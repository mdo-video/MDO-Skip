package it.mdovideo.skip;
import android.content.SharedPreferences;

final class SafePlaybackSettings {
    static void migrate(SharedPreferences prefs){
        // The audio-only builds forcibly wrote false on every start. Enable
        // the cutout once, then retain explicit changes across reconnections.
        if(!prefs.getBoolean("cutout_0915",false)){
            prefs.edit().putBoolean("black_ad_screen",true)
                .putBoolean("cutout_0915",true).apply();
        }
    }
}
