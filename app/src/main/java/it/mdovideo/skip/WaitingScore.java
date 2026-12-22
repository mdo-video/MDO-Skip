package it.mdovideo.skip;

/** Original 16-second figure, soft electric-piano partials over four slow chords. */
final class WaitingScore {
    static short[] render(int rate){
        int[][] notes={{50,57,61,66,69,64,61,57},{47,54,57,62,66,61,57,54},
                       {43,50,54,59,62,69,66,59},{45,52,55,59,64,61,59,52}};
        int n=rate*16;
        float[] mix=new float[n];
        for(int i=0;i<32;i++){
            int pitch=notes[i/8][i%8];
            double step=2*Math.PI*440*Math.pow(2,(pitch-69)/12.0)/rate;
            for(int j=0;j<rate*3;j++){
                double t=j/(double)rate,x=step*j;
                double env=Math.min(1,t*50)*Math.exp(-t*1.65)*Math.min(1,(3-t)*10);
                mix[(i*rate/2+j)%n]+=(float)(env*(Math.sin(x)+.19*Math.sin(2*x)+.06*Math.sin(3*x)));
            }
        }
        short[] out=new short[n];
        for(int i=0;i<n;i++)out[i]=(short)(mix[i]*4800);
        return out;
    }
}
