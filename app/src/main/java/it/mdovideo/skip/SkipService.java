package it.mdovideo.skip;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.util.Log;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;
import java.util.Arrays;

public class SkipService extends AccessibilityService {
    private static Set<String> set(String... values){return new HashSet<>(Arrays.asList(values));}
    private static final String YT="com.google.android.youtube";
    private static final Set<String> ENTER=set("full screen","fullscreen","schermo intero","a tutto schermo","modalità a schermo intero","attiva modalità a schermo intero","enter full screen","enter fullscreen");
    private static final Set<String> EXIT=set("exit full screen","exit fullscreen","esci da schermo intero","esci dalla modalità a schermo intero","esci dalla modalità a tutto schermo","esci da tutto schermo","chiudi schermo intero","disattiva modalità a schermo intero");
    private static final Set<String> SKIP=set("skip ad","skip ads","salta annuncio","salta annunci","salta la pubblicità","salta pubblicità","ignora annuncio","ignora annunci");
    private static final Set<String> AD_IDS=set("ad_badge","ad_label","ad_countdown","ad_duration_remaining","ad_info_button","ad_progress","ad_progress_bar","skip_ad_button","ad_skip_button","skip_ad_text","ad_action_button","ad_cta_button");
    private final Handler h=new Handler(Looper.getMainLooper());
    private boolean scheduled=false;
    private final Runnable scanTask=()->{scheduled=false;scan();};
    private SharedPreferences prefs;
    private boolean wantedFull=false, restorePending=false;
    private String previousState="";
    private long fullSeenAt=-1, lastAd=-1, lastSkip=-1, lastRestore=-1, manualExitAt=-1, lastEvent=-1;
    @Override protected void onServiceConnected(){ prefs=getSharedPreferences("settings",MODE_PRIVATE); Diagnostics.add(this,"Servizio connesso"); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(e==null || !YT.contentEquals(e.getPackageName()==null?"":e.getPackageName())) return;
        long now=SystemClock.elapsedRealtime();
        if(lastEvent>=0 && now-lastEvent>300000) resetSession();
        lastEvent=now;
        if(e.getEventType()==AccessibilityEvent.TYPE_VIEW_CLICKED){
            AccessibilityNodeInfo source=e.getSource();
            if(source!=null){try{
                if(hasLabel(source,EXIT)){resetSession(); manualExitAt=now; Diagnostics.add(this,"Uscita manuale da tutto schermo");}
                else if(hasLabel(source,ENTER) && (lastRestore<0 || now-lastRestore>1200)){wantedFull=true; fullSeenAt=now; manualExitAt=-1; Diagnostics.add(this,"Richiesta tutto schermo rilevata");}
            }finally{source.recycle();}}
        }
        if(!scheduled){scheduled=true;h.postDelayed(scanTask,100);}
    }
    private void resetSession(){wantedFull=false;restorePending=false;fullSeenAt=-1;lastAd=-1;}
    private static String label(CharSequence c){return c==null?"":c.toString().trim().toLowerCase(Locale.ROOT).replace('’','\'');}
    private static boolean hasLabel(AccessibilityNodeInfo n,Set<String> set){return set.contains(label(n.getText()))||set.contains(label(n.getContentDescription()));}
    private static String id(AccessibilityNodeInfo n){String v=n.getViewIdResourceName(); return v==null?"":v.substring(v.lastIndexOf('/')+1);}
    private static final Set<String> AD_LABELS=set("ad","ads","annuncio","annunci","pubblicità","sponsored","sponsorizzato");
    private static boolean adMarker(AccessibilityNodeInfo n){return AD_IDS.contains(id(n)) || AD_LABELS.contains(label(n.getText()));}
    private static boolean skipMarker(AccessibilityNodeInfo n){String i=id(n);return i.equals("skip_ad_button")||i.equals("ad_skip_button")||i.equals("skip_ad_text")||hasLabel(n,SKIP);}
    private static boolean canClick(AccessibilityNodeInfo n){return n.isVisibleToUser()&&n.isEnabled()&&n.isClickable();}
    private static boolean click(AccessibilityNodeInfo n){
        if(n==null||!n.isVisibleToUser()||!n.isEnabled())return false;
        if(canClick(n)) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        AccessibilityNodeInfo parent=n.getParent();
        for(int i=0;parent!=null&&i<2;i++){
            AccessibilityNodeInfo next=null;
            try{if(canClick(parent))return parent.performAction(AccessibilityNodeInfo.ACTION_CLICK); next=parent.getParent();}
            finally{parent.recycle();} parent=next;
        }
        if(parent!=null)parent.recycle(); return false;
    }
    private void scheduleFollowup(){if(!scheduled){scheduled=true;h.postDelayed(scanTask,500);}}
    private void scan(){
        if(prefs==null)return;
        boolean skipEnabled=prefs.getBoolean("skip",true), fullEnabled=prefs.getBoolean("fullscreen",true);
        if(!skipEnabled&&!fullEnabled){resetSession();return;}
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null){reportState("Interfaccia non disponibile");return;}
        if(!YT.contentEquals(root.getPackageName()==null?"":root.getPackageName())){root.recycle();resetSession();reportState("YouTube non in primo piano");return;}
        long now=SystemClock.elapsedRealtime();
        ArrayDeque<AccessibilityNodeInfo> q=new ArrayDeque<>(); List<AccessibilityNodeInfo> visited=new ArrayList<>();q.add(root);
        AccessibilityNodeInfo skip=null,enter=null; boolean ad=false,exit=false;
        try{
            while(!q.isEmpty()&&visited.size()<1000){
                AccessibilityNodeInfo n=q.removeFirst();visited.add(n);
                if(n.isVisibleToUser()){
                    if(adMarker(n))ad=true;
                    if(hasLabel(n,EXIT))exit=true;
                    if(hasLabel(n,ENTER))enter=n;
                    if(skipMarker(n)){ad=true;if(n.isEnabled())skip=n;}
                }
                for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)q.add(c);}
            }
            {
                if(exit && (manualExitAt<0 || now-manualExitAt>2000)){wantedFull=true;fullSeenAt=now;restorePending=false;}
                if(ad){lastAd=now;if(wantedFull)restorePending=true;}
                if(enter!=null&&!ad&&!restorePending){wantedFull=false;fullSeenAt=-1;}
                if(restorePending && lastAd>=0 && now-lastAd>4000){restorePending=false;wantedFull=false;}
            }
            boolean allowed=skipEnabled&&(!prefs.getBoolean("onlyFull",true)||wantedFull||exit);
            reportState("YouTube | "+(wantedFull||exit?"tutto schermo rilevato":"tutto schermo non rilevato")+" | "+(ad?"annuncio rilevato":"nessun annuncio")+" | "+(skip!=null?(allowed?"Salta disponibile":"Salta disponibile, ma non autorizzato"):"Salta non disponibile"));
            if(allowed&&skip!=null&&(lastSkip<0||now-lastSkip>850)){
                lastSkip=now;
                boolean accepted=click(skip);
                Diagnostics.add(this,accepted?"Comando Salta accettato":"Comando Salta rifiutato");
                if(accepted){Log.i("MDOSkip","Skip action accepted");scheduleFollowup();return;}
            }
            if(fullEnabled&&wantedFull&&restorePending&&!exit&&enter!=null&&(manualExitAt<0||now-manualExitAt>2000)&&(lastRestore<0||now-lastRestore>2500)&&click(enter)){
                lastRestore=now;restorePending=false;Diagnostics.add(this,"Ripristino tutto schermo accettato");Log.i("MDOSkip","Fullscreen restore accepted");scheduleFollowup();
            }
        }finally{for(AccessibilityNodeInfo n:visited)n.recycle();while(!q.isEmpty())q.removeFirst().recycle();}
    }
    private void reportState(String state){if(!state.equals(previousState)){previousState=state;Diagnostics.add(this,state);}}
    @Override public void onInterrupt(){h.removeCallbacks(scanTask);scheduled=false;resetSession();}
    @Override public void onDestroy(){h.removeCallbacksAndMessages(null);super.onDestroy();}
}
