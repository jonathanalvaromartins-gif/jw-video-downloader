package org.jwvd.qa.mp3instrument;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.nio.file.Files;
import java.security.*;
import java.util.*;

public final class Mp3BatchQA extends Instrumentation {
    public void onCreate(Bundle b){super.onCreate(b);start();}
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    static Field field(Class<?> c,String n)throws Exception{Field f=c.getDeclaredField(n);f.setAccessible(true);return f;}
    static Method method(Class<?> c,String n,Class<?>... t)throws Exception{Method m=c.getDeclaredMethod(n,t);m.setAccessible(true);return m;}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
    static String digest(File f,String algo)throws Exception{return hex(MessageDigest.getInstance(algo).digest(Files.readAllBytes(f.toPath())));}
    void click(String... labels)throws Exception{
        for(int i=0;i<50;i++){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null)for(String label:labels)for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText(label)){
                CharSequence t=node.getText();if(t==null||!t.toString().equalsIgnoreCase(label))continue;
                AccessibilityNodeInfo cur=node;while(cur!=null){if(cur.isClickable()&&cur.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;cur=cur.getParent();}
            }
            Thread.sleep(200);
        }
        throw new AssertionError("UI button not found: "+Arrays.toString(labels));
    }
    void main(Runnable r){runOnMainSync(r);waitForIdleSync();}
    String status(Activity a)throws Exception{return ((TextView)field(a.getClass(),"status").get(a)).getText().toString();}
    void waitBatch(Activity a)throws Exception{
        for(int i=0;i<150;i++){Thread.sleep(200);final boolean[] busy={true};main(()->{try{busy[0]=field(a.getClass(),"busy").getBoolean(a);}catch(Exception e){throw new RuntimeException(e);}});if(!busy[0])return;}
        throw new AssertionError("batch timeout");
    }
    File seed(Activity a,File source,Object vf,Class<?> catalog,Class<?> vc)throws Exception{
        String name=(String)method(catalog,"partialName",vc).invoke(null,vf);
        File dest=new File(a.getCacheDir(),name);Files.copy(source.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);return dest;
    }
    void runBatch(Activity a,Uri tree,Object entry,int format)throws Exception{
        main(()->{try{
            Map selected=(Map)field(a.getClass(),"selected").get(a);selected.clear();selected.put(method(a.getClass(),"key",entry.getClass()).invoke(a,entry),entry);
            field(a.getClass(),"organizeMode").setInt(a,3);field(a.getClass(),"originalNames").setBoolean(a,true);
            method(a.getClass(),"downloadAudioBatch",Uri.class,int.class,int.class).invoke(a,tree,format,128);
        }catch(Exception e){throw new RuntimeException(e);}});
        waitBatch(a);
    }
    public void onStart(){
        Bundle out=new Bundle();Activity a=null;
        try{
            // No remote media can be fetched by this test; the exact size/MD5 cache
            // fixture must satisfy the production download code's local reuse path.
            URL.setURLStreamHandlerFactory(proto->"https".equals(proto)?new URLStreamHandler(){
                protected URLConnection openConnection(URL u)throws IOException{throw new IOException("No network in synthetic QA");}
            }:null);
            Context c=getTargetContext();ClassLoader cl=c.getClassLoader();String p="org.jwvd.portability.qa.";
            Class<?> vc=Class.forName(p+"MediaPolicy$VideoFile",true,cl),ec=Class.forName(p+"CatalogClient$Entry",true,cl),cc=Class.forName(p+"CatalogClient",true,cl);
            Constructor<?> v=vc.getDeclaredConstructor(String.class,String.class,String.class,String.class,long.class,boolean.class);v.setAccessible(true);
            Constructor<?> e=ec.getDeclaredConstructor(String.class,String.class,List.class);e.setAccessible(true);
            String activity=p+"MainActivity";
            for(String prefs:new String[]{"MainActivity",activity})c.getSharedPreferences(prefs,0).edit().putBoolean("setupCompleted",true).commit();
            Intent launch=new Intent().setClassName(c.getPackageName(),activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a=startActivitySync(launch);final Activity act=a;
            Uri initial=DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Documents/JWVDFormatQA");
            main(()->act.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .putExtra(DocumentsContract.EXTRA_INITIAL_URI,initial)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),99));
            click("Use this folder","UTILISER CE DOSSIER","Utiliser ce dossier");
            click("Allow","ALLOW","Autoriser");
            Uri tree=null;for(int i=0;i<50;i++){
                for(UriPermission permission:c.getContentResolver().getPersistedUriPermissions())if(permission.isReadPermission()&&permission.isWritePermission()&&permission.getUri().toString().contains("JWVDFormatQA"))tree=permission.getUri();
                if(tree!=null)break;Thread.sleep(200);
            }
            check(tree!=null,"synthetic SAF tree not granted");
            out.putString("tree","PASS explicit isolated SAF grant");
            File source=new File(c.getCacheDir(),"format-fixture-source.mp4");
            try(InputStream in=getContext().getAssets().open("mono.mp4")){Files.copy(in,source.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
            String md5=digest(source,"MD5"),sha=digest(source,"SHA-256");
            Object va=v.newInstance("360p","https://www.jw.org/jwvd-test/clip-a.mp4",md5,"",source.length(),false);
            Object vb=v.newInstance("360p","https://www.jw.org/jwvd-test/clip-b.mp4",md5,"",source.length(),false);
            Object ea=e.newInstance("a","Fixture A",Collections.singletonList(va)),eb=e.newInstance("b","Fixture B",Collections.singletonList(vb));
            seed(a,source,va,cc,vc);runBatch(a,tree,ea,1);check(status(a).contains("1 média(s) enregistré(s), 0 échec(s)"),status(a));
            out.putString("mp3Only","PASS production batch using verified synthetic cache");
            seed(a,source,vb,cc,vc);runBatch(a,tree,eb,2);check(status(a).contains("1 média(s) enregistré(s), 0 échec(s)"),status(a));
            out.putString("both","PASS production MP4+MP3 batch");
            File dup=seed(a,source,vb,cc,vc);runBatch(a,tree,eb,2);check(status(a).contains("0 média(s) enregistré(s), 1 échec(s)"),status(a));check(dup.exists(),"collision should retain cache");
            out.putString("collision","PASS existing MP3 preserved, cache retained");
            check(digest(source,"SHA-256").equals(sha),"fixture source modified");
            out.putString("source","PASS source preserved");
            out.putString("stream","JWVD_BATCH_QA_PASS");finish(Activity.RESULT_OK,out);
        }catch(Throwable ex){StringWriter w=new StringWriter();ex.printStackTrace(new PrintWriter(w));out.putString("stream","JWVD_BATCH_QA_FAIL "+w.toString());finish(Activity.RESULT_CANCELED,out);}
    }
}
