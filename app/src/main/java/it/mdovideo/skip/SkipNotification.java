package it.mdovideo.skip;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.RemoteViews;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Compact controls for the system-bound accessibility service. */
final class SkipNotification {
    private static final String CHANNEL="skip_controls";
    private static final int ID=707;
    private final Context context;
    private final SharedPreferences prefs;
    private final NotificationManager manager;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private boolean closed,busy;
    private String available,status="";
    SkipNotification(Context context,SharedPreferences prefs){
        this.context=context;this.prefs=prefs;
        manager=context.getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"MDO Skip · Controlli",NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Stato e controlli rapidi di MDO Skip");
        channel.setShowBadge(false);manager.createNotificationChannel(channel);
    }
    private PendingIntent command(String action,int request){
        return PendingIntent.getBroadcast(context,request,new Intent(context,ControlReceiver.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private PendingIntent activity(String action,int request){
        Intent i=new Intent(context,MainActivity.class).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context,request,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private RemoteViews compact(boolean paused){
        RemoteViews v=new RemoteViews(context.getPackageName(),R.layout.notification_skip);
        v.setTextViewText(R.id.n_state,busy?"Ricerca OTA…":available!=null?"v"+available+" disponibile":!status.isEmpty()?status:paused?"In pausa":"Attivo");
        v.setTextViewText(R.id.n_pause,paused?"Riprendi":"Pausa");
        v.setTextViewCompoundDrawables(R.id.n_pause,0,paused?R.drawable.ic_skip_play:R.drawable.ic_skip_pause,0,0);
        v.setTextViewText(R.id.n_update,available!=null?"Installa":"OTA");
        v.setTextViewCompoundDrawables(R.id.n_update,0,available!=null?R.drawable.ic_skip_download:R.drawable.ic_skip_refresh,0,0);
        v.setOnClickPendingIntent(R.id.n_title,activity("it.mdovideo.skip.OPEN",10));
        v.setOnClickPendingIntent(R.id.n_pause,command(paused?ControlReceiver.RESUME:ControlReceiver.PAUSE,paused?12:11));
        v.setOnClickPendingIntent(R.id.n_stop,command(ControlReceiver.STOP,13));
        v.setOnClickPendingIntent(R.id.n_update,available!=null?activity(ControlReceiver.INSTALL,15):command(ControlReceiver.CHECK,14));
        v.setContentDescription(R.id.n_pause,paused?"Riprendi MDO Skip":"Metti in pausa MDO Skip");
        v.setContentDescription(R.id.n_stop,"Interrompi MDO Skip");
        v.setContentDescription(R.id.n_update,available!=null?"Installa aggiornamento "+available:"Cerca aggiornamenti OTA");
        return v;
    }
    void render(){
        if(closed)return;
        String state=ControlReceiver.state(prefs);
        if(ControlReceiver.STOPPED.equals(state)||!manager.areNotificationsEnabled()){manager.cancel(ID);return;}
        boolean paused=ControlReceiver.PAUSED.equals(state);
        Notification n=new Notification.Builder(context,CHANNEL)
            .setSmallIcon(R.drawable.ic_skip_notification)
            .setContentTitle("MDO Skip")
            .setContentText(paused?"In pausa":"Attivo")
            .setContentIntent(activity("it.mdovideo.skip.OPEN",10))
            .setCustomContentView(compact(paused))
            .setCustomBigContentView(compact(paused))
            .setStyle(new Notification.DecoratedCustomViewStyle())
            .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PRIVATE)
            .build();
        try{manager.notify(ID,n);}catch(SecurityException ignored){}
    }
    void check(){
        if(closed||busy||ControlReceiver.STOPPED.equals(ControlReceiver.state(prefs)))return;
        busy=true;available=null;status="";render();
        worker.execute(()->{
            String version=null,message="";
            try{Updater.ReleaseInfo info=Updater.lookup(context);if(info!=null)version=info.name;else message="Già aggiornato";}
            catch(Exception e){message="OTA non disponibile";}
            final String result=version,detail=message;
            main.post(()->{if(closed)return;busy=false;available=result;status=detail;render();});
        });
    }
    void close(){closed=true;worker.shutdownNow();manager.cancel(ID);}
}
