package it.mdovideo.skip;
public final class FullscreenPolicyTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    public static void main(String[] args){
        FullscreenPolicy p=new FullscreenPolicy();
        p.observe(true,false,true,true,0);check(!p.shouldRestore(),"unknown small stays small");
        p.manualEnter();p.observe(true,true,false,false,100);
        p.observe(true,false,true,false,200);check(p.shouldRestore(),"unexplained shrink including Silent restores");
        p.observe(true,false,true,false,900000);check(p.shouldRestore(),"intent never expires");
        for(int i=0;i<4;i++)p.attempt();
        check(!p.shouldRestore(),"bounded retries");
        p.observe(true,false,true,false,900100);p.observe(true,false,true,false,916000);
        check(p.shouldRestore(),"retry after cooldown");
        p.suspend();check(p.wanted()&&!p.shouldRestore(),"screen off saves choice");
        p.observe(true,false,false,false,2000000);check(!p.shouldRestore(),"wait for controls");
        p.observe(true,false,true,false,3000000);check(p.shouldRestore(),"unlock after long wait restores");
        p.manualExit(3000100);p.observe(true,true,false,true,3000200);
        p.observe(true,false,true,true,3000300);check(!p.wanted()&&!p.shouldRestore(),"manual exit wins even in ad");
        p.suspend();p.observe(true,false,true,false,4000000);check(!p.shouldRestore(),"small survives lock");
        p.load("normal");p.observe(true,true,false,false,4001000);check(!p.wanted(),"stored normal not overwritten automatically");
        p.manualEnter();p.observe(true,false,true,false,4002000);check(p.shouldRestore(),"new user choice");
        p.load("full");p.observe(true,false,true,false,5000000);check(p.shouldRestore(),"service restart restores saved full");
        p.observe(true,true,false,false,5001000);check(!p.shouldRestore()&&p.wanted(),"full confirmed");
        p.observe(false,false,true,false,5002000);check(!p.wanted(),"disable clears choice");
        p.load("full");
        p.observe(true,false,false,true,6000000);p.adSeen(6000000);
        check(p.pending()&&!p.shouldRestore(),"hidden controls retain restore request");
        check(!p.shouldReveal(true,true,6000000),"never reveal on ad creative");
        check(p.shouldReveal(true,false,6004000),"reveal known small player after ad");
        check(!p.shouldReveal(false,false,6004000),"no player geometry, no reveal");
        p.observe(true,false,true,false,6005000);check(p.shouldRestore(),"controls reappear, restore");
        check(!FullscreenPolicy.manualExitEvent(true,true,false,true),"own click never overwrites preference");
        check(!FullscreenPolicy.manualExitEvent(false,false,false,false),"ambiguous transition preserves preference");
        check(FullscreenPolicy.manualExitEvent(true,false,true,false),"manual exit from known full");
        p.manualExit(6006000);check(!p.shouldReveal(true,false,6007000),"manual small stays small");
        p.load("full");
        p.screenOff(true,true);check(p.wanted()&&p.pending()&&p.resumePending(),"screen off saves full and playing");
        p.suspend();p.observe(true,false,false,false,9000000);check(p.pending()&&p.resumePending(),"late return retains state");
        p.observe(true,false,true,false,10000000);check(p.shouldRestore()&&!p.shouldResume(false,true,false),"restore before resume");
        p.observe(true,true,false,false,10001000);check(p.shouldResume(true,true,false),"resume only confirmed full and paused");
        check(!p.shouldResume(true,true,true),"never auto resume ad");
        p.playPause(10002000);check(!p.resumePending(),"manual playback action cancels auto resume");
        p.screenOff(false,true);check(!p.resumePending(),"manual pause preserved at lock");
        p.screenOff(true,false);check(!p.resumePending(),"resume preference disabled");
        p.screenOff(true,true);p.manualExit(10003000);check(!p.resumePending()&&!p.wanted(),"manual exit cancels resume and full");
        check(FullscreenPolicy.fullGeometry(2560,1440,2560,1600),"Pad 5 letterboxed fullscreen");
        check(!FullscreenPolicy.fullGeometry(1500,850,2560,1600),"Pad 5 small player");
        check(FullscreenPolicy.userToggle(-1,false,true,true,false,true,false,true)==-1,"pre-click exit beats changed post-click state");
        check(FullscreenPolicy.userToggle(1,true,false,false,true,false,true,false)==1,"pre-click enter beats changed post-click state");
        check(FullscreenPolicy.userToggle(0,true,false,true,false,true,false,true)==-1,"observed full beats flipped label");
        check(FullscreenPolicy.userToggle(0,false,true,false,true,false,true,false)==1,"observed normal beats flipped label");
        check(FullscreenPolicy.userToggle(0,false,false,false,false,true,false,true)==-1,"source already shows enter after exit");
        p.load("full");p.manualExit(11000000);p.adSeen(11000100);p.observe(true,false,true,true,11000200);
        check(!p.shouldRestore(),"manual exit during ad cannot rearm");
        System.out.println("FullscreenPolicyTest OK");
    }
}
