package it.mdovideo.skip;
public final class TabletAdTest {
    static void ok(boolean b,String m){if(!b)throw new AssertionError(m);}
    public static void main(String[] args){
        // Photo normalized to the illuminated screen. Badge on right, label on left.
        ok(TabletAd.sponsor("sponsorizzato")&&TabletAd.heading(1200,750,802,48),"ad column");
        ok(TabletAd.inVideo(802,48,761,374,65,33),"button from photo");
        ok(TabletAd.inVideo(1604,96,1522,748,130,66),"different density");
        ok(!TabletAd.inVideo(802,48,1070,170,160,40),"download button");
        ok(!TabletAd.inVideo(802,48,719,591,92,28),"below video");
        ok(!TabletAd.heading(750,1200,511,60),"portrait");
        ok(TabletAd.control("salta ▶|").equals("salta"),"icon");
        ok(TabletAd.control("salta >i").equals("salta"),"misread arrow");
        ok(TabletAd.control("salta tra 3").isEmpty()&&TabletAd.control("skip intro").isEmpty(),"wrong target");
        ok(TabletAd.control("scarica").isEmpty(),"CTA");
        ok(TabletAd.fromZoom(312,400,800)+605==761,"touch back to screen");
        System.out.println("TabletAdTest OK");
    }
}
