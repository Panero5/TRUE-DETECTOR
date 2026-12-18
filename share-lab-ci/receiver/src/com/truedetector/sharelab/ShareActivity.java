package com.truedetector.sharelab;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ShareActivity extends Activity {
    private static final String HOST="appassets.androidplatform.net";
    private static final String ORIGIN="https://"+HOST;
    private static final int MODEL_BYTES=356501013;
    private final ExecutorService reads=Executors.newSingleThreadExecutor();
    private WebView web;
    private int generation;
    private volatile Ticket ticket;
    private static final class Ticket {
        final String key=UUID.randomUUID().toString();
        final byte[] note;
        Ticket(byte[] note){this.note=note;}
    }

    @Override public void onCreate(Bundle b) {super.onCreate(b);receive(getIntent());}
    @Override protected void onNewIntent(Intent i) {super.onNewIntent(i);setIntent(i);receive(i);}
    @Override protected void onDestroy(){
        generation++;ticket=null;reads.shutdownNow();dropWeb();super.onDestroy();
    }
    private void dropWeb(){
        if(web!=null){web.stopLoading();web.destroy();web=null;}
    }
    private void message(String message){
        TextView t=new TextView(this);t.setPadding(36,48,36,36);t.setTextSize(20);t.setText(message);
        setContentView(t);dropWeb();
    }

    private static Uri sharedUri(Intent i){
        if(i==null||!Intent.ACTION_SEND.equals(i.getAction())||!NoteInput.accepts(i.getType()))return null;
        Uri uri;
        if(Build.VERSION.SDK_INT>=33)uri=i.getParcelableExtra(Intent.EXTRA_STREAM,Uri.class);
        else {Object x=i.getParcelableExtra(Intent.EXTRA_STREAM);uri=x instanceof Uri?(Uri)x:null;}
        if(uri==null){
            ClipData clip=i.getClipData();
            if(clip!=null&&clip.getItemCount()==1)uri=clip.getItemAt(0).getUri();
        }
        return uri!=null&&"content".equals(uri.getScheme())&&uri.getAuthority()!=null?uri:null;
    }

    private void receive(Intent i){
        Log.i("TDShareLab","TD_SHARELAB_RECEIVED");
        int job=++generation;
        ticket=null;
        Uri uri;
        try{uri=sharedUri(i);}catch(RuntimeException malformed){uri=null;}
        if(uri==null){
            Log.i("TDShareLab","TD_SHARELAB_INVALID_INTENT");
            message("Comparte una sola nota Opus con el laboratorio.");return;
        }
        if(checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED){
            Log.i("TDShareLab","TD_SHARELAB_DENIED");
            message("Android no concedió acceso a esa nota.");return;
        }
        Log.i("TDShareLab","TD_SHARELAB_GRANT");
        final Uri selected=uri;
        message("Leyendo la nota en este dispositivo…");
        reads.execute(new Runnable(){@Override public void run(){
            try{
                final byte[] bytes=NoteInput.read(getContentResolver().openInputStream(selected));
                Log.i("TDShareLab","TD_SHARELAB_READ_OK");
                runOnUiThread(new Runnable(){@Override public void run(){
                    if(job==generation&&!isFinishing()&&!isDestroyed()) showPrepared(bytes);
                }});
            }catch(SecurityException e){
                Log.i("TDShareLab","TD_SHARELAB_DENIED");
                runOnUiThread(new Runnable(){@Override public void run(){
                    if(job==generation&&!isDestroyed())message("Android no concedió acceso a esa nota.");
                }});
            }catch(IOException|RuntimeException e){
                Log.i("TDShareLab","TD_SHARELAB_READ_ERROR");
                runOnUiThread(new Runnable(){@Override public void run(){
                    if(job==generation&&!isDestroyed())message("No se pudo leer la nota. Comprueba que sea un Opus de hasta 2 MB.");
                }});
            }
        }});
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void showPrepared(byte[] bytes){
        Ticket created=new Ticket(bytes);ticket=created;
        web=new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        web.getSettings().setSupportMultipleWindows(false);
        web.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest r){r.deny();}
            @Override public boolean onConsoleMessage(ConsoleMessage m){
                String v=m.message();
                if(v.matches("TD_SHARELAB_(RESULT_(NEGATIVE|POSITIVE|INCONCLUSIVE)|WEB_ERROR)"))Log.i("TDShareLab",v);
                return true;
            }
        });
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
            @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail details){
                Log.i("TDShareLab","TD_SHARELAB_RENDER_GONE");
                ticket=null;message("El motor local se cerró durante la prueba.");return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                return serve(created,r);
            }
        });
        setContentView(web);
        web.loadUrl(ORIGIN+"/app.html?note="+created.key);
    }

    private WebResourceResponse serve(Ticket created,WebResourceRequest r){
        Uri u=r.getUrl();
        if(ticket!=created||!"GET".equals(r.getMethod())||!"https".equals(u.getScheme())||
           !HOST.equals(u.getHost())||u.getPort()!=-1||u.getUserInfo()!=null)return notFound();
        try{
            String path=u.getPath(), key=u.getQueryParameter("note");
            if(!created.key.equals(key))return notFound();
            if("/app.html".equals(path))return response("text/html","UTF-8",getAssets().open("app.html"),0);
            if("/model.onnx".equals(path))return response("application/octet-stream",null,getAssets().open("model.onnx"),MODEL_BYTES);
            if("/note.opus".equals(path))return response("audio/ogg",null,new ByteArrayInputStream(created.note),created.note.length);
        }catch(IOException|RuntimeException e){return notFound();}
        return notFound();
    }

    private static WebResourceResponse response(String mime,String encoding,InputStream data,int length){
        java.util.Map<String,String> headers=new java.util.HashMap<>();
        headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");
        if(length>0)headers.put("Content-Length",Integer.toString(length));
        return new WebResourceResponse(mime,encoding,200,"OK",headers,data);
    }
    private static WebResourceResponse notFound(){
        return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",
            Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(new byte[0]));
    }
}
