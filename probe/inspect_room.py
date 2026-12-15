import hashlib,io,runpy,urllib.request,zipfile,subprocess,re
from pathlib import Path
out=Path('evidence')
out.mkdir(exist_ok=True)
google='https://dl.google.com/dl/android/maven2/'
def get(p):
    with urllib.request.urlopen(google+p,timeout=45) as r:
        if not r.url.startswith(google): raise ValueError(p)
        return r.read()
for v in ('2.6.1','2.8.4','2.8.5'):
    for n in ('room-compiler-processing','room-compiler'):
        p=f'androidx/room/{n}/{v}/{n}-{v}'
        raw=get(p+'.jar')
        jar=out/(n+'-'+v+'.jar')
        jar.write_bytes(raw)
        z=zipfile.ZipFile(io.BytesIO(raw))
        print(n,v,hashlib.sha256(raw).hexdigest())
        pom=get(p+'.pom')
        (out/(jar.stem+'.pom')).write_bytes(pom)
        for name in z.namelist():
            if name.endswith(('KotlinClassMetadata.class','JvmMetadataVersion.class','KotlinClassMetadata$Companion.class','KotlinClassMetadataUtilsKt.class')) or ('metadata' in name and name.endswith('.kotlin_module')):
                print(name)
            if name.endswith('JvmMetadataVersion.class'):
                data=subprocess.check_output(['javap','-c','-p','-classpath',str(jar),name[:-6].replace('/','.')])
                (out/(jar.stem+'-version.txt')).write_bytes(data)
        try:
            src=zipfile.ZipFile(io.BytesIO(get(p+'-sources.jar')))
            for name in src.namelist():
                if not name.endswith('.kt'):continue
                code=src.read(name).decode()
                if re.search(r'KotlinClassMetadata\.(read|readStrict|readLenient)',code):
                    print(name,[l.strip() for l in code.splitlines() if 'KotlinClassMetadata.read' in l][:3])
                    (out/(jar.stem+'-'+name.split('/')[-1])).write_text(code)
        except urllib.error.HTTPError as ex:print(ex.code,p)
for module in ('com/android/tools/r8','com/android/tools/build/gradle'):
    data=get(module+'/maven-metadata.xml').decode()
    print(module,re.findall(r'<version>(9\.1\.\d+|8\.13\.2)</version>',data)[-14:])
ks=urllib.request.urlopen('https://repo.maven.apache.org/maven2/com/google/devtools/ksp/symbol-processing-gradle-plugin/maven-metadata.xml').read().decode()
print('KSP',re.findall(r'<version>(2\.\d+\.\d+)</version>',ks)[-4:])
pairs=[('com.android.tools:r8','9.1.29'),('com.android.tools.build:gradle','8.13.2')]+[('androidx.room:'+n,v) for n in ('room-compiler','room-compiler-processing','room-runtime') for v in ('2.8.4','2.8.5')]
for p,res in zip(pairs,runpy.run_path('tools/check-dependencies.py')['query'](pairs),strict=True):print(p,res)
for j in out.glob('*.jar'):j.unlink()
