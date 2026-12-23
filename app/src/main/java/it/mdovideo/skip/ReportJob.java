package it.mdovideo.skip;

import android.app.job.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

public final class ReportJob extends JobService {
    static final String FILE="MDO-Skip-Diagnostica.txt";
    private static final int PERIODIC=6021,NOW=6022,CHECK=6023;
    private static final java.util.concurrent.ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private static volatile PostAdWindow pending;
    private static java.util.concurrent.ScheduledFuture<?> delayed;

    static synchronized void cancelPostAd(){
        pending=null;
        if(delayed!=null)delayed.cancel(false);
        delayed=null;
    }
    static synchronized void afterAd(Context context){
        cancelPostAd();
        Context c=context.getApplicationContext();
        if(!linked(c))return;
        PostAdWindow window=new PostAdWindow(android.os.SystemClock.elapsedRealtime());
        pending=window;
        delayed=worker.schedule(()->{
            synchronized(ReportJob.class){
                if(pending!=window||!linked(c))return;
                delayed=null;
                record(c,"Dopo spot · fine osservazione 10 s");
            }
            try{
                writeReport(c,()->pending==window,null);
            }catch(Exception e){
                synchronized(ReportJob.class){
                    if(pending==window&&linked(c))try{schedule(c,false);}catch(RuntimeException ignored){}
                }
            }finally{
                synchronized(ReportJob.class){if(pending==window)pending=null;}
            }
        },PostAdWindow.DELAY_MS,java.util.concurrent.TimeUnit.MILLISECONDS);
    }
    static synchronized void observePlayer(Context c,boolean playing,boolean paused,boolean full,boolean small){
        if(pending==null)return;
        String event=pending.observe(android.os.SystemClock.elapsedRealtime(),playing,paused,full,small);
        if(event!=null)record(c,event);
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("report",MODE_PRIVATE);}
    static boolean linked(Context c){return prefs(c).contains("uri");}
    private static boolean drive(Uri uri){
        return ReportPolicy.drive(uri.getAuthority());
    }
    static boolean direct(Context c){return DriveCloud.TARGET.equals(prefs(c).getString("uri",null));}
    static synchronized void google(Context c,String account,Result callback){
        SharedPreferences p=prefs(c);
        String old=p.getString("uri",null);
        try{
            if(!schedule(c,true))throw new IllegalStateException();
        }catch(RuntimeException e){callback.done(reason(e));return;}
        cancelPostAd();
        c.getSystemService(JobScheduler.class).cancel(CHECK);
        SharedPreferences.Editor change=p.edit();
        if(!account.equals(p.getString("googleAccount",null)))change.remove("cloudId").remove("creating");
        change.putString("uri",DriveCloud.TARGET).putString("googleAccount",account)
            .remove("localRevision").remove("checked").remove("error").remove("written").remove("verify")
            .remove("retried").remove("sent").putLong("revision",p.getLong("revision",0)+1).apply();
        if(old!=null&&!DriveCloud.TARGET.equals(old))release(c,Uri.parse(old));
        send(c,callback);
    }
    static String status(Context c){
        SharedPreferences p=prefs(c);
        if(!linked(c))return "Sincronizzazione disattivata";
        if(direct(c)){
            String account=p.getString("googleAccount","");
            if(p.getBoolean("error",false))return account+" · "+p.getString("detail","Invio in sospeso");
            long t=p.getLong("written",0);
            return account+" · "+(t==0?"Primo invio in attesa":"Verificato online il "+android.text.format.DateFormat.format("dd/MM HH:mm:ss",t));
        }
        if(!drive(Uri.parse(p.getString("uri",""))))return "Destinazione diversa da Google Drive. Seleziona Collega TXT su Drive.";
        if(p.getBoolean("error",false))return p.getString("detail","Scrittura non riuscita. Riprova o ricollega il TXT.");
        long when=p.getLong("written",0);
        if(when>0&&p.getBoolean("verify",false))return "TXT verificato sul tablet alle "+android.text.format.DateFormat.format("HH:mm:ss",when)
            +(p.getBoolean("checked",false)?" · seconda lettura riuscita":" · seconda lettura in attesa")
            +". Caricamento online da confermare.";
        return when==0?"Prima scrittura in attesa":"Google Drive · ultima scrittura sul tablet "+android.text.format.DateFormat.format("dd/MM HH:mm:ss",when);
    }
    static synchronized void record(Context c,String event){
        SharedPreferences p=prefs(c);
        if(!p.contains("uri"))return;
        String safe=ReportPolicy.safe(event);
        if(safe==null)return;
        String line=java.time.Instant.now()+"  "+safe;
        p.edit().putString("data",ReportPolicy.append(p.getString("data",""),line))
            .putLong("revision",p.getLong("revision",0)+1).apply();
    }
    static synchronized void clearReport(Context c){
        cancelPostAd();
        SharedPreferences p=prefs(c);
        if(!linked(c))return;
        p.edit().remove("data").putLong("revision",p.getLong("revision",0)+1).apply();
        send(c,message->{});
    }
    private static final int FLAGS=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static void release(Context c,Uri uri){
        try{c.getContentResolver().releasePersistableUriPermission(uri,FLAGS);}catch(RuntimeException ignored){}
    }
    interface Result{void done(String message);}
    static void link(Context context,Uri uri,boolean existing,Result callback){
        Context c=context.getApplicationContext();
        if(!"content".equals(uri.getScheme())||!drive(uri)){
            callback.done("Scegli Google Drive dal menu ☰. Questa destinazione non è riconosciuta come Drive.");return;
        }
        try{c.getContentResolver().takePersistableUriPermission(uri,FLAGS);}
        catch(RuntimeException e){callback.done("Drive non ha concesso accesso permanente in lettura e scrittura. Controlla l’account.");return;}
        worker.execute(()->{
            String result;
            try{
                if(existing&&!ReportPolicy.validReport(read(c,uri))){
                    result="File non riconosciuto. Scegli "+FILE+" predisposto su Drive.";
                }else{
                    synchronized(ReportJob.class){
                        SharedPreferences p=prefs(c);
                        String previous=p.getString("uri",null);
                        if(!schedule(c,true))throw new IllegalStateException();
                        cancelPostAd();
                        p.edit().putString("uri",uri.toString()).putBoolean("verify",true).remove("localRevision").remove("sent").remove("checked").remove("written").remove("error")
                            .putLong("revision",p.getLong("revision",0)+1).apply();
                        if(previous!=null&&!uri.toString().equals(previous))release(c,Uri.parse(previous));
                    }
                    result=manual(c,uri.toString());
                }
            }catch(Exception e){result=reason(e);}
            if(!uri.toString().equals(prefs(c).getString("uri",null)))release(c,uri);
            finish(callback,result);
        });
    }
    private static void finish(Result callback,String result){
        new android.os.Handler(android.os.Looper.getMainLooper()).post(()->callback.done(result));
    }
    private static String read(Context c,Uri uri)throws IOException{
        try(InputStream in=c.getContentResolver().openInputStream(uri);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            if(in==null)throw new IOException();
            byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1){
                if(bytes.size()+n>131072)throw new IOException();
                bytes.write(buf,0,n);
            }
            return bytes.toString("UTF-8");
        }
    }
    static synchronized void disconnect(Context c){
        cancelPostAd();
        String uri=prefs(c).getString("uri",null);
        prefs(c).edit().clear().apply();
        JobScheduler js=c.getSystemService(JobScheduler.class);
        js.cancel(PERIODIC);js.cancel(NOW);js.cancel(CHECK);
        if(uri!=null&&!DriveCloud.TARGET.equals(uri))release(c,Uri.parse(uri));
    }
    private static boolean schedule(Context c,boolean periodic){
        JobInfo.Builder job=new JobInfo.Builder(periodic?PERIODIC:NOW,new ComponentName(c,ReportJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true);
        if(periodic)job.setPeriodic(900000L);
        return c.getSystemService(JobScheduler.class).schedule(job.build())==JobScheduler.RESULT_SUCCESS;
    }
    // Re-arm the existing grant on upgrade, including reports previously marked as sent.
    static synchronized void resume(Context context){
        Context c=context.getApplicationContext();
        SharedPreferences p=prefs(c);
        String target=p.getString("uri",null);
        if(direct(c)){
            try{
                JobScheduler js=c.getSystemService(JobScheduler.class);
                if(js.getPendingJob(PERIODIC)==null)schedule(c,true);
                if(!p.contains("localRevision")&&js.getPendingJob(NOW)==null)schedule(c,false);
            }catch(RuntimeException ignored){}
            return;
        }
        if(target==null||!drive(Uri.parse(target))||!p.getBoolean("verify",false))return;
        try{
            JobScheduler scheduler=c.getSystemService(JobScheduler.class);
            if(scheduler.getPendingJob(PERIODIC)==null)schedule(c,true);
            if(!p.contains("localRevision")&&scheduler.getPendingJob(NOW)==null)schedule(c,false);
            else if(!p.getBoolean("checked",false)&&scheduler.getPendingJob(CHECK)==null)later(c);
        }catch(RuntimeException ignored){}
    }
    private static void later(Context c){
        JobInfo check=new JobInfo.Builder(CHECK,new ComponentName(c,ReportJob.class))
            .setMinimumLatency(120000L).setPersisted(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build();
        if(c.getSystemService(JobScheduler.class).schedule(check)!=JobScheduler.RESULT_SUCCESS)throw new IllegalStateException();
    }
    static void send(Context context,Result callback){
        Context c=context.getApplicationContext();
        String target=prefs(c).getString("uri",null);
        worker.execute(()->finish(callback,manual(c,target)));
    }
    private static String manual(Context c,String target){
        if(target==null||!target.equals(prefs(c).getString("uri",null)))return "File scollegato";
        try{
            writeReport(c,null,target);
            return status(c);
        }catch(Exception e){
            try{if(target.equals(prefs(c).getString("uri",null)))schedule(c,false);}catch(RuntimeException ignored){}
            return reason(e);
        }
    }
    private static String reason(Exception e){
        if(e instanceof DriveCloud.Failure failure)return DriveCloud.message(failure.code);
        if(e instanceof java.util.concurrent.ExecutionException)return DriveCloud.authFailure("Accesso per invio Drive",e.getCause());
        if(e instanceof SecurityException)return "Accesso negato. Ricollega il TXT dal menu Drive.";
        if(e instanceof FileNotFoundException)return "File non disponibile. Controlla l’account e ricollega il TXT.";
        if(e instanceof IllegalStateException)return "Android non ha attivato la sincronizzazione periodica.";
        return "Scrittura non verificata. Controlla rete e Drive ("+e.getClass().getSimpleName()+").";
    }
    private static OutputStream open(Context c,Uri uri)throws IOException{
        try{return c.getContentResolver().openOutputStream(uri,"wt");}
        catch(FileNotFoundException|IllegalArgumentException|UnsupportedOperationException e){
            return c.getContentResolver().openOutputStream(uri,"w");
        }
    }
    // A seekable descriptor lets Drive commit the complete file on close.
    // Providers without seek support keep the streaming path.
    private static void save(Context c,Uri uri,byte[] bytes,boolean seek)throws IOException{
        if(seek){
            android.os.ParcelFileDescriptor fd=null;
            try{fd=c.getContentResolver().openFileDescriptor(uri,"rwt");}
            catch(FileNotFoundException|IllegalArgumentException|UnsupportedOperationException ignored){}
            if(fd!=null){
                try(FileOutputStream file=new android.os.ParcelFileDescriptor.AutoCloseOutputStream(fd)){
                    file.write(bytes);
                    file.flush();
                    file.getFD().sync();
                    return;
                }catch(IOException|UnsupportedOperationException failure){
                    // Some providers expose a pipe even when rwt was accepted.
                }
            }
        }
        try(OutputStream out=open(c,uri)){
            if(out==null)throw new IOException();
            out.write(bytes);out.flush();
        }
    }
    private static void recheck(Context c,java.util.function.BooleanSupplier valid)throws Exception{
        SharedPreferences p=prefs(c);
        String target=p.getString("uri",null),header=p.getString("header",null);
        if(target==null||header==null||!p.getBoolean("verify",false))return;
        Uri uri=Uri.parse(target);
        try{
            try{c.getContentResolver().refresh(uri,null,null);}catch(RuntimeException ignored){}
            String current=read(c,uri);
            if(!valid.getAsBoolean()||!target.equals(p.getString("uri",null)))return;
            if(!current.isEmpty()&&!ReportPolicy.validReport(current))throw new SecurityException();
            if(!ReportPolicy.matchesCopy(current,header,p.getInt("bytes",-1))){
                if(p.getBoolean("retried",false))throw new IOException();
                p.edit().putBoolean("retried",true).apply();
                writeReport(c,valid,target);
                return;
            }
            p.edit().putBoolean("checked",true).putBoolean("error",false).apply();
        }catch(Exception e){
            if(target.equals(p.getString("uri",null)))p.edit().putBoolean("error",true).putString("detail",reason(e)).apply();
            throw e;
        }
    }
    private final java.util.Set<JobParameters> active=java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    @Override public boolean onStartJob(JobParameters params){
        active.add(params);
        worker.execute(()->{
            boolean retry=false;
            try{if(active.contains(params)){
                if(params.getJobId()==CHECK)recheck(this,()->active.contains(params));
                else writeReport(this,()->active.contains(params),null);
            }}
            catch(Exception e){retry=true;}
            boolean again=retry;
            new android.os.Handler(getMainLooper()).post(()->{if(active.remove(params))jobFinished(params,again);});
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){active.remove(params);return linked(this);}
    private static void writeReport(Context c,java.util.function.BooleanSupplier valid,String forced)throws Exception{
        SharedPreferences p=prefs(c);
        String target,body,account;
        long revision;
        synchronized(ReportJob.class){
            target=p.getString("uri",null);
            revision=p.getLong("revision",0);
            if(target==null||forced!=null&&!forced.equals(target))return;
            if(!ReportPolicy.shouldWrite(forced!=null,revision,p.getLong("localRevision",p.getBoolean("verify",false)?-1:p.getLong("sent",-1)),p.getBoolean("error",false)&&!p.getBoolean("retried",false)))return;
            body=p.getString("data","");account=p.getString("googleAccount","");
        }
        try{
            Uri uri=Uri.parse(target);
            boolean verify=drive(uri);
            String version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
            String data="MDO Skip "+version+" | UTC | "+java.time.Instant.now()+"\n"+body;
            if(valid!=null&&!valid.getAsBoolean()||!target.equals(p.getString("uri",null)))return;
            if(DriveCloud.TARGET.equals(target)){
                java.util.function.BooleanSupplier live=()->(valid==null||valid.getAsBoolean())&&direct(c)&&account.equals(p.getString("googleAccount",null));
                DriveCloud.upload(c,p,account,data,live);
                synchronized(ReportJob.class){
                    if(live.getAsBoolean())p.edit().putLong("localRevision",revision).putLong("written",System.currentTimeMillis())
                        .putBoolean("error",false).remove("detail").apply();
                }
                return;
            }
            byte[] bytes=data.getBytes(StandardCharsets.UTF_8);
            boolean retry=valid!=null&&forced!=null;
            save(c,uri,bytes,verify&&p.getBoolean("verify",false)&&!retry);
            if(verify&&p.getBoolean("verify",false)&&!data.equals(read(c,uri)))throw new IOException();
            synchronized(ReportJob.class){
                if(target.equals(p.getString("uri",null))){
                    p.edit().putLong("localRevision",revision).remove("sent")
                        .putBoolean("checked",false).putBoolean("retried",retry)
                        .putString("header",data.substring(0,data.indexOf('\n'))).putInt("bytes",bytes.length)
                        .putLong("written",System.currentTimeMillis()).putBoolean("error",false).apply();
                    if(verify&&p.getBoolean("verify",false))later(c);
                }
            }
        }catch(Exception e){
            synchronized(ReportJob.class){
                if(target.equals(p.getString("uri",null)))p.edit().putBoolean("error",true).putString("detail",reason(e)).apply();
            }
            throw e;
        }
    }
}
