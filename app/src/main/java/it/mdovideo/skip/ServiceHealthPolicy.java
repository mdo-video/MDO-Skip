package it.mdovideo.skip;

/** Uses uptime because Handler delays pause during deep sleep. */
final class ServiceHealthPolicy {
    static final long CHECK_MS=4000;
    private static final long GESTURE_TIMEOUT_MS=2000;
    private static final long SCAN_TIMEOUT_MS=6000;
    private ServiceHealthPolicy(){}
    static boolean gestureExpired(boolean inFlight,long since,long now){
        return inFlight&&since>=0&&now-since>=GESTURE_TIMEOUT_MS;
    }
    static boolean scanNeeded(boolean screenReady,boolean scheduled,long due,long lastScan,long now){
        if(!screenReady)return false;
        if(!scheduled)return true;
        return due<0||now-due>=1000||lastScan>=0&&now-lastScan>=SCAN_TIMEOUT_MS;
    }
}
