package it.mdovideo.skip;

/** Pure decision policy. Only acts on positively identified player ads. */
final class AdAudioPolicy {
    enum Action { NONE, MUTE, RESTORE, RELEASE }
    private long firstAd=-1,lastAd=-1,mutedAt=-1;
    private boolean muted,blocked;
    Action update(boolean enabled,boolean foreground,boolean playerAd,int volume,long now){
        if(!enabled||!foreground){
            boolean restore=muted;reset();return restore?Action.RESTORE:Action.NONE;
        }
        if(muted&&volume>0){
            muted=false;blocked=true;mutedAt=-1;return Action.RELEASE;
        }
        if(playerAd){
            if(firstAd<0)firstAd=now;
            lastAd=now;
            if(muted&&now-mutedAt>=120000){
                muted=false;blocked=true;return Action.RESTORE;
            }
            if(!muted&&!blocked&&volume>0&&now-firstAd>=250){
                muted=true;mutedAt=now;return Action.MUTE;
            }
        }else{
            firstAd=-1;
            if(lastAd>=0&&now-lastAd>=750){
                boolean restore=muted;reset();return restore?Action.RESTORE:Action.NONE;
            }
        }
        return Action.NONE;
    }
    void muteFailed(){muted=false;blocked=true;mutedAt=-1;}
    void reset(){firstAd=-1;lastAd=-1;mutedAt=-1;muted=false;blocked=false;}
}
