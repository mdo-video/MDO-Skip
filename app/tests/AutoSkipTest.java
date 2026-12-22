package it.mdovideo.skip;
public final class AutoSkipTest {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        check(AutoSkip.adId("video_ad_skip_button")&&AutoSkip.adId("skip_ad_text"),"player ids");
        check(!AutoSkip.adId("skip_next_button"),"playlist");
        check(AutoSkip.shortLabel("salta ›")&&AutoSkip.fullLabel("salta l’annuncio, pulsante"),"Italian");
        check(AutoSkip.fullLabel("skip this ad")&&AutoSkip.shortLabel("skip, button"),"English");
        check(!AutoSkip.shortLabel("salta tra 5")&&!AutoSkip.fullLabel("salta annuncio tra 3"),"timer");
        check(!AutoSkip.shortLabel("salta introduzione")&&!AutoSkip.fullLabel("skip intro"),"intro");
        check(AutoSkip.rank(false,true,true,false,true,true,false)>0,"detached compact button");
        check(AutoSkip.rank(false,true,false,false,false,true,false)==0,"plain feed label");
        check(AutoSkip.rank(true,true,true,true,true,false,false)==0,"disabled");
        check(AutoSkip.rank(true,true,true,true,true,true,true)==0,"countdown");
        AutoSkip a=new AutoSkip();
        check(a.next(0,true,true)==AutoSkip.Step.WAIT,"touch");
        check(a.next(1,false,true)==AutoSkip.Step.CLICK,"first click");
        a.sent(1,true);
        check(!a.absent(55),"frame gap");
        check(a.next(90,false,true)==AutoSkip.Step.WAIT,"avoid duplicates");
        check(a.next(320,false,true)==AutoSkip.Step.TAP,"fallback after shrink");
        check(a.next(321,false,false)==AutoSkip.Step.CLICK,"never tap large container");
        a.sent(330,false);
        check(a.needsVision(),"visual fallback");
        check(!a.absent(400)&&a.absent(910),"confirmed absence");
        check(a.next(920,false,true)==AutoSkip.Step.CLICK,"second spot");
        a.stale(930);
        check(a.recentStale(950)&&a.recentStale(1800)&&!a.recentStale(3200),"lost refresh enables two OCR frames");
        a.reset();
        check(!a.recentStale(990),"window change");
        System.out.println("AutoSkipTest OK");
    }
}
