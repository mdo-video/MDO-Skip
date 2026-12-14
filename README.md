# MDO Skip 0.1.0 — prototipo Android

Progetto Java nativo, Android 8+, senza dipendenze runtime né permesso Internet. Servizio di accessibilità abilitato volontariamente, limitato a YouTube. Il pulsante Salta è riconosciuto tramite ID e testi IT/EN. Il ripristino del tutto schermo è una euristica: richiede un controllo fullscreen riconoscibile e una pubblicità rilevata. Non forza la rotazione né usa coordinate fisse. Per impostazione predefinita Salta funziona solo dopo il riconoscimento del tutto schermo; disattivare il relativo interruttore per consentirlo anche in verticale. Non è un ad blocker: annunci non saltabili restano visibili. Nessuna garanzia di compatibilità con tutte le versioni di YouTube; verificare anche l'uscita volontaria e il cambio app. I termini di YouTube limitano l'accesso automatizzato; valutare la compatibilità prima dell'uso o della distribuzione.

## Compilazione
Aprire il progetto con Android Studio (JDK 17, SDK 35, Gradle 8.9) oppure caricare l'intero contenuto, inclusa .github, in un repository GitHub. Il workflow produce un APK debug scaricabile dalla sezione Actions > Artifacts. Non è stato compilato né testato su un dispositivo in questo ambiente.

## Prova
1. Installare l'APK debug; aprire MDO Skip; leggere la descrizione e abilitare volontariamente il servizio da Accessibilità. Su Android recenti un APK installato da file potrebbe richiedere l'autorizzazione manuale alle impostazioni con limitazioni.
2. Aprire YouTube e un video lungo; attivare tutto schermo mostrando i controlli del player.
3. Verificare che un annuncio non saltabile non provochi clic; uno saltabile deve ricevere un solo tentativo quando disponibile.
4. Se l'annuncio interrompe il tutto schermo, verificare che venga ripristinato se il controllo è esposto. Uscire volontariamente da tutto schermo e da YouTube: non deve interferire.
5. Ripetere in italiano e inglese, in verticale e in orizzontale. In caso di problemi: `adb logcat -s MDOSkip` mostra solo le azioni accettate, non il testo del video.
