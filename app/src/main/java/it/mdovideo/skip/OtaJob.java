package it.mdovideo.skip;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.net.ConnectivityManager;
import android.os.*;
import java.util.concurrent.*;
public final class OtaJob extends JobService {
    static final String KEY="auto_ota";
    private static final String CHANNEL="ota_ready";
    private static final int ID=6050;
    private volatile JobParameters active;
    private Future<?> work;
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static boolean enabled(Context c){return c.getSharedPreferences("settings",MODE_PRIVATE).getBoolean(KEY,true);}
    static boolean unmetered(Context c){
        ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
        return cm!=null&&cm.getActiveNetwork()!=null&&!cm.isActiveNetworkMetered();
    }
    static void schedule(Context c){
        try{
            JobScheduler js=c.getSystemService(JobScheduler.class);
            if(!enabled(c)){js.cancel(ID);dismiss(c);return;}
            if(js.getPendingJob(ID)==null)js.schedule(new JobInfo.Builder(ID,new ComponentName(c,OtaJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setPersisted(true)
                .setPeriodic(3600000L).build());
        }catch(RuntimeException ignored){} // Foreground checks remain available.
    }
    public static final class Updated extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent intent){
            if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())){
                dismiss(c);schedule(c);
            }
        }
    }
    static void dismiss(Context c){c.getSystemService(NotificationManager.class).cancel(ID);}
    static void ready(Context c,Updater.ReleaseInfo info){
        try{
            if(!enabled(c))return;
            NotificationManager m=c.getSystemService(NotificationManager.class);
            if(!m.areNotificationsEnabled())return;
            SharedPreferences prefs=c.getSharedPreferences("ota",MODE_PRIVATE);
            if(prefs.getInt("notified",0)>=info.code)return;
            m.createNotificationChannel(new NotificationChannel(CHANNEL,"Aggiornamenti pronti",NotificationManager.IMPORTANCE_LOW));
            Intent open=new Intent(c,MainActivity.class).setAction(ControlReceiver.INSTALL)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent tap=PendingIntent.getActivity(c,ID,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            m.notify(ID,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_skip_download)
                .setContentTitle("MDO Skip "+info.name+" pronta")
                .setContentText("APK verificato. Tocca per confermare l’installazione.")
                .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true).build());
            prefs.edit().putInt("notified",info.code).apply();
        }catch(RuntimeException ignored){}
    }
    @Override public boolean onStartJob(JobParameters params){
        if(!enabled(this))return false;
        active=params;
        work=worker.submit(()->{
            boolean retry=false;
            try{
                Updater.ReleaseInfo r=Updater.lookup(this);
                if(r!=null&&active==params&&enabled(this)&&unmetered(this)){
                    Updater.prepare(this,r,null,()->active==params&&enabled(this)&&unmetered(this));
                    if(active==params)ready(this,r);
                }
            }catch(Exception e){retry=true;}
            boolean again=retry;
            new Handler(getMainLooper()).post(()->{if(active==params){active=null;jobFinished(params,again);}});
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        if(active==params){active=null;if(work!=null)work.cancel(true);}
        return enabled(this);
    }
}
