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
    static int fromZoom(int value,int source,int scaled){
        return Math.round(value*(float)source/scaled);
    }
}
