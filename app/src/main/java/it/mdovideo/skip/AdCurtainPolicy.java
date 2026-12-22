package it.mdovideo.skip;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only verified player-ad evidence may cover the screen. Fail open on lost evidence. */
final class AdCurtainPolicy {
    private long first=-1,last=-1,shownAt=-1;
    private boolean visible,blocked;
    boolean update(boolean enabled,boolean foreground,boolean ad,long now){
        if(!enabled||!foreground){reset();return false;}
        if(ad){
            if(first<0)first=now;
            last=now;
            if(visible&&now-shownAt>=120000){visible=false;blocked=true;}
            if(!visible&&!blocked&&now-first>=200){visible=true;shownAt=now;}
        }else{
            first=-1;
            if(last<0||now-last>=550){visible=false;blocked=false;shownAt=-1;last=-1;}
        }
        return visible;
    }
    void reset(){first=-1;last=-1;shownAt=-1;visible=false;blocked=false;}
    // Search only inside the lower-right corner of the current player.
    static int searchLeft(int left,int right){return right-(right-left)*32/100;}
    static int searchTop(int top,int bottom){return bottom-(bottom-top)*35/100;}
    static boolean fresh(long seen,long now){return seen>=0&&now>=seen&&now-seen<1400;}
    static final class Timer {
        final int seconds;final boolean skip;
        Timer(int seconds,boolean skip){this.seconds=seconds;this.skip=skip;}
        String message(){
            if(seconds==0)return skip?"Attendo il tasto Salta…":"Il video riprenderà a breve";
            return skip?"Salta tra "+seconds+" s":"Annuncio · "+seconds+" s";
        }
    }
    private static final Pattern SKIP=Pattern.compile("^(?:salta(?: (?:l'annuncio|annuncio|annunci|la pubblicità))? (?:tra|fra|in)|skip(?: ad| ads)? in|(?:annuncio )?salta tra)\\s*(\\d{1,3})(?:\\s*(?:s|sec|secondi|seconds))?\\s*[.!]?$");
    private static final Pattern REMAIN=Pattern.compile("^(\\d{1,3})(?:\\s*(?:s|sec|secondi|seconds))?$");
    private static final Pattern CLOCK=Pattern.compile("^(\\d{1,2}):([0-5]\\d)$");
    static Timer parse(String id,String text){
        if(text==null)return null;
        text=text.trim().toLowerCase(java.util.Locale.ROOT).replace('’','\'');
        Matcher m=SKIP.matcher(text);
        if(m.matches())return bounded(Integer.parseInt(m.group(1)),true);
        // An unlabeled number outside a known ad timer is not a countdown.
        if(!"ad_duration_remaining".equals(id)&&!"ad_countdown".equals(id))return null;
        m=REMAIN.matcher(text);if(m.matches())return bounded(Integer.parseInt(m.group(1)),false);
        m=CLOCK.matcher(text);if(m.matches())return bounded(Integer.parseInt(m.group(1))*60+Integer.parseInt(m.group(2)),false);
        return null;
    }
    private static Timer bounded(int n,boolean skip){return n>=0&&n<=600?new Timer(n,skip):null;}
    static Timer prefer(Timer first,Timer next){return next!=null&&(first==null||next.skip&&!first.skip)?next:first;}
}
