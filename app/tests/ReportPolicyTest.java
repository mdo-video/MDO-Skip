package it.mdovideo.skip;
public class ReportPolicyTest {
    public static void main(String[] args){
        if(!DriveAuth.interrupted(0).contains("Android 0")
            ||!DriveAuth.failure("Consenso",10).contains("firma")
            ||!DriveAuth.failure("Consenso",16).contains("interrotta")
            ||!DriveAuth.failure("Invio",12345).contains("Invio · codice Google 12345"))
            throw new AssertionError("Drive authorization feedback");
        if(ReportPolicy.safe("Rilevamento · durante scansione · nodi 12")==null
            ||ReportPolicy.safe("Rilevamento · fine scansione · nodi 3000")==null
            ||ReportPolicy.safe("Rilevamento · durante scansione · nodi titolo")!=null)
            throw new AssertionError("Scan counters");
        PostAdWindow post=new PostAdWindow(500);
        if(PostAdWindow.DELAY_MS!=10000||post.observe(499,true,false,true,false)!=null
            ||!"Dopo spot · +0 ms · riproduzione non confermata · player ridotto".equals(ReportPolicy.safe(post.observe(500,false,false,false,true)))
            ||post.observe(700,false,false,false,true)!=null
            ||!"Dopo spot · +250 ms · riproduzione in pausa · player indeterminato".equals(ReportPolicy.safe(post.observe(750,false,true,false,false)))
            ||!"Dopo spot · +9999 ms · riproduzione attiva · player fullscreen".equals(ReportPolicy.safe(post.observe(10499,true,false,true,false)))
            ||post.observe(10500,false,true,false,true)!=null
            ||ReportPolicy.safe("Dopo spot · fine osservazione 10 s")==null
            ||ReportPolicy.safe("Dopo spot · +1 ms · riproduzione attiva · player titolo")!=null)
            throw new AssertionError("Post-ad observations");
        String online="MDO Skip 0.9.26 | UTC | 2026-12-23T12:00:00Z\nEvento A";
        if(!ReportPolicy.cloudVerified(online,online)||ReportPolicy.cloudVerified(online,online.replace("A","B"))
            ||ReportPolicy.cloudVerified(online,null)||ReportPolicy.cloudVerified("",""))throw new AssertionError("Drive API");
        String sample="header\nè";
        if(!ReportPolicy.matchesCopy(sample,"header",9)||ReportPolicy.matchesCopy(sample,"header",8)
            ||ReportPolicy.matchesCopy(sample,"stale!",9)||ReportPolicy.matchesCopy("","header",0))
            throw new AssertionError("Drive readback");
        if(!ReportPolicy.shouldWrite(true,1,1,false)||ReportPolicy.shouldWrite(false,1,1,false)
                ||!ReportPolicy.shouldWrite(false,1,1,true)||!ReportPolicy.shouldWrite(false,2,1,false))throw new AssertionError();
        if(!ReportPolicy.drive("com.google.android.apps.docs.storage")||ReportPolicy.drive("com.android.providers.downloads.documents")
                ||ReportPolicy.drive(null)||ReportPolicy.drive("com.google.android.apps.docs.storage.other"))throw new AssertionError();
        if(!ReportPolicy.validReport("MDO Skip | In attesa del primo invio dal tablet\n")
                ||!ReportPolicy.validReport("MDO Skip 0.9.24 | UTC | 2026-12-22T17:00:00Z\n")
                ||ReportPolicy.validReport("MDO Skip appunti\n")||ReportPolicy.validReport(""))throw new AssertionError();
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
