package it.mdovideo.skip;
public class ReportPolicyTest {
    public static void main(String[] args){
        for(String event:new String[]{"titolo","AutoSkip · email@example.com","Nero · primo disegno dopo 2 ms dalla creazione\naltro","https://example.com",""})
            if(ReportPolicy.safe(event)!=null)throw new AssertionError();
        for(String event:new String[]{"Sessione annuncio | iniziata","AutoSkip · Tablet · Clic accettato · [1,2][3,4]","Preavviso nel player · 2 s","Nero · primo disegno dopo 14 ms dalla creazione"}){
            String line=ReportPolicy.safe(event);
            if(line==null||line.contains("["))throw new AssertionError();
        }
        String report="";
        for(int i=0;i<1500;i++)report=ReportPolicy.append(report,"Nero · primo disegno dopo "+i+" ms dalla creazione");
        if(report.length()>32000||!report.startsWith("Nero")||!report.contains("1499 ms"))throw new AssertionError();
    }
}
