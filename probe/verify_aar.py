import json, hashlib, re
from provenance import GOOGLE, read, records
files=dict(records('input/candidate.xml'))
for g,n,v in [('room','room-runtime','2.8.5'),('sqlite','sqlite','2.6.2'),('sqlite','sqlite-framework','2.6.2')]:
    base=f'androidx/{g}/{n}-android/{v}/'
    module=base+f'{n}-android-{v}.module'
    data=read(GOOGLE+module)
    assert hashlib.sha256(data).hexdigest()==files[module]
    urls={f['url'] for variant in json.loads(data)['variants'] for f in variant.get('files',[]) if f['name']==n+'.aar'}
    url,=urls
    assert re.fullmatch(r'[a-z0-9.-]+\.aar',url) and '..' not in url
    actual=hashlib.sha256(read(GOOGLE+base+url)).hexdigest()
    assert actual==files[base+n+'.aar']
    print('MATCH',base+url,actual)
