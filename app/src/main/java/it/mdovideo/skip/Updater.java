package it.mdovideo.skip;
import android.app.Activity;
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
    private boolean busy,awaitPermission;
    Updater(Activity activity){this.activity=activity;}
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
    void check(boolean manual){check(manual,false);}
    void checkAndDownload(){check(true,true);}
    private void check(boolean manual,boolean installNow){
        if(busy){if(manual)toast("Controllo già in corso");return;}
        busy=true;
        new Thread(()->{
            try{
                ReleaseInfo info=lookup(activity);
                activity.runOnUiThread(()->{
                    busy=false;if(!alive())return;
                    if(info!=null&&installNow)download(info.code,info.name,info.hash);
                    else if(info!=null)new FluidDialog(activity,"MDO SKIP · OTA","Aggiornamento disponibile","Versione "+versionName()+"  →  "+info.name+"\n\nScarica la nuova versione. Le impostazioni rimarranno salvate.").action("Scarica e installa",true,()->download(info.code,info.name,info.hash)).action("Non ora",false,null).show();
                    else if(manual)new FluidDialog(activity,"MDO SKIP · OTA","Sei aggiornato","La versione "+versionName()+" è già la più recente.").action("Chiudi",true,null).show();
                });
            }catch(Exception e){activity.runOnUiThread(()->{busy=false;if(manual&&alive())new FluidDialog(activity,"MDO SKIP · OTA","Verifica non riuscita","Non è stato possibile controllare gli aggiornamenti.\n"+e.getMessage()).action("Riprova",true,()->check(true,installNow)).action("Chiudi",false,null).show();});}
        },"ota-check").start();
    }
    private void download(int code,String version,String expectedHash){
        if(busy||!alive())return;busy=true;
        FluidDialog dialog=new FluidDialog(activity,"MDO SKIP · OTA","Scaricamento aggiornamento","Preparazione della versione "+version+"…").withProgress().nonCancelable();dialog.show();
        new Thread(()->{
            File temp=new File(activity.getCacheDir(),"MDO-Skip-partial");
            try{
                HttpsURLConnection c=connect(REPO+"download/v"+version+"/MDO-Skip.apk");
                MessageDigest digest=MessageDigest.getInstance("SHA-256");int total=0;long length=c.getContentLengthLong();int lastPercent=-1;
                try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(temp)){
                    byte[] b=new byte[16384];int n;
                    while((n=in.read(b))!=-1){total+=n;if(total>MAX_APK)throw new IOException("APK troppo grande");digest.update(b,0,n);out.write(b,0,n);if(length>0){int pct=(int)Math.min(99,total*100L/length);if(pct!=lastPercent){lastPercent=pct;activity.runOnUiThread(()->dialog.progress(pct,"Download in corso · "+pct+"%"));}}}
                }finally{c.disconnect();}
                activity.runOnUiThread(()->dialog.progress(-1,"Verifica integrità e firma dell’APK…"));
                StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
                if(!expectedHash.equals(hex.toString()))throw new IOException("Hash APK non valido");
                verify(temp,code);
                if(apk().exists()&&!apk().delete())throw new IOException("File precedente non eliminabile");
                if(!temp.renameTo(apk()))throw new IOException("Salvataggio APK fallito");
                activity.runOnUiThread(()->{busy=false;if(!alive())return;dialog.dismiss();install();});
            }catch(Exception e){temp.delete();activity.runOnUiThread(()->{busy=false;if(!alive())return;dialog.dismiss();new FluidDialog(activity,"MDO SKIP · OTA","Download non riuscito",""+e.getMessage()).action("Riprova",true,()->download(code,version,expectedHash)).action("Chiudi",false,null).show();});}
        },"ota-download").start();
    }
    private static Signature[] signatures(PackageInfo p){
        if(Build.VERSION.SDK_INT>=28)return p.signingInfo==null?null:p.signingInfo.getApkContentsSigners();
        return p.signatures;
    }
    private void verify(File file,int expectedCode)throws Exception{
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo candidate=activity.getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(),flags);
        if(candidate==null||!activity.getPackageName().equals(candidate.packageName)||candidate.versionCode<=currentCode()||(expectedCode>0&&candidate.versionCode!=expectedCode))throw new IOException("Pacchetto o versione non validi");
        Signature[] a=signatures(installed(flags)),b=signatures(candidate);
        if(a==null||b==null||a.length==0||b.length==0||!new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))throw new IOException("Firma diversa: serve la prima installazione firmata MDO");
    }
    void onResume(){
        if(awaitPermission){awaitPermission=false;if(activity.getPackageManager().canRequestPackageInstalls())install();}
    }
    private void install(){
        try{
            verify(apk(),-1);
            if(!activity.getPackageManager().canRequestPackageInstalls()){
                new FluidDialog(activity,"MDO SKIP · OTA","Autorizza installazione","Android richiede il permesso di installare aggiornamenti da MDO Skip. L’installazione richiederà comunque la tua conferma.").action("Apri impostazioni",true,()->{
                    try{awaitPermission=true;activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));}
                    catch(Exception e){awaitPermission=false;toast("Impostazione non disponibile");}
                }).action("Annulla",false,null).show();return;
            }
            Intent intent=new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(UpdateProvider.APK_URI,"application/vnd.android.package-archive");
            intent.setClipData(ClipData.newRawUri("APK",UpdateProvider.APK_URI));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
        }catch(Exception e){if(alive())new FluidDialog(activity,"MDO SKIP · OTA","Installazione non disponibile",""+e.getMessage()).action("Chiudi",true,null).show();}
    }
}
