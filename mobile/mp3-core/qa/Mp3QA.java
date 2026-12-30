package org.jwvd.qa.mp3instrument;
import android.app.Instrumentation;
import android.app.Activity;
import android.content.Context;
import android.media.*;
import android.net.Uri;
import android.os.Bundle;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;

public final class Mp3QA extends Instrumentation {
    public void onCreate(Bundle b){super.onCreate(b);start();}
    static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    Bundle status(){Bundle b=new Bundle();b.putString("class",getClass().getName());b.putString("test","nativeMp3");b.putInt("numtests",1);b.putInt("current",1);return b;}
    File asset(String name,File dir)throws Exception{
        File dst=new File(dir,name);
        try(InputStream in=getContext().getAssets().open(name);OutputStream out=new FileOutputStream(dst)){
            byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }return dst;
    }
    void verify(File file,int channels)throws Exception{
        MediaExtractor e=new MediaExtractor();
        try {e.setDataSource(file.getAbsolutePath());check(e.getTrackCount()==1,"only audio track");MediaFormat f=e.getTrackFormat(0);
            check("audio/mpeg".equals(f.getString(MediaFormat.KEY_MIME)),"MP3 codec");
            check(f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==channels,"channel count");
            check(Math.abs(f.getLong(MediaFormat.KEY_DURATION)-2000000)<250000,"duration");
        }finally{e.release();}
    }
    byte[] hash(File f)throws Exception{return MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f.toPath()));}
    public void onStart(){
        sendStatus(1,status());Bundle b=status();int code=Activity.RESULT_CANCELED;File dir=null;
        try{
            Context ctx=getTargetContext();ClassLoader cl=ctx.getClassLoader();
            Class<?> cancelType=Class.forName("org.jwvd.portability.qa.CatalogClient$Cancel",true,cl);
            Object no=Proxy.newProxyInstance(cl,new Class<?>[]{cancelType},new InvocationHandler(){public Object invoke(Object o,Method m,Object[] a){return false;}});
            Object yes=Proxy.newProxyInstance(cl,new Class<?>[]{cancelType},new InvocationHandler(){public Object invoke(Object o,Method m,Object[] a){return true;}});
            Class<?> c=Class.forName("org.jwvd.portability.qa.Mp3Audio",true,cl);
            Method convert=c.getDeclaredMethod("convert",Context.class,Uri.class,File.class,int.class,cancelType);convert.setAccessible(true);
            Class<?> w=Class.forName("org.jwvd.portability.qa.WhisperAudio",true,cl);
            Method decode=w.getDeclaredMethod("decode",Context.class,Uri.class,File.class,cancelType);decode.setAccessible(true);
            dir=new File(ctx.getCacheDir(),"mp3-qa-"+System.nanoTime());check(dir.mkdir(),"test directory");
            File mono=asset("mono.mp4",dir),stereo=asset("stereo.wav",dir),silent=asset("silent.mp4",dir);
            byte[] initial=hash(mono);
            for(int rate:new int[]{96,128,192}){
                File out=new File(dir,"mono-"+rate+".mp3");convert.invoke(null,ctx,Uri.fromFile(mono),out,rate,no);
                verify(out,1);File pcm=new File(dir,"decoded-"+rate+".pcm");decode.invoke(null,ctx,Uri.fromFile(out),pcm,no);check(pcm.length()>1000,"decode result");
                b.putString("mono"+rate,"PASS actual MP4 to MP3, duration and decoded PCM");
            }
            File out=new File(dir,"stereo.mp3");convert.invoke(null,ctx,Uri.fromFile(stereo),out,128,no);verify(out,2);
            b.putString("stereo","PASS WAV stereo 48 kHz to MP3");
            check(Arrays.equals(initial,hash(mono)),"source unchanged");b.putString("sourcePreserved","PASS");
            try{convert.invoke(null,ctx,Uri.fromFile(silent),new File(dir,"bad.mp3"),128,no);throw new AssertionError("no-audio accepted");}
            catch(InvocationTargetException ok){check(ok.getCause() instanceof IOException,"no audio error");}b.putString("noAudio","PASS rejected");
            try{convert.invoke(null,ctx,Uri.fromFile(mono),new File(dir,"cancel.mp3"),128,yes);throw new AssertionError("cancel accepted");}
            catch(InvocationTargetException ok){check(ok.getCause() instanceof InterruptedIOException,"cancel error");}b.putString("cancel","PASS interrupted");
            try{convert.invoke(null,ctx,Uri.fromFile(mono),new File(dir,"invalid.mp3"),999,no);throw new AssertionError("invalid bitrate accepted");}
            catch(InvocationTargetException ok){check(ok.getCause() instanceof IOException,"quality error");}b.putString("badBitrate","PASS rejected");
            b.putString("stream","JWVD_NATIVE_MP3_QA_PASS");code=Activity.RESULT_OK;
        }catch(Throwable e){b.putString("failure",e.toString());b.putString("stream","JWVD_NATIVE_MP3_QA_FAIL "+e.toString());}
        finally{if(dir!=null){File[] files=dir.listFiles();if(files!=null)for(File f:files)f.delete();dir.delete();}}
        sendStatus(code==Activity.RESULT_OK?0:-2,b);finish(code,b);
    }
}
