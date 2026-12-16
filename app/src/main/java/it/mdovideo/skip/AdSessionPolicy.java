package it.mdovideo.skip;

/** Before a skip, bridge missing markers; after an accepted skip, prefer
 * showing the video as soon as the ad markers disappear. Never require
 * visible playback buttons, which YouTube hides during normal playback. */
final class AdSessionPolicy {
    private long lastConfirmed=-1,lastAction=-1,clearSince=-1;
    private boolean active;
    void reset(){lastConfirmed=-1;lastAction=-1;clearSince=-1;active=false;}
    boolean active(){return active;}
    void action(long now){if(active){lastAction=now;clearSince=-1;}}
    void visualEvidence(long now){if(active){lastConfirmed=now;clearSince=-1;}}
    boolean update(boolean confirmed,boolean ambiguous,boolean normalPlayback,long now){
        if(confirmed){
            if(!active){lastAction=-1;active=true;}
            lastConfirmed=now;clearSince=-1;return true;
        }
        if(!active)return false;
        if(ambiguous)clearSince=-1;
        else if(clearSince<0)clearSince=now;
        boolean afterAction=lastAction>=0;
        // A consecutive clear interval following skip is sufficient even with
        // all controls hidden. Fresh positive ad evidence resets that interval.
        if((afterAction&&clearSince>=0&&now-clearSince>=650)||
           (!afterAction&&normalPlayback&&clearSince>=0&&now-clearSince>=1800)||
           now-lastConfirmed>=(afterAction?2500:15000)){
            reset();return false;
        }
        return true;
    }
}
