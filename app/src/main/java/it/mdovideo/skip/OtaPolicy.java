package it.mdovideo.skip;
final class OtaPolicy {
    static boolean download(boolean enabled,boolean metered,int installed,int candidate){
        return enabled&&!metered&&candidate>installed;
    }
    static boolean offer(boolean explicit,boolean enabled,boolean visible,int offered,int candidate){
        return visible&&(explicit||enabled&&candidate>offered);
    }
    static boolean matches(int installed,int expected,int actual,String name,String actualName,String hash,String actualHash){
        return actual>installed&&actual==expected&&name.equals(actualName)&&hash.equals(actualHash);
    }
}
