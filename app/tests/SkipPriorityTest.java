package it.mdovideo.skip;

public final class SkipPriorityTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args) {
        check(SkipPriority.countdown("salta tra 5","","skip_ad_button"),"Italian wait");
        check(SkipPriority.countdown("skip","skip ad in 2",""),"English wait");
        check(!SkipPriority.countdown("salta","pulsante","skip_ad_button"),"enabled");
        check(!SkipPriority.context(false,false,false,true,false,false,false),"feed only");
        check(SkipPriority.context(false,true,false,false,false,false,false),"detached after resize");
        check(SkipPriority.context(false,false,true,false,true,false,false),"late small overlay");
        check(SkipPriority.context(false,false,false,false,false,false,true),"tiny player");
        check(SkipPriority.retry(-1,0)&&!SkipPriority.retry(100,1)&&SkipPriority.retry(300,1),"retry accepted click");
        check(SkipPriority.retry(1050,2)&&!SkipPriority.retry(500,2),"OCR gap");
        FullscreenPolicy f=new FullscreenPolicy();
        f.manualEnter();
        f.observe(true,false,true,true,100);
        check(f.shouldRestore() && SkipPriority.holdPlayer(true,false,true,true,false,-1),"ad shrinks player");
        check(SkipPriority.holdPlayer(true,false,false,true,false,-1),"missing frame");
        check(SkipPriority.holdPlayer(true,true,false,false,false,-1),"skip wins");
        check(SkipPriority.holdPlayer(true,false,false,false,true,-1),"disabled control");
        check(SkipPriority.holdPlayer(true,false,false,false,false,200),"post tap");
        check(!SkipPriority.holdPlayer(true,false,false,false,false,800)&&f.shouldRestore(),"restore after ad");
        f.manualExit(2000); f.observe(true,false,true,true,2100);
        check(!f.shouldRestore(),"manual exit");
        System.out.println("SkipPriorityTest OK");
    }
}
