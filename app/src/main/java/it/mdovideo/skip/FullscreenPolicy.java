package it.mdovideo.skip;

/** Explicit user intent wins over automatic restoration. */
final class FullscreenPolicy {
    private static final int MAX_ATTEMPTS=4;
    private static final long CONTEXT_MS=12000, UNKNOWN_GRACE=1000, RETURN_WAIT_MS=30000;
    private boolean wanted,pending,manualBlock,away,normalVisible,normalConfirmed;
    private int attempts;
    private long protectedUntil=-1,normalSince=-1,hiddenSince=-1,returnUntil=-1;
    boolean wanted(){return wanted;}
    boolean pending(){return pending;}
    boolean shouldRestore(){return wanted&&pending&&!manualBlock&&!away&&normalVisible&&attempts<MAX_ATTEMPTS;}
    void reset(){wanted=false;pending=false;manualBlock=false;away=false;normalVisible=false;normalConfirmed=false;attempts=0;protectedUntil=-1;normalSince=-1;hiddenSince=-1;returnUntil=-1;}
    void manualExit(long now){reset();manualBlock=true;}
    void manualEnter(){reset();wanted=true;}
    void suspend(){away=true;normalVisible=false;hiddenSince=-1;normalSince=-1;returnUntil=-1;attempts=0;}
    void attempt(){if(shouldRestore())attempts++;}
    void adSeen(long now){if(wanted&&!manualBlock)protectedUntil=now+CONTEXT_MS;}
    void playPause(long now){adSeen(now);}
    void observe(boolean enabled,boolean full,boolean normal,boolean ad,long now){
        if(!enabled){reset();return;}
        if(away){away=false;attempts=0;normalVisible=false;hiddenSince=-1;if(wanted&&!manualBlock){protectedUntil=now+CONTEXT_MS;returnUntil=now+RETURN_WAIT_MS;}}
        if(manualBlock){
            if(normal&&!full){normalConfirmed=true;return;}
            if(full&&!normal&&normalConfirmed){manualEnter();}
            else return;
        }
        if(full&&!normal){
            wanted=true;pending=false;attempts=0;normalVisible=false;hiddenSince=-1;normalSince=-1;
            if(ad)adSeen(now);
            if(returnUntil>=now){protectedUntil=now+CONTEXT_MS;returnUntil=-1;}
            return;
        }
        if(!wanted)return;
        if(ad)adSeen(now);
        if(!normal||full){
            if(normalVisible||hiddenSince<0)hiddenSince=now;
            normalVisible=false;
            return;
        }
        if(!normalVisible&&hiddenSince>=0&&now-hiddenSince>=1200)attempts=0;
        normalVisible=true;hiddenSince=-1;
        if(normalSince<0)normalSince=now;
        if(returnUntil>=now){protectedUntil=now+CONTEXT_MS;returnUntil=-1;}
        if(protectedUntil>=now){pending=true;return;}
        pending=false;
        if(now-normalSince>=UNKNOWN_GRACE)manualExit(now);
    }
}
