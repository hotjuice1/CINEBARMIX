import io,zipfile,subprocess,re,hashlib
from pathlib import Path
from provenance import read,GOOGLE,CENTRAL

old=read(GOOGLE+'androidx/room/room-compiler-processing/2.6.1/room-compiler-processing-2.6.1.jar')
assert hashlib.sha256(old).hexdigest()=='6ce5f6c1aac61fc44595030cbf9e1c89cc29a29ea764472b4e4a49d272f0a7cd'
def fingerprint(data,name,prefix):
    z=zipfile.ZipFile(io.BytesIO(data))
    classes={x[len(prefix):] for x in z.namelist() if x.startswith(prefix) and x.endswith('.class')}
    path=Path(name+'.jar')
    path.write_bytes(data)
    cls=(prefix+'jvm/KotlinClassMetadata$Companion').replace('/','.')
    dump=subprocess.check_output(['javap','-p','-classpath',str(path),'-c',cls],text=True).replace('androidx/room/jarjarred/','').replace('androidx.room.jarjarred.','')
    dump=re.sub(r'#\d+','#',dump)
    Path('evidence/'+name+'.txt').write_text(dump)
    return classes,dump
target,methods=fingerprint(old,'room','androidx/room/jarjarred/kotlinx/metadata/')
for v in ('0.6.2','0.7.0','0.8.0','0.9.0'):
    data=read(CENTRAL+'org/jetbrains/kotlinx/kotlinx-metadata-jvm/'+v+'/kotlinx-metadata-jvm-'+v+'.jar')
    names,dump=fingerprint(data,v,'kotlinx/metadata/')
    print('FINGERPRINT',v,len(target),len(names),'different classes',len(target^names),'methods equal',dump==methods)
