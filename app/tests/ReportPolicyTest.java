package it.mdovideo.skip;
public class ReportPolicyTest {
    public static void main(String[] args){
        for(String event:new String[]{"titolo","AutoSkip · email@example.com","Nero · primo disegno dopo 2 ms dalla creazione\naltro","https://example.com",""})
            if(ReportPolicy.safe(event)!=null)throw new AssertionError();
        for(String event:new String[]{"Sessione annuncio | iniziata","AutoSkip · Tablet · Clic accettato · [1,2][3,4]","Preavviso nel player · 2 s","Nero · primo disegno dopo 14 ms dalla creazione"}){
            String line=ReportPolicy.safe(event);
            if(line==null||line.contains("["))throw new AssertionError();
        }
        AdTiming t=new AdTiming();
        t.change(10);t.change(2990);t.scan(2870,43);
        String start=t.start(3000);
        if(!start.contains("eventi 1 · scansioni 1 · max 43")||ReportPolicy.safe(start)==null)throw new AssertionError(start);
        if(t.start(3100)!=null||t.near(353000))throw new AssertionError();
        t.start(353000);t.start(703000);
        if(t.near(1053000))throw new AssertionError();
        t.start(1053000);
        if(!t.near(1402000)||t.near(1405000))throw new AssertionError();
        t.reset();
        if(t.near(1402000)||ReportPolicy.safe("Nero · richiesta-disegno 32 ms · pronto")==null||
            ReportPolicy.safe("MediaSession · cambio da 12 ms")==null||ReportPolicy.safe("MediaSession · titolo")!=null)throw new AssertionError();
        String report="";
        for(int i=0;i<1500;i++)report=ReportPolicy.append(report,"Nero · primo disegno dopo "+i+" ms dalla creazione");
        if(report.length()>32000||!report.startsWith("Nero")||!report.contains("1499 ms"))throw new AssertionError();
    }
}
