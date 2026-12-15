package it.mdovideo.skip;
public final class FullscreenPolicyTest {
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    public static void main(String[] args){
        FullscreenPolicy p=new FullscreenPolicy();
        p.observe(true,false,true,true,0);
        check(!p.shouldRestore(),"normal video stays normal");
        p.observe(true,true,false,false,100);
        p.observe(true,false,true,false,200);
        check(!p.shouldRestore(),"unknown shrink never triggers immediately");
        p.observe(true,false,true,false,1500);
        check(!p.wanted(),"unknown shrink respects user");
        p.manualEnter();p.observe(true,true,false,false,2000);
        p.playPause(2100);p.observe(true,false,true,false,2200);
        check(p.shouldRestore(),"pause transition restores");
        p.manualExit(2300);p.observe(true,true,false,true,2400);
        p.observe(true,false,true,true,2500);
        check(!p.wanted()&&!p.shouldRestore(),"explicit exit overrides pause and ad");
        p.suspend();p.observe(true,false,true,false,600000);
        check(!p.shouldRestore(),"manual exit survives home");
        p.manualEnter();p.observe(true,true,false,false,601000);
        p.suspend();check(p.wanted()&&!p.shouldRestore(),"home keeps intent but no actions");
        p.observe(true,false,true,false,900000);
        check(p.shouldRestore(),"return from home restores");
        for(int i=0;i<4;i++)p.attempt();
        check(!p.shouldRestore(),"bounded retries");
        p.observe(true,true,false,false,901000);
        p.observe(true,false,true,true,902000);
        check(p.shouldRestore(),"ad restores");
        p.observe(true,false,true,false,904000);
        check(p.shouldRestore(),"ad ending preserves retry");
        p.manualExit(904100);
        p.observe(true,true,false,false,904200);
        check(!p.wanted(),"stale fullscreen after exit ignored");
        p.observe(true,false,true,false,904300);
        p.observe(true,true,false,false,905000);
        check(p.wanted(),"new fullscreen after normal confirmed");
        p.observe(false,false,true,true,906000);
        check(!p.wanted(),"disabled protection");
        p.manualEnter();p.observe(true,true,false,false,910000);
        p.suspend();check(p.wanted()&&!p.shouldRestore(),"screen off saves fullscreen without actions");
        p.observe(true,false,false,false,2000000);
        check(!p.shouldRestore(),"unlock before player controls must not click");
        p.observe(true,false,false,false,2015000);
        p.observe(true,false,true,false,2020000);
        check(p.shouldRestore(),"delayed player controls after unlocking restore fullscreen");
        p.manualExit(2020100);p.suspend();
        p.observe(true,false,true,false,3000000);
        check(!p.wanted()&&!p.shouldRestore(),"manual small screen preserved across lock");
        p.manualEnter();p.observe(true,true,false,false,3001000);p.suspend();
        p.observe(true,true,false,false,4000000);
        check(!p.shouldRestore(),"already fullscreen after unlock does not tap");
        p.observe(true,false,true,false,4002000);
        check(p.shouldRestore(),"delayed shrink after unlocking restores");
        p.manualExit(4002100);p.observe(true,false,true,false,4002200);
        check(!p.shouldRestore(),"manual exit immediately after unlock wins");
        System.out.println("FullscreenPolicyTest OK");
    }
}
