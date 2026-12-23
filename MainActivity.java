package com.yusuf.chatgptred;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Environment;
import android.os.Build;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.WebView;
import android.webkit.JavascriptInterface;
import com.getcapacitor.BridgeActivity;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends BridgeActivity {
    private FileSaver saver;
    private final ExecutorService fileExecutor=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean offlinePageShown=false,networkCallbackRegistered=false,downloadReceiverRegistered=false;
    private static final String DOWNLOAD_HOOK="(function(){if(window.__nativeDownloadHookV4)return;window.__nativeDownloadHookV4=true;"
      +"function fail(id){try{if(id)AndroidSaver.failChunked(id);else AndroidSaver.fail();}catch(e){}}"
      +"function streamBlob(blob,name){var id='';try{id=AndroidSaver.beginChunked(name||'chatgpt-file',blob.type||'application/octet-stream');if(!id)throw Error('storage');"
      +"var pos=0,step=48*1024;function next(){if(pos>=blob.size){AndroidSaver.finishChunked(id);return;}var part=blob.slice(pos,Math.min(pos+step,blob.size)),r=new FileReader();"
      +"r.onload=function(){try{var s=String(r.result||''),i=s.indexOf(',');if(i<0)throw Error('encoding');AndroidSaver.appendChunk(id,s.substring(i+1));pos+=part.size;setTimeout(next,0);}catch(e){fail(id);}};"
      +"r.onerror=function(){fail(id);};r.readAsDataURL(part);}next();}catch(e){fail(id);}}"
      +"document.addEventListener('click',function(e){var a=e.target&&e.target.closest?e.target.closest('a[download],a[href^=\"blob:\"],a[href^=\"data:\"]'):null;if(!a)return;var href=a.href||'';"
      +"if(href.indexOf('blob:')===0||href.indexOf('data:')===0){e.preventDefault();e.stopImmediatePropagation();var name=a.getAttribute('download')||'chatgpt-file';"
      +"fetch(href,{credentials:'include'}).then(function(res){if(!res.ok)throw Error('HTTP '+res.status);return res.blob();}).then(function(blob){streamBlob(blob,name);}).catch(function(){fail('');});}},true);})();";
    private static final String LIBRARY_HOOK="(function(){if(window.__chatgptLibraryV1){if(window.__cflEnsure)window.__cflEnsure();return;}if(!document.body)return;window.__chatgptLibraryV1=true;"
      +"var color=AndroidSaver.getAccent(),brand=AndroidSaver.getBrand();var btn=document.createElement('button');btn.id='__chatgpt_library_btn';btn.textContent='▤ Pustaka File';"
      +"btn.style.cssText='position:fixed;z-index:2147483646;right:12px;bottom:18px;border:0;border-radius:22px;padding:10px 14px;background:'+color+';color:white;font:600 13px system-ui;box-shadow:0 2px 10px #0005';"
      +"btn.style.pointerEvents='auto';document.documentElement.appendChild(btn);var shade=null;window.__cflEnsure=function(){if(!btn.isConnected){document.documentElement.appendChild(btn);if(pos)place(pos.x,pos.y);}};function esc(s){return String(s).replace(/[&<>]/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;'}[c];});}"
      +"function fmt(n){if(n<1024)return n+' B';if(n<1048576)return (n/1024).toFixed(1)+' KB';if(n<1073741824)return (n/1048576).toFixed(1)+' MB';return (n/1073741824).toFixed(2)+' GB';}"
      +"function render(){var items=[];try{items=JSON.parse(AndroidSaver.listFiles()||'[]');}catch(e){}var list=document.getElementById('__cfl_list');if(!list)return;list.innerHTML='';"
      +"if(!items.length){list.innerHTML='<p style=\"text-align:center;opacity:.7;padding:25px\">Belum ada file tersimpan.</p>';return;}"
      +"items.forEach(function(f){var row=document.createElement('div');row.style.cssText='padding:12px 0;border-bottom:1px solid #ddd;display:flex;gap:8px;align-items:center';"
      +"var info=document.createElement('div');info.style.cssText='flex:1;min-width:0';var nm=document.createElement('div');nm.textContent=f.name;nm.style.cssText='font-weight:600;overflow-wrap:anywhere';"
      +"var sm=document.createElement('small');sm.textContent=fmt(f.bytes)+' · '+new Date(f.modified).toLocaleString();sm.style.opacity='.65';info.append(nm,sm);"
      +"var open=document.createElement('button');open.textContent='Buka';open.onclick=function(){AndroidSaver.openFile(f.name);};var del=document.createElement('button');del.textContent='Hapus';del.onclick=function(){if(confirm('Hapus '+f.name+' dari Pustaka File?')){AndroidSaver.deleteFile(f.name);setTimeout(render,250);}};"
      +"[open,del].forEach(function(b){b.style.cssText='border:0;border-radius:8px;padding:8px 10px;background:'+color+';color:#fff;font-weight:600';});row.append(info,open,del);list.appendChild(row);});}"
      +"function show(){if(shade){shade.remove();shade=null;return;}shade=document.createElement('div');shade.style.cssText='position:fixed;inset:0;z-index:2147483647;background:#0008;display:flex;align-items:flex-end;justify-content:center';"
      +"var panel=document.createElement('div');panel.style.cssText='background:#fff;color:#222;width:100%;max-height:82vh;border-radius:18px 18px 0 0;padding:16px;box-sizing:border-box;font:14px system-ui;overflow:auto';"
      +"panel.innerHTML='<div style=\"display:flex;align-items:center;justify-content:space-between;gap:10px\"><b style=\"font-size:18px\">'+esc(brand)+'</b><button id=\"__cfl_close\">Tutup</button></div><p style=\"opacity:.7;margin:5px 0 12px\">File disimpan di perangkat sampai Anda menghapusnya.</p><div id=\"__cfl_list\"></div>';"
      +"var cl=document.createElement('button');cl.textContent='Buka Library ChatGPT';cl.style.cssText='width:100%;border:0;border-radius:10px;padding:11px;margin-bottom:8px;background:'+color+';color:#fff;font-weight:600';cl.onclick=function(){location.href='https://chatgpt.com/library';};panel.insertBefore(cl,panel.querySelector('#__cfl_list'));"
      +"shade.appendChild(panel);shade.addEventListener('click',function(e){if(e.target===shade){shade.remove();shade=null;}});shade.style.pointerEvents='auto';document.documentElement.appendChild(shade);panel.querySelector('#__cfl_close').onclick=function(){shade.remove();shade=null;};render();}"
      +"btn.style.touchAction='none';btn.style.userSelect='none';btn.style.bottom='150px';var pos=null,start=null,moved=false;try{pos=JSON.parse(localStorage.getItem('__cfl_pos'));}catch(e){}"
      +"function place(x,y){var w=btn.offsetWidth,h=btn.offsetHeight;btn.style.left=Math.max(4,Math.min(x,window.innerWidth-w-4))+'px';btn.style.top=Math.max(4,Math.min(y,window.innerHeight-h-4))+'px';btn.style.right='auto';btn.style.bottom='auto';}"
      +"if(pos)place(pos.x,pos.y);window.addEventListener('resize',function(){if(pos)place(pos.x,pos.y);});"
      +"btn.addEventListener('pointerdown',function(e){var r=btn.getBoundingClientRect();start={x:e.clientX,y:e.clientY,l:r.left,t:r.top};moved=false;btn.setPointerCapture(e.pointerId);});"
      +"btn.addEventListener('pointermove',function(e){if(!start)return;var dx=e.clientX-start.x,dy=e.clientY-start.y;if(!moved&&Math.abs(dx)+Math.abs(dy)<8)return;moved=true;place(start.l+dx,start.t+dy);});"
      +"function drop(){if(start&&moved){var r=btn.getBoundingClientRect();pos={x:r.left,y:r.top};try{localStorage.setItem('__cfl_pos',JSON.stringify(pos));}catch(e){}}start=null;}"
      +"btn.addEventListener('pointerup',drop);btn.addEventListener('pointercancel',drop);"
      +"btn.onclick=function(){if(moved){moved=false;return;}show();};})();";
    private final Runnable injector=new Runnable(){public void run(){WebView w=getWebViewSafe();if(w!=null&&!offlinePageShown){w.evaluateJavascript(DOWNLOAD_HOOK,null);w.evaluateJavascript(LIBRARY_HOOK,null);}handler.postDelayed(this,2000);}};
    private WebView getWebViewSafe(){return getBridge()==null?null:getBridge().getWebView();}
    private void setupDownloads(){WebView w=getWebViewSafe();if(w==null)return;if(saver==null){saver=new FileSaver(this);w.addJavascriptInterface(saver,"AndroidSaver");w.addJavascriptInterface(new RetryBridge(),"AndroidRetry");
      w.setDownloadListener((url,ua,cd,mime,len)->handleDownload(url,ua,cd,mime));}}
    private static String dispositionName(String cd){
      if(cd==null)return null;
      try{
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("filename\\*\\s*=\\s*UTF-8''([^;]+)",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(cd);
        if(m.find())return Uri.decode(m.group(1).trim());
        m=java.util.regex.Pattern.compile("filename\\s*=\\s*\"?([^\";]+)",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(cd);
        if(m.find())return m.group(1).trim();
      }catch(Exception ignored){}
      return null;
    }
    private void handleDownload(String url,String ua,String cd,String mime){
      if(url==null||url.isEmpty()){if(saver!=null)saver.toast("Alamat unduhan tidak valid");return;}
      try{String original=dispositionName(cd);
        String name=NameFix.fixName(original!=null?original:URLUtil.guessFileName(url,cd,mime),mime);
        if(url.startsWith("data:")){int c=url.indexOf(',');if(c<0)throw new IllegalArgumentException();String meta=url.substring(0,c),body=url.substring(c+1);byte[] bytes=meta.contains(";base64")?android.util.Base64.decode(body,android.util.Base64.DEFAULT):Uri.decode(body).getBytes("UTF-8");saver.saveBytes(bytes,name,mime);return;}
        if(!url.startsWith("http://")&&!url.startsWith("https://")){saver.toast("Jenis unduhan belum didukung");return;}
        DownloadManager.Request r=new DownloadManager.Request(Uri.parse(url));if(mime!=null&&!mime.isEmpty())r.setMimeType(mime);
        String cookie=CookieManager.getInstance().getCookie(url);if(cookie!=null&&!cookie.isEmpty())r.addRequestHeader("Cookie",cookie);
        if(ua!=null&&!ua.isEmpty())r.addRequestHeader("User-Agent",ua);r.addRequestHeader("Referer","https://chatgpt.com/");r.addRequestHeader("Accept","*/*");
        r.setTitle(name);r.setDescription("Mengunduh dari ChatGPT Red");r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);r.setAllowedOverMetered(true);r.setAllowedOverRoaming(false);
        r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"ChatGPT Red/"+name);
        DownloadManager dm=(DownloadManager)getSystemService(Context.DOWNLOAD_SERVICE);if(dm==null)throw new IllegalStateException();dm.enqueue(r);saver.toast("Unduhan dimulai. File akan masuk ke Pustaka File setelah selesai.");
      }catch(Exception e){if(saver!=null)saver.toast("Gagal memulai unduhan: "+e.getClass().getSimpleName()+" "+e.getMessage());}
    }
    private final BroadcastReceiver downloadReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
      long id=i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID,-1);if(id>=0){fileExecutor.execute(()->importCompletedDownload(id));reportFailedDownload(id);}
    }};
    private void reportFailedDownload(long id){
      DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
      try(Cursor cur=dm.query(new DownloadManager.Query().setFilterById(id))){
        if(cur!=null&&cur.moveToFirst()&&cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))==DownloadManager.STATUS_FAILED&&saver!=null)
          saver.toast("Unduhan gagal, kode "+cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)));
      }catch(Exception ignored){}
    }
    private void importCompletedDownload(long id){
      if(saver==null)return;String key="library_imported_"+id;
      if(getPreferences(MODE_PRIVATE).getBoolean(key,false))return;
      DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
      try(Cursor cur=dm.query(new DownloadManager.Query().setFilterById(id))){
        if(cur!=null&&cur.moveToFirst()&&cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))==DownloadManager.STATUS_SUCCESSFUL){
          String desc=cur.getString(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_DESCRIPTION));
          if(desc==null||!desc.equals("Mengunduh dari ChatGPT Red"))return;
          String title=cur.getString(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
          String mt=cur.getString(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE));
          Uri done=dm.getUriForDownloadedFile(id);
          if(done!=null&&saver.importDownloadedUri(done,title,mt))getPreferences(MODE_PRIVATE).edit().putBoolean(key,true).apply();
        }
      }catch(Exception e){saver.toast("Gagal menyalin unduhan ke Pustaka File.");}
    }
    private void importCompletedDownloads(){
      if(saver==null)return;DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
      try(Cursor cur=dm.query(new DownloadManager.Query().setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL))){
        if(cur==null)return;while(cur.moveToNext()){long id=cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
          String desc=cur.getString(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_DESCRIPTION));
          if(desc!=null&&desc.equals("Mengunduh dari ChatGPT Red"))fileExecutor.execute(()->importCompletedDownload(id));
        }
      }catch(Exception ignored){}
    }
    private void registerDownloadReceiver(){if(downloadReceiverRegistered)return;IntentFilter f=new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);if(Build.VERSION.SDK_INT>=33)registerReceiver(downloadReceiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(downloadReceiver,f);downloadReceiverRegistered=true;}
    private void unregisterDownloadReceiver(){if(downloadReceiverRegistered){try{unregisterReceiver(downloadReceiver);}catch(Exception ignored){}downloadReceiverRegistered=false;}}
    private class RetryBridge{@JavascriptInterface public void reload(){runOnUiThread(()->{if(hasValidatedInternet()){offlinePageShown=false;WebView w=getWebViewSafe();if(w!=null)w.loadUrl("https://chatgpt.com");}else if(saver!=null)saver.toast("Internet belum tersedia.");});}}
    private boolean hasValidatedInternet(){try{if(connectivity==null)connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(Build.VERSION.SDK_INT<23){android.net.NetworkInfo n=connectivity==null?null:connectivity.getActiveNetworkInfo();return n!=null&&n.isConnected();}Network n=connectivity==null?null:connectivity.getActiveNetwork();NetworkCapabilities c=n==null?null:connectivity.getNetworkCapabilities(n);return c!=null&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);}catch(Exception e){return false;}}
    private void showOfflinePage(){WebView w=getWebViewSafe();if(w==null||offlinePageShown)return;offlinePageShown=true;String h="<!doctype html><html><meta name='viewport' content='width=device-width,initial-scale=1'><meta name='theme-color' content='#c80303'><style>body{margin:0;background:#c80303;color:white;font:16px system-ui;min-height:100vh;display:grid;place-items:center;text-align:center}main{padding:28px}button{border:0;border-radius:24px;padding:13px 24px;background:white;color:#c80303;font-weight:700}</style><main><h2>ChatGPT Red</h2><h3>Koneksi internet terputus</h3><p>Periksa Wi-Fi atau data seluler.</p><button onclick='AndroidRetry.reload()'>Coba lagi</button></main></html>";w.loadDataWithBaseURL("https://chatgpt.com/",h,"text/html","UTF-8",null);}
    private void registerNetworkMonitor(){if(networkCallbackRegistered)return;connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(connectivity==null)return;networkCallback=new ConnectivityManager.NetworkCallback(){@Override public void onAvailable(Network n){checkNetworkState();}@Override public void onLost(Network n){checkNetworkState();}@Override public void onCapabilitiesChanged(Network n,NetworkCapabilities c){checkNetworkState();}};try{if(Build.VERSION.SDK_INT>=24)connectivity.registerDefaultNetworkCallback(networkCallback);else connectivity.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),networkCallback);networkCallbackRegistered=true;checkNetworkState();}catch(Exception ignored){}}
    private void checkNetworkState(){handler.post(()->{if(hasValidatedInternet()){if(offlinePageShown){offlinePageShown=false;WebView w=getWebViewSafe();if(w!=null)w.loadUrl("https://chatgpt.com");}}else showOfflinePage();});}
    private void unregisterNetworkMonitor(){if(networkCallbackRegistered&&connectivity!=null&&networkCallback!=null){try{connectivity.unregisterNetworkCallback(networkCallback);}catch(Exception ignored){}}networkCallbackRegistered=false;networkCallback=null;}
    @Override public void onResume(){super.onResume();CookieManager cm=CookieManager.getInstance();cm.setAcceptCookie(true);WebView w=getWebViewSafe();if(w!=null)cm.setAcceptThirdPartyCookies(w,true);setupDownloads();registerDownloadReceiver();importCompletedDownloads();handler.removeCallbacks(injector);handler.post(injector);registerNetworkMonitor();}
    @Override public void onPause(){handler.removeCallbacks(injector);unregisterNetworkMonitor();CookieManager.getInstance().flush();super.onPause();}
    @Override public void onStop(){CookieManager.getInstance().flush();super.onStop();}
    @Override public void onDestroy(){unregisterDownloadReceiver();fileExecutor.shutdown();super.onDestroy();}
}
