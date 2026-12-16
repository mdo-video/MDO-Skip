package it.mdovideo.skip;

/** Desired mode is independent of observed mode and never expires. */
final class FullscreenPolicy {
    private static final int MAX_ATTEMPTS=4;
    private static final long RETRY_COOLDOWN=4000;
    private String mode="unknown";
    private boolean pending,away,normalVisible,normalConfirmed;
    private int attempts;
    private long stableFullSince=-1,manualNormalUntil=-1;
    private boolean manualNormalAwaitingObservation;
    private long retryAt=-1,hiddenSince=-1;
    private boolean resumePending;
    private int resumeAttempts;
    void screenOff(boolean wasPlaying,boolean autoResume){
        resumePending=wanted()&&wasPlaying&&autoResume;resumeAttempts=0;
        suspend();
    }
    boolean resumePending(){return wanted()&&resumePending;}
    boolean shouldResume(boolean full,boolean paused,boolean ad){return resumePending()&&!away&&full&&paused&&!ad&&resumeAttempts<2;}
    void resumeAttempt(){if(++resumeAttempts>=2)resumePending=false;}
    void playbackConfirmed(){resumePending=false;resumeAttempts=0;}
    void cancelResume(){resumePending=false;resumeAttempts=0;}
    static boolean fullGeometry(int w,int h,int sw,int sh){
        return sw>0&&sh>0&&w>=sw*0.88&&h>=sh*0.78;
    }
    boolean wanted(){return "full".equals(mode);}
    String mode(){return mode;}
    boolean pending(){return pending;}
    boolean shouldRestore(){return wanted()&&pending&&!away&&normalVisible&&attempts<MAX_ATTEMPTS;}
    void load(String saved){reset();if("full".equals(saved)||"normal".equals(saved))mode=saved;}
    void reset(){cancelResume();mode="unknown";pending=false;away=false;normalVisible=false;normalConfirmed=false;attempts=0;retryAt=-1;hiddenSince=-1;stableFullSince=-1;manualNormalUntil=-1;manualNormalAwaitingObservation=false;}
    void manualExit(long now){reset();mode="normal";manualNormalUntil=now+4000;manualNormalAwaitingObservation=true;}
    void manualEnter(){reset();mode="full";}
    void suspend(){stableFullSince=-1;away=true;if(wanted())pending=true;normalVisible=false;hiddenSince=-1;attempts=0;retryAt=-1;}
    void attempt(){if(shouldRestore())attempts++;}
    void adSeen(long now){if(wanted())pending=true;}
    boolean shouldReveal(boolean smallPlayer,boolean ad,long now){return wanted()&&!away&&smallPlayer&&!normalVisible&&!ad;}
    static boolean manualExitEvent(boolean fromFull,boolean exitLabel,boolean enterLabel,boolean automatic){return !automatic&&(fromFull||exitLabel&&!enterLabel);}
    /** Snapshot of the actual control before the event wins over post-click labels. */
    static int userToggle(int cachedAction,boolean fromFull,boolean fromNormal,boolean eventEnter,boolean eventExit,boolean sourceEnter,boolean sourceExit,boolean wanted){
        if(cachedAction!=0)return cachedAction;
        if(fromFull&&!fromNormal)return -1;
        if(fromNormal&&!fromFull)return 1;
        if(eventExit&&!eventEnter)return -1;
        if(eventEnter&&!eventExit)return 1;
        // The source is frequently already updated to the inverse action.
        if(sourceEnter&&!sourceExit)return -1;
        if(sourceExit&&!sourceEnter)return 1;
        return wanted?-1:1;
    }
    void playPause(long now){cancelResume();}
    void observe(boolean enabled,boolean full,boolean normal,boolean ad,long now){
        if(!enabled){reset();return;}
        if(away){away=false;attempts=0;retryAt=-1;normalVisible=false;}
        if("normal".equals(mode)){
            if(normal&&!full&&!ad){normalConfirmed=true;manualNormalAwaitingObservation=false;}
            // Recover a stale normal preference only after sustained actual fullscreen
            // outside ads, never during a manual exit that has not taken effect.
            if(!full||normal||ad||now<manualNormalUntil||manualNormalAwaitingObservation){
                stableFullSince=-1;return;
            }
            if(stableFullSince<0)stableFullSince=now;
            if(now-stableFullSince<2500)return;
            mode="full";stableFullSince=-1;normalConfirmed=false;
        }
        if(full&&!normal){
            if("unknown".equals(mode))mode="full";
            pending=false;attempts=0;retryAt=-1;normalVisible=false;hiddenSince=-1;
            return;
        }
        if(!wanted())return;
        if(!normal||full){
            if(normalVisible||hiddenSince<0)hiddenSince=now;
            normalVisible=false;
            return;
        }
        if(!normalVisible&&hiddenSince>=0&&now-hiddenSince>=1200){attempts=0;retryAt=-1;}
        normalVisible=true;hiddenSince=-1;pending=true;
        if(attempts>=MAX_ATTEMPTS){
            if(retryAt<0)retryAt=now+RETRY_COOLDOWN;
            else if(now>=retryAt){attempts=0;retryAt=-1;}
        }
    }
}
