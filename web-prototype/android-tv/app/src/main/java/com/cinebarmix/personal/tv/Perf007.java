package com.cinebarmix.personal.tv;
import android.app.Activity;
import android.net.Uri;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

/** Opt-in diagnostic only. A scaled Android View is NOT proof of a capped Chromium raster buffer. */
final class Perf007 implements AutoCloseable {
    private static final String TAG="CinePerf007",ORIGIN="https://appassets.androidplatform.net:8765";
    private final Activity activity;private final FrameLayout root;private final WebView web;private final boolean requested;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WebMessagePort port;private int epoch=0,modeGeneration=0;private boolean closed=false,wantLow=false;
    private final View.OnLayoutChangeListener sizeListener=(v,l,t,r,b,ol,ot,orr,ob)->{if(r-l!=orr-ol||b-t!=ob-ot){if(port==null)logSize("window");else apply(wantLow,-1);}};
    private final HandlerThread frames=new HandlerThread("cine-perf007-frames");
    private final long[] frameTimes=new long[120];private int frameCount=0,frameDrops=0;
    private final Window.OnFrameMetricsAvailableListener frameListener=(w,m,d)->{
        if(m.getMetric(FrameMetrics.FIRST_DRAW_FRAME)!=0)return;frameTimes[frameCount++]=m.getMetric(FrameMetrics.TOTAL_DURATION);frameDrops+=d;
        if(frameCount==frameTimes.length){long[] a=frameTimes.clone();Arrays.sort(a);Log.i(TAG,String.format(Locale.ROOT,"window_frames=%d p50_ms=%.2f p95_ms=%.2f p99_ms=%.2f callback_drops=%d",a.length,a[59]/1e6,a[113]/1e6,a[118]/1e6,frameDrops));frameCount=0;frameDrops=0;}
    };
    Perf007(Activity a,FrameLayout r,WebView w,boolean requested){activity=a;root=r;web=w;this.requested=requested;root.addOnLayoutChangeListener(sizeListener);frames.start();a.getWindow().addOnFrameMetricsAvailableListener(frameListener,new Handler(frames.getLooper()));root.post(()->logSize("initial"));}
    void pageStarted(){epoch++;modeGeneration++;closePort();wantLow=false;setSize(false);}
    void pageFinished(){
        final int e=++epoch;closePort();wantLow=false;setSize(false);
        try{
            String script;try(InputStream in=activity.getAssets().open("perf007.js");ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);script=out.toString("UTF-8");}
            final String nonce=UUID.randomUUID().toString();
            web.evaluateJavascript("("+script+")("+JSONObject.quote(nonce)+")",result->{
                if(closed||epoch!=e)return;
                try{WebMessagePort[] pair=web.createWebMessageChannel();port=pair[0];port.setWebMessageCallback(new WebMessagePort.WebMessageCallback(){@Override public void onMessage(WebMessagePort p,WebMessage m){if(port==p&&!closed&&epoch==e)receive(m.getData());}},handler);
                    web.postWebMessage(new WebMessage(nonce,new WebMessagePort[]{pair[1]}),Uri.parse(ORIGIN));
                }catch(RuntimeException ex){Log.w(TAG,"channel unavailable; full view retained",ex);closePort();forceFull();}
            });
        }catch(Exception ex){Log.w(TAG,"diagnostic channel unavailable",ex);forceFull();}
    }
    private void receive(String raw){
        if(raw==null||raw.length()>2048)return;
        try{JSONObject j=new JSONObject(raw);String kind=j.optString("kind");if("ready".equals(kind)){
                Log.i(TAG,"web_ready "+j.optJSONObject("metrics"));send(new JSONObject().put("kind","config").put("enabled",requested&&eligible()));
            }else if("mode".equals(kind)){String mode=j.optString("mode");int id=j.optInt("id",-1);if(id<0||(!"ui".equals(mode)&&!"full".equals(mode)))return;apply(requested&&"ui".equals(mode),id);
            }else if("metrics".equals(kind)){Log.i(TAG,"web_metrics "+j.optJSONObject("metrics"));}
        }catch(Exception e){Log.w(TAG,"invalid diagnostic message",e);}
    }
    private boolean eligible(){return root.getWidth()>1920&&root.getHeight()>1080;}
    private int[] target(boolean low){int w=root.getWidth(),h=root.getHeight();if(w<=0||h<=0)return new int[]{0,0};double s=low&&eligible()?Math.min(1920.0/w,1080.0/h):1.0;return new int[]{Math.max(1,(int)Math.round(w*s)),Math.max(1,(int)Math.round(h*s))};}
    private void setSize(boolean low){
        int w=root.getWidth(),h=root.getHeight();int[] xy=target(low);boolean reduced=w>0&&h>0&&(xy[0]<w||xy[1]<h);
        int targetW=reduced?xy[0]:-1,targetH=reduced?xy[1]:-1;
        ViewGroup.LayoutParams lp=web.getLayoutParams();if(lp.width!=targetW||lp.height!=targetH)web.setLayoutParams(new FrameLayout.LayoutParams(targetW,targetH));
        web.setPivotX(0);web.setPivotY(0);web.setScaleX(reduced?(float)w/xy[0]:1f);web.setScaleY(reduced?(float)h/xy[1]:1f);
    }
    private void apply(boolean low,int id){wantLow=low;int generation=++modeGeneration;setSize(low);awaitLayout(generation,id,0);}
    private void awaitLayout(int generation,int id,int attempt){web.postOnAnimation(()->{
        if(closed||generation!=modeGeneration)return;
        int[] xy=target(wantLow);boolean ready=xy[0]>0&&web.getWidth()==xy[0]&&web.getHeight()==xy[1];
        if(!ready&&attempt<60){awaitLayout(generation,id,attempt+1);return;}
        if(!ready){wantLow=false;setSize(false);Log.w(TAG,"layout timeout; restore full");}
        boolean low=ready&&web.getWidth()<root.getWidth();logSize(low?"low-view":"full-view");
        try{send(new JSONObject().put("kind","ack").put("id",id).put("ok",ready).put("low",low).put("viewW",web.getWidth()).put("viewH",web.getHeight()));}catch(Exception ignored){}
    });}
    void forceFull(){wantLow=false;apply(false,-1);}
    private void send(JSONObject value){if(port!=null)try{port.postMessage(new WebMessage(value.toString()));}catch(RuntimeException ex){Log.w(TAG,"channel send failed",ex);}}
    private void logSize(String reason){
        Display display=activity.getWindowManager().getDefaultDisplay();Display.Mode mode=display.getMode();android.content.pm.PackageInfo p=WebView.getCurrentWebViewPackage();
        Log.i(TAG,"mode="+reason+" display="+mode.getPhysicalWidth()+"x"+mode.getPhysicalHeight()+"@"+mode.getRefreshRate()+" root="+root.getWidth()+"x"+root.getHeight()+" web="+web.getWidth()+"x"+web.getHeight()+" scale="+web.getScaleX()+"x"+web.getScaleY()+" densityDpi="+activity.getResources().getDisplayMetrics().densityDpi+" webview="+(p==null?"unknown":p.versionName));
    }
    private void closePort(){if(port!=null){try{port.close();}catch(RuntimeException ignored){}port=null;}}
    @Override public void close(){closed=true;epoch++;modeGeneration++;closePort();root.removeOnLayoutChangeListener(sizeListener);activity.getWindow().removeOnFrameMetricsAvailableListener(frameListener);frames.quitSafely();}
}
