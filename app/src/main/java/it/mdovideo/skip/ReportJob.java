package it.mdovideo.skip;

import android.app.job.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

public final class ReportJob extends JobService {
    static final String FILE="MDO-Skip-Diagnostica.txt";
    private static final int PERIODIC=6021,NOW=6022;
    private static final java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor();
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("report",MODE_PRIVATE);}
    static boolean linked(Context c){return prefs(c).contains("uri");}
    static String status(Context c){
        SharedPreferences p=prefs(c);
        if(!linked(c))return "Sincronizzazione disattivata";
        if(p.getBoolean("error",false))return "Scrittura non riuscita. Riprovo automaticamente. Controlla Drive e le autorizzazioni.";
        long when=p.getLong("written",0);
        return when==0?"Prima scrittura in attesa":"Ultima scrittura sul file · "+android.text.format.DateFormat.format("dd/MM HH:mm",when);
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
        SharedPreferences p=prefs(c);
        if(!linked(c))return;
        p.edit().remove("data").putLong("revision",p.getLong("revision",0)+1).apply();
        send(c);
    }
    static synchronized void connect(Context c,Uri uri){
        if(!"content".equals(uri.getScheme())||linked(c))throw new IllegalArgumentException();
        c.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        prefs(c).edit().clear().putString("uri",uri.toString()).putLong("revision",1).apply();
        try{
            if(!schedule(c,true))throw new IllegalStateException();
            send(c);
        }catch(RuntimeException e){disconnect(c);throw e;}
    }
    static synchronized void disconnect(Context c){
        String uri=prefs(c).getString("uri",null);
        prefs(c).edit().clear().apply();
        JobScheduler js=c.getSystemService(JobScheduler.class);
        js.cancel(PERIODIC);js.cancel(NOW);
        if(uri!=null)try{
            c.getContentResolver().releasePersistableUriPermission(Uri.parse(uri),Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        }catch(RuntimeException ignored){}
    }
    private static boolean schedule(Context c,boolean periodic){
        JobInfo.Builder job=new JobInfo.Builder(periodic?PERIODIC:NOW,new ComponentName(c,ReportJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true);
        if(periodic)job.setPeriodic(900000L);
        return c.getSystemService(JobScheduler.class).schedule(job.build())==JobScheduler.RESULT_SUCCESS;
    }
    static void send(Context c){
        if(linked(c))try{schedule(c,false);}catch(RuntimeException ignored){}
    }
    private final java.util.Set<JobParameters> active=java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    @Override public boolean onStartJob(JobParameters params){
        active.add(params);
        worker.execute(()->{
            boolean retry=false;
            try{if(active.contains(params))writeReport(params);}
            catch(Exception e){retry=true;}
            boolean again=retry;
            new android.os.Handler(getMainLooper()).post(()->{if(active.remove(params))jobFinished(params,again);});
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){active.remove(params);return linked(this);}
    private void writeReport(JobParameters params)throws Exception{
        SharedPreferences p=prefs(this);
        String target,body;
        long revision;
        synchronized(ReportJob.class){
            target=p.getString("uri",null);
            revision=p.getLong("revision",0);
            if(target==null||revision==p.getLong("sent",-1))return;
            body=p.getString("data","");
        }
        try{
            String version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;
            String data="MDO Skip "+version+" | UTC | "+java.time.Instant.now()+"\n"+body;
            if(!active.contains(params)||!target.equals(p.getString("uri",null)))return;
            try(OutputStream out=getContentResolver().openOutputStream(Uri.parse(target),"wt")){
                if(out==null)throw new IOException();
                out.write(data.getBytes(StandardCharsets.UTF_8));
            }
            synchronized(ReportJob.class){
                if(target.equals(p.getString("uri",null)))p.edit().putLong("sent",revision)
                    .putLong("written",System.currentTimeMillis()).putBoolean("error",false).apply();
            }
        }catch(Exception e){
            synchronized(ReportJob.class){
                if(target.equals(p.getString("uri",null)))p.edit().putBoolean("error",true).apply();
            }
            throw e;
        }
    }
}
