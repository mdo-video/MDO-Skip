package it.mdovideo.skip;

import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;

/** Keeps the user's enabled session visible and less likely to be reclaimed.
 * Android itself remains solely responsible for binding the accessibility service.
 */
public final class SkipKeeperService extends Service {
    static boolean active;
    private SharedPreferences prefs;
    private SkipNotification notification;
    private boolean lastConnected;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final Runnable monitor=this::check;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,key)->{
        if("run_state".equals(key)||"service_connection".equals(key))check();
    };

    static boolean accessEnabled(Context context){
        if(Settings.Secure.getInt(context.getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,0)==0)return false;
        String enabled=Settings.Secure.getString(context.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if(enabled==null)return false;
        ComponentName target=new ComponentName(context,SkipService.class);
        TextUtils.SimpleStringSplitter splitter=new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabled);
        while(splitter.hasNext())if(target.equals(ComponentName.unflattenFromString(splitter.next())))return true;
        return false;
    }
    static void request(Context context,SharedPreferences prefs){
        if(!accessEnabled(context)||ControlReceiver.STOPPED.equals(ControlReceiver.state(prefs))){
            if(active)context.stopService(new Intent(context,SkipKeeperService.class));
            return;
        }
        if(active)return;
        try{context.startForegroundService(new Intent(context,SkipKeeperService.class));}
        catch(RuntimeException e){Diagnostics.add(context,"Protezione servizio: Android non consente l'avvio ora ("+e.getClass().getSimpleName()+"). Apri MDO Skip.");}
    }
    @Override public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences("settings",MODE_PRIVATE);
        notification=new SkipNotification(this,prefs);
        prefs.registerOnSharedPreferenceChangeListener(listener);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        lastConnected=SkipService.connected;
        notification.connectionStatus(lastConnected?"":"Accessibilità in attesa di collegamento");
        boolean paused=ControlReceiver.PAUSED.equals(ControlReceiver.state(prefs));
        try{
            if(Build.VERSION.SDK_INT>=34)startForeground(SkipNotification.ID,notification.build(paused,true),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(SkipNotification.ID,notification.build(paused,true));
        }catch(RuntimeException e){
            Diagnostics.add(this,"Protezione servizio non disponibile: "+e.getClass().getSimpleName());
            stopSelf();
            return START_NOT_STICKY;
        }
        active=true;
        prefs.edit().putLong("keeper_connection",System.nanoTime()).apply();
        Diagnostics.add(this,"Protezione servizio in primo piano attiva");
        if(!accessEnabled(this)||ControlReceiver.STOPPED.equals(ControlReceiver.state(prefs))){
            stopSelf();return START_NOT_STICKY;
        }
        if(lastConnected)prefs.edit().putLong("notification_refresh",System.nanoTime()).apply();
        check();
        return START_STICKY;
    }
    private void check(){
        h.removeCallbacks(monitor);
        if(!active)return;
        if(!accessEnabled(this)||ControlReceiver.STOPPED.equals(ControlReceiver.state(prefs))){
            stopSelf();return;
        }
        boolean connected=SkipService.connected;
        if(connected!=lastConnected){
            lastConnected=connected;
            Diagnostics.add(this,connected?"Accessibilità ricollegata da Android":"Accessibilità scollegata: attesa ripristino Android");
            if(connected)prefs.edit().putLong("notification_refresh",System.nanoTime()).apply();
        }
        if(!connected){
            notification.connectionStatus("Accessibilità scollegata · apri MDO Skip");
            // Do not display an 'Attivo' notification while Android has not bound the service.
            if(SkipNotification.channelEnabled(this)){
                try{getSystemService(android.app.NotificationManager.class).notify(SkipNotification.ID,notification.build(ControlReceiver.PAUSED.equals(ControlReceiver.state(prefs)),true));}
                catch(RuntimeException ignored){}
            }
        }
        h.postDelayed(monitor,15000);
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onDestroy(){
        h.removeCallbacksAndMessages(null);
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
        boolean wasActive=active;
        active=false;
        prefs.edit().putLong("keeper_connection",System.nanoTime()).apply();
        if(wasActive)stopForeground(STOP_FOREGROUND_REMOVE);
        notification.close();
        // Keep ordinary controls if Android denied/ended only the protection service.
        if(SkipService.connected&&accessEnabled(this)&&!ControlReceiver.STOPPED.equals(ControlReceiver.state(prefs)))
            prefs.edit().putLong("notification_refresh",System.nanoTime()).apply();
        super.onDestroy();
    }
}
