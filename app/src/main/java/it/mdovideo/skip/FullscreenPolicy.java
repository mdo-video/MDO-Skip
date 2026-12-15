package it.mdovideo.skip;

/** Remembers fullscreen intent while the accessibility service is alive. */
final class FullscreenPolicy {
    private static final int MAX_ATTEMPTS=4;
    private boolean wanted,pending,manualBlock,away,normalVisible;
    private int attempts;
    private long manualAt=-1,hiddenSince=-1;
    boolean wanted(){return wanted;}
    boolean pending(){return pending;}
    boolean shouldRestore(){return wanted&&pending&&!manualBlock&&!away&&normalVisible&&attempts<MAX_ATTEMPTS;}
    void reset(){wanted=false;pending=false;manualBlock=false;away=false;normalVisible=false;attempts=0;manualAt=-1;hiddenSince=-1;}
    void manualExit(long now){reset();manualBlock=true;manualAt=now;}
    void manualEnter(){reset();wanted=true;}
    void suspend(){away=true;normalVisible=false;hiddenSince=-1;attempts=0;}
    void attempt(){if(shouldRestore())attempts++;}
    void adSeen(long now){if(wanted&&!manualBlock)pending=true;}
    void observe(boolean enabled,boolean full,boolean normal,boolean ad,long now){
        if(!enabled){reset();return;}
        if(away){away=false;attempts=0;normalVisible=false;hiddenSince=-1;}
        if(manualBlock){
            if(normal&&!full){manualBlock=false;manualAt=-1;}
            else if(full&&now-manualAt>=2500&&!ad){manualBlock=false;manualAt=-1;}
            else return;
        }
        if(full){
            wanted=true;pending=false;attempts=0;normalVisible=false;hiddenSince=-1;
            return;
        }
        if(!wanted)return;
        if(!normal){
            if(normalVisible||hiddenSince<0)hiddenSince=now;
            normalVisible=false;
            return;
        }
        if(!normalVisible&&hiddenSince>=0&&now-hiddenSince>=1200)attempts=0;
        normalVisible=true;hiddenSince=-1;
        pending=true;
    }
}
