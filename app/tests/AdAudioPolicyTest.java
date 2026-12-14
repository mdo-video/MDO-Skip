package it.mdovideo.skip;
public class AdAudioPolicyTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        AdAudioPolicy p=new AdAudioPolicy();
        check(p.update(true,true,true,6,0)==AdAudioPolicy.Action.NONE);
        check(p.update(true,true,true,6,450)==AdAudioPolicy.Action.MUTE);
        check(p.update(true,true,false,0,900)==AdAudioPolicy.Action.NONE);
        check(p.update(true,true,false,0,1300)==AdAudioPolicy.Action.RESTORE);
        p.update(true,true,true,6,2000);
        check(p.update(true,true,true,6,2450)==AdAudioPolicy.Action.MUTE);
        check(p.update(true,false,true,0,2500)==AdAudioPolicy.Action.RESTORE);
        p.update(true,true,true,6,3000);
        check(p.update(true,true,true,6,3450)==AdAudioPolicy.Action.MUTE);
        check(p.update(true,true,true,3,3900)==AdAudioPolicy.Action.RELEASE);
        check(p.update(true,true,true,3,4350)==AdAudioPolicy.Action.NONE);
        check(p.update(true,true,false,3,5300)==AdAudioPolicy.Action.NONE);
        p.update(true,true,true,0,6000);
        check(p.update(true,true,true,0,6450)==AdAudioPolicy.Action.NONE);
        p.reset();p.update(true,true,true,6,7000);
        check(p.update(true,true,true,6,7450)==AdAudioPolicy.Action.MUTE);
        check(p.update(true,true,true,0,127450)==AdAudioPolicy.Action.RESTORE);
        check(p.update(true,true,true,6,128000)==AdAudioPolicy.Action.NONE);
        p.reset();p.update(true,true,true,6,150000);
        check(p.update(true,true,true,6,150450)==AdAudioPolicy.Action.MUTE);
        check(p.update(false,true,true,0,150900)==AdAudioPolicy.Action.RESTORE);
        System.out.println("Ad audio policy tests passed");
    }
}
