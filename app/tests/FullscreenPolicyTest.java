package it.mdovideo.skip;
public final class FullscreenPolicyTest {
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    public static void main(String[] args){
        FullscreenPolicy p=new FullscreenPolicy();
        p.observe(true,false,true,true,0);
        check(!p.shouldRestore(),"normal video must stay normal");
        p.observe(true,true,false,false,100);
        p.observe(true,false,true,false,200);
        p.observe(true,false,true,true,1200);
        check(p.shouldRestore(),"ad after fullscreen loss must restore");
        p.observe(true,false,true,false,3500);
        check(p.shouldRestore(),"skip/ad ending must preserve retry");
        p.observe(true,true,false,false,4000);
        check(!p.shouldRestore()&&p.wanted(),"confirmed fullscreen clears pending");
        p.observe(true,true,false,true,4100);
        p.observe(true,false,true,true,4200);
        check(p.shouldRestore(),"second ad must restore");
        p.manualExit(4300);
        p.observe(true,true,false,true,4400);
        p.observe(true,false,true,true,4500);
        check(!p.shouldRestore(),"manual exit must cancel restoration");
        p.manualEnter();
        p.observe(true,false,true,true,5000);
        p.observe(true,false,true,false,18001);
        check(!p.shouldRestore(),"bounded retries");
        p.manualEnter();
        p.observe(true,false,true,false,19000);
        p.observe(true,false,true,false,24000);
        check(!p.wanted(),"normal playback without ad clears session");
        p.manualEnter();p.adSeen(25000);
        check(p.shouldRestore(),"OCR skip can mark ad transition");
        p.observe(false,false,true,true,26000);
        check(!p.shouldRestore(),"disabled protection");
        System.out.println("FullscreenPolicyTest OK");
    }
}
