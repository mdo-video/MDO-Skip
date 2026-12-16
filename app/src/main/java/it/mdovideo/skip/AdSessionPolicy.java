package it.mdovideo.skip;

/** Bridge short gaps in native ad markers, with a bounded fail-open interval.
 * Generic feed labels never start a session. A click request is not proof of end. */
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
        if(ambiguous||!normalPlayback)clearSince=-1;
        else if(clearSince<0)clearSince=now;
        boolean afterAction=lastAction>=0&&lastAction>=lastConfirmed-1000;
        // A confirmed player and clear playback after an attempted skip may end
        // the curtain sooner; otherwise bridge transient missing nodes for up to 15s.
        if((afterAction&&clearSince>=0&&now-clearSince>=1000)||
           (!afterAction&&clearSince>=0&&now-clearSince>=2500)||
           now-lastConfirmed>=15000){
            reset();return false;
        }
        return true;
    }
}
