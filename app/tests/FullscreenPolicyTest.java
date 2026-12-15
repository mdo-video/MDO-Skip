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
        System.out.println("FullscreenPolicyTest OK");
    }
}
