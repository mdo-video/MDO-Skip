package it.mdovideo.skip;

/** Only observations from fresh YouTube scans. Hidden controls are not proof of playback. */
final class PostAdWindow {
    static final long DELAY_MS=10_000L;
    private final long end;
    private String previous="";
    PostAdWindow(long end){this.end=end;}
    String observe(long now,boolean playing,boolean paused,boolean full,boolean small){
        long elapsed=now-end;
        if(elapsed<0||elapsed>=DELAY_MS)return null;
        String playback=playing==paused?"non confermata":playing?"attiva":"in pausa";
        String layout=full?"fullscreen":small?"ridotto":"indeterminato";
        String state=playback+" · player "+layout;
        if(state.equals(previous))return null;
        previous=state;
        return "Dopo spot · +"+elapsed+" ms · riproduzione "+state;
    }
}
