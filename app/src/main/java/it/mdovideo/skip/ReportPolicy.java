package it.mdovideo.skip;

import java.util.regex.Pattern;

/** Only known, app-generated telemetry may leave the device. */
final class ReportPolicy {
    private static final Pattern ALLOWED=Pattern.compile(
        "Nero · primo disegno dopo [0-9]+ ms dalla creazione"+
        "|Dopo spot · fine osservazione 10 s"+
        "|Dopo spot · [+][0-9]{1,4} ms · riproduzione (?:attiva|in pausa|non confermata) · player (?:fullscreen|ridotto|indeterminato)"+
        "|Rilevamento · (?:durante|fine) scansione · nodi [0-9]{1,4}"+
        "|Nero e audio · primo segnale dopo [0-9]+ ms di scansione"+
        "|Avvio annuncio · evento Android ricevuto da [0-9]+ ms · audio e nero richiesti"+
        "|Nero · richiesta-disegno [0-9]+ ms · (?:pronto|a freddo)"+
        "|Prima dello spot · 2 s · eventi [0-9]+ · scansioni [0-9]+ · max [0-9]+ ms · intervallo [0-9]+ s"+
        "|MediaSession · (?:segnale player dopo [0-9]{1,4} ms|cambio senza conferma entro 1200 ms)"+
        "|MediaSession · (?:(?:indicatore|cambio) da [0-9]+ ms|nessun segnale recente)"+
        "|Schermo nero [|] finestra non disponibile"+
        "|Preavviso nel player · [12] s"+
        "|Sessione annuncio \\| (?:iniziata|terminata: evidenza cessata)"+
        "|Servizio (?:connesso \\([0-9.]+\\)|accessibilità scollegato)"+
        "|Ripristino automatico: (?:callback gesto scaduta|scansione riavviata)"+
        "|Schermo ridotto senza segnali pubblicitari: mantengo normale"+
        "|Ripristino fullscreen richiesto: attendo conferma"+
        "|AutoSkip · (?:(?:Tablet · )?(?:Ancora visibile · )?(?:Clic accettato|Tocco inviato|Comando rifiutato)"+
        "|Tocco OCR (?:inviato|rifiutato)|Pulsante scomparso dopo il tentativo"+
        "|Controllo cambiato o disabilitato, nuova lettura|Nessun pulsante accessibile · OCR (?:abilitato|spento)"+
        "|Conto alla rovescia o pulsante disabilitato|OCR · attendo seconda lettura|OCR · area disabilitata o conto alla rovescia)");
    static boolean drive(String authority){
        return "com.google.android.apps.docs.storage".equals(authority)
            ||"com.google.android.apps.docs.storage.legacy".equals(authority);
    }
    static boolean shouldWrite(boolean force,long revision,long sent,boolean error){
        return force||revision!=sent||error;
    }
    static boolean cloudVerified(String expected,String received){
        return validReport(expected)&&expected.equals(received);
    }
    static boolean matchesCopy(String content,String header,int bytes){
        return content!=null&&header!=null&&content.startsWith(header+"\n")
            &&content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length==bytes;
    }
    static boolean validReport(String data){
        if(data==null)return false;
        if(data.trim().equals("MDO Skip | In attesa del primo invio dal tablet"))return true;
        int end=data.indexOf('\n');
        return end>0&&end<120&&data.substring(0,end).matches("MDO Skip [0-9.]+ \\| UTC \\| [0-9T:Z.\\-]+");
    }
    static String safe(String event){
        if(event==null||event.length()>250)return null;
        if(event.startsWith("AutoSkip · ")){
            int coords=event.indexOf(" · [");
            if(coords>0)event=event.substring(0,coords);
        }
        return ALLOWED.matcher(event).matches()?event:null;
    }
    static String append(String previous,String line){
        String all=previous+line+"\n";
        if(all.length()<=32000)return all;
        return all.substring(all.indexOf('\n',all.length()-32000)+1);
    }
}
