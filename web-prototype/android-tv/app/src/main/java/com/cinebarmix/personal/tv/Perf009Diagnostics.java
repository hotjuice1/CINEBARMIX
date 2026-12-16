package com.cinebarmix.personal.tv;
import android.app.Activity;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.webkit.*;
import java.util.Arrays;
import java.util.Locale;
import java.io.*;

/** Diagnostic build only; no player, viewport, or key routing behavior changes. */
final class Perf009Diagnostics implements AutoCloseable {
    private static final String TAG="CinePerf009";
    private final Activity activity;private final View root;private final WebView web;
    private final HandlerThread frames=new HandlerThread("cine-perf009-frames");
    private final long[] total=new long[120],draw=new long[120],gpu=new long[120],keys=new long[60];
    private int count=0,drops=0,overBudget=0,deadlineMiss=0,keyCount=0,keyHandled=0;private boolean closed=false;
    private final Window.OnFrameMetricsAvailableListener listener=(w,m,d)->{
        if(m.getMetric(FrameMetrics.FIRST_DRAW_FRAME)!=0)return;
        long duration=m.getMetric(FrameMetrics.TOTAL_DURATION);total[count]=duration;draw[count]=m.getMetric(FrameMetrics.DRAW_DURATION);
        gpu[count]=Build.VERSION.SDK_INT>=31?m.getMetric(FrameMetrics.GPU_DURATION):-1;
        if(duration>16666667L)overBudget++;
        if(Build.VERSION.SDK_INT>=31&&m.getMetric(FrameMetrics.DEADLINE)>0&&duration>m.getMetric(FrameMetrics.DEADLINE))deadlineMiss++;
        drops+=d;count++;
        if(count==total.length){Log.i(TAG,String.format(Locale.ROOT,"frames n=%d total_p50_ms=%.2f total_p95_ms=%.2f total_p99_ms=%.2f draw_p95_ms=%.2f gpu_p95_ms=%.2f over_16_7=%d deadline_miss=%d callback_drops=%d",count,q(total,.50),q(total,.95),q(total,.99),q(draw,.95),q(gpu,.95),overBudget,deadlineMiss,drops));count=0;drops=0;overBudget=0;deadlineMiss=0;}
    };
    private final View.OnLayoutChangeListener sizeListener=(v,l,t,r,b,ol,ot,orr,ob)->{if(r-l!=orr-ol||b-t!=ob-ot)report();};
    Perf009Diagnostics(Activity a,View r,WebView w,String asset){activity=a;root=r;web=w;frames.start();a.getWindow().addOnFrameMetricsAvailableListener(listener,new Handler(frames.getLooper()));root.addOnLayoutChangeListener(sizeListener);Log.i(TAG,"variant="+asset);}
    void report(){if(closed)return;Display.Mode mode=activity.getWindowManager().getDefaultDisplay().getMode();android.content.pm.PackageInfo p=WebView.getCurrentWebViewPackage();
        Log.i(TAG,"display="+mode.getPhysicalWidth()+"x"+mode.getPhysicalHeight()+"@"+mode.getRefreshRate()+" root="+root.getWidth()+"x"+root.getHeight()+" web="+web.getWidth()+"x"+web.getHeight()+" densityDpi="+activity.getResources().getDisplayMetrics().densityDpi+" webview="+(p==null?"unknown":p.versionName));}
    void attach(){if(closed)return;report();try(InputStream in=activity.getAssets().open("perf009.js");ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);web.evaluateJavascript(out.toString("UTF-8"),null);}catch(IOException e){Log.w(TAG,"diagnostic JS unavailable",e);}}
    boolean console(ConsoleMessage m){String msg=m.message(),src=m.sourceId();if(msg==null||!msg.startsWith("CINE009 ")||msg.length()>4096)return false;
        // evaluateJavascript source may be the local document or empty; do not log other console messages.
        if(src!=null&&!src.isEmpty()&&!src.startsWith("https://appassets.androidplatform.net:8765/"))return true;
        Log.i(TAG,msg);return true;}
    void keyRoundtrip(long start,boolean handled){if(closed||start==0)return;keys[keyCount++]=SystemClock.elapsedRealtimeNanos()-start;if(handled)keyHandled++;if(keyCount==keys.length){Log.i(TAG,String.format(Locale.ROOT,"key_bridge n=%d p50_ms=%.2f p95_ms=%.2f p99_ms=%.2f rutube_handled=%d",keyCount,q(keys,.50),q(keys,.95),q(keys,.99),keyHandled));keyCount=0;keyHandled=0;}}
    private static double q(long[] source,double p){long[] a=source.clone();Arrays.sort(a);return a[(int)Math.ceil(a.length*p)-1]/1000000.0;}
    @Override public void close(){closed=true;root.removeOnLayoutChangeListener(sizeListener);activity.getWindow().removeOnFrameMetricsAvailableListener(listener);frames.quitSafely();}
}
