package it.mdovideo.skip;

/** Monotonic, session-local observations. Predictions may accelerate checks only. */
final class AdTiming {
    private final long[] scans=new long[32],events=new long[128],gaps=new long[5];
    private final int[] costs=new int[32];
    private int index,changes,count;
    private long last=-1,expected=-1;
    void reset(){index=changes=count=0;last=expected=-1;}
    void change(long now){events[changes++%events.length]=now;}
    void scan(long now,int ms){
        int i=index++%scans.length;
        scans[i]=now;costs[i]=ms;
    }
    boolean near(long now){return expected>=0&&now>=expected-2000&&now<expected+1000;}
    String start(long now){
        if(last>=0&&now-last<15000)return null;
        int n=0,max=0,e=0;
        for(int i=0;i<Math.min(index,scans.length);i++)
            if(now-scans[i]<=2000&&now>=scans[i]){n++;max=Math.max(max,costs[i]);}
        for(int i=0;i<Math.min(changes,events.length);i++)
            if(now-events[i]<=2000&&now>=events[i])e++;
        long delta=last<0?0:now-last;
        last=now;expected=-1;
        if(delta>=60000&&delta<=3600000){
            gaps[count++%gaps.length]=delta;
            if(count>=3){
                long[] sorted=java.util.Arrays.copyOf(gaps,Math.min(count,gaps.length));
                java.util.Arrays.sort(sorted);
                long median=sorted[sorted.length/2];
                int close=0;
                for(long g:sorted)if(Math.abs(g-median)<=2000)close++;
                if(close>=3)expected=now+median;
            }
        }else count=0;
        return "Prima dello spot · 2 s · eventi "+e+" · scansioni "+n+" · max "+max+" ms · intervallo "+delta/1000+" s";
    }
}
