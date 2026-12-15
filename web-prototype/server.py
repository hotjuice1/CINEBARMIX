"""Local CINEBARMIX server. Only public RUTUBE catalog JSON is fetched.
Run with Python 3. No dependencies. No video proxy or access-control bypass."""
import json, re, urllib.request, urllib.error, urllib.parse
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
