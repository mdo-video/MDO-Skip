package it.mdovideo.skip;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.function.BooleanSupplier;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
final class Updater {
    private static final String REPO="https://github.com/mdo-video/MDO-Skip/releases/";
    private static final int MAX_APK=50*1024*1024;
    private final Activity activity;
    private boolean busy,visible,queued,resumedOnce;
    private ReleaseInfo awaiting;
    Updater(Activity activity){this.activity=activity;OtaJob.schedule(activity);}
    private boolean alive(){return !activity.isFinishing()&&!activity.isDestroyed();}
    private PackageInfo installed(int flags)throws Exception{return activity.getPackageManager().getPackageInfo(activity.getPackageName(),flags);}
    String versionName(){try{return installed(0).versionName;}catch(Exception e){return "?";}}
    private int currentCode()throws Exception{return installed(0).versionCode;}
    private File apk(){return new File(activity.getCacheDir(),UpdateProvider.APK_NAME);}
    private void toast(String msg){if(alive())Toast.makeText(activity,msg,Toast.LENGTH_LONG).show();}
    private static boolean trusted(URL u){
        String host=u.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&(host.equals("github.com")||host.endsWith(".githubusercontent.com"));
    }
    private static HttpsURLConnection connect(String address)throws IOException{
        URL url=new URL(address);
        for(int i=0;i<6;i++){
            if(!trusted(url))throw new IOException("Origine aggiornamento non autorizzata");
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent","MDO-Skip-Updater");int code=c.getResponseCode();
            if(code>=300&&code<400){String location=c.getHeaderField("Location");c.disconnect();if(location==null)throw new IOException("Reindirizzamento non valido");url=new URL(url,location);continue;}
            if(code!=200){c.disconnect();throw new IOException("GitHub HTTP "+code);}
            return c;
        }
        throw new IOException("Troppi reindirizzamenti");
    }
    private static JSONObject metadata()throws Exception{
        HttpsURLConnection c=connect(REPO+"latest/download/update.json");
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>16384)throw new IOException("Manifest troppo grande");out.write(buf,0,n);}
            return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
        }finally{c.disconnect();}
    }
    static final class ReleaseInfo {
        final int code;final String name,hash;
        ReleaseInfo(int code,String name,String hash){this.code=code;this.name=name;this.hash=hash;}
    }
    static ReleaseInfo lookup(android.content.Context context)throws Exception{
        JSONObject info=metadata();int code=info.getInt("versionCode");String name=info.getString("versionName");
        String hash=info.getString("sha256").toLowerCase(Locale.ROOT);
        if(code<=0||!name.matches("[0-9]+\\.[0-9]+\\.[0-9]+")||!hash.matches("[a-f0-9]{64}"))throw new IOException("Manifest non valido");
        return code>context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionCode?new ReleaseInfo(code,name,hash):null;
    }
    private static SharedPreferences state(Context c){return c.getSharedPreferences("ota",Context.MODE_PRIVATE);}
    private static File file(Context c){return new File(c.getCacheDir(),UpdateProvider.APK_NAME);}
    private static String hash(File apk)throws Exception{
        if(apk.length()<=0||apk.length()>MAX_APK)throw new IOException("Dimensione APK non valida");
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(apk)){
            byte[] buf=new byte[32768];int n;
            while((n=in.read(buf))!=-1)digest.update(buf,0,n);
        }
        StringBuilder text=new StringBuilder();
        for(byte b:digest.digest())text.append(String.format(Locale.ROOT,"%02x",b&255));
        return text.toString();
    }
    private static Signature[] signatures(PackageInfo p){
        if(Build.VERSION.SDK_INT>=28)return p.signingInfo==null?null:p.signingInfo.getApkContentsSigners();
        return p.signatures;
    }
    private static void verify(Context c,File apk,ReleaseInfo r)throws Exception{
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageManager pm=c.getPackageManager();
        PackageInfo installed=pm.getPackageInfo(c.getPackageName(),flags);
        PackageInfo candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
        if(candidate==null||!c.getPackageName().equals(candidate.packageName)
                ||!OtaPolicy.matches(installed.versionCode,r.code,candidate.versionCode,r.name,candidate.versionName,r.hash,hash(apk)))
            throw new IOException("Pacchetto, versione o integrità non validi");
        Signature[] a=signatures(installed),b=signatures(candidate);
        if(a==null||b==null||a.length==0||b.length==0||!new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))
            throw new IOException("Firma diversa dalla versione installata");
    }
    private static synchronized ReleaseInfo cached(Context c){
        SharedPreferences sp=state(c);
        ReleaseInfo r=new ReleaseInfo(sp.getInt("code",0),sp.getString("name",""),sp.getString("hash",""));
        if(!file(c).isFile()||r.code<=0)return null;
        try{verify(c,file(c),r);return r;}
        catch(Exception e){return null;}
    }
    // Serialize foreground and scheduled downloads. Publish only verified files.
    static synchronized void prepare(Context c,ReleaseInfo r,java.util.function.IntConsumer progress,BooleanSupplier live)throws Exception{
        if(!live.getAsBoolean())throw new InterruptedIOException();
        ReleaseInfo existing=cached(c);
        if(existing!=null&&existing.code>r.code)throw new IOException("Versione più recente già pronta");
        if(existing!=null&&existing.code==r.code&&existing.hash.equals(r.hash)&&existing.name.equals(r.name))return;
        File tmp=new File(c.getCacheDir(),"MDO-Skip-partial.apk");
        try{
            HttpsURLConnection conn=connect(REPO+"download/v"+r.name+"/MDO-Skip.apk");
            try(InputStream in=conn.getInputStream();OutputStream out=new FileOutputStream(tmp)){
                long length=conn.getContentLengthLong();int total=0,last=-1,n,nextCheck=0;
                byte[] buf=new byte[32768];
                while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    if(total>=nextCheck){
                        if(!live.getAsBoolean())throw new InterruptedIOException();
                        nextCheck=total+512*1024;
                    }
                    if((total+=n)>MAX_APK)throw new IOException("APK troppo grande");
                    out.write(buf,0,n);
                    if(progress!=null&&length>0){
                        int pct=(int)Math.min(99,total*100L/length);
                        if(pct!=last){last=pct;progress.accept(pct);}
                    }
                }
            }finally{conn.disconnect();}
            verify(c,tmp,r);
            if(!live.getAsBoolean())throw new InterruptedIOException();
            android.system.Os.rename(tmp.getAbsolutePath(),file(c).getAbsolutePath());
            state(c).edit().putInt("code",r.code).putString("name",r.name).putString("hash",r.hash).apply();
        }finally{tmp.delete();}
    }
    void check(boolean manual){check(manual,false);}
    void checkAndDownload(){if(busy){queued=true;return;}check(true,true);}
    private void idle(){
        busy=false;
        if(queued){queued=false;if(visible&&alive())checkAndDownload();}
    }
    private void check(boolean manual,boolean installNow){
        if(busy){if(manual)toast("Controllo già in corso");return;}
        busy=true;
        new Thread(()->{
            try{
                ReleaseInfo local=cached(activity);
                if(local!=null&&(installNow||manual||OtaJob.enabled(activity)&&local.code>state(activity).getInt("offered",0))){
                    activity.runOnUiThread(()->deliver(local,manual));return;
                }
                ReleaseInfo info=lookup(activity);
                boolean auto=info!=null&&OtaPolicy.download(OtaJob.enabled(activity),!OtaJob.unmetered(activity),currentCode(),info.code);
                if(info!=null&&!manual&&auto){
                    prepare(activity,info,null,()->OtaJob.enabled(activity)&&OtaJob.unmetered(activity));
                    activity.runOnUiThread(()->deliver(info,false));return;
                }
                activity.runOnUiThread(()->{
                    if(queued){idle();return;}busy=false;if(!alive()||!visible)return;
                    if(info!=null&&(installNow||manual&&auto))download(info);
                    else if(info!=null&&manual)new FluidDialog(activity,"MDO SKIP · OTA","Aggiornamento disponibile","Versione "+versionName()+" → "+info.name+"\n\nScaricare con la rete attuale?")
                        .action("Scarica e installa",true,()->download(info)).action("Non ora",false,null).show();
                    else if(manual)new FluidDialog(activity,"MDO SKIP · OTA","Sei aggiornato","La versione "+versionName()+" è già la più recente.").action("Chiudi",true,null).show();
                });
            }catch(Exception e){activity.runOnUiThread(()->{idle();if(manual&&alive()&&visible)new FluidDialog(activity,"MDO SKIP · OTA","Verifica non riuscita","Controlla la rete e riprova.").action("Riprova",true,()->check(true,installNow)).action("Chiudi",false,null).show();});}
        },"ota-check").start();
    }
    private void download(ReleaseInfo r){
        if(busy||!alive())return;busy=true;
        FluidDialog dialog=new FluidDialog(activity,"MDO SKIP · OTA","Scaricamento aggiornamento","Preparazione della versione "+r.name+"…").withProgress().nonCancelable();dialog.show();
        new Thread(()->{
            try{
                prepare(activity,r,pct->activity.runOnUiThread(()->{if(alive())dialog.progress(pct,"Download in corso · "+pct+"%");}),()->true);
                activity.runOnUiThread(()->{if(alive())dialog.dismiss();deliver(r,true);});
            }catch(Exception e){activity.runOnUiThread(()->{busy=false;if(!alive())return;dialog.dismiss();if(visible)new FluidDialog(activity,"MDO SKIP · OTA","Download non riuscito",""+e.getMessage()).action("Riprova",true,()->download(r)).action("Chiudi",false,null).show();});}
        },"ota-download").start();
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener staged=(sp,key)->{
        if("code".equals(key)&&visible&&!busy&&awaiting==null)check(false);
    };
    void onPause(){visible=false;state(activity).unregisterOnSharedPreferenceChangeListener(staged);}
    void onResume(){
        visible=true;
        state(activity).registerOnSharedPreferenceChangeListener(staged);
        if(resumedOnce&&awaiting==null&&!busy&&OtaJob.enabled(activity)&&state(activity).getInt("code",0)>state(activity).getInt("offered",0)
                &&apk().isFile())check(false);
        resumedOnce=true;
        if(awaiting!=null){
            awaiting=null;
            if(activity.getPackageManager().canRequestPackageInstalls())checkAndDownload();
        }
    }
    private void deliver(ReleaseInfo r,boolean explicit){
        explicit|=queued;queued=false;busy=false;
        SharedPreferences sp=state(activity);
        if(!OtaPolicy.offer(explicit,OtaJob.enabled(activity),visible&&alive(),sp.getInt("offered",0),r.code)){
            if(sp.getInt("offered",0)<r.code)OtaJob.ready(activity,r);
            return;
        }
        if(sp.getInt("code",0)!=r.code||!r.hash.equals(sp.getString("hash",""))||!apk().isFile())return;
        try{
            if(!activity.getPackageManager().canRequestPackageInstalls()){
                sp.edit().putInt("offered",r.code).apply();
                new FluidDialog(activity,"MDO SKIP · OTA","Autorizza installazione","Android richiede il permesso di installare aggiornamenti da MDO Skip. L’installazione richiederà comunque la tua conferma.").action("Apri impostazioni",true,()->{
                    try{awaiting=r;activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));}
                    catch(Exception e){awaiting=null;toast("Impostazione non disponibile");}
                }).action("Annulla",false,null).show();return;
            }
            Intent intent=new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(UpdateProvider.APK_URI,"application/vnd.android.package-archive");
            intent.setClipData(ClipData.newRawUri("APK",UpdateProvider.APK_URI));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
            sp.edit().putInt("offered",r.code).putInt("notified",r.code).apply();
            OtaJob.dismiss(activity);
        }catch(Exception e){if(alive())new FluidDialog(activity,"MDO SKIP · OTA","Installazione non disponibile",""+e.getMessage()).action("Chiudi",true,null).show();}
    }
}
