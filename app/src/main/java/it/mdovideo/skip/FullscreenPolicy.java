package it.mdovideo.skip;

/** Remembers a confirmed or requested fullscreen session across an ad transition. */
final class FullscreenPolicy {
    private static final long TRANSITION_GRACE=4500, RESTORE_TIMEOUT=12000;
    private boolean wanted,pending,manualBlock;
    private long normalSince=-1,lastAd=-1,manualAt=-1;
    boolean wanted(){return wanted;}
    boolean pending(){return pending;}
    boolean shouldRestore(){return wanted&&pending&&!manualBlock;}
    void reset(){wanted=false;pending=false;manualBlock=false;normalSince=-1;lastAd=-1;manualAt=-1;}
    void manualExit(long now){reset();manualBlock=true;manualAt=now;}
    void manualEnter(){reset();wanted=true;}
    void adSeen(long now){if(wanted&&!manualBlock){lastAd=now;pending=true;}}
    void observe(boolean enabled,boolean full,boolean normal,boolean ad,long now){
        if(!enabled){reset();return;}
        if(manualBlock){
            if(normal&&!full){manualBlock=false;manualAt=-1;}
            else if(full&&now-manualAt>=2500&&!ad){manualBlock=false;manualAt=-1;}
            else return;
        }
        if(full){
            wanted=true;pending=false;normalSince=-1;lastAd=-1;
            if(ad)adSeen(now);
            return;
        }
        if(!wanted)return;
        if(ad)adSeen(now);
        if(pending&&lastAd>=0&&now-lastAd>RESTORE_TIMEOUT){reset();return;}
        if(normal){
            if(normalSince<0)normalSince=now;
            if(!pending&&now-normalSince>=TRANSITION_GRACE)reset();
        }else normalSince=-1;
    }
}
