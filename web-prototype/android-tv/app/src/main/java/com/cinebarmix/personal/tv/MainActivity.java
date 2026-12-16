package com.cinebarmix.personal.tv;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.FrameLayout;
import android.net.Uri;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.json.*;

public final class MainActivity extends Activity {
    private static final String HOST="appassets.androidplatform.net";
    private static final String ORIGIN="https://"+HOST+":8765";
    private static final int LIMIT=4*1024*1024;
    private final Semaphore slots=new Semaphore(4);
    private WebView web;
    private FrameLayout root;
    private View custom;
    private WebChromeClient.CustomViewCallback customCallback;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();
        root=new FrameLayout(this);
        web=new WebView(this);
        root.addView(web,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root);
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req) {
                return req.isForMainFrame()&&!local(req.getUrl());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req) {
                Uri u=req.getUrl();
                if(!local(u)) {
                    // Reject cleartext network resources; HTTPS provider requests remain untouched.
                    if("http".equalsIgnoreCase(u.getScheme())) return json(403,"{\"error\":\"Cleartext blocked\"}");
                    return null;
                }
                if(!"GET".equals(req.getMethod()))return json(405,"{\"error\":\"Method not allowed\"}");
                try {
                    switch(u.getPath()) {
                        case "/": case "/index.html":
                            return new WebResourceResponse("text/html","UTF-8",getAssets().open("index.html"));
                        case "/_catalog/health": return json(200,"{\"ok\":true}");
                        case "/_catalog/rutube": return catalog(u.getQueryParameter("url"));
                        case "/_catalog/rutube-channel": return resolveChannel(u.getQueryParameter("slug"));
                        case "/_catalog/aniliberty": return animeCatalog(u.getQueryParameter("path"));
                        case "/_catalog/artwork": return artwork(u);
                        default: return json(404,"{\"error\":\"Not found\"}");
                    }
                } catch(Exception e) {return json(503,"{\"error\":\"Source unavailable\"}");}
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            // WebView otherwise supplies a large system play-icon bitmap before video frames arrive.
            @Override public android.graphics.Bitmap getDefaultVideoPoster(){
                android.graphics.Bitmap poster=android.graphics.Bitmap.createBitmap(2,2,android.graphics.Bitmap.Config.ARGB_8888);
                poster.eraseColor(android.graphics.Color.BLACK);
                return poster;
            }
            @Override public void onShowCustomView(View view,CustomViewCallback callback){
                if(custom!=null){callback.onCustomViewHidden();return;}
                custom=view;customCallback=callback;web.setVisibility(View.GONE);
                root.addView(view,new FrameLayout.LayoutParams(-1,-1));immersive();
            }
            @Override public void onHideCustomView(){exitCustom();}
        });
        web.setFocusable(true);web.setFocusableInTouchMode(true);web.requestFocus();
        web.loadUrl(ORIGIN+"/index.html?tv=1");
    }
    // RUTUBE iframe consumes vertical D-pad as volume. Route it back to host controls.
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        int key=event.getKeyCode();
        if(web!=null&&custom==null&&web.hasFocus()&&event.getAction()==android.view.KeyEvent.ACTION_DOWN
            &&(key==android.view.KeyEvent.KEYCODE_DPAD_UP||key==android.view.KeyEvent.KEYCODE_DPAD_DOWN)){
            android.view.KeyEvent copy=new android.view.KeyEvent(event);
            WebView target=web;
            target.evaluateJavascript("(function(){var m=document.getElementById('modal'),f=document.activeElement;if(!m||!m.open||!m.classList.contains('cinema-rutube')||!f||f.tagName!=='IFRAME'||!document.getElementById('embedSlot').contains(f))return false;var b=document.getElementById('rutubeControls');if(!b||b.hidden)b=document.getElementById('cinemaPlay');if(b)b.focus({preventScroll:true});return true})()", result->{
                if(web==target&&!isFinishing()&&!"true".equals(result))super.dispatchKeyEvent(copy);
            });
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(5894|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);}
    private static boolean local(Uri u){return "https".equals(u.getScheme())&&HOST.equals(u.getHost())&&u.getPort()==8765;}
    private static WebResourceResponse json(int status,String body){
        String reason=status==200?"OK":status==404?"Not Found":status==405?"Method Not Allowed":status==403?"Forbidden":"Service Unavailable";
        Map<String,String> headers=new HashMap<>();headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");
        return new WebResourceResponse("application/json","UTF-8",status,reason,headers,new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }
    private static boolean allowedCatalog(URL url){
        return "https".equals(url.getProtocol())&&"rutube.ru".equals(url.getHost())
            &&url.getUserInfo()==null&&(url.getPort()==-1||url.getPort()==443)
            &&url.getRef()==null&&!url.getPath().contains("..")
            &&(url.getPath().equals("/api/search/video/")||url.getPath().matches("/api/(feeds|metainfo|video|tags|playlist|playlists|cardgroup|cardgroups|tv|person)/[A-Za-z0-9_/-]+/?"));
    }
    private WebResourceResponse resolveChannel(String slug)throws Exception{
        if(slug==null||!slug.matches("[A-Za-z0-9_]{1,80}"))return json(403,"{\"error\":\"Invalid channel alias\"}");
        if(!slots.tryAcquire())return json(503,"{\"error\":\"Busy\"}");
        try{
            URL url=new URL("https://rutube.ru/u/"+slug+"/");
            for(int i=0;i<3;i++){
                if(!"https".equals(url.getProtocol())||!"rutube.ru".equals(url.getHost())||url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443)||!url.getPath().matches("/(u/[A-Za-z0-9_]+|channel/[0-9]+)/?"))return json(403,"{\"error\":\"Unsupported redirect\"}");
                HttpURLConnection conn=(HttpURLConnection)url.openConnection();
                conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(5000);conn.setReadTimeout(5000);
                conn.setRequestProperty("Accept","text/html");conn.setRequestProperty("User-Agent","Mozilla/5.0");
                try{
                    int status=conn.getResponseCode();
                    if(status==301||status==302||status==307||status==308){String next=conn.getHeaderField("Location");if(next==null)break;url=new URL(url,next);continue;}
                    if(status!=200)return json(404,"{\"error\":\"Channel alias not found\"}");
                    String id=null;
                    java.util.regex.Matcher direct=java.util.regex.Pattern.compile("^/channel/([0-9]+)/?$").matcher(url.getPath());
                    if(direct.matches())id=direct.group(1);
                    else try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>LIMIT)break;out.write(buf,0,n);}
                        String html=out.toString("UTF-8");
                        int start=html.indexOf("channelIdBySlug");
                        if(start>=0){String area=html.substring(start,Math.min(html.length(),start+12000));java.util.regex.Matcher m=java.util.regex.Pattern.compile("\"?channel_id\"?\\s*:\\s*\"?([0-9]{1,15})").matcher(area);if(m.find())id=m.group(1);}
                    }
                    if(id==null)return json(404,"{\"error\":\"Channel ID not found\"}");
                    return json(200,new JSONObject().put("id",id).put("alias",slug).toString());
                }finally{conn.disconnect();}
            }
            return json(503,"{\"error\":\"Channel resolution failed\"}");
        }catch(IOException e){return json(503,"{\"error\":\"Channel network failure\"}");}finally{slots.release();}
    }
    private static final class UpstreamHttpException extends IOException {
        final int status;
        UpstreamHttpException(int status){super("HTTP "+status);this.status=status;}
    }
    private static String readJson(URL url)throws Exception{return readJson(url,false);}
    private static String readJson(URL url,boolean catalog)throws Exception{
        for(int attempt=0;attempt<(catalog?3:1);attempt++){
            if(catalog&&!allowedCatalog(url))throw new IOException("Unsupported catalog redirect");
            HttpURLConnection conn=(HttpURLConnection)url.openConnection();
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(5000);conn.setReadTimeout(5000);
            conn.setRequestProperty("Accept","application/json");
            conn.setRequestProperty("User-Agent",catalog?"CINEBARMIX/0.9.9":"CINEBARMIX-TV/0.9.44");
            try {
                int status=conn.getResponseCode();
                if(catalog&&(status==301||status==302||status==307||status==308)){
                    String location=conn.getHeaderField("Location");
                    if(location==null||location.isEmpty())throw new IOException("Missing catalog redirect");
                    url=new URL(url,location);
                    continue;
                }
                if(status!=200)throw new UpstreamHttpException(status);
                try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>LIMIT)throw new IOException("Response too large");out.write(buf,0,n);}
                    return out.toString("UTF-8");
                }
            }finally{conn.disconnect();}
        }
        throw new IOException("Too many catalog redirects");
    }
    private WebResourceResponse catalog(String raw)throws Exception{
        if(raw==null||raw.length()>2048)return json(403,"{\"error\":\"Invalid URL\"}");
        URL url=new URL(raw);
        if(!allowedCatalog(url))return json(403,"{\"error\":\"Unsupported catalog URL\"}");
        if(!slots.tryAcquire())return json(503,"{\"error\":\"Busy\"}");
        try{
            return json(200,readJson(url,true));
        }catch(UpstreamHttpException e){
            return json(503,"{\"error\":\"RUTUBE HTTP "+e.status+"\"}");
        }catch(SocketTimeoutException e){
            return json(503,"{\"error\":\"RUTUBE timeout\"}");
        }catch(IOException e){
            return json(503,"{\"error\":\"RUTUBE network or redirect failure\"}");
        }finally{slots.release();}
    }
    private WebResourceResponse animeCatalog(String path)throws Exception{
        if(path==null||!path.matches("/anime/releases/(latest\\?limit=30|[A-Za-z0-9-]{1,300})"))
            return json(403,"{\"error\":\"Unsupported anime catalog path\"}");
        if(!slots.tryAcquire())return json(503,"{\"error\":\"Busy\"}");
        try{
            URL url=new URL("https://aniliberty.top/api/v1"+path);
            for(int i=0;i<3;i++){
                if(!"https".equals(url.getProtocol())||!Arrays.asList("aniliberty.top","www.aniliberty.top").contains(url.getHost())||url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443)||!url.getFile().equals("/api/v1"+path))return json(403,"{\"error\":\"Unsupported redirect\"}");
                HttpURLConnection conn=(HttpURLConnection)url.openConnection();
                conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(5000);conn.setReadTimeout(5000);
                conn.setRequestProperty("Accept","application/json");
                try{
                    int status=conn.getResponseCode();
                    if(status==301||status==302||status==307||status==308){String next=conn.getHeaderField("Location");if(next==null)throw new IOException("Missing redirect");url=new URL(url,next);continue;}
                    if(status!=200)return json(503,"{\"error\":\"AniLiberty HTTP "+status+"\"}");
                    try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>LIMIT)throw new IOException("Response too large");out.write(buf,0,n);}
                        return json(200,out.toString("UTF-8"));
                    }
                }finally{conn.disconnect();}
            }
            return json(503,"{\"error\":\"Too many redirects\"}");
        }catch(IOException e){return json(503,"{\"error\":\"AniLiberty network failure\"}");}finally{slots.release();}
    }
    private static String norm(String x){return x.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]","");}
    private WebResourceResponse artwork(Uri req)throws Exception{
        String name=req.getQueryParameter("name"),year=req.getQueryParameter("year"),original=req.getQueryParameter("original"),kind=req.getQueryParameter("type");
        if(name==null||name.isEmpty()||name.length()>150||year==null||!year.matches("\\d{4}")||original!=null&&original.length()>150)return json(200,"{}");
        if(!slots.tryAcquire())return json(503,"{}");
        try {
            String type="Сериалы".equals(kind)||"Аниме".equals(kind)?"series":"movie";
            String query=original==null||original.isEmpty()?name:original;
            String escaped=URLEncoder.encode(query,"UTF-8").replace("+","%20");
            JSONObject obj=new JSONObject(readJson(new URL("https://v3-cinemeta.strem.io/catalog/"+type+"/top/search="+escaped+".json")));
            JSONArray list=obj.optJSONArray("metas");if(list==null)return json(200,"{}");
            Map<String,JSONObject> matches=new HashMap<>();
            for(int i=0;i<list.length();i++){
                JSONObject m=list.optJSONObject(i);if(m==null)continue;String id=m.optString("id"),title=norm(m.optString("name")),release=m.optString("releaseInfo",m.optString("year"));
                if(id.matches("tt[0-9]+")&&release.startsWith(year)&&(title.equals(norm(name))||title.equals(norm(query))))matches.put(id,m);
            }
            if(matches.size()!=1)return json(200,"{}");
            JSONObject m=matches.values().iterator().next();JSONObject out=new JSONObject();
            out.put("poster",m.optString("poster"));out.put("backdrop",m.optString("background"));out.put("rating",m.optString("imdbRating"));out.put("rating_source","IMDb");out.put("source","Cinemeta");out.put("year",year);out.put("description",m.optString("description"));out.put("genres",m.optJSONArray("genres"));return json(200,out.toString());
        } finally {slots.release();}
    }
    private void exitCustom(){if(custom==null)return;root.removeView(custom);custom=null;web.setVisibility(View.VISIBLE);if(customCallback!=null){customCallback.onCustomViewHidden();customCallback=null;}web.requestFocus();immersive();}
    @Override public void onBackPressed(){if(custom!=null){exitCustom();return;}web.evaluateJavascript("document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}))",null);}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)immersive();}
    @Override protected void onPause(){super.onPause();if(web!=null){web.evaluateJavascript("document.querySelectorAll('video').forEach(v=>v.pause());if(document.querySelector('#modal.cinema-rutube[open]'))closeFilm()",null);web.onPause();}}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override protected void onDestroy(){exitCustom();if(web!=null){root.removeView(web);web.destroy();web=null;}super.onDestroy();}
}
