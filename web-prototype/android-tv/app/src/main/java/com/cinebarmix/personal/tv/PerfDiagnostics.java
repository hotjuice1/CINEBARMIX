package com.cinebarmix.personal.tv;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.FrameMetrics;
import android.view.Window;
import android.webkit.WebView;
import java.util.Arrays;
import java.util.Locale;

/** Local-only diagnostic window metrics. Does not measure WebView renderer or display presentation. */
final class PerfDiagnostics implements AutoCloseable {
    private static final String TAG="CinePerf";
    private final Window window;
    private final HandlerThread thread=new HandlerThread("cine-perf-metrics");
    private final long[] total=new long[120],draw=new long[120],gpu=new long[120];
    private int count=0,callbackDrops=0;
    private final Window.OnFrameMetricsAvailableListener listener=this::onFrame;
    PerfDiagnostics(Window window){
        this.window=window;thread.start();
        window.addOnFrameMetricsAvailableListener(listener,new Handler(thread.getLooper()));
        android.content.pm.PackageInfo provider=WebView.getCurrentWebViewPackage();
        Log.i(TAG,"diagnostic app window metrics; sdk="+Build.VERSION.SDK_INT+" webview="+(provider==null?"unknown":provider.versionName));
    }
    private void onFrame(Window w,FrameMetrics metrics,int dropped){
        if(metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME)!=0)return;
        total[count]=metrics.getMetric(FrameMetrics.TOTAL_DURATION);
        draw[count]=metrics.getMetric(FrameMetrics.DRAW_DURATION);
        gpu[count]=Build.VERSION.SDK_INT>=31?metrics.getMetric(FrameMetrics.GPU_DURATION):-1;
        callbackDrops+=dropped;count++;
        if(count==total.length){
            Log.i(TAG,String.format(Locale.ROOT,"window_frames=%d total_p50_ms=%.2f total_p95_ms=%.2f total_p99_ms=%.2f draw_p95_ms=%.2f gpu_p95_ms=%.2f callback_drops=%d",count,p(total,.50),p(total,.95),p(total,.99),p(draw,.95),p(gpu,.95),callbackDrops));
            count=0;callbackDrops=0;
        }
    }
    private double p(long[] source,double q){
        long[] a=source.clone();Arrays.sort(a);return a[(int)Math.ceil(a.length*q)-1]/1000000.0;
    }
    @Override public void close(){window.removeOnFrameMetricsAvailableListener(listener);thread.quitSafely();}
}
