package it.mdovideo.skip;
public final class ServiceHealthPolicyTest {
    private static void check(boolean v,String message){if(!v)throw new AssertionError(message);}
    public static void main(String[] args){
        check(!ServiceHealthPolicy.scanNeeded(false,false,-1,-1,10000),"no scanning when locked");
        check(ServiceHealthPolicy.scanNeeded(true,false,-1,-1,10000),"recover missing schedule");
        check(!ServiceHealthPolicy.scanNeeded(true,true,10500,9500,10000),"healthy schedule untouched");
        check(ServiceHealthPolicy.scanNeeded(true,true,8000,9500,10000),"overdue scheduled scan");
        check(ServiceHealthPolicy.scanNeeded(true,true,10500,3000,10000),"stale scan despite pending callback");
        check(!ServiceHealthPolicy.gestureExpired(true,9000,10000),"allow normal callback");
        check(ServiceHealthPolicy.gestureExpired(true,8000,10000),"recover lost callback");
        check(!ServiceHealthPolicy.gestureExpired(false,1000,10000),"no in-flight gesture");
        check(!ServiceHealthPolicy.gestureExpired(true,-1,10000),"uninitialized timestamp");
        System.out.println("Service health policy: OK");
    }
}
