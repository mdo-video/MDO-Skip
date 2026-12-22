package it.mdovideo.skip;

/** Tablet watch layout. The heading identifies a search region, never a tap point. */
final class TabletAd {
    static boolean sponsor(String t){
        return t.equals("sponsorizzato")||t.equals("sponsorizzata")||t.equals("sponsored")
            ||t.startsWith("sponsorizzato ·")||t.startsWith("sponsored ·");
    }
    static boolean heading(int width,int height,int x,int y){
        return width>height && x>=width*.47 && x<=width*.83 && y>=0 && y<height*.22;
    }
    // Only use a left-aligned, widescreen playback surface with room for a side panel.
    static boolean leftPlayer(int sw,int sh,int left,int top,int width,int height){
        return sw>sh && left>=0 && left<=sw*.06 && top>=0 && top<sh*.20
            && width>=sw*.45 && left+width<=sw*.83 && top+height<=sh
            && height>=width*.49 && height<=width*.64;
    }
    static boolean inVideo(int divider,int top,int x,int y,int w,int h){
        int videoHeight=divider*9/16;
        return divider>0 && w>0 && h>0 && w<=divider*.32 && h<=videoHeight*.22
            && x>divider*.58 && x<divider && y>top+videoHeight*.42 && y<top+videoHeight;
    }
    // ML Kit may read the next icon as a vertical line or a triangle plus a letter.
    static String control(String text){
        if(text.length()>22)return "";
        String t=text.replaceAll("[\\s\\p{P}\\p{S}\\uFE0F]+$","").trim();
        if(t.matches("(salta|skip)\\s+[»▶▷►>]*(?:ii|ll)")||t.matches("(salta|skip)(?:[\\s▶▷►>]+[il]|[\\s▶▷►>]*[|⏭])?"))
            return t.startsWith("salta")?"salta":"skip";
        return "";
    }
    // Sample thin horizontal strips near the left edge. A partial progress bar
    // locates a search band, never a click point or proof of a skip button.
    static int progress(int[] samples,int stride,int rows,int screenHeight){
        int start=-1,found=-1;
        for(int y=0;y<=rows;y++){
            int hits=0;
            if(y<rows)for(int x=0;x<stride;x++){
                int c=samples[y*stride+x],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
                if(r>=195&&g>=137&&g<=r&&r-g<=106&&b<=110&&g-b>=72)hits++;
            }
            if(hits*10>=stride*9){
                if(start<0)start=y;
            }else if(start>=0){
                if(start>0&&y<rows&&y-start<=Math.max(4,screenHeight/90)){
                    if(found>=0)return -1;
                    found=start;
                }
                start=-1;
            }
        }
        return found;
    }
    static boolean aboveBar(int sw,int bottom,int x,int y,int w,int h){
        int gap=bottom-y;
        return x>=sw*.40&&x<=sw*.79&&gap>sw*.012&&gap<sw*.14
            &&w>0&&w<sw*.18&&h>0&&h<sw*.065
            &&bottom>=x*.48&&bottom<=x*.70+sw*.10;
    }
    static int fromZoom(int value,int source,int scaled){
        return Math.round(value*(float)source/scaled);
    }
}
