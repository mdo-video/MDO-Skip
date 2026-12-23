package it.mdovideo.skip;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.app.KeyguardManager;
import android.os.Build;
import android.content.res.Configuration;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class SkipService extends AccessibilityService {
    private static final java.util.regex.Pattern SPACE=java.util.regex.Pattern.compile("\\s+");
    private static final String YT="com.google.android.youtube";
    private static Set<String> set(String... s){return new HashSet<>(Arrays.asList(s));}
    private static final Set<String> ENTER=set("full screen","fullscreen","schermo intero","a tutto schermo","modalità a schermo intero","attiva modalità a schermo intero","enter full screen","enter fullscreen","passa a schermo intero","passa a tutto schermo","attiva schermo intero","entra in modalità a schermo intero");
    private static final Set<String> EXIT=set("exit full screen","exit fullscreen","esci da schermo intero","esci dalla modalità a schermo intero","esci dalla modalità a tutto schermo","esci da tutto schermo","chiudi schermo intero","disattiva modalità a schermo intero","esci dalla modalità schermo intero","esci dallo schermo intero","exit full-screen mode","exit fullscreen mode");
    private static final Set<String> FULL_TOGGLE_IDS=set("fullscreen_button","full_screen_button","fullscreen_toggle","player_fullscreen_button","fullscreen_button_container","fullscreen_toggle_button");
    private static final Set<String> PLAY_LABELS=set("riproduci","play","riprendi","resume","riprendi riproduzione","riproduci video","riproduci il video","play video","resume video","riprendi il video");
    private static final Set<String> PAUSE_LABELS=set("pausa","pause","metti in pausa","pause video","metti in pausa il video","pause playback");
    private static final Set<String> SURFACE_IDS=set("player_view","watch_player","video_player","player_root","player_container","player_surface","video_surface","player_surface_view","video_surface_view","video_view","player_video_view");
    private static final Set<String> PLAY_PAUSE_IDS=set("play_pause_button","player_play_pause_button","play_pause","pause_button","play_button");
    private static final Set<String> PLAY_PAUSE=set("pausa","pause","riproduci","play","riprendi","resume","metti in pausa","riprendi riproduzione","pause video","play video","metti in pausa il video","riproduci video");
    private static final Set<String> AD_IDS=set("ad_badge","ad_label","ad_countdown","ad_duration_remaining","ad_info_button","ad_progress","ad_progress_bar","ad_action_button","ad_cta_button");
    private static final Set<String> AD_LABELS=set("ad","ads","annuncio","annunci","pubblicità","sponsored","sponsorizzato");
    private final Handler h=new Handler(Looper.getMainLooper());
    private final Runnable scanTask=this::runScan;
    private final Runnable healthTask=this::watchdog;
    private long lastScan=-1,gestureSince=-1;
    private int gestureGeneration;
    private boolean screenWasReady;
    private void cancelScan(){h.removeCallbacks(scanTask);scheduled=false;scheduledAt=-1;}
    private void clearGesture(){gestureGeneration++;gestureRunning=false;gestureSince=-1;}
    private void startHealth(){
        h.removeCallbacks(healthTask);
        if(running()&&connected)h.postDelayed(healthTask,ServiceHealthPolicy.CHECK_MS);
    }
    private void watchdog(){
        if(!running()||!connected)return;
        try{
            refreshScreenState();
            long now=SystemClock.uptimeMillis();
            if(ServiceHealthPolicy.gestureExpired(gestureRunning,gestureSince,now)){
                clearGesture();
                Diagnostics.add(this,"Ripristino automatico: callback gesto scaduta");
            }
            if(ServiceHealthPolicy.scanNeeded(screenWasReady,scheduled,scheduledAt,lastScan,now)){
                cancelScan();
                schedule(0);
                Diagnostics.add(this,"Ripristino automatico: scansione riavviata");
            }
        }catch(RuntimeException e){
            Diagnostics.add(this,"Controllo servizio: "+e.getClass().getSimpleName());
        }finally{startHealth();}
    }
    private void recover(){
        if(!running()||!connected)return;
        stopAdPresentation();cancelScan();clearGesture();clearTransient();
        if(Build.VERSION.SDK_INT>=33)try{clearCache();}catch(RuntimeException ignored){}
        wakeRecovery=fullscreen.wanted();
        screenWasReady=screenReady();
        lastScan=-1;
        if(screenWasReady)schedule(0);
        startHealth();
        Diagnostics.add(this,"Scansione ripristinata senza perdere la modalità video");
    }
    private void runScan(){
        scheduled=false;scheduledAt=-1;
        if(!running()||!connected)return;
        if(!screenReady()){refreshScreenState();return;}
        lastScan=SystemClock.uptimeMillis();
        try{scan();}
        catch(RuntimeException e){
            report("Scansione interrotta: "+e.getClass().getSimpleName()+" | nuovo tentativo");
            stopAdPresentation();
            clearGesture();
            visionAllowed=false;
            if(vision!=null)vision.reset();
        }finally{
            if(ytForeground)timing.scan(SystemClock.elapsedRealtime(),(int)(SystemClock.uptimeMillis()-lastScan));
            // Keep a low-rate watchdog even if Android omits accessibility events.
            if(running()&&connected&&screenReady()&&!scheduled)schedule(2000);
        }
    }
    private boolean scheduled,gestureRunning,restoreTap;
    private long scheduledAt=-1;
    private long lastAdAction=-1;
    private static final Set<String> VIDEO_SURFACES=set("video_surface","player_surface","player_surface_view","video_surface_view","video_view","player_video_view","video_texture_view","player_texture_view","surface_view");
    private final FullscreenPolicy fullscreen=new FullscreenPolicy();
    private SharedPreferences prefs;
    private SkipNotification notification;
    static boolean connected;
    private final SharedPreferences.OnSharedPreferenceChangeListener controlListener=(preferences,key)->{
        if("run_state".equals(key)){applyControl();SkipKeeperService.request(this,prefs);}
        else if("recover_request".equals(key))recover();
        else if("notification_refresh".equals(key)||"notification_native".equals(key)||"fullscreen".equals(key)||"skip_debug".equals(key)||"skip".equals(key)||"vision".equals(key)||"waiting_music".equals(key)||"mono_cutout".equals(key)||"mute_ads".equals(key)||"black_ad_screen".equals(key))applyControl();
        else if("ota_request".equals(key)&&notification!=null)notification.check();
        else if("manual_mode_request".equals(key)&&prefs!=null){if("normal".equals(prefs.getString(MODE_KEY,"unknown")))fullscreen.manualExit(SystemClock.elapsedRealtime());else fullscreen.manualEnter();clearTransient();lastManualToggle=SystemClock.uptimeMillis();schedule(80);}
    };
    private VisionEngine vision;
    private WaitingMusic music;
    private int melody=-1;
    android.graphics.Bitmap curtainFrame(int id,android.graphics.Bitmap source,Rect bounds){
        return curtain==null?source:curtain.frame(id,source,bounds);
    }
    private AdAudio adAudio;
    private AdCurtain curtain;
    private final AdSessionPolicy adSession=new AdSessionPolicy();
    private long lastVision=-1,playerAdSince=-1,lastVisualAd=-1;
    private boolean visionAllowed;
    private Rect tabletHeader;
    private boolean tabletControl(Rect b){
        return tabletHeader!=null&&TabletAd.inVideo(tabletHeader.left,tabletHeader.centerY(),
            b.centerX(),b.centerY(),b.width(),b.height());
    }
    private static boolean tabletLabel(AccessibilityNodeInfo n){
        return !TabletAd.control(label(n.getText())).isEmpty()||!TabletAd.control(label(n.getContentDescription())).isEmpty();
    }
    private int visionWindow=-1;
    private long lastSkip=-1,lastRestore=-1,lastYouTube=-1;
    private long observedAt=-1,lastReveal=-1,lastAdEvidence=-1;
    private Rect visionPlayer=null;
    private Rect blockedSkip=null;
    private static final Set<String> PLAYER_IDS=set("player_view","watch_player","player_container","video_player","player_root","player_overlays","player_overlay","player_controls","player_controls_overlay");
    private static final Set<String> REVEAL_IDS=set("player_controls_overlay","player_overlay","player_overlays","player_controls");
    private boolean observedFull,observedNormal;
    private long observedChangeAt=-1,previousObservedAt=-1,lastUserTouch=-1,lastManualToggle=-1,normalSince=-1;
    private boolean previousFull,previousNormal,touchActive;
    private int toggleDirection;
    private long toggleAt=-1,autoIssuedAt=-1;
    private Rect toggleBounds,autoBounds;
    private String toggleId="";
    private int toggleWindow=-1;
    private long lastLookup=-1;
    private String autoToggleId="";
    private int autoToggleWindow=-1;
    private boolean autoClickPending;
    private String previousState="";
    private boolean screenReceiverRegistered;
    private boolean wakeRecovery,wasPlaying,ytForeground;
    private long lastPlaybackSeen=-1,lastResume=-1;
    private static final String RESUME_KEY="resume_after_screen_off";
    private static final String MODE_KEY="preferred_player_mode";
    private final BroadcastReceiver screenReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            String action=intent.getAction();
            if(Intent.ACTION_SCREEN_OFF.equals(action))onScreenUnavailable();
            else if(Intent.ACTION_SCREEN_ON.equals(action)||Intent.ACTION_USER_PRESENT.equals(action))refreshScreenState();
        }
    };
    private void onScreenUnavailable(){
        if(!screenWasReady)return;
        screenWasReady=false;
        cancelScan();clearGesture();wakeRecovery=false;
        stopAdPresentation();
        if(running()&&prefs.getBoolean("fullscreen",true)){
            fullscreen.screenOff(ytForeground&&wasPlaying,prefs.getBoolean(RESUME_KEY,true));
            saveMode();clearTransient();
        }else suspendFullscreen(false);
        ytForeground=false;wasPlaying=false;lastPlaybackSeen=-1;
        report(fullscreen.wanted()?"Schermo spento | fullscreen memorizzato":"Schermo spento | modalità normale");
    }
    private void refreshScreenState(){
        boolean ready=screenReady();
        if(!ready){onScreenUnavailable();return;}
        if(!screenWasReady){
            screenWasReady=true;
            if(running()){
                wakeRecovery=fullscreen.wanted();
                report("Schermo riattivato | attesa YouTube");
                cancelScan();schedule(250);
            }
        }
    }
    private boolean screenReady(){
        android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);
        KeyguardManager km=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        return (pm==null||pm.isInteractive())&&(km==null||!km.isKeyguardLocked());
    }
    private void registerScreenReceiver(){
        if(screenReceiverRegistered)return;
        IntentFilter filter=new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);filter.addAction(Intent.ACTION_SCREEN_ON);filter.addAction(Intent.ACTION_USER_PRESENT);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screenReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenReceiver,filter);
        screenReceiverRegistered=true;
    }
    private void unregisterScreenReceiver(){
        if(screenReceiverRegistered){unregisterReceiver(screenReceiver);screenReceiverRegistered=false;}
    }
    @Override protected void onServiceConnected(){
        if(notification!=null)closeControl();
        prefs=getSharedPreferences("settings",MODE_PRIVATE);
        SafePlaybackSettings.migrate(prefs);
        adAudio=new AdAudio(this);
        if(prefs.getBoolean("waiting_music",false))updateAdSound(false,SystemClock.elapsedRealtime());
        if(curtain!=null)curtain.close();
        OtaJob.schedule(this);
        SessionProbe.wake=sessionWake;
        curtain=new AdCurtain(this);
        if(prefs.getBoolean("fullscreen",true))fullscreen.load(prefs.getString(MODE_KEY,"unknown"));
        wakeRecovery=fullscreen.wanted();
        screenWasReady=screenReady();lastScan=-1;clearGesture();
        Diagnostics.add(this,"Servizio connesso (0.9.31)");
        notification=new SkipNotification(this,prefs);
        connected=true;
        prefs.edit().putLong("service_connection",System.nanoTime()).apply();
        prefs.registerOnSharedPreferenceChangeListener(controlListener);
        registerScreenReceiver();
        applyControl();
        SkipKeeperService.request(this,prefs);
    }
    private boolean running(){return prefs!=null&&ControlReceiver.RUNNING.equals(ControlReceiver.state(prefs));}
    private void stopAdPresentation(){mediaWatch.reset();timing.reset();outline.clear();autoSkip.reset();adSession.reset();if(curtain!=null)curtain.stop();if(adAudio!=null)adAudio.stop();if(music!=null)music.stop();}
    private void applyControl(){
        if(prefs!=null&&(!prefs.getBoolean("skip_debug",false)||!prefs.getBoolean("skip",true)))outline.clear();
        if(notification==null)return;
        if(!prefs.getBoolean("black_ad_screen",true)&&curtain!=null)curtain.stop();
        if(!running()){
            cancelScan();h.removeCallbacks(healthTask);clearGesture();
            stopAdPresentation();fullscreen.suspend();clearTransient();
        }else {
            if(!prefs.getBoolean("fullscreen",true)){fullscreen.reset();wakeRecovery=false;prefs.edit().remove(MODE_KEY).apply();}
            refreshScreenState();
            if(screenWasReady)schedule(0);
            startHealth();
        }
        notification.render();
    }
    private void closeControl(){
        unregisterScreenReceiver();
        cancelScan();h.removeCallbacks(healthTask);clearGesture();
        connected=false;
        Diagnostics.add(this,"Servizio accessibilità scollegato");
        if(prefs!=null){prefs.unregisterOnSharedPreferenceChangeListener(controlListener);prefs.edit().putLong("service_connection",System.nanoTime()).apply();}
        if(notification!=null){notification.close();notification=null;}
    }
    private void schedule(long ms){
        if(!running()||!connected)return;
        long due=SystemClock.uptimeMillis()+ms;
        if(scheduled&&scheduledAt<=due)return;
        if(scheduled)h.removeCallbacks(scanTask);
        scheduled=true;scheduledAt=due;h.postDelayed(scanTask,ms);
    }
    private void saveMode(){String mode=fullscreen.mode();if(!mode.equals(prefs.getString(MODE_KEY,"unknown")))prefs.edit().putString(MODE_KEY,mode).apply();}
    private boolean wakeWaiting(){return wakeRecovery&&fullscreen.wanted();}
    private void updateAdSound(boolean audioAd,long now){
        boolean withMusic=prefs.getBoolean("waiting_music",false);
        boolean muteEnabled=prefs.getBoolean("mute_ads",true);
        if(adAudio!=null)adAudio.update(muteEnabled&&!withMusic,true,audioAd,now);
        int chosen=WaitingScore.valid(prefs.getInt("waiting_tune_v2",WaitingScore.GLASS));
        if(withMusic&&(music==null||melody!=chosen)){
            if(music!=null)music.close();
            melody=chosen;music=new WaitingMusic(this,chosen,false);
        }
        if(music!=null)music.update(withMusic&&audioAd,now);
    }
    // Let the overlay draw before a full walk of the watch page and its comments.
    private final AdTiming timing=new AdTiming();
    private final MediaWatch mediaWatch=new MediaWatch();
    private void observeMedia(int id,long at,boolean confirmed){
        String event=mediaWatch.observe(id,at,confirmed);
        if(event!=null)Diagnostics.add(this,event);
    }
    private final Runnable sessionWake=()->{
        if(!connected||!running()||!ytForeground||!screenReady())return;
        schedule(0);
        if(curtain==null||curtain.showing()||adSession.active()||!prefs.getBoolean("black_ad_screen",true))return;
        long at=SystemClock.elapsedRealtime();
        observeMedia(visionWindow,at,false);
        mediaWatch.arm(visionWindow,SessionProbe.transition,at);
    };
    private void closeRenderer(){
        if(SessionProbe.wake==sessionWake)SessionProbe.wake=null;
        if(curtain!=null){curtain.close();curtain=null;}
    }
    private long watchUntil=-1;
    private int watchWindow=-1;
    private int warning(AccessibilityNodeInfo node){
        CharSequence t=node.getText(),d=node.getContentDescription();
        int count=t!=null&&t.length()>=7&&t.length()<=42?AdCurtainPolicy.warning(label(t)):-1;
        if(count<0&&d!=null&&d.length()>=7&&d.length()<=42)count=AdCurtainPolicy.warning(label(d));
        if(count<0||!playerAncestor(node))return -1;
        long time=SystemClock.elapsedRealtime();
        if(count>0&&count<=2&&(watchWindow!=node.getWindowId()||time>watchUntil+3000)){
            watchWindow=node.getWindowId();
            watchUntil=time+count*1000L+400;
            Diagnostics.add(this,"Preavviso nel player · "+count+" s");
        }
        return count;
    }
    private void earlyCurtain(AccessibilityEvent event){
        AccessibilityNodeInfo source=null,root=null;
        try{
            source=event.getSource();
            if(!youtubeRoot(source)||!source.isVisibleToUser())return;
            String name=id(source);
            boolean badge=warning(source)==0||AD_IDS.contains(name)||fullSkipNode(source)||adMarker(source)
                    ||AdCurtainPolicy.parse(name,label(source.getText()))!=null
                    ||AdCurtainPolicy.parse(name,label(source.getContentDescription()))!=null;
            if(!badge||(!AdCurtainPolicy.immediate(name,false,false)&&!playerAncestor(source)))return;
            root=youtubeActiveRoot();
            if(root==null||root.getWindowId()!=source.getWindowId())return;
            Rect app=bounds(root);
            if(!app.intersect(screenBounds())||!Rect.intersects(app,bounds(source)))return;
            Rect region=visionWindow==root.getWindowId()&&visualArea!=null&&app.contains(visualArea)
                    ?new Rect(visualArea):app;
            boolean legacy=android.os.Build.VERSION.SDK_INT<34&&prefs.getBoolean("skip",true)&&prefs.getBoolean("vision",false);
            long signal=SystemClock.elapsedRealtime();
            ReportJob.cancelPostAd();
            curtain.update(root.getWindowId(),true,app,region,null,legacy,
                    prefs.getBoolean("mono_cutout",true),signal);
            updateAdSound(true,signal);
            observeMedia(root.getWindowId(),signal,true);
            Diagnostics.add(this,"Avvio annuncio · evento Android ricevuto da "+
                    Math.max(0,SystemClock.uptimeMillis()-event.getEventTime())+" ms · audio e nero richiesti");
        }catch(RuntimeException ignored){
            // A disappearing source is common on player changes. Continue with the normal scan.
        }finally{
            if(source!=null)source.recycle();
            if(root!=null)root.recycle();
        }
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(!running()||!screenReady()||e==null||!YT.contentEquals(e.getPackageName()==null?"":e.getPackageName()))return;
        timing.change(SystemClock.elapsedRealtime());
        if((e.getEventType()==AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
                ||e.getEventType()==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                ||e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
                &&curtain!=null&&!curtain.showing()&&prefs.getBoolean("black_ad_screen",true)){
            earlyCurtain(e);
            if(curtain.showing()){schedule(20);return;}
        }
        final long eventTime=e.getEventTime()>0?e.getEventTime():SystemClock.uptimeMillis();
        if(e.getEventType()==AccessibilityEvent.TYPE_TOUCH_INTERACTION_START){
            if(!gestureRunning){touchActive=true;lastUserTouch=SystemClock.uptimeMillis();}
            return;
        }
        if(e.getEventType()==AccessibilityEvent.TYPE_TOUCH_INTERACTION_END){
            touchActive=false;if(!gestureRunning)lastUserTouch=SystemClock.uptimeMillis();schedule(100);return;
        }
        if(e.getEventType()==AccessibilityEvent.TYPE_VIEW_CLICKED){
            long now=SystemClock.uptimeMillis();
            AccessibilityNodeInfo n=e.getSource();
            try{
                boolean enter=enterLabel(label(e.getContentDescription())),exit=exitLabel(label(e.getContentDescription())),play=PLAY_PAUSE.contains(label(e.getContentDescription()));
                for(CharSequence t:e.getText()){enter|=enterLabel(label(t));exit|=exitLabel(label(t));play|=PLAY_PAUSE.contains(label(t));}
                String control=n==null?"":id(n);
                Rect clicked=n==null?new Rect():bounds(n);
                boolean sourceEnter=n!=null&&isEnter(n),sourceExit=n!=null&&isExit(n);
                boolean namedToggle=isToggleId(control);
                AccessibilityNodeInfo parent=n==null?null:n.getParent();
                for(int i=0;parent!=null&&i<3;i++){
                    AccessibilityNodeInfo current=parent;parent=null;
                    try{
                        if(isToggleId(id(current))||isEnter(current)||isExit(current)){
                            namedToggle=true;sourceEnter|=isEnter(current);sourceExit|=isExit(current);
                            control=id(current);clicked=bounds(current);break;
                        }
                        parent=current.getParent();
                    }finally{current.recycle();}
                }
                if(parent!=null)parent.recycle();
                boolean cachedTarget=toggleAt>=0&&eventTime>=toggleAt&&eventTime-toggleAt<=8000&&toggleWindow==e.getWindowId()
                    && ((!control.isEmpty()&&control.equals(toggleId))||(!clicked.isEmpty()&&toggleBounds!=null&&toggleBounds.contains(clicked.centerX(),clicked.centerY())&&clicked.width()<=toggleBounds.width()*2&&clicked.height()<=toggleBounds.height()*2));
                boolean toggle=enter||exit||sourceEnter||sourceExit||namedToggle||cachedTarget;
                boolean sameAuto=autoClickPending&&autoIssuedAt>=0&&eventTime>=autoIssuedAt-100&&eventTime-autoIssuedAt<=2000&&now-autoIssuedAt<=3000&&e.getWindowId()==autoToggleWindow
                    &&((!control.isEmpty()&&control.equals(autoToggleId))||(!clicked.isEmpty()&&autoBounds!=null&&autoBounds.contains(clicked.centerX(),clicked.centerY())));
                boolean physicalTouch=lastUserTouch>=0&&eventTime-lastUserTouch>=-200&&eventTime-lastUserTouch<=450&&!gestureRunning;
                if(toggle&&prefs.getBoolean("fullscreen",true)){
                    boolean auto=sameAuto&&!physicalTouch&&eventTime-autoIssuedAt<=600;
                    autoClickPending=false;
                    if(!auto){
                        boolean recent=observedAt>=0&&Math.abs(eventTime-observedAt)<=8000;
                        boolean fromFull=recent&&observedFull&&!observedNormal;
                        boolean fromNormal=recent&&observedNormal&&!observedFull;
                        if(observedChangeAt>=0&&eventTime<=observedChangeAt+350&&eventTime>=observedChangeAt-1000&&previousObservedAt>=0){
                            fromFull=previousFull&&!previousNormal;fromNormal=previousNormal&&!previousFull;
                        }
                        int direction=FullscreenPolicy.userToggle(cachedTarget&&eventTime>=toggleAt&&toggleAt>observedChangeAt+350&&eventTime-toggleAt<1200?toggleDirection:0,fromFull,fromNormal,enter,exit,sourceEnter,sourceExit,fullscreen.wanted());
                        lastManualToggle=now;restoreTap=false;wakeRecovery=false;normalSince=-1;fullscreen.cancelResume();
                        if(direction<0){
                            fullscreen.manualExit(SystemClock.elapsedRealtime());saveMode();
                            Diagnostics.add(this,"Input utente: schermo normale, ripristino annullato");
                        }
                        else if(direction>0){fullscreen.manualEnter();saveMode();Diagnostics.add(this,"Input utente: schermo intero");}
                    }else Diagnostics.add(this,"Conferma azione fullscreen automatica");
                }else if(play||PLAY_PAUSE_IDS.contains(control)||(n!=null&&has(n,PLAY_PAUSE))){
                    wasPlaying=false;lastPlaybackSeen=-1;fullscreen.playPause(now);
                }
            }finally{if(n!=null)n.recycle();}
        }
        schedule(e.getEventType()==AccessibilityEvent.TYPE_VIEW_CLICKED?15:0);
    }
    private void clearTransient(){touchActive=false;lastUserTouch=-1;toggleAt=-1;toggleDirection=0;toggleBounds=null;observedChangeAt=-1;previousObservedAt=-1;normalSince=-1;autoSkip.reset();outline.clear();lastTrace="";lastLookup=-1;restoreTap=false;autoClickPending=false;observedAt=-1;observedFull=false;observedNormal=false;visionAllowed=false;visionWindow=-1;visionPlayer=null;blockedSkip=null;lastReveal=-1;lastAdEvidence=-1;playerAdSince=-1;lastVisualAd=-1;if(vision!=null)vision.reset();}
    private void reset(){fullscreen.reset();clearTransient();}
    private void suspendFullscreen(boolean enabled){
        if(enabled)fullscreen.suspend();else fullscreen.reset();
        clearTransient();
    }
    private static final java.util.regex.Pattern EXIT_TEXT=java.util.regex.Pattern.compile("^(esci|chiudi|disattiva|riduci|exit|leave|close|minimize|minimise).*?(schermo intero|tutto schermo|full[ -]?screen).*$");
    private static final java.util.regex.Pattern ENTER_TEXT=java.util.regex.Pattern.compile("^(attiva|passa|entra|espandi|enter|enable|expand|switch to|full[ -]?screen|schermo intero).*?(schermo intero|tutto schermo|full[ -]?screen).*$");
    private static final java.util.regex.Pattern TOGGLE_NAME=java.util.regex.Pattern.compile(".*(?:full_?screen|fullscreen)_(?:button|toggle|icon|control)(?:_.*)?");
    private static final java.util.regex.Pattern PLAYER_NAME=java.util.regex.Pattern.compile(".*(watch_player|player_view|player_container|player_controls|player_overlay|player_overlays|video_player|ad_overlay|ad_container|ad_player|player_root).*");
    private static final java.util.regex.Pattern AD_NUMBER=java.util.regex.Pattern.compile("^(sponsorizzato|sponsorizzata|sponsored|annuncio|pubblicità|ad|advertisement)[\\s·•:,.–—-]+[0-9]+\\s*(di|of|/)\\s*[0-9]+.*");
    private static final java.util.regex.Pattern AD_PREFIX=java.util.regex.Pattern.compile("^(sponsorizzato|sponsorizzata|sponsored|annuncio|pubblicità|ad|advertisement)\\s*[·•:,.–—-].*");
    static String label(CharSequence c){return c==null||c.length()==0?"":SPACE.matcher(c.toString().replace('\u00a0',' ').replace('\u202f',' ').replace("\u200b","").replace("\u200e","").replace("\u200f","").trim().toLowerCase(Locale.ROOT).replace('’','\'')).replaceAll(" ");}
    private static boolean has(AccessibilityNodeInfo n,Set<String> s){return s.contains(label(n.getText()))||s.contains(label(n.getContentDescription()));}
    private static String id(AccessibilityNodeInfo n){String v=n.getViewIdResourceName();return v==null?"":v.substring(v.lastIndexOf('/')+1);}
    private static boolean exitLabel(String t){
        return EXIT.contains(t)||EXIT_TEXT.matcher(t).matches();
    }
    private static boolean enterLabel(String t){
        return !exitLabel(t)&&(ENTER.contains(t)||ENTER_TEXT.matcher(t).matches());
    }
    private static boolean isToggleId(String v){return FULL_TOGGLE_IDS.contains(v)||TOGGLE_NAME.matcher(v).matches();}
    private static boolean isEnter(AccessibilityNodeInfo n){return enterLabel(label(n.getText()))||enterLabel(label(n.getContentDescription()));}
    private static boolean isExit(AccessibilityNodeInfo n){return exitLabel(label(n.getText()))||exitLabel(label(n.getContentDescription()));}
    private static boolean playerAncestor(AccessibilityNodeInfo n){
        AccessibilityNodeInfo parent=n.getParent();
        for(int i=0;parent!=null&&i<7;i++){
            AccessibilityNodeInfo next=null;
            try{
                String name=id(parent);
                if(PLAYER_NAME.matcher(name).matches())return true;
                next=parent.getParent();
            }finally{parent.recycle();}
            parent=next;
        }
        if(parent!=null)parent.recycle();return false;
    }
    static boolean adText(String t){
        if(AD_LABELS.contains(t)||t.equals("inserzione")||t.equals("advertisement")||t.equals("annuncio pubblicitario")||t.equals("sponsorizzata"))return true;
        if(AD_NUMBER.matcher(t).matches())return true;
        if(AD_PREFIX.matcher(t).matches())return true;
        return t.equals("visita inserzionista")||t.equals("visita l'inserzionista")||t.equals("visit advertiser")||t.equals("about this ad")||t.equals("informazioni sull'annuncio");
    }
    private static boolean skipId(String i){return i.equals("skip_button")||AutoSkip.adId(i);}
    static boolean shortSkip(String t){return AutoSkip.shortLabel(t);}
    private static boolean shortSkipNode(AccessibilityNodeInfo n){return shortSkip(label(n.getText()))||shortSkip(label(n.getContentDescription()));}
    static boolean fullSkip(String t){return AutoSkip.fullLabel(t);}
    private static boolean fullSkipNode(AccessibilityNodeInfo n){return fullSkip(label(n.getText()))||fullSkip(label(n.getContentDescription()));}
    private static boolean adMarker(AccessibilityNodeInfo n){
        return AD_IDS.contains(id(n))||(skipId(id(n))&&!id(n).equals("skip_button"))||adText(label(n.getText()))||adText(label(n.getContentDescription()));
    }
    private static boolean waiting(AccessibilityNodeInfo n){
        return SkipPriority.countdown(label(n.getText()),label(n.getContentDescription()),id(n));
    }
    private boolean candidate(AccessibilityNodeInfo n){
        return skipId(id(n))||shortSkipNode(n)||fullSkipNode(n)||tabletHeader!=null&&tabletControl(bounds(n))&&tabletLabel(n);
    }
    // A compact ad overlay can be a sibling of the video, beyond a large comments tree.
    private void findDetached(AccessibilityNodeInfo root,ArrayList<AccessibilityNodeInfo> nodes){
        for(String word:new String[]{"Salta","Skip"}){
            java.util.List<AccessibilityNodeInfo> matches=root.findAccessibilityNodeInfosByText(word);
            if(matches==null)continue;
            for(AccessibilityNodeInfo n:matches){
                if(n.getWindowId()==root.getWindowId()&&youtubeRoot(n)&&n.isVisibleToUser()
                        &&candidate(n)&&!nodes.contains(n))nodes.add(n);
                else n.recycle();
            }
        }
    }
    private final AutoSkip autoSkip=new AutoSkip();
    private final SkipOutline outline=new SkipOutline(this,h);
    private String lastTrace="";
    private void traceSkip(String status,Rect box,int color){
        if(prefs==null)return;
        if(!status.equals(lastTrace)){Diagnostics.add(this,"AutoSkip · "+status);lastTrace=status;}
        if(box!=null&&prefs.getBoolean("skip_debug",false))outline.show(box,color);
    }
    private static boolean actionNode(AccessibilityNodeInfo n){
        return n.isClickable()||(n.getActions()&AccessibilityNodeInfo.ACTION_CLICK)!=0;
    }
    private static boolean enclosingButton(AccessibilityNodeInfo n,Rect b,Rect screen){
        AccessibilityNodeInfo p=n.getParent();
        for(int i=0;p!=null&&i<3;i++){
            AccessibilityNodeInfo current=p;p=null;
            try{
                Rect area=bounds(current);
                if(!compactButton(area,screen)||!area.contains(b)||!current.isEnabled()||waiting(current))return false;
                if(actionNode(current))return true;
                p=current.getParent();
            }finally{current.recycle();}
        }
        if(p!=null)p.recycle();
        return false;
    }
    private int rankControl(AccessibilityNodeInfo n,Rect screen,Rect geometry,boolean evidence,boolean marker,boolean media){
        if(!youtubeRoot(n)||!n.isVisibleToUser()||!candidate(n)||!n.isEnabled()||waiting(n))return 0;
        Rect b=bounds(n);
        boolean compact=compactButton(b,screen);
        boolean action=actionNode(n);
        boolean explicit=fullSkipNode(n)||AutoSkip.adId(id(n));
        boolean named=shortSkipNode(n)||fullSkipNode(n)||tabletControl(b)&&tabletLabel(n);
        if(!compact&&!(action&&Rect.intersects(b,screen)&&(explicit||named&&evidence)))return 0;
        boolean inPlayer=playerAncestor(n);
        boolean near=nearPlayer(geometry,b,screen);
        boolean shortButton=shortSkipNode(n)&&!label(n.getText()).startsWith("ignora")
                &&!label(n.getContentDescription()).startsWith("ignora");
        boolean overlay=shortButton&&inside(geometry,b)&&b.centerX()>=geometry.centerX()&&b.centerY()>=geometry.centerY();
        boolean context=SkipPriority.context(evidence,false,adSession.active(),marker,near,overlay,inPlayer);
        // YouTube sometimes puts a standalone Salta button below the video with no ad badge.
        boolean detached=tabletControl(b)&&tabletLabel(n)||shortButton&&compact&&media&&(action||enclosingButton(n,b,screen));
        return AutoSkip.rank(explicit,named,action,context,detached,n.isEnabled(),false);
    }
    private boolean disabledParent(AccessibilityNodeInfo n,Rect screen){
        AccessibilityNodeInfo p=n.getParent();
        for(int i=0;p!=null&&i<3;i++){
            AccessibilityNodeInfo current=p;p=null;
            try{
                if(!compactButton(bounds(current),screen))return false;
                if(!current.isEnabled()||waiting(current))return true;
                p=current.getParent();
            }finally{current.recycle();}
        }
        if(p!=null)p.recycle();return false;
    }
    private boolean sameWindow(int window){
        AccessibilityNodeInfo root=youtubeActiveRoot();
        if(root==null)return false;
        try{return youtubeRoot(root)&&root.getWindowId()==window;}
        finally{root.recycle();}
    }
    private void driveSkip(AccessibilityNodeInfo node,int window,Rect screen,Rect geometry,
                           boolean evidence,boolean marker,boolean media){
        long at=SystemClock.elapsedRealtime();
        boolean busy=userBusy()||gestureRunning;
        AutoSkip.Step step=autoSkip.next(at,busy,compactButton(bounds(node),screen));
        if(step==AutoSkip.Step.WAIT){
            if(busy)traceSkip("Attendo la fine del gesto",bounds(node),0xffffb340);
            schedule(95);return;
        }
        if(!sameWindow(window)||!node.refresh()||node.getWindowId()!=window||
                rankControl(node,screen,geometry,evidence,marker,media)==0||disabledParent(node,screen)){
            autoSkip.stale(at);
            traceSkip("Controllo cambiato o disabilitato, nuova lettura",null,0);
            schedule(75);return;
        }
        Rect current=bounds(node);
        boolean retry=autoSkip.confirming();
        boolean tablet=tabletControl(current)&&tabletLabel(node);
        // An accessibility parent may be the whole playback surface. Use only the label itself here.
        boolean nativeClick=!tablet&&step==AutoSkip.Step.CLICK&&actionClick(node);
        boolean sent=nativeClick;
        if(!sent&&compactButton(current,screen)&&sameWindow(window)&&node.refresh()
                &&node.getWindowId()==window&&current.equals(bounds(node))&&!disabledParent(node,screen)
                &&rankControl(node,screen,geometry,evidence,marker,media)>0)sent=tapRect(current);
        if(tablet&&!sent&&sameWindow(window)&&node.refresh()&&current.equals(bounds(node))
                &&node.getWindowId()==window&&rankControl(node,screen,geometry,evidence,marker,media)>0
                &&!disabledParent(node,screen)&&actionNode(node)&&!userBusy()&&!gestureRunning){
            sent=nativeClick=node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        autoSkip.sent(at,nativeClick);
        lastSkip=at;
        if(sent){lastAdAction=at;adSession.action(at);lastVisualAd=-1;}
        String result=nativeClick?"Clic accettato":sent?"Tocco inviato":"Comando rifiutato";
        traceSkip((tablet?"Tablet · ":"")+(retry?"Ancora visibile · ":"")+result+" · "+current.toShortString(),current,sent?0xff33e898:0xffff5656);
        schedule(85);
    }
    private static boolean actionClick(AccessibilityNodeInfo n){
        if(n==null||!n.isEnabled()||!n.isVisibleToUser())return false;
        if((n.isClickable()||(n.getActions()&AccessibilityNodeInfo.ACTION_CLICK)!=0)&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
        AccessibilityNodeInfo p=n.getParent();
        for(int i=0;p!=null&&i<3;i++){
            AccessibilityNodeInfo next=null;
            try{
                if(!p.isEnabled()||!p.isVisibleToUser())return false;
                Rect a=new Rect(),b=new Rect();n.getBoundsInScreen(a);p.getBoundsInScreen(b);
                boolean close=!a.isEmpty()&&!b.isEmpty()&&b.contains(a)&&b.width()<=Math.max(a.width()*4,320)&&b.height()<=Math.max(a.height()*4,180);
                if(close&&p.isClickable()&&p.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
                next=p.getParent();
            }finally{p.recycle();}
            p=next;
        }
        if(p!=null)p.recycle();return false;
    }
    private boolean tap(AccessibilityNodeInfo n){
        if(!n.isVisibleToUser()||!n.isEnabled())return false;
        Rect b=new Rect();n.getBoundsInScreen(b);return tapRect(b);
    }
    private Rect screenBounds(){
        android.util.DisplayMetrics dm=new android.util.DisplayMetrics();
        ((android.view.WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
        return new Rect(0,0,dm.widthPixels,dm.heightPixels);
    }
    private static Rect bounds(AccessibilityNodeInfo n){Rect b=new Rect();n.getBoundsInScreen(b);return b;}
    private static boolean smallPlayer(Rect p,Rect screen){
        return p!=null&&!p.isEmpty()&&p.width()>=screen.width()*0.32&&p.height()>=screen.height()*0.10
            &&p.height()<screen.height()*0.78;
    }
    private static boolean compactButton(Rect b,Rect screen){
        return !b.isEmpty()&&screen.contains(b)&&b.width()<=screen.width()*0.55&&b.height()<=screen.height()*0.24;
    }
    private static boolean nearPlayer(Rect player,Rect button,Rect screen){
        if(player==null||!compactButton(button,screen))return false;
        Rect expanded=new Rect(player);
        expanded.inset(-Math.max(16,player.width()/8),-Math.max(16,player.height()/12));
        return expanded.contains(button.centerX(),button.centerY());
    }
    private static boolean inside(Rect outer,Rect inner){return outer!=null&&!inner.isEmpty()&&outer.contains(inner);}
    private boolean tapRect(Rect b){
        if(!running()||!screenReady()||gestureRunning||userBusy())return false;
        android.util.DisplayMetrics dm=new android.util.DisplayMetrics();
        ((android.view.WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
        if(b.isEmpty()||!b.intersect(0,0,dm.widthPixels,dm.heightPixels)||b.width()>dm.widthPixels*0.75||b.height()>dm.heightPixels*0.40)return false;
        Path path=new Path();path.moveTo(b.exactCenterX(),b.exactCenterY());
        GestureDescription g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,60)).build();
        gestureRunning=true;
        gestureSince=SystemClock.uptimeMillis();
        final int generation=++gestureGeneration;
        boolean sent=false;
        try{
            sent=dispatchGesture(g,new GestureResultCallback(){
                private void finish(String message){
                    if(generation!=gestureGeneration)return;
                    clearGesture();Diagnostics.add(SkipService.this,message);schedule(400);
                }
                @Override public void onCompleted(GestureDescription g){finish("Tocco controllo completato");}
                @Override public void onCancelled(GestureDescription g){finish("Tocco controllo annullato");}
            },h);
        }finally{if(!sent&&generation==gestureGeneration)clearGesture();}
        return sent;
    }
    private boolean userBusy(){long now=SystemClock.uptimeMillis();return (touchActive&&lastUserTouch>=0&&now-lastUserTouch<3000)||(lastUserTouch>=0&&now-lastUserTouch<350)||(lastManualToggle>=0&&now-lastManualToggle<900);}
    private void report(String s){if(!s.equals(previousState)){previousState=s;Diagnostics.add(this,s);}}
    private static boolean youtubeRoot(AccessibilityNodeInfo root){
        return root!=null&&YT.contentEquals(root.getPackageName()==null?"":root.getPackageName());
    }
    // Accessibility overlays may temporarily replace the active root. Only
    // use a focused application window; never search a background YouTube app.
    private AccessibilityNodeInfo youtubeActiveRoot(){
        AccessibilityNodeInfo direct=getRootInActiveWindow();
        if(youtubeRoot(direct))return direct;
        if(direct!=null){
            CharSequence pkg=direct.getPackageName();
            boolean own=pkg!=null&&getPackageName().contentEquals(pkg);
            direct.recycle();
            if(!own)return null;
        }
        java.util.List<AccessibilityWindowInfo> windows=getWindows();
        AccessibilityNodeInfo candidate=null;
        boolean otherFocused=false;
        try{
            for(AccessibilityWindowInfo window:windows){
                if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION||!window.isFocused())continue;
                AccessibilityNodeInfo r=window.getRoot();
                if(youtubeRoot(r)&&candidate==null)candidate=r;
                else{if(!youtubeRoot(r))otherFocused=true;if(r!=null)r.recycle();}
            }
        }finally{for(AccessibilityWindowInfo window:windows)window.recycle();}
        if(otherFocused&&candidate!=null){candidate.recycle();return null;}
        return candidate;
    }
    private long lastHeartbeat=-1;
    private void scan(){
        if(!running())return;
        boolean skipEnabled=prefs.getBoolean("skip",true),fullEnabled=prefs.getBoolean("fullscreen",true),muteEnabled=prefs.getBoolean("mute_ads",true);
        boolean withMusic=prefs.getBoolean("waiting_music",false);
        final boolean blackEnabled=prefs.getBoolean("black_ad_screen",true);
        if(!skipEnabled&&!fullEnabled&&!muteEnabled&&!withMusic&&!blackEnabled){stopAdPresentation();reset();return;}
        if(!fullEnabled)fullscreen.reset();
        if(!screenReady()){stopAdPresentation();suspendFullscreen(fullEnabled);if(wakeWaiting())schedule(1000);return;}
        AccessibilityNodeInfo root=youtubeActiveRoot();
        long now=SystemClock.elapsedRealtime();
        if(root==null){
            stopAdPresentation();
            report("YouTube: finestra attiva non disponibile o altra app in primo piano");
            suspendFullscreen(fullEnabled);if(wakeWaiting()||fullscreen.wanted()||(lastYouTube>=0&&now-lastYouTube<15000))schedule(lastYouTube>=0&&now-lastYouTube<2000?100:800);
            return;
        }
        if(!YT.contentEquals(root.getPackageName()==null?"":root.getPackageName())){
            root.recycle();ytForeground=false;wasPlaying=false;lastPlaybackSeen=-1;
            stopAdPresentation();suspendFullscreen(fullEnabled);report(fullscreen.wanted()?"YouTube in background | fullscreen memorizzato":"YouTube non in primo piano");if(wakeWaiting()||fullscreen.wanted()||(lastYouTube>=0&&now-lastYouTube<10000))schedule(1500);return;
        }
        lastYouTube=now;ytForeground=true;
        PlayerScan<AccessibilityNodeInfo> q=new PlayerScan<>();
        ArrayList<AccessibilityNodeInfo> nodes=new ArrayList<>();
        boolean actionableSeen=false;
        boolean looking=blackEnabled&&curtain!=null&&!curtain.showing();
        if(!blackEnabled||!SessionProbe.connected)mediaWatch.reset();
        observeMedia(root.getWindowId(),now,false);
        boolean burst=looking&&mediaWatch.watching(root.getWindowId(),now);
        if(burst)curtain.prepare(root.getWindowId(),now);
        boolean brief=burst&&!gestureRunning&&!userBusy()&&!fullscreen.pending()
                &&mediaWatch.quick(root.getWindowId(),now);
        Rect previousHeader=tabletHeader;
        AccessibilityNodeInfo skip=null,enter=null,exitNode=null,player=null,reveal=null,toggleNode=null,surface=null,playNode=null;
        Rect playerBounds=null,screen=screenBounds(),disabledBounds=null,surfaceBounds=null;
        tabletHeader=null;
        boolean playing=false,paused=false;
        boolean ad=false,playerAd=false,exit=false,shortSeen=false,disabledSkip=false;
        AdCurtainPolicy.Timer adTimer=null;
        AccessibilityNodeInfo videoSurface=null;
        Rect videoBounds=null;
        try{
            while(nodes.size()<3000){
                AccessibilityNodeInfo n=nodes.isEmpty()?root:q.next(AccessibilityNodeInfo::getChild);
                if(n==null)break;
                nodes.add(n);
                String ni=id(n);
                if(n.isVisibleToUser()){
                    String title=label(n.getText()),description=label(n.getContentDescription());
                    boolean skipLabel=fullSkip(title)||fullSkip(description);
                    boolean skipControl=skipId(ni);
                    boolean marker=AD_IDS.contains(ni)||skipControl&&!ni.equals("skip_button")||adText(title)||adText(description);
                    if(marker||skipLabel)ad=true;
                    AdCurtainPolicy.Timer timer=AdCurtainPolicy.parse(ni,title);
                    adTimer=AdCurtainPolicy.prefer(adTimer,timer);
                    adTimer=AdCurtainPolicy.prefer(adTimer,AdCurtainPolicy.parse(ni,description));
                    boolean direct=AdCurtainPolicy.immediate(ni,false,false);
                    boolean playerBadge=AD_IDS.contains(ni)&&!direct&&playerAncestor(n);
                    if((skipControl&&!ni.equals("skip_button"))||skipLabel||direct||playerBadge)playerAd=true;
                    boolean imminent=!playerAd&&blackEnabled&&warning(n)==0;
                    if(imminent)playerAd=true;
                    // Apply the same geometry and ancestry checks as the final pass as
                    // soon as the player is known. A feed label alone cannot trigger it.
                    Rect known=videoBounds!=null?videoBounds:surfaceBounds!=null?surfaceBounds:playerBounds;
                    boolean local=looking&&!playerAd&&!skipControl&&!skipLabel&&known!=null
                            &&(marker||timer!=null)&&nearPlayer(known,bounds(n),screen)
                            &&(playerAncestor(n)||AD_IDS.contains(ni)&&inside(known,bounds(n)));
                    if(local)playerAd=true;
                    if(looking&&skipEnabled&&(skipControl||skipLabel||shortSkipNode(n))&&n.isEnabled()&&!waiting(n))
                        actionableSeen=true;
                    if(looking&&!actionableSeen&&(imminent||direct||playerBadge||local)
                            &&!skipControl&&!skipLabel&&youtubeRoot(n)&&n.getWindowId()==root.getWindowId()){
                        Rect app=bounds(root);
                        if(app.intersect(screen)&&Rect.intersects(app,bounds(n))){
                            long signal=SystemClock.elapsedRealtime();
                            boolean legacy=android.os.Build.VERSION.SDK_INT<34&&skipEnabled&&prefs.getBoolean("vision",false);
                            Rect region=known!=null&&app.contains(known)?new Rect(known):
                                    visionWindow==root.getWindowId()&&visualArea!=null&&app.contains(visualArea)
                                    ?new Rect(visualArea):app;
                            curtain.update(root.getWindowId(),true,app,region,null,legacy,prefs.getBoolean("mono_cutout",true),signal);
                            if(curtain.showing()){
                                ReportJob.cancelPostAd();
                                updateAdSound(true,signal);
                                observeMedia(root.getWindowId(),signal,true);
                                Diagnostics.add(this,"Nero e audio · primo segnale dopo "+(signal-now)+" ms di scansione");
                                Diagnostics.add(this,"Rilevamento · durante scansione · nodi "+nodes.size());
                                schedule(20);return;
                            }
                        }
                    }
                    if(screen.width()>screen.height()&&(TabletAd.sponsor(title)||TabletAd.sponsor(description))){
                        Rect badge=bounds(n);
                        if(TabletAd.heading(screen.width(),screen.height(),badge.left,badge.centerY()))tabletHeader=badge;
                    }
                    if(isExit(n)&&n.isEnabled()){exit=true;exitNode=n;}
                    if(isEnter(n)&&n.isEnabled())enter=n;
                    if(isToggleId(ni)&&n.isEnabled()&&!isExit(n))toggleNode=n;
                    String cls=n.getClassName()==null?"":n.getClassName().toString();
                    boolean actualSurface=VIDEO_SURFACES.contains(ni)||((cls.endsWith("SurfaceView")||cls.endsWith("TextureView"))&&playerAncestor(n));
                    if(actualSurface){
                        Rect b=bounds(n);
                        if(b.intersect(screen)&&b.width()>=screen.width()*0.28&&b.height()>=screen.height()*0.10
                            &&(videoBounds==null||(long)b.width()*b.height()>(long)videoBounds.width()*videoBounds.height())){
                            videoSurface=n;videoBounds=b;
                        }
                    }
                    if(SURFACE_IDS.contains(ni)||actualSurface){
                        Rect b=bounds(n);
                        if(b.intersect(screen)&&b.width()>=screen.width()*0.32&&b.height()>=screen.height()*0.10
                            &&(surfaceBounds==null||(long)b.width()*b.height()>(long)surfaceBounds.width()*surfaceBounds.height())){
                            surface=n;surfaceBounds=b;
                        }
                    }
                    if(n.isEnabled()&&(has(n,PAUSE_LABELS)||has(n,PLAY_LABELS))&&(PLAY_PAUSE_IDS.contains(ni)||playerAncestor(n))){
                        if(has(n,PAUSE_LABELS))playing=true;
                        if(has(n,PLAY_LABELS)){paused=true;playNode=n;}
                    }
                    if(PLAYER_IDS.contains(ni)){
                        Rect b=bounds(n);
                        if(b.intersect(screen)&&b.width()>=screen.width()*0.32&&b.height()>=screen.height()*0.10
                            &&(playerBounds==null||(long)b.width()*b.height()>(long)playerBounds.width()*playerBounds.height())){
                            player=n;playerBounds=b;
                        }
                    }
                    if(REVEAL_IDS.contains(ni)&&n.isEnabled()&&n.isClickable())reveal=n;
                    if(shortSkipNode(n))shortSeen=true;
                    if(candidate(n)&&(!n.isEnabled()||waiting(n))){
                        disabledSkip=true;Rect b=bounds(n);if(!b.isEmpty())disabledBounds=b;
                    }
                }
                q.children(n,n.getChildCount(),looking&&PLAYER_IDS.contains(ni));
                // No partial result may drive fullscreen, skip, or playback state.
                if(brief&&playerBounds!=null&&q.finishedPlayer()&&!ad&&!playerAd&&!actionableSeen
                        &&!shortSeen&&!disabledSkip&&adTimer==null&&tabletHeader==null
                        &&SystemClock.elapsedRealtime()-now<80){
                    tabletHeader=previousHeader;
                    schedule(MediaWatch.GAP);
                    return;
                }
            }
            Rect geometry=videoBounds!=null?videoBounds:surfaceBounds!=null?surfaceBounds:playerBounds;
            boolean small=smallPlayer(geometry,screen);
            boolean fullByGeometry=geometry!=null&&FullscreenPolicy.fullGeometry(geometry.width(),geometry.height(),screen.width(),screen.height());
            boolean fullNow=exit&&enter==null||fullByGeometry&&enter==null&&!small;
            if(enter!=null&&exit&&small){exit=false;exitNode=null;fullNow=false;}
            if(enter!=null&&exit&&!small){enter=null;fullNow=true;}
            if(playing&&!paused){wasPlaying=true;lastPlaybackSeen=now;}
            else if(paused&&!playing){wasPlaying=false;lastPlaybackSeen=now;}
            if(fullNow&&fullscreen.resumePending()&&playing&&!paused)fullscreen.playbackConfirmed();
            // A sponsorship label in the feed is not enough: require the actual player region.
            if(!playerAd&&geometry!=null){
                for(AccessibilityNodeInfo n:nodes){
                    if(!n.isVisibleToUser()||!nearPlayer(geometry,bounds(n),screen))continue;
                    if(adMarker(n)&&(playerAncestor(n)||AD_IDS.contains(id(n))&&inside(geometry,bounds(n)))){playerAd=true;break;}
                    if(AdCurtainPolicy.parse(id(n),label(n.getText()))!=null&&playerAncestor(n)){playerAd=true;break;}
                }
            }
            if(lastVisualAd>=0&&now-lastVisualAd<900)playerAd=true;
            if(playerAd&&blackEnabled&&curtain!=null&&!curtain.showing()&&geometry!=null){
                Rect firstApp=bounds(root);
                if(firstApp.intersect(screen)){
                    long signal=SystemClock.elapsedRealtime();
                    boolean legacy=android.os.Build.VERSION.SDK_INT<34&&skipEnabled&&prefs.getBoolean("vision",false);
                    curtain.update(root.getWindowId(),true,firstApp,geometry,null,legacy,prefs.getBoolean("mono_cutout",true),signal);
                    updateAdSound(true,signal);
                    observeMedia(root.getWindowId(),signal,true);
                    Diagnostics.add(this,"Nero e audio · primo segnale dopo "+(signal-now)+" ms di scansione");
                }
                Diagnostics.add(this,"Rilevamento · fine scansione · nodi "+nodes.size());
            }
            if(playerAd)observeMedia(root.getWindowId(),SystemClock.elapsedRealtime(),true);
            if(playerAd){if(playerAdSince<0||lastAdEvidence<0||now-lastAdEvidence>1200)playerAdSince=now;lastAdEvidence=now;}
            else if(lastAdEvidence<0||now-lastAdEvidence>1200)playerAdSince=-1;
            boolean recentAd=lastAdEvidence>=0&&now-lastAdEvidence<=3500;
            // Prefer the actual video edge over the inset title in the companion column.
            if(geometry!=null&&(tabletHeader!=null||ad||recentAd)
                    &&TabletAd.leftPlayer(screen.width(),screen.height(),geometry.left,geometry.top,
                            geometry.width(),geometry.height())){
                tabletHeader=new Rect(geometry.right,geometry.top,geometry.right+1,geometry.top+1);
            }
            if(enter==null&&!exit&&small&&toggleNode!=null&&inside(geometry,bounds(toggleNode)))enter=toggleNode;
            boolean resizing=observedFull&&!fullNow||observedChangeAt>=0&&SystemClock.uptimeMillis()-observedChangeAt<2200;
            // Scan the entire active window even when the player has no usable geometry.
            if(skipEnabled&&(lastLookup<0||now-lastLookup>=(resizing||recentAd||shortSeen||ad?350:950))){
                lastLookup=now;
                findDetached(root,nodes);
            }
            boolean media=geometry!=null||enter!=null||exit||playing||paused||toggleNode!=null;
            boolean evidence=playerAd||recentAd;
            Rect rejected=null;
            int best=0;
            for(AccessibilityNodeInfo n:nodes){
                if(n.getWindowId()!=root.getWindowId()||!n.isVisibleToUser()||!youtubeRoot(n)||!candidate(n))continue;
                if(!n.isEnabled()||waiting(n)||disabledParent(n,screen)){
                    disabledSkip=true;
                    if(!bounds(n).isEmpty())disabledBounds=bounds(n);
                    continue;
                }
                int rank=rankControl(n,screen,geometry,evidence,ad,media);
                if(rank>best){best=rank;skip=n;}
                else if(rank==0)rejected=bounds(n);
            }
            if(skip!=null){playerAd=true;lastAdEvidence=now;}
            if(!skipEnabled){autoSkip.reset();outline.clear();}
            else if(skip==null){
                if(autoSkip.absent(now))traceSkip("Pulsante scomparso dopo il tentativo",null,0);
                else if(disabledSkip)traceSkip("Conto alla rovescia o pulsante disabilitato",disabledBounds,0xffffb340);
                else if(rejected!=null)traceSkip("Etichetta senza conferma del pulsante pubblicitario",rejected,0xffffb340);
                else if(playerAd||recentAd||adSession.active()||resizing||media)
                    traceSkip("Nessun pulsante accessibile · OCR "+(prefs.getBoolean("vision",false)?"abilitato":"spento"),null,0);
            }
            boolean wasAdSession=adSession.active();
            boolean adPresentation=adSession.update(playerAd,ad||skip!=null,geometry!=null&&(fullNow||small)&&nodes.size()>1,now);
            if(wasAdSession!=adPresentation){
                Diagnostics.add(this,"Sessione annuncio | "+(adPresentation?"iniziata":"terminata: evidenza cessata"));
                if(adPresentation){
                    ReportJob.cancelPostAd();
                    long detected=SystemClock.elapsedRealtime();
                    String stats=timing.start(detected);
                    if(stats!=null){
                        Diagnostics.add(this,stats);
                        long marker=SessionProbe.marker,transition=SessionProbe.transition;
                        if(marker>=0&&detected-marker<=3000)Diagnostics.add(this,"MediaSession · indicatore da "+(detected-marker)+" ms");
                        else if(transition>=0&&detected-transition<=3000)Diagnostics.add(this,"MediaSession · cambio da "+(detected-transition)+" ms");
                        else if(SessionProbe.connected)Diagnostics.add(this,"MediaSession · nessun segnale recente");
                    }
                }else{
                    lastVisualAd=-1;
                    ReportJob.afterAd(this);
                }
            }
            if(!wasAdSession&&!adPresentation&&!ad&&!playerAd&&skip==null&&geometry!=null)
                ReportJob.observePlayer(this,playing,paused,fullNow,small);
            boolean landscape=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
            // Allow late ad markers before classifying a gesture/back exit without a click.
            if(fullEnabled&&fullscreen.wanted()&&observedNormal&&previousFull&&observedChangeAt>=0&&SystemClock.uptimeMillis()-observedChangeAt<2200&&!fullNow&&small&&enter!=null
                    &&normalSince>=0&&SystemClock.uptimeMillis()-normalSince>=800
                    &&!playerAd&&!recentAd&&!adPresentation&&!wakeRecovery
                    &&(lastAdAction<0||now-lastAdAction>5000)
                    &&(lastManualToggle<0||lastManualToggle<normalSince-1500)){
                fullscreen.manualExit(now);
                Diagnostics.add(this,"Schermo ridotto senza segnali pubblicitari: mantengo normale");
            }
            String priorMode=fullscreen.mode();
            fullscreen.observe(fullEnabled,fullNow,enter!=null,ad||playerAd||recentAd,now);
            if(!priorMode.equals(fullscreen.mode()))Diagnostics.add(this,"Fullscreen | modalità sincronizzata: "+fullscreen.mode());
            if(fullNow&&fullEnabled&&!fullscreen.resumePending())wakeRecovery=false;
            if(fullEnabled&&fullscreen.wanted()&&(playerAd||small&&!fullNow))fullscreen.adSeen(now);
            if(fullEnabled)saveMode();
            if(fullNow||enter!=null||small){
                boolean nextNormal=!fullNow&&(enter!=null||small);
                long uptime=SystemClock.uptimeMillis();
                if(observedAt>=0&&(observedFull!=fullNow||observedNormal!=nextNormal)){
                    previousFull=observedFull;previousNormal=observedNormal;previousObservedAt=observedAt;observedChangeAt=uptime;
                }
                observedAt=uptime;observedFull=fullNow;observedNormal=nextNormal;
                if(nextNormal){if(normalSince<0)normalSince=uptime;}else normalSince=-1;
            }
            AccessibilityNodeInfo knownToggle=fullNow?exitNode:enter;
            if(knownToggle!=null){
                long uptime=SystemClock.uptimeMillis();
                int direction=fullNow?-1:1;
                if(toggleDirection==direction||toggleAt<0||observedChangeAt<0||uptime-observedChangeAt>450){
                    toggleDirection=direction;toggleAt=uptime;toggleId=id(knownToggle);toggleBounds=bounds(knownToggle);toggleWindow=root.getWindowId();
                }
            }
            if(fullNow||!fullscreen.wanted())restoreTap=false;
            // The mask follows confirmed player ads only. A sponsored card alone is insufficient.
            if(blackEnabled&&curtain!=null){
                Rect app=bounds(root);
                Rect region=geometry;
                if(small&&geometry!=null&&geometry.width()<screen.width()*.85){
                    region=geometry;
                }else if(tabletHeader!=null){
                    int edge=tabletHeader.left,top=tabletHeader.centerY();
                    region=new Rect(app.left,top,edge,top+(edge-app.left)*9/16);
                }else if(fullNow)region=app;
                Rect target=skip==null?null:bounds(skip);
                if(target!=null&&!compactButton(target,screen))target=null;
                boolean legacy=android.os.Build.VERSION.SDK_INT<34&&skipEnabled&&prefs.getBoolean("vision",false);
                if(app.intersect(screen)){
                    curtain.update(root.getWindowId(),playerAd,app,region,target,legacy,prefs.getBoolean("mono_cutout",true),SystemClock.elapsedRealtime());
                }else curtain.stop();
            }
            if(lastHeartbeat<0||now-lastHeartbeat>=((small||tabletHeader!=null)?4500:15000)){lastHeartbeat=now;Diagnostics.add(this,"0.9.31 | scansione "+(SystemClock.elapsedRealtime()-now)+"ms | player "+(geometry==null?"assente":geometry.toShortString())+" | modo desiderato "+fullscreen.mode()+" | piccolo "+small+" | annuncio player "+playerAd+" | sessione "+adPresentation+" | OCR "+prefs.getBoolean("vision",false)+" | Salta "+(skip!=null)+" | fullscreen controllo "+(enter!=null)+" | gesto "+gestureRunning); }
            boolean audioAd=playerAd||(lastVisualAd>=0&&now-lastVisualAd<900);
            updateAdSound(audioAd,now);
            boolean allowed=skipEnabled;
            report("YT | "+(fullNow?"fullscreen":fullscreen.pending()?"ripristino fullscreen in attesa":landscape?"orizzontale":"normale")+" | "+(ad?"annuncio":"nessun annuncio")+" | "+(skip!=null?"Salta riconosciuto "+(allowed?"(attivo)":"(disattivato)"):disabledSkip?"Salta trovato ma disabilitato":shortSeen?"Salta senza contesto annuncio":"Salta assente")+" | nodi "+nodes.size());
            Rect nextVisionPlayer=null;
            // Ads can render the skip control alongside the video; OCR checks the current window when ad context is known.
            // Full active YouTube window: the skip button can be outside the video surface.
            if(vision!=null&&visionWindow!=root.getWindowId())vision.reset();
            boolean hold=SkipPriority.holdPlayer(allowed,skip!=null,playerAd,adPresentation,
                    disabledSkip&&(ad||recentAd||resizing),lastSkip<0?-1:now-lastSkip);
            if(vision!=null&&tabletHeader==null&&!java.util.Objects.equals(visualArea,geometry)&&!vision.verifyingTablet(now))vision.reset();
            visualArea=geometry==null?null:new Rect(geometry);
            visionPlayer=nextVisionPlayer;blockedSkip=disabledBounds;
            visionAllowed=allowed&&(skip==null||autoSkip.needsVision()||autoSkip.recentStale(now))&&prefs.getBoolean("vision",false);
            visionWindow=root.getWindowId();
            // Native skip never waits for OCR.
            if(visionAllowed&&!userBusy()&&android.os.Build.VERSION.SDK_INT>=30&&!gestureRunning&&(lastVision<0||now-lastVision>=(playerAd||recentAd||small||resizing||tabletHeader!=null?520:750))&&(lastSkip<0||now-lastSkip>310)){
                lastVision=now;
                if(vision==null)vision=new VisionEngine(this);
                vision.capture(visionWindow,playerAd||recentAd||adPresentation||ad&&geometry!=null,tabletHeader);
            }else if(!visionAllowed&&vision!=null)vision.reset();
            if(allowed&&skip!=null){
                driveSkip(skip,root.getWindowId(),screen,geometry,evidence,ad,media);
                return;
            }else if(hold||visionAllowed&&vision!=null&&vision.verifyingTablet(now)){
                // During resize and across consecutive ads, keep scanning without changing the controls.
                schedule(100);
            }else if(fullEnabled&&fullscreen.shouldRestore()&&!exit&&enter!=null&&(!allowed||skip==null)&&!gestureRunning&&!userBusy()&&normalSince>=0&&SystemClock.uptimeMillis()-normalSince>=(playerAd||recentAd||wakeRecovery?250:850)&&(lastSkip<0||now-lastSkip>=450)&&(lastRestore<0||now-lastRestore>=1100)){
                if(!enter.refresh()||!(isEnter(enter)||(small&&isToggleId(id(enter))&&!isExit(enter)&&inside(geometry,bounds(enter))))||!enter.isVisibleToUser()||!enter.isEnabled()){schedule(250);return;}
                lastRestore=now;
                autoClickPending=true;autoToggleId=id(enter);autoToggleWindow=root.getWindowId();autoIssuedAt=SystemClock.uptimeMillis();autoBounds=bounds(enter);
                fullscreen.attempt();
                boolean accepted=!restoreTap&&actionClick(enter);
                if(accepted){restoreTap=true;Diagnostics.add(this,"Ripristino fullscreen richiesto: attendo conferma");}
                else{restoreTap=false;Diagnostics.add(this,tap(enter)?"Tocco fullscreen inviato: attendo conferma":"Ripristino fullscreen non riuscito: riprovo");}
                schedule(220);
            }else if(fullEnabled&&(recentAd||wakeRecovery||lastAdAction>=0&&now-lastAdAction<6000)&&fullscreen.shouldReveal(small,playerAd,now)&&enter==null&&!fullNow&&skip==null
                    &&!gestureRunning&&!userBusy()&&(lastAdAction<0||now-lastAdAction>=650)
                    &&(lastReveal<0||now-lastReveal>=1800)){
                lastReveal=now;
                boolean revealed=reveal!=null&&inside(geometry,bounds(reveal))&&reveal.refresh()&&reveal.isVisibleToUser()&&reveal.isEnabled()
                    &&REVEAL_IDS.contains(id(reveal))&&reveal.isClickable()&&reveal.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                // Reveal controls on a confirmed video surface, never on a known ad or Play/Pause.
                // Playing is not a reason to block recovery; avoid center, edges and clickable controls.
                AccessibilityNodeInfo target=videoSurface!=null?videoSurface:surface;
                if(!revealed&&target!=null&&target.refresh()&&target.isVisibleToUser()&&!paused
                        &&smallPlayer(bounds(target),screen)){
                    Rect rect=bounds(target);
                    if(rect.intersect(screen)){
                        int x=rect.left+rect.width()/4,y=rect.top+rect.height()/3;
                        boolean occupied=false;
                        for(AccessibilityNodeInfo n:nodes){
                            if(n==target||n==root||n==player||n==surface||n==videoSurface||n==reveal||!n.isVisibleToUser()||!n.isClickable())continue;
                            Rect hit=bounds(n);
                            if(hit.contains(x,y)&&hit.width()<rect.width()*0.8&&hit.height()<rect.height()*0.8){occupied=true;break;}
                        }
                        if(!occupied)revealed=tapRect(new Rect(x-3,y-3,x+3,y+3));
                    }
                }
                Diagnostics.add(this,revealed?"Fullscreen Guardian: controlli richiesti senza pausa":"Fullscreen Guardian: attesa controllo o superficie sicura");
                if(revealed)schedule(180);
            }else if(fullEnabled&&prefs.getBoolean(RESUME_KEY,true)&&fullscreen.shouldResume(fullNow,paused&&!playing,ad||recentAd)
                    &&playNode!=null&&!gestureRunning&&!userBusy()&&(lastResume<0||now-lastResume>=1800)){
                if(playNode.refresh()&&playNode.isVisibleToUser()&&playNode.isEnabled()&&has(playNode,PLAY_LABELS)
                        &&(PLAY_PAUSE_IDS.contains(id(playNode))||playerAncestor(playNode))){
                    lastResume=now;fullscreen.resumeAttempt();
                    boolean sent=actionClick(playNode)||tap(playNode);
                    Diagnostics.add(this,sent?"Risveglio: ripresa video richiesta":"Risveglio: ripresa non riuscita");
                }
            }
        }finally{
            for(AccessibilityNodeInfo n:nodes)n.recycle();
        }
        long check=SystemClock.elapsedRealtime();
        if(mediaWatch.watching(visionWindow,check)){schedule(MediaWatch.GAP);return;}
        if(blackEnabled&&curtain!=null&&!curtain.showing()&&visualArea!=null&&
                ((visionWindow==watchWindow&&check<watchUntil)||timing.near(check)
                  ||(SessionProbe.transition>=0&&check-SessionProbe.transition<850))){schedule(40);return;}
        schedule(fullscreen.pending()||lastAdEvidence>=0&&now-lastAdEvidence<3500?100:blackEnabled&&visualArea!=null?125:250);
    }
    boolean visionStillAllowed(int window){
        if(!running()||!screenReady()||!visionAllowed||visionWindow!=window||prefs==null||!prefs.getBoolean("vision",false)||!prefs.getBoolean("skip",true)||gestureRunning||userBusy())return false;
        AccessibilityNodeInfo r=youtubeActiveRoot();if(r==null)return false;
        try{return YT.contentEquals(r.getPackageName()==null?"":r.getPackageName())&&r.getWindowId()==window;}
        finally{r.recycle();}
    }
    private Rect visualArea;
    boolean visualOverlay(int window,Rect b){
        Rect a=visualArea;
        return visionWindow==window&&a!=null&&a.contains(b)&&b.centerX()>a.centerX()
            &&b.centerY()>a.centerY()&&b.width()<a.width()*0.45&&b.height()<a.height()*0.25;
    }
    void visionPreview(int window,Rect b){
        if(visionStillAllowed(window)){
            if(curtain!=null)curtain.found(window,b);
            traceSkip("OCR · attendo seconda lettura",b,0xffffb340);
        }
    }
    void visionAdEvidence(int window){
        if(!visionStillAllowed(window))return;
        lastVisualAd=SystemClock.elapsedRealtime();
        adSession.visualEvidence(lastVisualAd);
        schedule(80);
    }
    boolean visionTap(int window,Rect bounds){
        if(!visionStillAllowed(window))return false;
        if(blockedSkip!=null&&Rect.intersects(blockedSkip,bounds)){
            traceSkip("OCR · area disabilitata o conto alla rovescia",bounds,0xffffb340);return false;
        }
        if(visionPlayer!=null&&!inside(visionPlayer,bounds))return false;
        long now=SystemClock.elapsedRealtime();if(lastSkip>=0&&now-lastSkip<450)return false;
        if(curtain!=null)curtain.found(window,bounds);
        lastSkip=now;lastAdAction=now;boolean sent=tapRect(new Rect(bounds));
        if(sent){adSession.action(now);lastVisualAd=-1;}
        autoSkip.sent(now,false);
        traceSkip(sent?"Tocco OCR inviato":"Tocco OCR rifiutato",bounds,sent?0xff33e898:0xffff5656);
        if(sent&&prefs.getBoolean("fullscreen",true))fullscreen.adSeen(now);
        return sent;
    }
    @Override public void onInterrupt(){stopAdPresentation();cancelScan();clearGesture();suspendFullscreen(prefs!=null&&prefs.getBoolean("fullscreen",true));if(running()&&connected){if(screenReady())schedule(1000);startHealth();}}
    @Override public boolean onUnbind(android.content.Intent intent){closeRenderer();closeControl();stopAdPresentation();h.removeCallbacks(scanTask);scheduled=false;reset();return super.onUnbind(intent);}
    @Override public void onDestroy(){closeRenderer();if(music!=null)music.close();closeControl();stopAdPresentation();visionAllowed=false;if(vision!=null)vision.close();h.removeCallbacksAndMessages(null);super.onDestroy();}
}

