package it.mdovideo.skip;

/** One observation per cluster of YouTube transitions. Never authorizes UI or audio actions. */
final class MediaWatch {
    static final long WINDOW=1200, GAP=16;
    private long start=-1;
    private int window=-1;
    private boolean fullDue;
    void reset(){start=-1;window=-1;fullDue=false;}
    boolean arm(int id,long at,long now){
        if(id<0||at<0||at>now||now-at>=WINDOW||start>=0)return false;
        start=at;window=id;fullDue=false;
        return true;
    }
    boolean watching(int id,long now){
        return start>=0&&id==window&&now>=start&&now-start<WINDOW;
    }
    boolean quick(int id,long now){
        if(!watching(id,now))return false;
        // Interleave with a full pass so sibling controls, OCR and fullscreen are serviced.
        fullDue=!fullDue;
        return fullDue;
    }
    String observe(int id,long now,boolean confirmed){
        if(start<0)return null;
        long age=now-start;
        if(id!=window||age<0){reset();return null;}
        if(!confirmed&&age<WINDOW)return null;
        reset();
        return age<WINDOW?"MediaSession · segnale player dopo "+age+" ms":
            "MediaSession · cambio senza conferma entro 1200 ms";
    }
}
