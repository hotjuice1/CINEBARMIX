#!/usr/bin/env python3
"""CINEBARMIX Perf009 local Android TV capture. Python 3.8+, adb only."""
import argparse, csv, json, math, os, re, shutil, subprocess, sys, time, zipfile
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime

PKG="com.cinebarmix.personal.tv.perf009"
ACT=PKG+"/com.cinebarmix.personal.tv.MainActivity"
ROOT=Path(__file__).resolve().parent
ADB=os.environ.get("ADB") or shutil.which("adb")
if not ADB and (ROOT/"platform-tools"/"adb.exe").exists(): ADB=str(ROOT/"platform-tools"/"adb.exe")
if not ADB and (ROOT/"platform-tools"/"adb").exists(): ADB=str(ROOT/"platform-tools"/"adb")
def quant(a,p):
    return round(sorted(a)[max(0,math.ceil(len(a)*p)-1)],2) if a else None
def stats(a):
    return dict(n=len(a),p50=quant(a,.5),p95=quant(a,.95),p99=quant(a,.99),max=max(a) if a else None)
def events(path):
    if not path.exists(): return []
    out=[]
    for line in path.read_text(encoding="utf-8",errors="replace").splitlines():
        if "CINE009 " not in line: continue
        try: out.append(json.loads(line.split("CINE009 ",1)[1]))
        except (ValueError,TypeError): pass
    return out
def section_summary(path):
    es=events(path)
    sections=[e for e in es if e.get("kind")=="section"]
    timed=[e["raf_ms"] for e in sections if isinstance(e.get("raf_ms"),(int,float))]
    input_timed=[e["input_raf_ms"] for e in sections if isinstance(e.get("input_raf_ms"),(int,float))]
    commits=[e["commit_ms"] for e in sections if isinstance(e.get("commit_ms"),(int,float))]
    return dict(section_events=len(sections),click_to_raf=stats(timed),input_to_raf=stats(input_timed),click_to_dom_commit=stats(commits),
                periodic=[e for e in es if e.get("kind")=="periodic"],images=[e for e in es if e.get("kind")=="images"],viewport=[e for e in es if e.get("kind")=="viewport"])
def parse_gfx(text):
    # Android gfxinfo CSV flags=0, FrameCompleted-IntendedVsync in ns.
    values=[]; header=None
    for line in text.splitlines():
        parts=line.strip().split(",")
        if parts and parts[0]=="Flags" and "IntendedVsync" in parts and "FrameCompleted" in parts:
            header=parts; continue
        if line.startswith("---PROFILEDATA---"): header=None; continue
        if not header: continue
        try:
            if int(parts[header.index("Flags")])!=0: continue
            t=int(parts[header.index("FrameCompleted")])-int(parts[header.index("IntendedVsync")])
            if 0<t<10**10: values.append(t/1e6)
        except (ValueError,IndexError): pass
    return dict(duration_ms=stats(values),over_16_7=sum(v>16.6667 for v in values))
def parse_mem(text):
    out={}
    for key in ["TOTAL PSS","TOTAL RSS","TOTAL SWAP PSS"]:
        m=re.search(r"\b"+key+r":\s*(\d+)",text)
        if m: out[key.lower().replace(" ","_")+"_kb"]=int(m.group(1))
    for key in ["Java Heap","Native Heap","Code","Stack","Graphics","Private Other","System"]:
        m=re.search(r"^\s*"+key+r":\s*(\d+)",text,re.M)
        if m: out[key.lower().replace(" ","_")+"_kb"]=int(m.group(1))
    return out
class Session:
    def __init__(self,serial,out):
        self.serial=serial;self.out=out;self.failures=[];self.log=None
    def adb(self,*args,timeout=35,stdin=None,check=True):
        p=subprocess.run([ADB,"-s",self.serial,*args],input=stdin,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=timeout)
        text=p.stdout.decode("utf-8",errors="replace")
        if check and p.returncode: raise RuntimeError("adb "+str(args[:3])+": "+text[-300:])
        return p.returncode,text
    def capture(self,path,*args,timeout=45):
        try:
            rc,t=self.adb(*args,timeout=timeout,check=False)
            path.write_text(t,encoding="utf-8")
            if rc: self.failures.append({"file":path.name,"returncode":rc})
            return t
        except Exception as e:
            self.failures.append({"file":path.name,"error":str(e)})
            path.write_text("ERROR "+str(e),encoding="utf-8");return ""
    def hardware(self):
        for name,args in {
            "display":("dumpsys","display"),"cpuinfo":("cat","/proc/cpuinfo"),"meminfo":("cat","/proc/meminfo"),
            "webview":("dumpsys","webviewupdate"),"surfaceflinger":("dumpsys","SurfaceFlinger"),
            "thermal":("dumpsys","thermalservice"),"codec":("dumpsys","media.codec"),
            "gpu":("dumpsys","gpu"),"wm-size":("wm","size"),"wm-density":("wm","density")}.items():
            self.capture(self.out/("hardware-"+name+".txt"),"shell",*args)
        props={}
        for p in ["ro.product.manufacturer","ro.product.model","ro.board.platform","ro.hardware","ro.soc.model","ro.soc.manufacturer","ro.build.version.release","ro.build.version.sdk","ro.product.cpu.abilist"]:
            _,v=self.adb("shell","getprop",p,check=False);props[p]=v.strip()
        (self.out/"hardware.json").write_text(json.dumps(props,indent=2),encoding="utf-8")
    def start_log(self,folder):
        self.stop_log();folder.mkdir(parents=True,exist_ok=True)
        self.logpath=folder/"cine.log";self.logfile=self.logpath.open("wb")
        self.log=subprocess.Popen([ADB,"-s",self.serial,"logcat","-v","epoch","-T","1","-s","CinePerf009:I","*:S"],stdout=self.logfile,stderr=subprocess.STDOUT)
        time.sleep(.5)
    def stop_log(self):
        if self.log:
            self.log.terminate()
            try:self.log.wait(timeout=5)
            except subprocess.TimeoutExpired:self.log.kill();self.log.wait()
            self.logfile.close();self.log=None
    def wait(self,fn,seconds=25):
        end=time.monotonic()+seconds
        while time.monotonic()<end:
            r=fn(events(self.logpath))
            if r is not None:return r
            if self.log and self.log.poll() is not None:raise RuntimeError("logcat ended")
            time.sleep(.2)
        raise RuntimeError("UI telemetry timeout; inspect "+str(self.logpath))
    def launch(self,folder,variant="baseline",probe=False):
        self.adb("shell","am","force-stop",PKG);self.start_log(folder)
        args=["shell","am","start","-W","-n",ACT,"--es","perf_variant",variant]
        if probe:args+=["--ez","surface_probe","true"]
        self.adb(*args,timeout=45)
        if not probe:
            self.wait(lambda es:next((e for e in reversed(es) if e.get("kind")=="ready"),None),45)
            self.adb("shell","dumpsys","gfxinfo",PKG,"reset",check=False)
    def focus(self,es):
        for e in reversed(es):
            if e.get("kind") in ("focus","ready"):return e.get("nav")
        return None
    def switch(self,target):
        es=events(self.logpath);cur=self.focus(es)
        if cur is None or cur<0:raise RuntimeError("Not in sidebar; no unsafe key presses sent")
        if cur!=target:
            code="20" if cur<target else "19"
            # One at a time avoids queuing ahead of the WebView vertical key bridge.
            for expected in range(cur+(1 if cur<target else -1),target+(1 if cur<target else -1),1 if cur<target else -1):
                self.adb("shell","input","keyevent",code,timeout=10)
                self.wait(lambda es:True if self.focus(es)==expected else None,6)
        before=len(events(self.logpath))
        self.adb("shell","input","keyevent","23",timeout=10)
        self.wait(lambda es:next((e for e in es[before:] if e.get("kind")=="section" and e.get("to")==target and isinstance(e.get("raf_ms"),(int,float))),None),20)
    def snapshot(self,folder,number):
        folder.mkdir(parents=True,exist_ok=True);p=folder/("snapshot-%04d"%number);p.mkdir(exist_ok=True)
        gfx=self.capture(p/"gfxinfo.txt","shell","dumpsys","gfxinfo",PKG,"framestats")
        mem=self.capture(p/"meminfo.txt","shell","dumpsys","meminfo","-d",PKG)
        self.capture(p/"ps.txt","shell","ps","-A")
        # Renderer may be a separate sandbox process; identify via OS process list and collect PID PSS where possible.
        ps=(p/"ps.txt").read_text(encoding="utf-8",errors="replace")
        for line in ps.splitlines()[1:]:
            cols=line.split()
            if len(cols)>=2 and cols[1].isdigit() and PKG in line and "sandboxed_process" in line:
                self.capture(p/("renderer-"+cols[1]+".txt"),"shell","dumpsys","meminfo","-d",cols[1])
        for name,args in {"layers":("dumpsys","SurfaceFlinger","--list"),"surfaceflinger":("dumpsys","SurfaceFlinger"),
                          "cpu":("dumpsys","cpuinfo"),"thermal":("dumpsys","thermalservice"),"codec":("dumpsys","media.codec")}.items():
            self.capture(p/(name+".txt"),"shell",*args)
        (p/"summary.json").write_text(json.dumps({"epoch":time.time(),"gfx":parse_gfx(gfx),"memory":parse_mem(mem)},indent=2),encoding="utf-8")
    def trace(self,folder,label):
        remote="/data/misc/perfetto-traces/cine009-"+str(int(time.time()))+"-"+label+".pftrace"
        try:
            conf=(ROOT/"perf009.pbtxt").read_bytes()
            rc,t=self.adb("shell","perfetto","--txt","-c","-","-o",remote,stdin=conf,timeout=45,check=False)
            (folder/("perfetto-"+label+".txt")).write_text(t,encoding="utf-8")
            if rc:raise RuntimeError(t[-300:])
            self.adb("pull",remote,str(folder/(label+".pftrace")),timeout=90)
        except Exception as e:self.failures.append({"trace":label,"error":str(e)})
        finally:
            try:self.adb("shell","rm","-f",remote,check=False)
            except Exception:pass
    def run_arm(self,variant,count,soak_seconds=0):
        folder=self.out/variant;self.launch(folder,variant if variant!="soak" else "baseline")
        total=0;started=time.monotonic();end=started+soak_seconds;next_sample=started+300
        self.snapshot(folder,0)
        # 0=Home, 9=Settings, 5=Favorites; never activate content or destructive settings controls.
        sequence=[9,0,5,0,9,0,2,0]
        with ThreadPoolExecutor(max_workers=1) as pool:
            trace=pool.submit(self.trace,folder,"navigation")
            try:
                while total<count or (soak_seconds and time.monotonic()<end):
                    self.switch(sequence[total%len(sequence)]);total+=1
                    if total%25==0:print(variant,total,"verified switches",flush=True)
                    if time.monotonic()>=next_sample or (not soak_seconds and total%50==0):
                        self.snapshot(folder,total);next_sample=time.monotonic()+300
                    time.sleep(.25 if not soak_seconds else 2)
            finally:trace.result()
        self.snapshot(folder,total)
        timeline=[json.loads(p.read_text(encoding="utf-8")) for p in sorted(folder.glob("snapshot-*/summary.json"))]
        result=section_summary(self.logpath);result.update({"memory_timeline":timeline,"verified_switches":total,"duration_s":round(time.monotonic()-started,1),"planned_soak_s":soak_seconds})
        (folder/"summary.json").write_text(json.dumps(result,indent=2),encoding="utf-8")
        self.stop_log();return result
    def probe(self):
        folder=self.out/"surface-probe";self.launch(folder,probe=True)
        with ThreadPoolExecutor(max_workers=1) as pool:
            trace=pool.submit(self.trace,folder,"surfaces");time.sleep(25);self.snapshot(folder,0);trace.result()
        self.stop_log()
    def video(self):
        folder=self.out/"video-manual";self.launch(folder)
        print("Select a known 4K source with the remote and start playback. Then press Enter here.",flush=True)
        input()
        with ThreadPoolExecutor(max_workers=1) as pool:
            trace=pool.submit(self.trace,folder,"video");time.sleep(30);self.snapshot(folder,0);trace.result()
        self.stop_log()
def selftest():
    assert stats([1,2,3,4])["p95"]==4
    s="---PROFILEDATA---\nFlags,IntendedVsync,FrameCompleted\n0,100000000,116000000\n1,100000000,160000000\n0,200000000,230000000\n---PROFILEDATA---"
    assert parse_gfx(s)["duration_ms"]["n"]==2 and parse_gfx(s)["over_16_7"]==1
    assert parse_mem("TOTAL PSS: 12345 TOTAL RSS: 23456\n Native Heap: 4321\n Graphics: 10")["native_heap_kb"]==4321
    print("parser self-test PASS")
def main():
    p=argparse.ArgumentParser();p.add_argument("--device");p.add_argument("--connect");p.add_argument("--minutes",type=float,default=120);p.add_argument("--switches",type=int,default=100)
    p.add_argument("--baseline-only",action="store_true");p.add_argument("--video",action="store_true");p.add_argument("--self-test",action="store_true");p.add_argument("--apk",type=Path,default=ROOT/"CINEBARMIX-perf009.apk")
    a=p.parse_args()
    if a.self_test:selftest();return 0
    if not ADB:raise RuntimeError("adb not found. Install official Android SDK Platform-Tools and put adb on PATH, or extract platform-tools beside this script.")
    if a.minutes<0 or a.switches<1:raise RuntimeError("Invalid duration/count")
    if a.connect:subprocess.run([ADB,"connect",a.connect],check=True)
    devices=subprocess.check_output([ADB,"devices"],text=True).splitlines()[1:]
    ready=[line.split()[0] for line in devices if len(line.split())>=2 and line.split()[1]=="device"]
    serial=a.device or (ready[0] if len(ready)==1 else None)
    if not serial or serial not in ready:raise RuntimeError("Authorize TV ADB and connect it; if multiple devices use --device SERIAL. See adb devices.")
    if not a.apk.is_file():raise RuntimeError("APK missing "+str(a.apk))
    out=ROOT/("CINE009-"+datetime.now().strftime("%Y%m%d-%H%M%S"));out.mkdir();s=Session(serial,out);results={}
    try:
        s.adb("install","-r",str(a.apk),timeout=120)
        s.hardware()
        for v in (["baseline"] if a.baseline_only else ["baseline","images"]):
            try:results[v]=s.run_arm(v,a.switches)
            except Exception as e:s.failures.append({"arm":v,"error":str(e)});s.stop_log()
        if a.minutes:
            try:results["soak"]=s.run_arm("soak",0,a.minutes*60)
            except Exception as e:s.failures.append({"arm":"soak","error":str(e)});s.stop_log()
        try:s.probe()
        except Exception as e:s.failures.append({"arm":"surface-probe","error":str(e)});s.stop_log()
        if a.video:s.video()
    except KeyboardInterrupt:s.failures.append({"interrupted":True})
    finally:
        s.stop_log()
        (out/"report.json").write_text(json.dumps({"results":results,"failures":s.failures,"note":"ADB input and RAF proxies, not physical remote-to-photon; gfxinfo rolling native window data; raw system dumps may contain private app names."},indent=2),encoding="utf-8")
        z=out.with_suffix(".zip")
        with zipfile.ZipFile(z,"w",zipfile.ZIP_DEFLATED) as f:
            for file in out.rglob("*"):
                if file.is_file():f.write(file,file.relative_to(out))
        print("Local report:",z,"\nReview raw system dumps before sharing. No upload performed.",flush=True)
    return 1 if s.failures else 0
if __name__=="__main__":
    try:sys.exit(main())
    except Exception as e:print("ERROR:",e,file=sys.stderr);sys.exit(1)
