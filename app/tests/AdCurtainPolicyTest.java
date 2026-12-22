package it.mdovideo.skip;
public final class AdCurtainPolicyTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        AdCurtainPolicy p=new AdCurtainPolicy();
        check(p.update(true,true,true,0));check(p.update(true,true,true,250));
        check(p.update(true,true,false,400));check(!p.update(true,true,false,850));
        check(p.update(true,true,true,1000));check(p.update(true,true,true,1300));
        check(!p.update(true,false,true,1301));
        check(p.update(true,true,true,2000));check(p.update(true,true,true,2250));
        check(p.update(true,true,true,121999));check(!p.update(true,true,true,122000));check(!p.update(true,true,true,123000));
        check(!p.update(false,true,true,123001));
        check(AdCurtainPolicy.parse("","Salta tra 5 secondi").skip);
        check(AdCurtainPolicy.parse("","Skip in 3").seconds==3);
        check(AdCurtainPolicy.parse("ad_duration_remaining","0:15").seconds==15);
        check(AdCurtainPolicy.parse("ad_countdown","5").seconds==5);
        check(AdCurtainPolicy.parse("","5")==null);
        check(AdCurtainPolicy.parse("","Annuncio 1 di 2")==null);
        check(AdCurtainPolicy.parse("","Salta intro")==null);
        check(AdCurtainPolicy.parse("","Skip in 999")==null);
        check(AdCurtainPolicy.searchLeft(0,1600)==1296);
        check(AdCurtainPolicy.searchTop(64,964)==730);
        check(AdCurtainPolicy.searchLeft(100,1100)==910);
        check(AdCurtainPolicy.searchTop(200,800)==644);
        check(AdCurtainPolicy.fresh(100,900)&&!AdCurtainPolicy.fresh(100,1500));
        check(!AdCurtainPolicy.fresh(-1,5));
        p.reset();
        check(!p.update(true,true,false,0)&&!p.update(true,true,false,1500));
        check(p.update(true,true,true,1600)&&p.update(true,true,true,1850));
        check(!p.update(false,true,true,1851));
        check(AdCurtainPolicy.searchLeft(0,2560)==2074);
        check(AdCurtainPolicy.searchTop(0,1600)==1184);
        check(AdCurtainPolicy.searchLeft(0,1580)<1450&&AdCurtainPolicy.searchTop(64,953)<768);
        check(AdCurtainPolicy.immediate("ad_progress_bar",false,false));
        check(AdCurtainPolicy.immediate("ad_countdown",false,false));
        check(AdCurtainPolicy.immediate("ad_badge",true,true));
        check(!AdCurtainPolicy.immediate("ad_badge",false,true));
        check(!AdCurtainPolicy.immediate("player_view",true,false));
        check(!AdCurtainPolicy.immediate("buffering",true,false));
        p.reset();
        check(p.update(true,true,true,10));
        check(p.update(true,true,false,559));
        check(!p.update(true,true,false,560));
        check(p.update(true,true,true,561));
        check(!p.update(true,false,true,562));
        System.out.println("Ad curtain policy OK");
    }
}
