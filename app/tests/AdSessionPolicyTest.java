package it.mdovideo.skip;
public final class AdSessionPolicyTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    public static void main(String[] args){
        AdSessionPolicy p=new AdSessionPolicy();
        check(!p.update(false,true,false,0),"generic label cannot start session");
        check(p.update(true,true,false,1000),"native ad starts session");
        check(p.update(false,false,false,2000),"one missing scan is not an end");
        check(p.update(false,true,false,6000),"bridge the reported missing marker gap");
        p.action(6500);
        check(p.update(false,true,false,6600),"click request is not confirmation");
        check(p.update(true,true,false,7600),"still ad after click");
        check(p.update(false,false,true,7700),"wait for clear playback");
        check(p.update(false,false,true,8800),"new ad evidence after click requires longer clear playback");
        check(!p.update(false,false,true,10300),"confirmed clear playback ends naturally");
        check(p.update(true,true,false,11000),"new ad");
        p.action(12000);
        check(p.update(false,false,true,12200),"post-skip clear debounce");
        check(!p.update(false,false,true,13201),"post-skip clear playback ends");
        check(p.update(true,true,false,15000),"new ad");
        check(p.update(false,true,false,22000),"survive old seven second cutoff");
        p.visualEvidence(23000);
        check(p.update(false,true,false,30000),"OCR renews established session");
        check(!p.update(false,true,false,38000),"bounded fail-open despite ambiguous labels");
        p.update(true,true,false,39000);p.reset();
        check(!p.update(false,true,false,39001),"leaving app resets");
        System.out.println("AdSessionPolicyTest OK");
    }
}
