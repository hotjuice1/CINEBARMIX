from pathlib import Path
import subprocess
import hashlib

BASE='f171e74be54ada8b6eb8fec34e0f5cee4b6a01a8'
EXPERIMENT='6f1af7eddd766663d179cd11e19509fa4c766bb3'
root=Path(__file__).resolve().parents[1]
def read(sha):
    return subprocess.check_output(['git','show',sha+':web-prototype/index.html'],cwd=root)
before=read(BASE)
experiment=read(EXPERIMENT)
assert (root/'web-prototype/index.html').read_bytes()==before, 'normal HTML differs from owner baseline'
assert before.split(b'</head>')[0]==experiment.split(b'</head>')[0]
target=root/'web-prototype/android-tv/app/src/perf008/assets'
target.mkdir(parents=True,exist_ok=True)
for label,flags in [('nav',[b'NAV']),('layer',[b'LAYER']),('combined',[b'NAV',b'LAYER'])]:
    data=experiment
    for flag in flags:
        key=b'PERF008_'+flag+b'=false'
        assert data.count(key)==1
        data=data.replace(key,b'PERF008_'+flag+b'=true')
    assert data.split(b'</head>')[0]==before.split(b'</head>')[0]
    dest=target/('perf008-'+label+'.html')
    dest.write_bytes(data)
    print(label, hashlib.sha256(data).hexdigest())
