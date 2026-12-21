package it.mdovideo.skip;

import java.util.regex.Pattern;

/** Ad controls and player resizing must never compete for the same gesture. */
final class SkipPriority {
    private static final Pattern WAIT = Pattern.compile(
        "(?:salta|skip|ignora|potrai saltare|puoi saltare|you can skip).*\\d|(?:^|\\s)\\d+\\s*(?:s|sec|secondi|seconds)?$");
    static boolean countdown(String text, String description, String id) {
        return id.contains("countdown") || id.contains("skip_timer")
            || WAIT.matcher(text).find() || WAIT.matcher(description).find();
    }
    static boolean holdPlayer(boolean enabled, boolean candidate, boolean playerAd,
                              boolean session, boolean waiting, long sinceSkip) {
        return enabled && (candidate || playerAd || session || waiting
                || (sinceSkip >= 0 && sinceSkip < 700));
    }
    static boolean context(boolean confirmed, boolean recent, boolean session,
                           boolean marker, boolean near, boolean overlay, boolean inPlayer) {
        return confirmed || recent || inPlayer || overlay || (marker && near) || (session && near);
    }
    static boolean retry(long elapsed, int attempts) {
        return elapsed < 0 || elapsed >= (attempts < 2 ? 300 : 1050);
    }
}
