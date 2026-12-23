package it.mdovideo.skip;

/** Build local messages without displaying raw account, intent or exception data. */
final class DriveAuth {
    static String interrupted(int result){
        return "Consenso Drive interrotto (Android "+result+"). Nessun dettaglio da Google.";
    }
    static String failure(String stage,int code){
        String hint=switch(code){
            case 7 -> "Controlla la connessione e riprova.";
            case 10 -> "Verifica client Android, pacchetto e firma in Google Cloud.";
            case 15 -> "Tempo scaduto. Riprova.";
            case 16 -> "Richiesta interrotta. Google non indica il motivo.";
            default -> "Autorizzazione non completata.";
        };
        return stage+" · codice Google "+code+"\n"+hint;
    }
}
