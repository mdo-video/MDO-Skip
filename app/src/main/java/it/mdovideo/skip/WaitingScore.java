package it.mdovideo.skip;

/** Original 16-second figure, soft electric-piano partials over four slow chords. */
final class WaitingScore {
    static final int GLASS=5;
    static final String[] NAMES={"Origine · Piano elettrico","Riva · Onde lente","Lino · Piano morbido","Vetro · Campane leggere","Sera · Accordi sospesi","Glass Walls at Noon"};
    static int valid(int i){return i>=0&&i<NAMES.length?i:0;}
    static short[] render(int rate,int tune){
        if(tune==GLASS)throw new IllegalArgumentException("Recorded track");
        if(valid(tune)==0)return render(rate);
        // Diatonic, overlapping phrases. Wrap tails across the loop boundary.
        int[][][] chords={
            {{45,52,59,61,64},{42,49,57,61,64},{38,45,54,57,61},{40,47,54,59,64}},
            {{48,55,59,64,67},{45,52,60,64,67},{41,48,57,60,64},{43,50,57,62,67}},
            {{50,57,61,66,69},{43,50,59,62,66},{47,54,62,66,69},{45,52,59,62,64}},
            {{41,48,55,57,60},{40,47,55,59,62},{38,45,53,57,60},{43,50,55,57,62}}};
        int seconds=new int[]{0,6,5,4,7}[tune];
        float[] mix=new float[4*seconds*rate];
        for(int bar=0;bar<4;bar++){
            int[] notes=chords[tune-1][bar];
            double start=bar*seconds;
            if(tune==1){
                for(int i=0;i<4;i++)voice(mix,rate,start+i*.23,notes[i],1.2,6.6,.19,.05,0);
                voice(mix,rate,start+2.7,notes[4],.26,4,.32,.08,0);
            }else if(tune==2){
                int[] order={0,2,4,3,1};
                double[] times={0,.14,1.25,2.5,3.75};
                for(int i=0;i<5;i++)voice(mix,rate,start+times[i],notes[order[i]],.043,3.8,.56,.14,.035);
            }else if(tune==3){
                voice(mix,rate,start,notes[0],.45,4.7,.35,.08,0);
                voice(mix,rate,start+.33,notes[3],.09,3.6,.45,.16,.065);
                voice(mix,rate,start+2,notes[bar%2==0?4:2],.085,3.5,.4,.12,.08);
            }else{
                for(int i=0;i<5;i++)voice(mix,rate,start+i*.075,notes[i],1.5,8,.21,.09,.015);
                voice(mix,rate,start+3.45,notes[2]+12,.5,4.5,.22,.025,0);
            }
        }
        double energy=0,peak=0;
        for(float s:mix){energy+=s*s;peak=Math.max(peak,Math.abs(s));}
        double scale=Math.min(8200/peak,2050/Math.sqrt(energy/mix.length));
        short[] out=new short[mix.length];
        for(int i=0;i<out.length;i++)out[i]=(short)(mix[i]*scale);
        return out;
    }
    private static void voice(float[] mix,int rate,double start,int note,double attack,double length,
                              double level,double second,double third){
        double step=2*Math.PI*440*Math.pow(2,(note-69)/12.0)/rate;
        int offset=(int)(start*rate);
        for(int j=0;j<length*rate;j++){
            double t=j/(double)rate,x=step*j;
            double a=Math.min(1,t/attack);
            double env=a*a*(3-2*a)*Math.exp(-3.2*t/length)*Math.min(1,(length-t)*3);
            mix[(offset+j)%mix.length]+=(float)(level*env*(Math.sin(x)+second*Math.sin(2*x)+third*Math.sin(3*x)));
        }
    }
    static int quieter(float[] db,int current){
        int best=current;
        float error=6.02f;
        for(int i=current-1;i>0;i--){
            float drop=db[current]-db[i];
            if(drop>0&&drop<=9&&Math.abs(drop-6.02f)<error){best=i;error=Math.abs(drop-6.02f);}
        }
        return best;
    }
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
