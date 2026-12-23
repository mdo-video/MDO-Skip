package it.mdovideo.skip;

import android.accounts.Account;
import android.content.Context;
import android.content.SharedPreferences;
import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.ClearTokenRequest;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Private app-created report only. OAuth credentials stay in Google Play services. */
final class DriveCloud {
    static final String TARGET="google:report";
    private static final String FILES="/drive/v3/files/";
    static String authFailure(String stage,Throwable error){
        if(error instanceof com.google.android.gms.common.api.ApiException api)
            return DriveAuth.failure(stage,api.getStatusCode());
        return stage+" · "+(error==null?"nessun dettaglio":error.getClass().getSimpleName());
    }
    static AuthorizationRequest request(String name){
        return AuthorizationRequest.builder().setAccount(new Account(name,"com.google"))
            .setRequestedScopes(Collections.singletonList(new Scope("https://www.googleapis.com/auth/drive.file"))).build();
    }
    static final class Failure extends IOException {
        final int code;
        Failure(int code){this.code=code;}
    }
    static String message(int code){
        switch(code){
            case 401:return "Autorizzazione scaduta. Premi Accedi con Google.";
            case 403:return "Google ha negato la scrittura. Verifica API Drive, autorizzazioni e spazio disponibile.";
            case 404:return "Registro assente. Verrà creato un nuovo TXT al prossimo invio.";
            case 409:return "Creazione già richiesta. Riprovo con lo stesso identificativo.";
            case 412:return "Il file non è più privato o non appartiene all’app. Invio sospeso.";
            case 422:return "Drive ha risposto con una copia diversa. Invio da verificare.";
            default:return "Drive non disponibile (HTTP "+code+"). Nuovo tentativo automatico.";
        }
    }
    private static String call(String token,String method,String path,String body)throws IOException{
        HttpsURLConnection http=(HttpsURLConnection)new URL("https://www.googleapis.com"+path).openConnection();
        try{
            http.setConnectTimeout(12000);http.setReadTimeout(18000);
            http.setUseCaches(false);http.setInstanceFollowRedirects(false);
            http.setRequestMethod(method);
            http.setRequestProperty("Authorization","Bearer "+token);
            if(body!=null){
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                http.setDoOutput(true);http.setFixedLengthStreamingMode(bytes.length);
                http.setRequestProperty("Content-Type",path.startsWith("/upload/")?"text/plain; charset=UTF-8":"application/json; charset=UTF-8");
                try(OutputStream out=http.getOutputStream()){out.write(bytes);}
            }
            int code=http.getResponseCode();
            if(code<200||code>=300)throw new Failure(code);
            try(InputStream in=http.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] block=new byte[4096];int n;
                while((n=in.read(block))!=-1){
                    if(out.size()+n>150000)throw new Failure(422);
                    out.write(block,0,n);
                }
                return out.toString("UTF-8");
            }
        }finally{http.disconnect();}
    }
    static void upload(Context c,SharedPreferences prefs,String name,String text,BooleanSupplier live)throws Exception{
        for(int i=0;i<2;i++){
            if(!live.getAsBoolean())return;
            AuthorizationResult result=Tasks.await(Identity.getAuthorizationClient(c).authorize(request(name)),25,TimeUnit.SECONDS);
            String token=result.getAccessToken();
            if(result.hasResolution()||token==null||token.isEmpty())throw new Failure(401);
            try{transfer(prefs,token,text,live);return;}
            catch(Failure e){
                if(e.code!=401||i>0)throw e;
                Tasks.await(Identity.getAuthorizationClient(c).clearToken(ClearTokenRequest.builder().setToken(token).build()),10,TimeUnit.SECONDS);
            }
        }
    }
    private static void transfer(SharedPreferences prefs,String token,String text,BooleanSupplier live)throws Exception{
        if(!live.getAsBoolean())return;
        String id=prefs.getString("cloudId",null);
        if(id==null){
            id=new JSONObject(call(token,"GET",FILES+"generateIds?count=1&space=drive",null)).getJSONArray("ids").getString(0);
            synchronized(ReportJob.class){
                if(!live.getAsBoolean())return;
                if(!prefs.edit().putString("cloudId",id).putBoolean("creating",true).commit())throw new IOException();
            }
        }
        if(!id.matches("[A-Za-z0-9_-]+"))throw new Failure(412);
        if(prefs.getBoolean("creating",false)){
            JSONObject meta=new JSONObject().put("id",id).put("name",ReportJob.FILE).put("mimeType","text/plain")
                .put("appProperties",new JSONObject().put("mdoSkip","report-v1"));
            if(!live.getAsBoolean())return;
            try{call(token,"POST","/drive/v3/files?fields=id",meta.toString());}
            catch(Failure e){if(e.code!=409)throw e;}
        }
        if(!live.getAsBoolean())return;
        String file=FILES+id;
        JSONObject meta;
        try{meta=new JSONObject(call(token,"GET",file+"?fields=id,ownedByMe,shared,trashed,appProperties,mimeType",null));}
        catch(Failure e){
            synchronized(ReportJob.class){
                if(e.code==404&&live.getAsBoolean()&&!prefs.getBoolean("creating",false))prefs.edit().remove("cloudId").apply();
            }
            throw e;
        }
        if(!meta.optBoolean("ownedByMe")||meta.optBoolean("shared",true)||meta.optBoolean("trashed",true)
            ||!"text/plain".equals(meta.optString("mimeType"))||meta.optJSONObject("appProperties")==null
            ||!"report-v1".equals(meta.getJSONObject("appProperties").optString("mdoSkip")))throw new Failure(412);
        synchronized(ReportJob.class){
            if(!live.getAsBoolean())return;
            prefs.edit().remove("creating").apply();
        }
        call(token,"PATCH","/upload"+file+"?uploadType=media&fields=id",text);
        if(!live.getAsBoolean())return;
        String copy=call(token,"GET",file+"?alt=media",null);
        if(!ReportPolicy.cloudVerified(text,copy))throw new Failure(422);
    }
}
