"""Local CINEBARMIX server. Only public RUTUBE catalog JSON is fetched.
Run with Python 3. No dependencies. No video proxy or access-control bypass."""
import os, json, re, urllib.request, urllib.error, urllib.parse
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from pathlib import Path
from functools import partial
import threading, webbrowser

ROOT = Path(__file__).resolve().parent
LIMIT = 4 * 1024 * 1024
SLOTS = threading.BoundedSemaphore(4)
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None
OPENER = urllib.request.build_opener(NoRedirect())

def allowed(url):
    p = urllib.parse.urlsplit(url)
    return (p.scheme == "https" and p.netloc == "rutube.ru"
            and re.fullmatch(r"/api/(?:feeds|metainfo|video|tags|playlist|playlists|cardgroup|cardgroups|tv|person)/[A-Za-z0-9_/-]+/?", p.path)
            and ".." not in p.path and not p.fragment)

def upstream(url):
    for _ in range(3):
        if not allowed(url):
            raise ValueError("Unsupported catalog URL")
        req = urllib.request.Request(url, headers={"Accept":"application/json","User-Agent":"CINEBARMIX/0.9.9"})
        try:
            with OPENER.open(req, timeout=12) as res:
                raw = res.read(LIMIT+1)
                if len(raw)>LIMIT: raise ValueError("Response too large")
                return json.loads(raw)
        except urllib.error.HTTPError as e:
            if e.code in (301,302,307,308) and e.headers.get("Location"):
                url = urllib.parse.urljoin(url,e.headers["Location"])
                continue
            raise
    raise ValueError("Too many redirects")

def vk_search(q):
    token = os.environ.get("VK_ACCESS_TOKEN", "").strip()
    if not token:
        raise ValueError("Для поиска VK Видео задайте VK_ACCESS_TOKEN перед запуском server.py.")
    if not 1 <= len(q) <= 150:
        raise ValueError("Введите название длиной до 150 символов.")
    # Token stays server-side; never include it in URLs or returned errors.
    body = urllib.parse.urlencode({"access_token":token,"v":"5.199","q":q,"count":50,"sort":2,"filters":"long","adult":0}).encode()
    req = urllib.request.Request("https://api.vk.com/method/video.search",data=body,headers={"Accept":"application/json"})
    with OPENER.open(req,timeout=15) as res:
        raw=res.read(LIMIT+1)
        if len(raw)>LIMIT: raise ValueError("VK response too large")
        data=json.loads(raw)
    if "error" in data:
        raise ValueError("VK API: код ошибки "+str(data["error"].get("error_code","unknown")))
    items=[]
    for x in data.get("response",{}).get("items",[]):
        if x.get("is_private") or x.get("is_live") or x.get("is_paid") or not x.get("player") or x.get("duration",0)<1200:
            continue
        p=urllib.parse.urlsplit(x["player"])
        if p.scheme!="https" or p.netloc not in ("vk.com","vkvideo.ru") or p.path!="/video_ext.php":
            continue
        if not isinstance(x.get("owner_id"),int) or not isinstance(x.get("id"),int):
            continue
        images=[i for i in x.get("image",[]) if isinstance(i,dict)]
        image=max(images,key=lambda i:i.get("width",0),default={}).get("url","")
        items.append({"id":x["id"],"owner_id":x["owner_id"],"title":x.get("title",""),"description":x.get("description",""),"player":x["player"],"image":image,"views":x.get("views",0)})
    return {"items":items}

class Handler(SimpleHTTPRequestHandler):
    def reply(self, status, data):
        raw=json.dumps(data,ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type","application/json; charset=utf-8")
        self.send_header("Cache-Control","no-store")
        self.send_header("Content-Length",str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)
    def do_GET(self):
        p=urllib.parse.urlsplit(self.path)
        if p.path=="/_catalog/health":
            return self.reply(200,{"ok":True})
        if p.path=="/_catalog/vk":
            if self.headers.get("Sec-Fetch-Site")=="cross-site":
                return self.reply(403,{"error":"Cross-site request rejected"})
            if not SLOTS.acquire(timeout=2):
                return self.reply(503,{"error":"Busy"})
            try:
                return self.reply(200,vk_search(urllib.parse.parse_qs(p.query).get("q",[""])[0].strip()))
            except ValueError as e:
                return self.reply(400,{"error":str(e)[:200]})
            except Exception:
                return self.reply(502,{"error":"VK API недоступен"})
            finally:
                SLOTS.release()
        if p.path!="/_catalog/rutube":
            return super().do_GET()
        if self.headers.get("Sec-Fetch-Site")=="cross-site":
            return self.reply(403,{"error":"Cross-site request rejected"})
        url=urllib.parse.parse_qs(p.query).get("url",[""])[0]
        if not allowed(url):
            return self.reply(400,{"error":"Unsupported catalog URL"})
        if not SLOTS.acquire(timeout=2):
            return self.reply(503,{"error":"Busy"})
        try:
            self.reply(200,upstream(url))
        except urllib.error.HTTPError as e:
            self.reply(502,{"error":"RUTUBE HTTP "+str(e.code)})
        except Exception as e:
            self.reply(502,{"error":str(e)[:200]})
        finally:
            SLOTS.release()

if __name__=="__main__":
    server=ThreadingHTTPServer(("127.0.0.1",8765),partial(Handler,directory=str(ROOT)))
    print("CINEBARMIX: http://127.0.0.1:8765/index.html",flush=True)
    webbrowser.open("http://127.0.0.1:8765/index.html")
    try: server.serve_forever()
    except KeyboardInterrupt: pass
    finally: server.server_close()
