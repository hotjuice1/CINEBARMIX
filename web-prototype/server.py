"""Local CINEBARMIX server. Public catalog and artwork metadata only.
Run with Python 3. No dependencies. No video proxy or access-control bypass."""
import os, time, unicodedata, sqlite3, json, re, urllib.request, urllib.error, urllib.parse
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from pathlib import Path
from functools import partial
import threading, webbrowser, argparse, socket, ipaddress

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
            and (p.path == "/api/search/video/" or re.fullmatch(r"/api/(?:feeds|metainfo|video|tags|playlist|playlists|cardgroup|cardgroups|tv|person)/[A-Za-z0-9_/-]+/?", p.path))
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

ART_LOCK = threading.Lock()
ART_CACHE = {}
ART_DB = Path(os.environ.get('LOCALAPPDATA') or Path.home()) / 'CINEBARMIX' / 'artwork-cache.sqlite3'
ART_DB.parent.mkdir(parents=True, exist_ok=True)
def art_disk_get(key):
    with sqlite3.connect(ART_DB) as db:
        db.execute('CREATE TABLE IF NOT EXISTS artwork (key TEXT PRIMARY KEY, ts REAL, value TEXT)')
        row=db.execute('SELECT ts,value FROM artwork WHERE key=?',(json.dumps(key,ensure_ascii=False),)).fetchone()
        if row and time.time()-row[0]<30*86400: return json.loads(row[1])
    return None
def art_disk_put(key,result):
    with sqlite3.connect(ART_DB) as db:
        db.execute('CREATE TABLE IF NOT EXISTS artwork (key TEXT PRIMARY KEY, ts REAL, value TEXT)')
        db.execute('INSERT OR REPLACE INTO artwork VALUES (?,?,?)',(json.dumps(key,ensure_ascii=False),time.time(),json.dumps(result,ensure_ascii=False)))

def art_key(s):
    return "".join(c for c in unicodedata.normalize("NFKC",s.casefold().replace("ё","е")) if c.isalnum())
def art_json(host,path,params,headers=None):
    url="https://"+host+path+"?"+urllib.parse.urlencode(params)
    req=urllib.request.Request(url,headers={"Accept":"application/json","User-Agent":"CINEBARMIX/0.9.22 (personal media catalog)",**(headers or {})})
    with OPENER.open(req,timeout=8) as res:
        raw=res.read(LIMIT+1)
        if len(raw)>LIMIT: raise ValueError("Artwork response too large")
        return json.loads(raw)
def cinemeta_art(name,year,kind,original=""):
    # Public Stremio addon protocol, metadata only, no streams or credentials.
    names={art_key(n) for n in (name,original) if n.strip()}
    types=("movie",) if kind=="Фильмы" else ("series",) if kind=="Сериалы" else ("movie","series")
    candidates={}
    for category in types:
        for query in dict.fromkeys(filter(None,(original,name))):
            path="/catalog/"+category+"/top/search="+urllib.parse.quote(query,safe="")+".json"
            try:
                data=art_json("v3-cinemeta.strem.io",path,{})
            except (urllib.error.URLError,ValueError):
                continue
            for x in data.get("metas",[]):
                imdb=x.get("imdb_id") or x.get("id","")
                if not re.fullmatch(r"tt[0-9]+",str(imdb)): continue
                if x.get("type") and x["type"]!=category: continue
                if art_key(str(x.get("name") or "")) not in names: continue
                release=re.match(r"\d{4}",str(x.get("releaseInfo") or x.get("year") or ""))
                if year and (not release or release.group()!=year): continue
                candidates[(category,imdb)]=x
            if candidates and year: break
    if len(candidates)!=1: return {}
    (category,imdb),x=next(iter(candidates.items()))
    if not x.get("poster") or not x.get("background") or not x.get("description"):
        try:
            meta=art_json("v3-cinemeta.strem.io","/meta/"+category+"/"+imdb+".json",{}).get("meta",{})
            if (meta.get("imdb_id") or meta.get("id"))==imdb: x={**x,**meta}
        except (urllib.error.URLError,ValueError): pass
    return {"poster":x.get("poster") or "","backdrop":x.get("background") or "","source":"Cinemeta","credit":"https://www.imdb.com/title/"+imdb+"/","imdb_id":imdb,"description":str(x.get("description") or "")[:1600],"rating":x.get("imdbRating"),"rating_source":"IMDb","year":str(x.get("releaseInfo") or x.get("year") or "")[:4],"genres":x.get("genres") or []}

def kp_metadata(name,year,kind,original,imdb):
    # Optional independent provider; never infer or substitute a rating.
    token=os.environ.get("POISKKINO_API_KEY","").strip()
    if not token: return {}
    params={"limit":10}
    if re.fullmatch(r"tt[0-9]+",str(imdb or "")):
        params["externalId.imdb"]=imdb
        path="/v1.5/movie"
    else:
        if not year: return {}
        params["query"]=name
        path="/v1.5/movie/search"
    try:
        data=art_json("api.poiskkino.dev",path,params,{"X-API-KEY":token})
        names={art_key(n) for n in (name,original) if n.strip()}
        types={"Фильмы":{"movie"},"Сериалы":{"tv-series","animated-series"},"Мультфильмы":{"cartoon","animated-series"},"Аниме":{"anime"}}
        matches={}
        for x in data.get("docs",[]):
            if x.get("type") not in types.get(kind,set()): continue
            if imdb:
                if (x.get("externalId") or {}).get("imdb")!=imdb: continue
            elif str(x.get("year"))!=year or not any(art_key(str(x.get(k) or "")) in names for k in ("name","alternativeName","enName")): continue
            if x.get("id"): matches[x["id"]]=x
        if len(matches)!=1: return {}
        x=next(iter(matches.values()))
        score=float((x.get("rating") or {}).get("kp") or 0)
        votes=int((x.get("votes") or {}).get("kp") or 0)
        if not 0<score<=10 or votes<=0: return {}
        return {"kp_rating":score,"kp_votes":votes,"kp_id":x["id"],"description_ru":str(x.get("shortDescription") or x.get("description") or "")[:1600],"description_source":"ПоискКино","description_url":"https://www.kinopoisk.ru/film/"+str(x["id"])+"/"}
    except (urllib.error.URLError,ValueError,TypeError,AttributeError): return {}

def russian_metadata(name,year,original,imdb):
    # Russian Wikipedia lead, only after identity verification via Wikidata.
    if not year and not imdb: return {}
    try:
        for title in dict.fromkeys((name, name+" (фильм, "+year+")", name+" (фильм)")):
            data=art_json("ru.wikipedia.org","/w/api.php",{"action":"query","titles":title,"redirects":1,"prop":"pageprops|extracts","exintro":1,"explaintext":1,"format":"json","formatversion":2})
            pages=data.get("query",{}).get("pages",[])
            if len(pages)!=1: continue
            page=pages[0]
            qid=page.get("pageprops",{}).get("wikibase_item","")
            if not re.fullmatch(r"Q[0-9]+",qid): continue
            entity=art_json("www.wikidata.org","/wiki/Special:EntityData/"+qid+".json",{}).get("entities",{}).get(qid,{})
            claims=entity.get("claims",{})
            def values(prop):
                return [c.get("mainsnak",{}).get("datavalue",{}).get("value") for c in claims.get(prop,[])]
            ids=values("P345")
            if not imdb or imdb not in ids: continue
            extract=str(page.get("extract") or "").strip()
            if extract and re.search(r"[А-Яа-яЁё]",extract):
                return {"description_ru":extract[:1000],"description_source":"Википедия (CC BY-SA)","description_url":"https://ru.wikipedia.org/?curid="+str(page["pageid"])}
    except (urllib.error.URLError,ValueError,TypeError,KeyError,AttributeError): pass
    return {}

def match_art(name,year,kind,original=""):
    key=('cinemeta-v4',name,year,kind,original,bool(os.environ.get('TMDB_READ_TOKEN','').strip()),bool(os.environ.get('POISKKINO_API_KEY','').strip()))
    with ART_LOCK:
        hit=ART_CACHE.get(key)
        if hit and time.time()-hit[0]<86400: return hit[1]
        cached=art_disk_get(key)
        if cached and cached.get('poster') and not os.environ.get('POISKKINO_API_KEY','').strip(): return cached
        result={}
        names={art_key(n) for n in (name,original) if n.strip()}
        def exact(*values):
            return any(art_key(str(v or "")) in names for v in values)
        token=os.environ.get("TMDB_READ_TOKEN","").strip()
        try: result=cinemeta_art(name,year,kind,original)
        except (urllib.error.URLError,ValueError): result={}
        if token and not result.get('poster'):
            category="movie" if kind=="Фильмы" else "tv"
            matches={}
            for query,language in [(name,"ru-RU"),(original,"en-US")]:
                if not query: continue
                try:
                    data=art_json("api.themoviedb.org","/3/search/"+category,{"query":query,"language":language,"include_adult":"false"},{"Authorization":"Bearer "+token})
                except (urllib.error.URLError,ValueError):
                    continue
                for x in data.get("results",[]):
                    if x.get("adult") or not exact(x.get("title"),x.get("name"),x.get("original_title"),x.get("original_name")): continue
                    if year and str(x.get("release_date") or x.get("first_air_date") or "")[:4]!=year: continue
                    if x.get("poster_path"): matches[x["id"]]=x
                if len(matches)==1 and year: break
            candidates=list(matches.values())
            if len(candidates)==1:
                x=candidates[0]
                def image(field,size):
                    p=x.get(field) or ""
                    return "https://image.tmdb.org/t/p/"+size+p if re.fullmatch(r"/[A-Za-z0-9_.-]+",p) else ""
                result={"poster":image("poster_path","w500"),"backdrop":image("backdrop_path","w1280"),"source":"TMDB","credit":"https://www.themoviedb.org/"+category+"/"+str(x["id"]),"description":str(x.get("overview") or "")[:1600],"rating":x.get("vote_average") if x.get("vote_count",0)>0 else None,"rating_source":"TMDB","year":str(x.get("release_date") or x.get("first_air_date") or "")[:4]}
        if not result.get("poster") and kind in ("Сериалы","Аниме"):
            data=art_json("api.tvmaze.com","/search/shows",{"q":original or name})
            candidates=[x["show"] for x in data if exact(x["show"].get("name")) and (not year or str(x["show"].get("premiered") or "")[:4]==year)]
            if len(candidates)==1:
                x=candidates[0]
                result={"poster":(x.get("image") or {}).get("original",""),"source":"TVmaze","credit":x.get("url",""),"description":re.sub(r"<[^>]*>","",str(x.get("summary") or ""))[:1600],"rating":(x.get("rating") or {}).get("average"),"rating_source":"TVmaze","year":str(x.get("premiered") or "")[:4],"genres":x.get("genres") or []}
        if not result.get("poster"):
            # Commons only: exact Russian Wikipedia title, no non-free images from other wikis.
            data=art_json("ru.wikipedia.org","/w/api.php",{"action":"query","titles":name,"prop":"pageprops","format":"json","formatversion":"2"})
            pages=data.get("query",{}).get("pages",[])
            qid=pages[0].get("pageprops",{}).get("wikibase_item","") if len(pages)==1 and exact(pages[0].get("title")) else ""
            if re.fullmatch(r"Q[0-9]+",qid):
                entity=art_json("www.wikidata.org","/wiki/Special:EntityData/"+qid+".json",{}).get("entities",{}).get(qid,{})
                claims=entity.get("claims",{})
                dates=[str(c.get("mainsnak",{}).get("datavalue",{}).get("value",{}).get("time",""))[1:5] for c in claims.get("P577",[])]
                posters=[c.get("mainsnak",{}).get("datavalue",{}).get("value","") for c in claims.get("P3383",[])]
                if posters and year and year in dates:
                    file=posters[0]
                    if isinstance(file,str) and file:
                        info=art_json("commons.wikimedia.org","/w/api.php",{"action":"query","titles":"File:"+file,"prop":"imageinfo","iiprop":"url|extmetadata","iiurlwidth":500,"format":"json","formatversion":"2"})
                        ii=info.get("query",{}).get("pages",[{}])[0].get("imageinfo",[{}])[0]
                        result={"poster":ii.get("thumburl",""),"source":"Wikimedia Commons","credit":ii.get("descriptionurl","")}
        result.update(kp_metadata(name,year,kind,original,result.get('imdb_id')))
        if not result.get('description_ru') and not re.search(r'[А-Яа-яЁё]',str(result.get('description') or '')):
            result.update(russian_metadata(name,year,original,result.get('imdb_id')))
        if result.get('poster'): art_disk_put(key,result)
        ART_CACHE[key]=(time.time(),result)
        if len(ART_CACHE)>2000: ART_CACHE.pop(next(iter(ART_CACHE)))
        return result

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
        if p.path not in ('/', '/index.html', '/_catalog/health', '/_catalog/artwork', '/_catalog/rutube'):
            return self.reply(404,{'error':'Not found'})
        host=self.headers.get('Host','').split(':')[0]
        try: trusted=host=='localhost' or ipaddress.ip_address(host).is_loopback or ipaddress.ip_address(host).is_private
        except ValueError: trusted=False
        if not trusted: return self.reply(403,{'error':'Untrusted host'})
        if p.path=="/_catalog/health":
            return self.reply(200,{"ok":True})
        if p.path=="/_catalog/artwork":
            if self.headers.get("Sec-Fetch-Site")=="cross-site":
                return self.reply(403,{"error":"Cross-site request rejected"})
            params=urllib.parse.parse_qs(p.query)
            name=params.get("name",[""])[0].strip()
            year=params.get("year",[""])[0]
            kind=params.get("type",[""])[0]
            original=params.get("original",[""])[0][:150]
            if not 1<=len(name)<=150 or (year and not re.fullmatch(r"[0-9]{4}",year)):
                return self.reply(400,{"error":"Invalid metadata query"})
            try: return self.reply(200,match_art(name,year,kind,original))
            except Exception: return self.reply(503,{"error":"Artwork source unavailable"})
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
    parser=argparse.ArgumentParser(description="CINEBARMIX local cinema")
    parser.add_argument("--tv",action="store_true",help="Allow access from your trusted local network")
    args=parser.parse_args()
    server=ThreadingHTTPServer(("0.0.0.0" if args.tv else "127.0.0.1",8765),partial(Handler,directory=str(ROOT)))
    print("CINEBARMIX: http://127.0.0.1:8765/index.html",flush=True)
    if args.tv:
        print("TV mode: private home network only. Do not forward port 8765 on your router.",flush=True)
        try:
            with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as sock:
                sock.connect(("192.0.2.1",80))
                print("Open on TV: http://"+sock.getsockname()[0]+":8765/index.html",flush=True)
        except OSError:
            print("Use ipconfig to find your PC's local IPv4 address.",flush=True)
    webbrowser.open("http://127.0.0.1:8765/index.html")
    try: server.serve_forever()
    except KeyboardInterrupt: pass
    finally: server.server_close()
