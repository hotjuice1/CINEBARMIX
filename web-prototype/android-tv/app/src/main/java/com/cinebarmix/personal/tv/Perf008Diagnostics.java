package com.cinebarmix.personal.tv;
import android.app.Activity;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.webkit.WebView;
import java.util.Arrays;
import java.util.Locale;

/** Local diagnostic only: no viewport override, no player modifications, no network telemetry. */
final class Perf008Diagnostics implements AutoCloseable {
    private static final String TAG="CinePerf008";
    private final Activity activity;private final View root;private final WebView web;
    private final HandlerThread frames=new HandlerThread("cine-perf008-frames");
    private final long[] total=new long[120],draw=new long[120],gpu=new long[120];
    private int count=0,drops=0;private boolean closed=false;
    private final Window.OnFrameMetricsAvailableListener listener=(w,m,d)->{
        if(m.getMetric(FrameMetrics.FIRST_DRAW_FRAME)!=0)return;
        total[count]=m.getMetric(FrameMetrics.TOTAL_DURATION);draw[count]=m.getMetric(FrameMetrics.DRAW_DURATION);
        gpu[count]=Build.VERSION.SDK_INT>=31?m.getMetric(FrameMetrics.GPU_DURATION):-1;drops+=d;count++;
        if(count==total.length){Log.i(TAG,String.format(Locale.ROOT,"window_frames=%d total_p50_ms=%.2f total_p95_ms=%.2f total_p99_ms=%.2f draw_p95_ms=%.2f gpu_p95_ms=%.2f callback_drops=%d",count,q(total,.50),q(total,.95),q(total,.99),q(draw,.95),q(gpu,.95),drops));count=0;drops=0;}
    };
    private final View.OnLayoutChangeListener sizeListener=(v,l,t,r,b,ol,ot,orr,ob)->{if(r-l!=orr-ol||b-t!=ob-ot)report();};
    Perf008Diagnostics(Activity a,View r,WebView w){activity=a;root=r;web=w;frames.start();a.getWindow().addOnFrameMetricsAvailableListener(listener,new Handler(frames.getLooper()));root.addOnLayoutChangeListener(sizeListener);}
    void report(){if(closed)return;Display.Mode mode=activity.getWindowManager().getDefaultDisplay().getMode();android.content.pm.PackageInfo p=WebView.getCurrentWebViewPackage();
        Log.i(TAG,"display="+mode.getPhysicalWidth()+"x"+mode.getPhysicalHeight()+"@"+mode.getRefreshRate()+" root="+root.getWidth()+"x"+root.getHeight()+" web="+web.getWidth()+"x"+web.getHeight()+" densityDpi="+activity.getResources().getDisplayMetrics().densityDpi+" webview="+(p==null?"unknown":p.versionName));
        String url=web.getUrl();if(url==null||!url.startsWith("https://appassets.androidplatform.net:8765/"))return;
        web.evaluateJavascript("JSON.stringify({cssW:innerWidth,cssH:innerHeight,dpr:devicePixelRatio,visualW:visualViewport?.width,visualH:visualViewport?.height,visualScale:visualViewport?.scale,screenW:screen.width,screenH:screen.height})",s->{if(!closed)Log.i(TAG,"viewport="+s);});
    }
    private static double q(long[] source,double p){long[] a=source.clone();Arrays.sort(a);return a[(int)Math.ceil(a.length*p)-1]/1000000.0;}
    @Override public void close(){closed=true;root.removeOnLayoutChangeListener(sizeListener);activity.getWindow().removeOnFrameMetricsAvailableListener(listener);frames.quitSafely();}
}
