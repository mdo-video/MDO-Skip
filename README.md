# MDO Skip 0.7.6 — Android

Progetto Java nativo, Android 8+, con ML Kit OCR locale opzionale; Internet utilizzato per aggiornamenti GitHub. Servizio di accessibilità abilitato volontariamente, limitato a YouTube. Il pulsante Salta è riconosciuto tramite ID e testi IT/EN. Il ripristino del tutto schermo è una euristica: richiede un controllo fullscreen riconoscibile e una pubblicità rilevata. Non forza la rotazione né usa coordinate fisse. Salta funziona indipendentemente dal tutto schermo; il ripristino è separato e opzionale. Non è un ad blocker: annunci non saltabili restano visibili. Nessuna garanzia di compatibilità con tutte le versioni di YouTube; verificare anche l'uscita volontaria e il cambio app. I termini di YouTube limitano l'accesso automatizzato; valutare la compatibilità prima dell'uso o della distribuzione.

## Compilazione
Aprire il progetto con Android Studio (JDK 17, SDK 35, Gradle 8.9) oppure caricare l'intero contenuto, inclusa .github, in un repository GitHub. Il workflow produce un APK scaricabile da Actions > Artifacts. Con il secret MDO_SKIP_SIGNING produce una release firmata e pubblica APK e manifest OTA. Senza secret produce solo una build debug di prova.

## Prova
1. Installare l'APK debug; aprire MDO Skip; leggere la descrizione e abilitare volontariamente il servizio da Accessibilità. Su Android recenti un APK installato da file potrebbe richiedere l'autorizzazione manuale alle impostazioni con limitazioni.
2. Aprire YouTube e un video lungo; attivare tutto schermo mostrando i controlli del player.
3. Verificare che un annuncio non saltabile non provochi clic; uno saltabile deve ricevere un solo tentativo quando disponibile.
4. Se l'annuncio interrompe il tutto schermo, verificare che venga ripristinato se il controllo è esposto. Uscire volontariamente da tutto schermo e da YouTube: non deve interferire.
5. Ripetere in italiano e inglese, in verticale e in orizzontale. In caso di problemi: `adb logcat -s MDOSkip` mostra solo le azioni accettate, non il testo del video.

## OTA e diagnostica
- L'app controlla le release GitHub all'apertura e tramite il pulsante Controlla aggiornamenti OTA. Scarica solo da GitHub, verifica SHA-256, package, versionCode e certificato di firma. Android richiede autorizzazione alla sorgente e conferma dell'installazione.
- Configurare il secret MDO_SKIP_SIGNING con un JSON contenente keystore (PKCS12 in base64), password e alias fisso mdo-skip. Conservare una copia privata della chiave. Non pubblicarla né cambiarla tra versioni. Eseguire il workflow dopo aver aggiunto il secret. La build debug precedente può richiedere una disinstallazione iniziale prima di installare la release firmata.
- Incrementare versionCode e versionName per ogni nuova release. Non sovrascrivere una release pubblicata.
- Registro attività: 80 eventi locali, copiabili o cancellabili; nessun titolo o testo del video viene salvato. Un comando accettato non garantisce che YouTube abbia effettivamente cambiato stato.

## 0.2.1
Riconoscimento aggiuntivo dei controlli Salta, ricerca periodica solo quando YouTube è attivo, tocco sul rettangolo del pulsante identificato se il click non funziona, rilevamento orientamento orizzontale per il filtro fullscreen. Il servizio richiede anche la capacità di eseguire gesti. Nessun tocco a coordinate fisse. I risultati su dispositivo restano da verificare.

## 0.2.2
Riconosce indicatori pubblicitari composti (es. Sponsorizzato · 2 di 2, Visita inserzionista) e varianti del pulsante Salta con simboli o descrizioni di accessibilità. La diagnostica distingue pulsanti disabilitati da quelli non esposti. Nessun tocco a coordinate fisse. Verifica su tablet necessaria.

## 0.3.0 AI Vision
Fallback OCR locale ML Kit (modello latino incluso), opzionale e disattivato inizialmente. Richiede Android 11+, screenshot della finestra da Android 14; su Android 11–13 ritaglia la finestra attiva di YouTube. Verifica contesto annuncio, un solo candidato Salta e posizione coerente in due immagini consecutive prima di inviare un tocco; non tenta di aggirare schermate protette. Nessuna immagine o testo OCR salvati dall'app; diagnostica limitata agli stati. Confermare funzionamento sul dispositivo. OTA invariato.

## 0.4.0
Silenziamento facoltativo del volume multimediale durante annunci player identificati da indicatori specifici, non dal solo testo sponsorizzato. Due osservazioni, ripristino a fine annuncio/uscita/interruzione, rispetto delle modifiche manuali del volume, limite di sicurezza due minuti. Android usa un flusso audio condiviso: altri audio concomitanti possono essere coinvolti; un arresto forzato può richiedere il ripristino manuale. AI Vision resta opzionale. Workflow con test e massimo tre tentativi solo per errori temporanei di rete, mantenendo la firma OTA.

## 0.5.0
Salta funziona in qualsiasi orientamento, anche con le preferenze delle versioni precedenti. Il servizio mantiene la memoria del fullscreen attraverso la transizione pubblicitaria, dà priorità al salto disponibile e riprova il ripristino fino alla conferma o al timeout. Se il controllo di uscita viene premuto volontariamente, annulla il ripristino. La modalità normale non viene forzata a fullscreen. Il ripristino richiede un controllo YouTube riconoscibile e resta da verificare su dispositivo. Test JVM della macchina a stati in CI.

## 0.6.0
La preferenza fullscreen rimane in memoria mentre il servizio è attivo, anche senza annunci e durante il passaggio ad altre app. Al ritorno su YouTube, o se il player si riduce durante una pausa, tenta il ripristino soltanto tramite il controllo fullscreen identificato; non preme Play/Pausa. Massimo quattro tentativi per transizione, riarmati quando il controllo scompare/riappare o YouTube torna in primo piano. Il tasto di uscita fullscreen esplicito annulla la preferenza. Il gesto Indietro, il mini-player senza controllo fullscreen e un riavvio del servizio non sono garantiti. Verificare su dispositivo.

## 0.7.0 — MDO Fluid e controlli rapidi
Notifica ongoing a bassa priorità con tre comandi nella vista compatta: Pausa/Riprendi, Stop e OTA/Installa. Pausa sospende tutte le azioni, incluso OCR e mute; Stop arresta l'automazione, rimuove la notifica e conserva le preferenze per riavvio dall'app. L'accessibilità resta abilitata. OTA verifica il manifest in background; Installa apre direttamente il flusso di download verificato, con conferma del sistema Android. Android 13+ richiede il permesso notifiche; Android 14+ e alcune personalizzazioni OEM possono consentire di rimuovere le notifiche ongoing o ridurre lo spazio della vista compatta. UI nativa MDO Fluid adattata alle linee guida Rifornimento: card 20dp, bordo 1dp, accento verde acqua, tema di sistema chiaro/scuro. Verifica visiva fisica necessaria.

## 0.7.1 — Priorità input utente
Il click sul toggle fullscreen usa anche lo stato osservato prima del click, perché la descrizione del nodo può già essere cambiata. L'uscita manuale annulla il ripristino; il fullscreen automatico richiede un contesto recente di annuncio, play/pausa o ritorno in primo piano. Una riduzione non spiegata viene trattata come scelta dell'utente dopo una breve finestra di transizione. I gesti senza evento accessibile non sono distinguibili con certezza, specialmente se coincidono con una pubblicità. Nessuna intercettazione globale di tocchi o tasti.

## 0.7.2 — Affidabilità notifiche
Nuovo canale a priorità normale senza suono o vibrazione, layout compatto semplificato, azioni native e fallback standard quando la pubblicazione non viene confermata. La Home mostra lo stato reale del collegamento di accessibilità e della notifica, consente la ripubblicazione e la selezione manuale della modalità standard. Android può confermare una notifica attiva senza garantire che la skin OEM la mostri visivamente. Nessuna modifica alla logica fullscreen o Salta.

## 0.7.3 — MDO Fluid, dialoghi e tablet
Componente condiviso per tutti i dialoghi interni: aggiornamento disponibile, download con avanzamento quando disponibile, verifica, errori, autorizzazione installazione, AI Vision, registro e conferma cancellazione. Tema chiaro/scuro, angoli 26dp, azioni 48dp e larghezza massima 440dp; Home centrata con larghezza massima 680dp. Le finestre di autorizzazione e installazione del sistema Android restano native. Nessuna modifica alle automazioni o alla firma OTA. Verifica visiva fisica necessaria.

## 0.7.4 — Icone e notifica Fluid
Icona launcher adattiva con fondo verde petrolio opaco e simbolo skip chiaro, variante monocromatica per temi Android e icona di stato separata. Controlli compatti a pillola con palette chiara/scura e accento MDO Fluid; azioni e fallback standard invariati. Il launcher o HyperOS può applicare una maschera/tema e gestisce autonomamente l’icona di stato; verifica visiva sul dispositivo necessaria.

## 0.7.5 — Blocco e sblocco schermo
Ricezione esplicita di SCREEN_OFF, SCREEN_ON e USER_PRESENT nel servizio, sospensione OCR/audio/gesti a schermo spento e con keyguard attivo, ripresa su YouTube dopo lo sblocco. La finestra di ripristino attende i controlli del player fino a 30 secondi dal ritorno, rispettando la riduzione manuale. Test JVM aggiunti per attesa, scelta manuale e ritorno già fullscreen. La memoria vale durante la vita del servizio; non forza la riproduzione o il riavvio di YouTube. Verifica fisica necessaria.

## 0.7.6 — Preferenza fullscreen persistente e salto in modalità normale
La modalità desiderata non scade e viene salvata nelle preferenze del servizio. Uscita esplicita annulla il ripristino; il fullscreen desiderato si ripristina anche dopo pause esterne come Silent, sospensione e sblocco. Quattro tentativi per ciclo, con attesa di 15 secondi prima di riprovare. Finestra di riattivazione fino a 45 secondi, nessuna azione su keyguard o app diverse da YouTube. Riconoscimento ampliato dei controlli Salta e fullscreen; OCR opzionale adattato al player piccolo. Un gesto non esposto da YouTube può non essere riconosciuto come manuale: verifica reale necessaria. Non cambia lo stato Play/Pausa. Test JVM aggiornati.

## 0.8.2 — Priorità input e Salta in modalità normale
Snapshot del controllo fullscreen prima del click, confronto con eventi ritardati e distinzione delle azioni automatiche. Finestra di 700 ms prima del ripristino; sospensione durante tocchi comunicati dal sistema. Contesto annuncio e riconoscimento OCR estesi alla finestra attiva quando l'annuncio cambia geometria; verifica dei nodi prima del click e fallback dopo tentativi senza esito. Comando esplicito Modalità video memorizzata nelle impostazioni per gesti che YouTube non comunica. Nessuna intercettazione del touchscreen. Verifica fisica su Pad 5 necessaria.

## 0.8.3
Dopo due tentativi nativi senza scomparsa del pulsante, lascia una finestra di 3,6 secondi all'OCR opzionale per confermare due immagini; il click nativo non impedisce più il fallback. Un ID generico skip_button non basta da solo a identificare un annuncio.

## 0.8.4 — Salta e recupero fullscreen senza pausa
Scansione prioritaria degli eventi, polling rapido durante annunci/ripristino, preferenza per geometria superficie video effettiva, pulsanti Salta compatti e riconoscibili, fallback OCR opzionale anche durante riduzione. Dopo la scomparsa dell'annuncio, mostra i controlli anche mentre il video è in riproduzione; non invia Play/Pausa per recuperare fullscreen e non tocca la creatività pubblicitaria. Retry ripristino più rapidi, test di transizione ad → controlli → fullscreen e scelta normale manuale. Test su dispositivo ancora necessario; disponibilità eventi e nodi dipende da YouTube.
