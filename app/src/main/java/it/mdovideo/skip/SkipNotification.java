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
    static final String CHANNEL="skip_controls_visible_v2";
    static final int ID=707;
    private final Context context;
    private final SharedPreferences prefs;
    private final NotificationManager manager;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private boolean closed,busy;
    private int generation;
    private String lastDiagnostic="";
    private String available,status="";
    SkipNotification(Context context,SharedPreferences prefs){
        this.context=context;this.prefs=prefs;
        manager=context.getSystemService(NotificationManager.class);
        ensureChannel(context);
    }
    static void ensureChannel(Context context){
        NotificationManager m=context.getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Servizio MDO Skip",NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Notifica persistente e controlli rapidi");
        channel.setSound(null,null);channel.enableVibration(false);channel.setShowBadge(false);
        m.createNotificationChannel(channel);
    }
    static boolean channelEnabled(Context context){
        NotificationManager m=context.getSystemService(NotificationManager.class);
        NotificationChannel ch=m.getNotificationChannel(CHANNEL);
        return m.areNotificationsEnabled()&&ch!=null&&ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static boolean posted(Context context){
        try{
            for(android.service.notification.StatusBarNotification n:context.getSystemService(NotificationManager.class).getActiveNotifications())
                if(n.getId()==ID)return true;
        }catch(RuntimeException ignored){}
        return false;
    }
    private void diagnostic(String message){
        if(!message.equals(lastDiagnostic)){lastDiagnostic=message;Diagnostics.add(context,message);}
        if(!message.equals(prefs.getString("notification_status","")))prefs.edit().putString("notification_status",message).apply();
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
        
        v.setTextViewText(R.id.n_update,available!=null?"Installa":"OTA");
        
        v.setOnClickPendingIntent(R.id.n_title,activity("it.mdovideo.skip.OPEN",10));
        v.setOnClickPendingIntent(R.id.n_pause,command(paused?ControlReceiver.RESUME:ControlReceiver.PAUSE,paused?12:11));
        v.setOnClickPendingIntent(R.id.n_stop,command(ControlReceiver.STOP,13));
        v.setOnClickPendingIntent(R.id.n_update,available!=null?activity(ControlReceiver.INSTALL,15):command(ControlReceiver.CHECK,14));
        v.setContentDescription(R.id.n_pause,paused?"Riprendi MDO Skip":"Metti in pausa MDO Skip");
        v.setContentDescription(R.id.n_stop,"Interrompi MDO Skip");
        v.setContentDescription(R.id.n_update,available!=null?"Installa aggiornamento "+available:"Cerca aggiornamenti OTA");
        return v;
    }
    Notification build(boolean paused,boolean standard){
        String summary=busy?"Ricerca aggiornamenti…":available!=null?"Aggiornamento v"+available+" disponibile":!status.isEmpty()?status:paused?"In pausa · tocca Riprendi":"Attivo · automazione in background";
        Notification.Builder b=new Notification.Builder(context,CHANNEL)
            .setSmallIcon(R.drawable.ic_skip_notification)
            .setColor(0xff087c6a)
            .setContentTitle("MDO Skip").setContentText(summary)
            .setContentIntent(activity("it.mdovideo.skip.OPEN",10))
            .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context,paused?R.drawable.ic_skip_play:R.drawable.ic_skip_pause),paused?"Riprendi":"Pausa",command(paused?ControlReceiver.RESUME:ControlReceiver.PAUSE,paused?12:11)).build())
            .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context,R.drawable.ic_skip_stop),"Stop",command(ControlReceiver.STOP,13)).build())
            .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context,available!=null?R.drawable.ic_skip_download:R.drawable.ic_skip_refresh),available!=null?"Installa":"OTA",available!=null?activity(ControlReceiver.INSTALL,15):command(ControlReceiver.CHECK,14)).build());
        if(!standard)b.setCustomContentView(compact(paused)).setCustomBigContentView(compact(paused)).setStyle(new Notification.DecoratedCustomViewStyle());
        return b.build();
    }
    void render(){
        if(closed)return;
        final int request=++generation;
        String state=ControlReceiver.state(prefs);
        if(ControlReceiver.STOPPED.equals(state)){manager.cancel(ID);diagnostic("Notifica: servizio interrotto");return;}
        if(!channelEnabled(context)){manager.cancel(ID);diagnostic("Notifica: permesso o canale disattivato");return;}
        boolean paused=ControlReceiver.PAUSED.equals(state);
        boolean standard=prefs.getBoolean("notification_native",false);
        try{
            manager.notify(ID,build(paused,standard));
        }catch(RuntimeException e){
            diagnostic("Notifica compatta non pubblicata: "+e.getClass().getSimpleName());
            standard=true;
            try{manager.notify(ID,build(paused,true));}catch(RuntimeException ex){diagnostic("Notifica standard non pubblicata: "+ex.getClass().getSimpleName());return;}
        }
        final boolean nativeUsed=standard;
        main.postDelayed(()->{
            if(closed||request!=generation)return;
            if(posted(context)){diagnostic(nativeUsed?"Notifica standard pubblicata":"Notifica compatta pubblicata");return;}
            if(!nativeUsed){
                try{manager.notify(ID,build(paused,true));}catch(RuntimeException ex){diagnostic("Notifica standard non pubblicata: "+ex.getClass().getSimpleName());return;}
                main.postDelayed(()->{if(!closed&&request==generation)diagnostic(posted(context)?"Notifica standard pubblicata (fallback)":"Notifica non confermata da Android");},900);
            }else diagnostic("Notifica non confermata da Android");
        },900);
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
    void connectionStatus(String message){status=message;}
    void close(){closed=true;worker.shutdownNow();main.removeCallbacksAndMessages(null);if(!SkipKeeperService.active)manager.cancel(ID);}
}

