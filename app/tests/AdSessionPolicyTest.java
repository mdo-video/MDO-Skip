package it.mdovideo.skip;
public final class AdSessionPolicyTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    public static void main(String[] args){
        AdSessionPolicy p=new AdSessionPolicy();
        check(!p.update(false,true,false,0),"generic label cannot start session");
        check(p.update(true,true,false,1000),"native ad starts session");
        check(p.update(false,false,false,2000),"one missing scan is not an end");
        check(p.update(false,true,false,6000),"bridge missing marker gap before skip");
        p.action(6500);
        check(p.update(true,true,false,6600),"ad still visible after click");
        check(p.update(false,false,false,6700),"debounce even with controls hidden");
        check(p.update(false,false,false,7200),"short loss");
        check(!p.update(false,false,false,7350),"video revealed without play controls");
        check(p.update(true,true,false,8000),"another ad starts");
        p.action(8200);
        check(p.update(false,false,false,8300),"brief transition");
        check(p.update(true,true,false,8600),"second ad appears, keep curtain");
        check(p.update(true,true,false,15000),"positive markers keep curtain");
        check(p.update(false,true,false,16000),"ambiguous post skip");
        check(!p.update(false,true,false,17500),"post-skip bounded fail open");
        check(p.update(true,true,false,20000),"natural ending");
        check(p.update(false,false,true,20100),"natural debounce");
        check(!p.update(false,false,true,21900),"natural playback without visible controls");
        check(p.update(true,true,false,23000),"new ad");
        check(p.update(false,true,false,30000),"old seven second cutoff avoided before skip");
        p.visualEvidence(31000);
        check(p.update(false,true,false,40000),"OCR renews established session");
        check(!p.update(false,true,false,46000),"bounded fail-open before skip");
        p.update(true,true,false,47000);p.reset();
        check(!p.update(false,true,false,47001),"leaving app resets");
        System.out.println("AdSessionPolicyTest OK");
    }
}
