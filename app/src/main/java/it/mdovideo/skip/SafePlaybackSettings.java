package it.mdovideo.skip;
import android.content.SharedPreferences;

/** Temporary safe release: no visual overlay; migrate prior opt-in once. */
final class SafePlaybackSettings {
    static void migrate(SharedPreferences prefs){
        if(!prefs.getBoolean("audio_only_096",false)){
            prefs.edit().putBoolean("black_ad_screen",false).putBoolean("mute_ads",true)
                .putBoolean("audio_only_096",true).apply();
        }else if(prefs.getBoolean("black_ad_screen",false)){
            prefs.edit().putBoolean("black_ad_screen",false).apply();
        }
    }
}
