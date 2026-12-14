package it.mdovideo.skip;
import android.content.Context;
import android.media.AudioManager;

/** Optional device media-stream mute, never changes ringer or alarm volume. */
final class AdAudio {
    private final Context context;
    private final AudioManager audio;
    private final AdAudioPolicy policy=new AdAudioPolicy();
    private int original=-1;
    AdAudio(Context c){context=c;audio=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);}
    void update(boolean enabled,boolean foreground,boolean ad,long now){
        if(audio==null)return;
        try{
            int volume=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            AdAudioPolicy.Action action=policy.update(enabled,foreground,ad,volume,now);
            if(action==AdAudioPolicy.Action.MUTE){
                if(audio.isVolumeFixed()){policy.muteFailed();return;}
                original=volume;
                audio.setStreamVolume(AudioManager.STREAM_MUSIC,0,0);
                if(audio.getStreamVolume(AudioManager.STREAM_MUSIC)!=0){
                    restore();policy.muteFailed();
                    Diagnostics.add(context,"Audio | Silenziamento non disponibile");
                }else Diagnostics.add(context,"Audio | Pubblicità silenziata");
            }else if(action==AdAudioPolicy.Action.RESTORE)restore();
            else if(action==AdAudioPolicy.Action.RELEASE){
                original=-1;Diagnostics.add(context,"Audio | Volume modificato dall'utente, automazione sospesa per questo annuncio");
            }
        }catch(RuntimeException e){
            restore();policy.muteFailed();
            Diagnostics.add(context,"Audio | Controllo volume non disponibile");
        }
    }
    private void restore(){
        if(original<0||audio==null)return;
        int saved=original;original=-1;
        try{
            if(audio.getStreamVolume(AudioManager.STREAM_MUSIC)==0){
                audio.setStreamVolume(AudioManager.STREAM_MUSIC,Math.min(saved,audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)),0);
                Diagnostics.add(context,"Audio | Volume precedente ripristinato");
            }
        }catch(RuntimeException e){Diagnostics.add(context,"Audio | Ripristina manualmente il volume multimediale");}
    }
    void stop(){restore();policy.reset();}
}
