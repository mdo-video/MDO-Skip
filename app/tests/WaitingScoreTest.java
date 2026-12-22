package it.mdovideo.skip;
public final class WaitingScoreTest {
    public static void main(String[] args){
        java.util.Set<Integer> distinct=new java.util.HashSet<>();
        for(int i=0;i<5;i++){
            short[] score=WaitingScore.render(16000,i);
            int peak=0;double sum=0;
            for(short sample:score){peak=Math.max(peak,Math.abs((int)sample));sum+=sample*sample;}
            double rms=Math.sqrt(sum/score.length);
            int seam=Math.abs(score[0]-score[score.length-1]);
            System.out.println("Mix "+i+" peak "+peak+" rms "+rms+" seam "+seam);
            if(!distinct.add(java.util.Arrays.hashCode(score))||peak>10922||rms<950||rms>3500||seam>1300)
                throw new AssertionError("audio "+i);
        }
        float[] db={Float.NEGATIVE_INFINITY,-19,-13,-10,-7};
        if(WaitingScore.quieter(db,4)!=2||WaitingScore.quieter(db,1)!=1||
           WaitingScore.quieter(new float[]{0,-24,-10},2)!=2)throw new AssertionError("volume");
        System.out.println("WaitingScoreTest OK");
    }
}
