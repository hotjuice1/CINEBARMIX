"""Only in the hosted CI emulator. Copy a real schema to a different application ID."""
import sqlite3, subprocess, time, tempfile
from pathlib import Path

old = "com.cinebarmix"
new = old + ".probe"

def adb(*args, data=None):
    return subprocess.check_output(["adb",*args],input=data,timeout=60)

def launch(app, *extras):
    adb("shell","am","start","-W","-n",app+"/com.cinebarmix.ratings.MainActivity",*extras)

def stop(app):
    adb("shell","am","force-stop",app)

def extract(file):
    return adb("exec-out","run-as",old,"cat","databases/"+file)

assert adb("shell","getprop","ro.kernel.qemu").strip()==b"1"
adb("install","previous/legacy.apk")
launch(old)
time.sleep(10)
stop(old)
with tempfile.TemporaryDirectory() as tmp:
    db=Path(tmp)/"ratings.db"
    db.write_bytes(extract("ratings.db"))
    names=adb("shell","run-as",old,"ls","databases").split()
    if b"ratings.db-wal" in names:
        (db.parent/"ratings.db-wal").write_bytes(extract("ratings.db-wal"))
    con=sqlite3.connect(db)
    assert con.execute("pragma user_version").fetchone()==(1,)
    print("Original identity",con.execute("select identity_hash from room_master_table").fetchall())
    con.executemany("insert into ratings(titleKey,source,externalId,score,votes,updatedAt,asOf) values(?,?,?,?,?,?,?)",[
        ("ci-legacy","IMDB","tt0000001",7.5,867,1700000000000,None),
        ("ci-legacy","TMDB","99",6.25,None,1700000000100,"2023-08-03")])
    con.commit()
    con.execute("pragma wal_checkpoint(truncate)")
    con.close()
    adb("install","probe/probe.apk")
    adb("shell","run-as",new,"mkdir","databases")
    adb("shell","-T","run-as",new,"sh","-c","'cat > databases/ratings.db'",data=db.read_bytes())
    assert adb("exec-out","run-as",new,"cat","databases/ratings.db")==db.read_bytes()
    for phase in ("open","reopen"):
        adb("logcat","-c")
        launch(new,"--es","dbcheck",phase)
        time.sleep(3)
        lines=adb("logcat","-d","DB_CHECK:I","AndroidRuntime:E","*:S").decode()
        print(lines[-2000:])
        assert "PASS "+phase in lines
        stop(new)
