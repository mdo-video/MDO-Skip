package it.mdovideo.skip;
public final class FullscreenPolicyTest {
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    public static void main(String[] args){
        FullscreenPolicy p=new FullscreenPolicy();
        p.observe(true,false,true,true,0);
        check(!p.shouldRestore(),"normal video must stay normal");
        p.observe(true,true,false,false,100);
        p.observe(true,false,true,false,200);
        check(p.shouldRestore(),"pause or shrink without ad restores");
        p.observe(true,false,true,true,1200);
        check(p.shouldRestore(),"ad restores");
        p.observe(true,false,true,false,3500);
        check(p.shouldRestore(),"ad ending preserves retry");
        p.observe(true,true,false,false,4000);
        check(!p.shouldRestore()&&p.wanted(),"confirmed fullscreen clears pending");
        p.suspend();
        check(p.wanted()&&!p.shouldRestore(),"home keeps intent but no actions");
        p.observe(true,false,true,false,600000);
        check(p.shouldRestore(),"return from home restores even after a long time");
        for(int i=0;i<4;i++)p.attempt();
        check(!p.shouldRestore()&&p.wanted(),"bounded attempts preserve intent");
        p.observe(true,false,false,false,601000);
        check(!p.shouldRestore(),"hidden controls cannot be tapped");
        p.observe(true,false,true,false,602500);
        check(p.shouldRestore(),"reappearing control rearms attempts");
        p.manualExit(603000);
        p.observe(true,true,false,true,603100);
        p.observe(true,false,true,true,603200);
        check(!p.wanted()&&!p.shouldRestore(),"explicit exit overrides");
        p.suspend();
        p.observe(true,false,true,false,604000);
        check(!p.shouldRestore(),"manual exit survives home");
        p.manualEnter();
        p.observe(true,false,true,false,605000);
        check(p.shouldRestore(),"explicit enter rearms");
        p.observe(false,false,true,true,606000);
        check(!p.wanted()&&!p.shouldRestore(),"disabled protection");
        System.out.println("FullscreenPolicyTest OK");
    }
}
