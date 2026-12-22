package it.mdovideo.skip;
public final class WaitingScoreTest {
    public static void main(String[] args){
        short[] score=WaitingScore.render(16000);
        int peak=0;
        for(short sample:score)peak=Math.max(peak,Math.abs((int)sample));
        if(score.length!=256000||peak<1000||peak>20000||Math.abs(score[0]-score[score.length-1])>1200)
            throw new AssertionError("Loop peak "+peak);
        System.out.println("WaitingScoreTest OK");
    }
}
