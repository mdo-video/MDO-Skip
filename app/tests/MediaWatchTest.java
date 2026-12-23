package it.mdovideo.skip;
public class MediaWatchTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        MediaWatch w=new MediaWatch();
        check(!w.arm(-1,5,5)&&!w.arm(2,10,9)&&!w.arm(2,10,1210));
        check(w.arm(2,100,105)&&!w.watching(3,110));
        check(w.quick(2,120)&&!w.quick(2,140)&&w.quick(2,160));
        check(w.observe(2,200,false)==null);
        check(!w.arm(2,300,300));
        check("MediaSession · segnale player dopo 330 ms".equals(ReportPolicy.safe(w.observe(2,430,true))));
        check(!w.watching(2,431)&&w.observe(2,440,true)==null);
        check(w.arm(2,500,500)&&w.observe(2,1699,false)==null);
        check(!w.watching(2,1700));
        check("MediaSession · cambio senza conferma entro 1200 ms".equals(ReportPolicy.safe(w.observe(2,1700,false))));
        check(w.observe(2,1800,false)==null);
        check(w.arm(2,2000,2000)&&w.observe(3,2100,true)==null&&!w.watching(2,2101));
        check(w.arm(2,3000,3000));
        w.reset();
        check(w.observe(2,4500,false)==null);
        check(ReportPolicy.safe("MediaSession · segnale player dopo titolo ms")==null);
    }
}
