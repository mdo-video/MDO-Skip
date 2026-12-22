package it.mdovideo.skip;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only verified player-ad evidence may cover the screen. Fail open on lost evidence. */
final class AdCurtainPolicy {
    private long last=-1,shownAt=-1;
    private boolean visible,blocked;
    // Do not anticipate from a feed card, a resize or a generic buffering event.
    static boolean immediate(String id,boolean inPlayer,boolean badgeOrTimer){
        return id.equals("ad_countdown")||id.equals("ad_duration_remaining")
            ||id.equals("ad_progress")||id.equals("ad_progress_bar")||inPlayer&&badgeOrTimer;
    }
    static int extent(int size,float density,boolean textOnly,int limit){
        int target=textOnly?size+Math.round(4*density):Math.round(size*.86f);
        return Math.max(1,Math.min(target,Math.round(limit*density)));
    }
    static int transmission(boolean searching,boolean neutral){
        return searching?7:neutral?48:255;
    }
    // A warning only accelerates observation. Never cover the remaining video on a positive count.
    private static final Pattern WARNING=Pattern.compile("^(?:annunci(?:o)? (?:tra|fra)|pubblicità (?:tra|fra)|ads? in|ad starts in) ([0-5])(?: ?(?:s|sec|secondi|secondo|seconds|second))?[.!…]?$");
    static int warning(String text){
        if(text==null||text.length()<7||text.length()>40)return -1;
        Matcher m=WARNING.matcher(text);
        return m.matches()?Integer.parseInt(m.group(1)):-1;
    }
    boolean update(boolean enabled,boolean foreground,boolean ad,long now){
        if(!enabled||!foreground){reset();return false;}
        if(ad){
            last=now;
            if(visible&&now-shownAt>=120000){visible=false;blocked=true;}
            if(!visible&&!blocked){visible=true;shownAt=now;}
        }else{
            if(last<0||now-last>=550){visible=false;blocked=false;shownAt=-1;last=-1;}
        }
        return visible;
    }
    void reset(){last=-1;shownAt=-1;visible=false;blocked=false;}
    // Search only inside the lower-right corner of the current player.
    static int searchLeft(int left,int right){return right-(right-left)*19/100;}
    static int searchTop(int top,int bottom){return bottom-(bottom-top)*26/100;}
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
