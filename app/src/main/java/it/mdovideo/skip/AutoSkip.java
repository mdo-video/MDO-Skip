package it.mdovideo.skip;

import java.util.regex.Pattern;

/** Only the control, ad evidence and time enter this decision. No screen mode. */
final class AutoSkip {
    private static final Pattern SHORT = Pattern.compile(
        "(?:salta|skip|ignora)[\\p{P}\\p{S}\\s\\uFE0F]*(?:(?:pulsante|button)[\\p{P}\\p{S}\\s]*)?");
    private static final Pattern FULL = Pattern.compile(
        "(?:salta|skip|ignora)\\s+(?:(?:l['’]|gli |la |le |questo |questa |this )?(?:annunci|annuncio|pubblicità|pubblicita|inserzione|inserzioni|ad|ads|advertisement|advertisements))"+
        "[\\p{P}\\p{S}\\s\\uFE0F]*(?:(?:pulsante|button)[\\p{P}\\p{S}\\s]*)?");
    static boolean shortLabel(String t){return t.length()>=4&&t.length()<48&&SHORT.matcher(t).matches();}
    static boolean fullLabel(String t){return t.length()>=7&&t.length()<80&&FULL.matcher(t).matches();}
    static boolean adId(String id){
        return id.contains("skip") && id.matches("(?:[a-z0-9]+_)*(?:skip_ads?|ads?_skip)(?:_[a-z0-9]+)*");
    }
    static int rank(boolean explicit,boolean named,boolean action,boolean playerEvidence,
                    boolean shortButton,boolean enabled,boolean countdown){
        if(!enabled||countdown)return 0;
        if(!explicit&&!playerEvidence&&!shortButton)return 0;
        return (explicit?100:60)+(named?20:0)+(action?15:0);
    }
    enum Step { WAIT, CLICK, TAP }
    private long issued=-1,missing=-1;
    private long staleAt=-1;
    void stale(long now){staleAt=now;}
    boolean recentStale(long now){return staleAt>=0&&now>=staleAt&&now-staleAt<2200;}
    private int attempts;
    private boolean accepted;
    void reset(){staleAt=issued=missing=-1;attempts=0;accepted=false;}
    boolean needsVision(){return attempts>=2;}
    boolean confirming(){return issued>=0;}
    boolean absent(long now){
        if(issued<0)return false;
        if(missing<0)missing=now;
        if(now-missing<500)return false;
        reset();return true;
    }
    Step next(long now,boolean busy,boolean safeTap){
        missing=-1;
        if(busy||!SkipPriority.retry(issued<0?-1:now-issued,attempts))return Step.WAIT;
        return accepted&&safeTap?Step.TAP:Step.CLICK;
    }
    void sent(long now,boolean nativeAccepted){
        issued=now;missing=-1;accepted=nativeAccepted;
        attempts=Math.min(attempts+1,3);
    }
}
