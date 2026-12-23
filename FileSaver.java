package com.yusuf.chatgptred;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import androidx.core.content.FileProvider;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Persistent private library plus a public Downloads copy. */
public class FileSaver {
    private final Activity act;
    private final Map<String, ChunkSession> sessions = new ConcurrentHashMap<>();
    private final File libraryDir;
    private static class ChunkSession {
        final File temp; final FileOutputStream out; final String name; final String mime;
        ChunkSession(File f, FileOutputStream o, String n, String m) { temp=f; out=o; name=n; mime=m; }
    }
    public FileSaver(Activity activity) {
        act=activity; libraryDir=new File(act.getFilesDir(), "ChatGPTLibrary");
        if (!libraryDir.exists()) libraryDir.mkdirs();
    }
    @JavascriptInterface public void save(String base64, String name, String mime) {
        try { saveBytes(Base64.decode(base64, Base64.DEFAULT), name, mime); }
        catch(Exception e) { toast("Gagal menyimpan file ke Pustaka File."); }
    }
    @JavascriptInterface public synchronized String beginChunked(String rawName, String mime) {
        try {
            String name=NameFix.fixName(rawName,mime);
            File temp=File.createTempFile("chatgpt-download-", ".part", act.getCacheDir());
            String id=UUID.randomUUID().toString();
            sessions.put(id,new ChunkSession(temp,new FileOutputStream(temp),name,mime)); return id;
        } catch(Exception e) { toast("Tidak dapat menyiapkan penyimpanan file."); return ""; }
    }
    @JavascriptInterface public void appendChunk(String id,String base64) {
        ChunkSession s=sessions.get(id); if(s==null)return;
        try { byte[] b=Base64.decode(base64,Base64.DEFAULT); synchronized(s){s.out.write(b);} }
        catch(Exception e){abortChunked(id);toast("Transfer file terputus. Unduh ulang file.");}
    }
    @JavascriptInterface public void finishChunked(String id) {
        ChunkSession s=sessions.remove(id); if(s==null)return;
        try { synchronized(s){s.out.flush();s.out.close();} saveTempFile(s.temp,s.name,s.mime); }
        catch(Exception e){try{s.out.close();}catch(Exception ignored){} toast("Gagal menyimpan file. Periksa ruang penyimpanan.");}
        finally{s.temp.delete();}
    }
    @JavascriptInterface public void failChunked(String id) {abortChunked(id);toast("Unduhan gagal. Tautan mungkin kedaluwarsa atau koneksi terputus.");}
    private void abortChunked(String id) {ChunkSession s=sessions.remove(id);if(s!=null){try{s.out.close();}catch(Exception ignored){}s.temp.delete();}}
    @JavascriptInterface public void fail() {toast("Gagal mengunduh file. Periksa koneksi lalu coba lagi.");}
    @JavascriptInterface public String getAccent() { return "#c80303"; }
    @JavascriptInterface public String getBrand() { return "ChatGPT Red"; }
    @JavascriptInterface public String listFiles() {
        JSONArray a=new JSONArray(); File[] files=libraryDir.listFiles();
        if(files!=null)for(File f:files) if(f.isFile()&&NameFix.extOf(f.getName()).equals("bin")){
            String fixed=realName(f,f.getName());
            if(!fixed.equals(f.getName()))f.renameTo(new File(libraryDir,uniqueName(libraryDir,fixed)));
        }
        files=libraryDir.listFiles();
        if(files==null)return a.toString();
        Arrays.sort(files,(x,y)->Long.compare(y.lastModified(),x.lastModified()));
        for(File f:files) if(f.isFile()) try {
            JSONObject o=new JSONObject();o.put("name",f.getName());o.put("bytes",f.length());o.put("modified",f.lastModified());a.put(o);
        }catch(Exception ignored){}
        return a.toString();
    }
    private File safeFile(String name) {
        if(name==null||name.trim().isEmpty())return null;
        File f=new File(libraryDir,NameFix.clean(name));
        try { if(!f.getCanonicalPath().startsWith(libraryDir.getCanonicalPath()+File.separator))return null; }
        catch(Exception e){return null;}
        return f;
    }
    @JavascriptInterface public void openFile(String name) {
        try { File f=safeFile(name); if(f==null||!f.isFile()){toast("File tidak ditemukan.");return;}
            Uri u=FileProvider.getUriForFile(act,act.getPackageName()+".fileprovider",f);
            String mime=MimeTypeMap.getSingleton().getMimeTypeFromExtension(NameFix.extOf(f.getName()));
            if(mime==null)mime="application/octet-stream";
            Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(u,mime);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            act.startActivity(Intent.createChooser(i,"Buka file dengan"));
        }catch(Exception e){toast("Tidak ada aplikasi yang dapat membuka file ini.");}
    }
    @JavascriptInterface public boolean deleteFile(String name) {
        File f=safeFile(name); boolean ok=f!=null&&f.isFile()&&f.delete();
        if(ok)toast("File dihapus dari Pustaka File.");else toast("File tidak dapat dihapus."); return ok;
    }
    public void toast(final String message) {act.runOnUiThread(()->android.widget.Toast.makeText(act,message,android.widget.Toast.LENGTH_LONG).show());}
    public boolean importDownloadedUri(Uri uri,String name,String mime) {
        try(InputStream in=act.getContentResolver().openInputStream(uri)) {
            if(in==null)throw new IOException("Tidak dapat membaca unduhan");
            File temp=File.createTempFile("chatgpt-import-", ".part",act.getCacheDir());
            try(FileOutputStream out=new FileOutputStream(temp)){copy(in,out);}
            try{saveLibraryOnly(temp,name);}finally{temp.delete();}
            return true;
        }catch(Exception e){toast("Unduhan selesai, tetapi gagal dimasukkan ke Pustaka File.");return false;}
    }
    public void saveBytes(byte[] data,String name,String mime)throws Exception {
        File temp=File.createTempFile("chatgpt-download-", ".part",act.getCacheDir());
        try(FileOutputStream out=new FileOutputStream(temp)){out.write(data);out.flush();}
        try{saveTempFile(temp,name,mime);}finally{temp.delete();}
    }
    private String uniqueName(File dir,String raw) {
        String clean=NameFix.fixName(raw,null); File f=new File(dir,clean); if(!f.exists())return clean;
        int dot=clean.lastIndexOf('.');String stem=dot>0?clean.substring(0,dot):clean;String ext=dot>0?clean.substring(dot):"";
        for(int i=1;i<10000;i++){String n=stem+" ("+i+")"+ext;if(!new File(dir,n).exists())return n;}
        return UUID.randomUUID()+ext;
    }
    /** Nama dengan ekstensi .bin atau tanpa ekstensi diperbaiki dari isi file. */
    private static String realName(File f,String name){
        String ext=NameFix.extOf(name);
        if(!ext.isEmpty()&&!ext.equals("bin"))return name;
        String found=null;
        try(FileInputStream in=new FileInputStream(f)){
            byte[] h=new byte[8];int n=in.read(h);
            if(n>=4){
                if(h[0]=='%'&&h[1]=='P'&&h[2]=='D'&&h[3]=='F')found="pdf";
                else if((h[0]&0xFF)==0x89&&h[1]=='P'&&h[2]=='N'&&h[3]=='G')found="png";
                else if((h[0]&0xFF)==0xFF&&(h[1]&0xFF)==0xD8)found="jpg";
                else if(h[0]=='P'&&h[1]=='K'){
                    found="zip";
                    try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(f)){
                        if(z.getEntry("ppt/presentation.xml")!=null)found="pptx";
                        else if(z.getEntry("word/document.xml")!=null)found="docx";
                        else if(z.getEntry("xl/workbook.xml")!=null)found="xlsx";
                    }
                }
            }
        }catch(Exception ignored){}
        return found==null?name:NameFix.withExt(name,found);
    }
    private void saveLibraryOnly(File temp,String rawName)throws Exception {
        if(!libraryDir.exists()&&!libraryDir.mkdirs())throw new IOException("Pustaka File tidak tersedia");
        String name=uniqueName(libraryDir,realName(temp,NameFix.clean(rawName)));File dest=new File(libraryDir,name);
        try(FileInputStream in=new FileInputStream(temp);FileOutputStream out=new FileOutputStream(dest)){
            copy(in,out);out.getFD().sync();
        }
        toast("Unduhan selesai dan masuk ke Pustaka File.");
    }
    private void saveTempFile(File temp,String rawName,String rawMime)throws Exception {
        String name=realName(temp,NameFix.fixName(rawName,rawMime));String ext=NameFix.extOf(name);String mime=rawMime;
        String guessed=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if((mime==null||mime.isEmpty()||mime.contains("octet-stream"))&&guessed!=null)mime=guessed;
        if(mime==null||mime.isEmpty())mime="application/octet-stream";
        if(!libraryDir.exists()&&!libraryDir.mkdirs())throw new IOException("Pustaka File tidak tersedia");
        String libraryName=uniqueName(libraryDir,name);File dest=new File(libraryDir,libraryName);
        try(FileInputStream in=new FileInputStream(temp);FileOutputStream out=new FileOutputStream(dest)){copy(in,out);out.getFD().sync();}
        boolean publicSaved=false;
        try {
            if(Build.VERSION.SDK_INT>=29) {
                ContentValues v=new ContentValues();v.put(MediaStore.Downloads.DISPLAY_NAME,name);v.put(MediaStore.Downloads.MIME_TYPE,mime);
                v.put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/ChatGPT Red");v.put(MediaStore.Downloads.IS_PENDING,1);
                Uri uri=act.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
                if(uri==null)throw new IOException("Tidak dapat membuat file publik");boolean ok=false;
                try(FileInputStream in=new FileInputStream(temp);OutputStream out=act.getContentResolver().openOutputStream(uri,"w")){if(out==null)throw new IOException("Tidak dapat membuka file");copy(in,out);out.flush();ContentValues done=new ContentValues();done.put(MediaStore.Downloads.IS_PENDING,0);act.getContentResolver().update(uri,done,null,null);ok=true;}
                finally{if(!ok)act.getContentResolver().delete(uri,null,null);}
                publicSaved=true;
            }
        }catch(Exception ignored){}
        toast(publicSaved?"File tersimpan di Download/ChatGPT Red dan Pustaka File.":"File tersimpan di Pustaka File aplikasi.");
    }
    private static void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[64*1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
}
