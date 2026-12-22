package it.mdovideo.skip;

import android.content.ComponentName;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import java.util.List;

/** Optional session observer. No notification callbacks, text or playback commands. */
public final class SessionProbe extends NotificationListenerService {
    private MediaSessionManager manager;
    private MediaController controller;
    private long duration=-1,position=-1;
    private boolean ad;
    static volatile long marker=-1,transition=-1;
    static volatile boolean connected;
    static Runnable wake;
    private void signal(boolean explicit){
        long now=SystemClock.elapsedRealtime();
        if(explicit)marker=now;
        if(now-transition>500||explicit){
            transition=now;
            if(wake!=null)wake.run();
        }
    }
    private final MediaController.Callback callback=new MediaController.Callback(){
        @Override public void onMetadataChanged(MediaMetadata m){
            if(m==null||controller==null)return;
            boolean flag=m.getLong("android.media.metadata.ADVERTISEMENT")==1;
            long d=m.getLong(MediaMetadata.METADATA_KEY_DURATION);
            if(flag&&!ad)signal(true);
            else if(duration>0&&d>0&&duration!=d)signal(false);
            duration=d;ad=flag;
        }
        @Override public void onPlaybackStateChanged(PlaybackState s){
            if(s==null||controller==null)return;
            long p=s.getPosition();
            if(position>10000&&p>=0&&p<1000)signal(false);
            position=p;
        }
        @Override public void onSessionDestroyed(){select(null);}
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener listener=this::select;
    private void select(List<MediaController> sessions){
        MediaController next=null;
        if(sessions!=null)for(MediaController c:sessions)
            if("com.google.android.youtube".equals(c.getPackageName())){next=c;break;}
        if(next!=null&&controller!=null&&controller.getSessionToken().equals(next.getSessionToken()))return;
        if(controller!=null)controller.unregisterCallback(callback);
        controller=next;duration=position=-1;ad=false;marker=transition=-1;
        if(next!=null){
            try{
                next.registerCallback(callback);
                callback.onMetadataChanged(next.getMetadata());
                callback.onPlaybackStateChanged(next.getPlaybackState());
            }catch(RuntimeException ignored){select(null);}
        }
    }
    @Override public void onListenerConnected(){
        resetProbe();
        manager=getSystemService(MediaSessionManager.class);
        ComponentName name=new ComponentName(this,SessionProbe.class);
        try{
            manager.addOnActiveSessionsChangedListener(listener,name);
            select(manager.getActiveSessions(name));connected=true;
        }catch(RuntimeException ignored){resetProbe();}
    }
    private void resetProbe(){
        connected=false;
        if(manager!=null)try{manager.removeOnActiveSessionsChangedListener(listener);}catch(RuntimeException ignored){}
        manager=null;select(null);
    }
    @Override public void onListenerDisconnected(){resetProbe();}
    @Override public void onDestroy(){resetProbe();super.onDestroy();}
}
