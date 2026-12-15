import concurrent.futures, hashlib, re, urllib.request, urllib.error, urllib.parse
from pathlib import Path
import xml.etree.ElementTree as ET

GOOGLE = 'https://dl.google.com/dl/android/maven2/'
CENTRAL = 'https://repo.maven.apache.org/maven2/'
MIRROR = 'https://maven-central.storage-download.googleapis.com/maven2/'
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args): return None
def read(url):
    with urllib.request.build_opener(NoRedirect).open(url, timeout=40) as r:
        return r.read()
def records(path):
    for c in ET.parse(path).findall('.//{*}component'):
        g,n,v = [c.attrib[k] for k in ('group','name','version')]
        for a in c.findall('{*}artifact'):
            f = a.attrib['name']
            if not all(re.fullmatch(r'[A-Za-z0-9_.+-]+',x) and '..' not in x for x in (g,n,v,f)):
                raise ValueError(f)
            h, = a.findall('{*}sha256')
            yield '/'.join((g.replace('.','/'),n,v,f)), h.attrib['value']
def verify(item):
    path,h = item
    google = path.startswith(('androidx/', 'com/android/', 'com/google/android/', 'com/google/testing/'))
    bases = [GOOGLE,CENTRAL] if google else [CENTRAL,GOOGLE]
    errors=[]
    for base in bases:
        try:
            blob=read(base+path)
            if hashlib.sha256(blob).hexdigest()!=h: return 'MISMATCH '+path
            return 'OK '+h+' '+base+path
        except urllib.error.HTTPError as ex:
            if ex.code in (301,302,307,308):
                host=urllib.parse.urlsplit(ex.headers['Location']).hostname
                errors.append('redirect-blocked:'+str(host))
                if base==CENTRAL:
                    try:
                        data=read(MIRROR+path)
                        if hashlib.sha256(data).hexdigest()!=h:return 'MISMATCH '+path
                        return 'OK '+h+' '+MIRROR+path+' '+errors[-1]
                    except OSError as err: errors.append(str(err))
            else: errors.append(str(ex))
        except OSError as err: errors.append(str(err))
    return 'UNVERIFIED '+path+' '+','.join(errors)
if __name__=='__main__':
    baseline=dict(records('gradle/verification-metadata.xml'))
    changes={}
    for path,h in records('input/candidate.xml'):
        if path in baseline:
            if baseline[path]!=h: raise SystemExit('Changed checksum: '+path)
        else: changes[path]=h
    with concurrent.futures.ThreadPoolExecutor(5) as pool:
        results=list(pool.map(verify,changes.items()))
    Path('evidence/verified.txt').write_text('\n'.join(results)+'\n')
    failed=[x for x in results if not x.startswith('OK ')]
    print('Verified',len(results)-len(failed),'of',len(results))
    for x in failed[:12]: print(x)
    if failed or not results: raise SystemExit(1)
