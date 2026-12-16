package com.cinebarmix.personal.tv;
import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.media.MediaPlayer;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.FrameLayout;

/** Independent native surfaces, synthetic local video only; not an integration with the existing providers. */
final class SurfaceProbe009 implements AutoCloseable {
    private static final String TAG="CinePerf009";
    private final SurfaceView video,overlay;private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaPlayer player;private boolean prepared=false,resumed=true,closed=false;
    private final Runnable progress=new Runnable(){@Override public void run(){if(closed)return;if(prepared&&player!=null)try{Log.i(TAG,"probe_position_ms="+player.getCurrentPosition()+" playing="+player.isPlaying()+" decoded="+player.getVideoWidth()+"x"+player.getVideoHeight());}catch(IllegalStateException ignored){}handler.postDelayed(this,2000);}};
    SurfaceProbe009(Activity a,FrameLayout root){
        root.setBackgroundColor(Color.BLACK);video=new SurfaceView(a);overlay=new SurfaceView(a);
        video.getHolder().setFixedSize(3840,2160);
        overlay.setZOrderMediaOverlay(true);overlay.getHolder().setFormat(PixelFormat.TRANSLUCENT);overlay.getHolder().setFixedSize(1920,1080);
        root.addView(video,new FrameLayout.LayoutParams(-1,-1));root.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        Display.Mode mode=a.getWindowManager().getDefaultDisplay().getMode();Log.i(TAG,"probe_display="+mode.getPhysicalWidth()+"x"+mode.getPhysicalHeight()+"@"+mode.getRefreshRate());
        video.getHolder().addCallback(new SurfaceHolder.Callback(){
            @Override public void surfaceCreated(SurfaceHolder h){}
            @Override public void surfaceChanged(SurfaceHolder h,int format,int w,int height){Log.i(TAG,"probe_video_surface="+w+"x"+height);if(player==null&&!closed)start(a,h);}
            @Override public void surfaceDestroyed(SurfaceHolder h){release();}
        });
        overlay.getHolder().addCallback(new SurfaceHolder.Callback(){
            @Override public void surfaceCreated(SurfaceHolder h){}
            @Override public void surfaceChanged(SurfaceHolder h,int format,int w,int height){
                Log.i(TAG,"probe_ui_surface="+w+"x"+height);Canvas c=null;try{c=h.lockCanvas();if(c==null)return;c.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xbb161616);c.drawRoundRect(40,40,1120,162,20,20,p);p.setColor(Color.WHITE);p.setTextSize(34);c.drawText("CINEBARMIX diagnostic: UI 1080p / video 2160p",65,95,p);p.setTextSize(24);c.drawText("Synthetic local fixture; see CinePerf009 logs",65,133,p);}catch(RuntimeException ex){Log.w(TAG,"overlay drawing failed",ex);}finally{if(c!=null)h.unlockCanvasAndPost(c);}
            }
            @Override public void surfaceDestroyed(SurfaceHolder h){}
        });handler.postDelayed(progress,2000);
    }
    private void start(Activity a,SurfaceHolder holder){try{
        final MediaPlayer m=new MediaPlayer();player=m;
        try(AssetFileDescriptor fd=a.getAssets().openFd("probe-2160p.mp4")){m.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());}
        m.setSurface(holder.getSurface());m.setLooping(true);m.setVolume(0,0);
        m.setOnVideoSizeChangedListener((p,w,h)->Log.i(TAG,"probe_decoded="+w+"x"+h));
        m.setOnPreparedListener(p->{if(player!=p||closed)return;prepared=true;Log.i(TAG,"probe_prepared="+p.getVideoWidth()+"x"+p.getVideoHeight());if(resumed)p.start();});
        m.setOnErrorListener((p,what,extra)->{Log.e(TAG,"probe_error what="+what+" extra="+extra);release();return true;});
        m.prepareAsync();
    }catch(Exception e){Log.e(TAG,"probe_start_failed",e);release();}}
    void pause(){resumed=false;if(prepared&&player!=null)try{player.pause();}catch(IllegalStateException ignored){}}
    void resume(){resumed=true;if(prepared&&player!=null)try{player.start();}catch(IllegalStateException ignored){}}
    private void release(){prepared=false;MediaPlayer m=player;player=null;if(m!=null)m.release();}
    @Override public void close(){closed=true;handler.removeCallbacks(progress);release();}
}
