package it.mdovideo.skip;
public final class AdCurtainPolicyTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        AdCurtainPolicy p=new AdCurtainPolicy();
        check(!p.update(true,true,true,0));check(p.update(true,true,true,250));
        check(p.update(true,true,false,400));check(!p.update(true,true,false,850));
        check(!p.update(true,true,true,1000));check(p.update(true,true,true,1300));
        check(!p.update(true,false,true,1301));
        check(!p.update(true,true,true,2000));check(p.update(true,true,true,2250));
        check(!p.update(true,true,true,122250));check(!p.update(true,true,true,123000));
        check(!p.update(false,true,true,123001));
        check(AdCurtainPolicy.parse("","Salta tra 5 secondi").skip);
        check(AdCurtainPolicy.parse("","Skip in 3").seconds==3);
        check(AdCurtainPolicy.parse("ad_duration_remaining","0:15").seconds==15);
        check(AdCurtainPolicy.parse("ad_countdown","5").seconds==5);
        check(AdCurtainPolicy.parse("","5")==null);
        check(AdCurtainPolicy.parse("","Annuncio 1 di 2")==null);
        check(AdCurtainPolicy.parse("","Salta intro")==null);
        check(AdCurtainPolicy.parse("","Skip in 999")==null);
        System.out.println("Ad curtain policy OK");
    }
}
