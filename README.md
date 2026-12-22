# NOKK Mobile (Android)

App Android nativa per NOKK e i suoi bot. Ha il proprio repository
(`nokk-mobile`) e parla con lo stesso server delle due varianti web di NOKK:
desktop (`main`) e hosting (`copilot/supabase-config-storage`).

## Cosa fa

- **Chat**: messaggi con risposta in streaming (interrogazione del job, come la
  web app) e scelta del provider già configurato su NOKK. Il testo delle
  risposte si può selezionare e copiare; il menu ⋮ condivide l'intera chat o
  copia l'ultima risposta. Il microfono scrive al posto tuo (dettatura del
  telefono, italiano). Se una risposta non arriva, il pulsante *Riprova
  l'ultimo messaggio* la richiede di nuovo. La scelta dei bot non sta più
  nella chat: i bot hanno una sezione propria.
- **Bot** (*sezione separata*): elenco dei bot del server con ricerca, badge (avvio automatico,
  comandi, ricordi) e le stesse azioni del pannello web: usa, modifica,
  esegui adesso, duplica ed elimina. I modelli (`templates`) creano un bot
  già impostato. Il modulo completo copre nome, icona, ruolo, strumenti,
  avvio automatico con orario e giorni, richiesta programmata, memoria e
  webhook; tutto viene salvato con `POST /api/bots` e compare anche sul
  computer. Ogni scheda mostra l'ultimo controllo e ha il pulsante di
  condivisione del bot come JSON (`ACTION_SEND`). Da Impostazioni puoi
  aggiungere il browser Playwright ai bot (`POST /api/mcp`). L'elenco resta
  leggibile anche senza rete: l'app salva l'ultima copia scaricata.
- **Pipeline**: avvio di una pipeline tra tre bot (idee → sviluppo →
  revisione → report), scelta dell'idea, avanzamento con indicatore a
  passi, lettura di sviluppo/revisione/report ed eliminazione. Lo stato si
  aggiorna ogni 6 secondi, come nel pannello web.
- **Sci**: sezione per registrare l'uscita con il pulsante grande *Avvia* / *Ferma*. Durante la registrazione un servizio in primo piano con notifica fissa continua anche a schermo spento e legge la posizione GPS (distanza, velocità attuale e massima, quota, dislivello in discesa e in salita) e il barometro, se il telefono ce l'ha, per una quota più stabile. I calcoli scartano i punti GPS imprecisi o troppo vicini, contano km totali, tempo in movimento, velocità media e massima, dislivello in discesa, discese stimate e salvano la traccia. Lo storico resta sul telefono (data, km, dislivello, durata, mappa con il percorso, eliminazione con conferma). La sezione ha una mappa grande e vettoriale (OpenFreeMap con OpenMapTiles e dati OpenStreetMap) con le piste da sci OpenSnowMap e le cime con quota, nitida a ogni zoom; segue il tema dell'app: con i temi scuri usa lo stile scuro, con il tema chiaro quello chiaro. La mappa segue il GPS e disegna il percorso in diretta (rosa con bordo bianco il percorso, verde la partenza, rosso l'arrivo, pallino blu con alone e cerchio di precisione la posizione attuale); si usa con trascinamento e pizzico, con i pulsanti + e − per lo zoom, *Ricentra* se la sposti e *Ingrandisci* per lo schermo intero. La posizione attuale si vede anche prima di Avvia. Nello storico *Mostra traccia* apre la mappa con l'uscita già inquadrata. La mappa si scarica con la rete e resta in cache; senza rete la traccia si vede lo stesso. Crediti: mappa © OpenFreeMap · © OpenMapTiles · dati © OpenStreetMap, piste © OpenSnowMap (CC-BY-SA). Lo storico ha anche *Esporta GPX* su ogni uscita: salva un file GPX 1.1 valido (track con punti, orario, quota e velocità dove disponibili, in estensione `nokk:speed`) e apre il selettore *Condividi con* di Android; funziona senza rete. Nella sezione Sci la scheda *Record* mostra i primati personali (distanza massima, dislivello positivo massimo, velocità massima, discesa più lunga in metri di dislivello) con la data dell'uscita in cui sono stati fatti e si aggiorna a ogni uscita salvata. Nello storico *Confronta uscite* fa scegliere due uscite e mostra distanza, dislivello in discesa, durata, velocità media e massima con la differenza in percentuale della prima rispetto alla seconda («non disponibile» se manca un dato). La *fine uscita automatica* (Impostazioni → 5, 10, 20 minuti o Mai; 10 di default) ferma la registrazione se la velocità resta sotto 1 km/h per la soglia scelta, salva l'uscita e manda la notifica «Uscita salvata» con distanza, dislivello in discesa e durata; in sosta la schermata Sci mostra che il fermo automatico è in attesa e quanto manca. Senza segnale GPS per oltre 2 minuti la registrazione non si ferma da sola.
- **Voce in cuffia (hey nokk)**: puoi dire «hey nokk», fare una domanda e sentire la risposta ad alta voce nelle cuffie; la musica va in pausa e riparte dopo la risposta. La parola di attivazione usa Vosk con il modello italiano piccolo (circa 50 MB), scaricato una volta dalla sezione Sci: dopo il download funziona **senza rete**. Lo stesso flusso vale in due casi. *Durante lo Sci*: l'ascolto è attivo mentre la registrazione Sci è in corso; l'interruttore è in *Impostazioni → Voce in cuffia (hey nokk)*; il pulsante *Ascolta* nella notifica fissa e una pressione del tasto play/pausa delle cuffie avviano l'ascolto. *Fuori dallo Sci, con le cuffie*: con cuffie Bluetooth o con filo collegate l'ascolto resta attivo anche con l'app in background, con un servizio in primo piano e una notifica discreta (canale «Hey nokk con le cuffie», silenziosa, pulsante *Ascolta*); il servizio segue i cambi di uscita audio di Android (AudioDeviceCallback e AUDIO_BECOMING_NOISY) e si accende o si spegne da solo quando colleghi o scolleghi le cuffie. Senza cuffie l'ascolto è spento e il microfono non viene aperto. L'interruttore è in *Impostazioni → Hey nokk con le cuffie* (acceso di default): spegnendolo l'ascolto si ferma subito. Durante lo Sci la voce passa al servizio dello Sci e riprende a fine registrazione. Con le cuffie il tasto play/pausa resta alla musica. La domanda viene riconosciuta con il riconoscimento vocale di Android. Quando parte l'ascolto la musica va in pausa (tasto multimedia; se l'app musicale non si ferma, il volume viene abbassato solo per la risposta con il focus audio temporaneo) e riparte da sola dopo la risposta; senza musica non succede nulla. La risposta usa la sintesi vocale italiana di Android sul volume dei media; se è lunga legge l'inizio e un riassunto breve dei dati sci di oggi, mentre il testo intero resta nella chat. Durante la risposta la parola di attivazione è spenta. Per la domanda l'audio prova a usare il microfono delle cuffie Bluetooth (SCO) e poi torna normale; con il Bluetooth la pausa della musica parte prima del passaggio a SCO e il riconoscimento aspetta un attimo che la rotta sia pronta. Domanda e risposta compaiono nella chat aperta. Quando parte l'ascolto suona un breve segnale di conferma nelle cuffie (interruttore in *Impostazioni → Suono di conferma «hey nokk»*, attivo di default), sintetizzato dall'app, senza file da scaricare. Se il server NOKK non è raggiungibile, «hey nokk» risponde comunque in locale con i dati già sul telefono (ora, dati sci, meteo solo se già in cache); per il resto risponde «NOKK sul PC non è raggiungibile, riprova quando è acceso». Opzionale: interruttore *Impostazioni → Modello locale per le domande* (spento di default) scarica una volta un modello locale (~547 MB, Qwen2.5-0.5B int8, pubblico senza login) per capire meglio le domande; il modello sceglie solo l'intenzione, i dati li mette il codice.
- **Approvazioni dal telefono**: quando un comando di NOKK aspetta il via libera, in chat compare la richiesta con il dettaglio del comando, la cartella di lavoro e i pulsanti *Approva* e *Rifiuta*. La chiamata è la stessa di NOKK CLI e del web: `POST /api/jobs/{id}/approval` con `{"action_id": ..., "approved": true|false}`. Dopo la scelta la scheda si aggiorna subito con l'esito (*Approvato da telefono* / *Rifiutato da telefono*) e la chat continua a mostrare l'avanzamento fino alla risposta. Se manca la rete o il server è spento, o se la richiesta è già stata decisa da un altro dispositivo o è scaduta, l'app mostra un messaggio in italiano e non si chiude; con un errore di rete si può riprovare. La schermata *Occhio* ha la sezione *Approvazioni in attesa* con il comando e i pulsanti accanto (dati da `GET /api/jobs` e `GET /api/jobs/{id}`). Se l'app è aperta in background arriva un avviso locale sul canale già usato da lavori e bot; il tocco apre direttamente la chat della richiesta. Le schede di approvazione restano solo sul telefono e non vengono sincronizzate con il server.
- **Dati sci nella chat**: con l'interruttore *Impostazioni → Dati sci nella chat* attivo, ogni messaggio inviato a NOKK porta in coda un riassunto compatto dei dati sci di oggi e dell'ultima uscita (per esempio «Dati sci di oggi: 12,4 km, dislivello in discesa 1850 m, ...»); il testo mostrato nella chat non cambia, il server resta quello di sempre. Senza uscite non si aggiunge nulla.
- **Occhio**: una schermata di riepilogo con tutto ciò che richiede
  attenzione: pipeline in corso, in attesa di scelta o in errore, bot che
  hanno fallito l'ultima esecuzione, attività in ritardo o in scadenza oggi e
  il prossimo evento. Ogni riga apre la sezione giusta; l'ultimo controllo è
  scritto in fondo, e la spunta sulle attività in ritardo o di oggi le segna
  come fatte. Il numero di cose da guardare compare come pallino sulla voce
  *Occhio*. Si aggiorna con l'icona in alto, all'ingresso nella
  schermata e con `nokk://eye`.
- **Piano personale**: sezione *Piano* con attività (scadenza, spunta,
  eliminazione) e calendario (eventi con data e ora), letti e salvati su
  `/api/planner`: gli stessi del pannello web. L'icona 🤖 su una riga porta
  l'attività nella chat, già scritta come domanda. Una copia del piano resta
  sul telefono: senza rete vedi l'ultima versione scaricata.
- **Ricerca**: dalla chat (icona lente) si cerca in una volta sola fra titoli
  e testi delle chat, attività del piano e bot; un risultato apre la sezione
  corrispondente.
- **Messaggi in attesa**: se scrivi senza rete il messaggio resta salvato sul
  telefono e parte da solo al primo ritorno della connessione (o toccando la
  barra "messaggi in attesa"). La coda tiene al massimo 20 messaggi.
- **Avvisi di lavori e bot**: con WorkManager l'app controlla ogni 15 minuti
  pipeline e bot e manda una notifica quando una pipeline finisce, si rompe o
  chiede una scelta, o quando un bot va in errore, e ricorda una volta al
  giorno le attività di oggi e quelle in ritardo. Un avviso non si ripete per
  lo stesso evento. L'interruttore è in *Impostazioni*; su Android 13+ serve il
  permesso notifiche, chiesto al primo avvio.
- **Più chat**: ogni conversazione ha titolo e cronologia propria e resta
  salvata sul telefono; l'elenco si apre da *Chat → icona elenco*, con nuova
  chat, rinomina (salvata anche sul server) ed eliminazione con conferma.
- **Widget**: cinque widget Glance. `NOKK · chat rapida` mostra l'ultima
  risposta con i pulsanti Apri chat / Bot; `NOKK · bot` elenca i primi bot
  con le scorciatoie Apri bot e Nuovo bot; `NOKK · pipeline` mostra topic e
  stato della pipeline più recente; `NOKK · chiedi` è una barra di ricerca
  che apre l'app con la casella di scrittura già attiva; `NOKK · occhio`
  mostra lo stato di pipeline, bot e piano con il pulsante Apri Occhio. Si
  aggiornano quando l'app cambia i dati.
- **Permessi**: all'avvio l'app legge `/api/session` e mostra solo le sezioni
  consentite (chat, piano, bot); un server che non conosce un permesso resta
  compatibile e non nasconde nulla. Per lo Sci l'app chiede posizione precisa,
  posizione in background se serve, notifiche, microfono, Bluetooth e servizio
  in primo piano con una spiegazione in italiano; se l'utente nega, il resto
  dell'app funziona (senza microfono resta la chat, senza voce in cuffia).
- **Connessione AI**: da *Impostazioni → Connessione AI* cambi provider e
  modello, l'indirizzo API (endpoint compatibili OpenAI e Ollama) e la chiave,
  come dal pannello web. Il pulsante *Verifica* controlla chiave e indirizzo e
  propone l'elenco modelli del provider. Le chiavi restano sul server: il
  telefono non le riceve mai indietro.
- **Tema**: *Segui sfondo* prende i colori dello sfondo del telefono
  (Material You, Android 12+), gli altri sono palette fisse: Nokk (viola e
  turchese, scuro), Ametista, Oceano, Foresta e Sabbia (chiaro). Si sceglie da
  Impostazioni, resta salvato e cambia anche le icone di sistema.
- **Impostazioni** a schede: account e server, tema, connessione AI, bot,
  widget, condivisione, approvazioni e uscita.
- **Condivisione dal telefono**: *Condividi → NOKK* da qualsiasi app (testo e
  link) e *NOKK* nel menu del testo selezionato (`ACTION_PROCESS_TEXT`).
  Il testo arriva già scritto nella chat, non viene inviato da solo.
- **Scorciatoie**: pressione prolungata sull'icona per *Nuova chat*, *Bot*,
  *Pipeline* e *Occhio*.
- **Deep link**: `nokk://chat?text=...`, `nokk://chat?id=<chat>`, `nokk://bots`,
  `nokk://bots?new=1`, `nokk://pipeline`, `nokk://eye`, `nokk://ski`.
- **Sessione**: login con nome utente e password; sul telefono resta solo il
  cookie di sessione, mai la password.

## Aggiornamenti

L'app si aggiorna da sola, senza Play Store: all'avvio e ogni volta che torni
nell'app (al massimo una volta ogni sei ore) legge l'ultima release del canale
configurato, confronta la versione con quella installata e mostra un avviso in
alto con le note. Il pulsante
*Aggiorna* scarica l'APK, verifica dimensione e SHA-256 dichiarati e apre
l'installer di sistema; i dati e la sessione restano.

- **Canale predefinito**: l'ultima release GitHub del progetto
  (`https://api.github.com/repos/MrFranz2010/nokk-mobile/releases/latest`). Si cambia da
  *Impostazioni → Aggiornamenti app → Cambia canale*; va bene qualsiasi JSON
  con la stessa forma (`tag_name`, `assets[].browser_download_url`).
- **Pubblicare una versione**: alza `versionCode` e `versionName` in
  `app/build.gradle.kts`, aggiorna `release-notes.md`, poi crea un tag
  `mobile-vX.Y` e pushalo. Il workflow `android` compila e pubblica la release
  con l'APK allegato; le note vengono da `release-notes.md` se presente. Ogni
  versione passa sempre da GitHub Releases, mai da un file nel repository.
- **Controlli prima della build**: il workflow esegue
  `.github/scripts/check-version.sh`. Se il tag `mobile-vX.Y` non corrisponde a
  `versionName`, o se `versionCode` non è maggiore di quello del tag
  precedente, la build si ferma. Così due release diverse non possono più
  avere la stessa versione.
- **Vecchio canale `ai`**: se nel repository c'è il secret `AI_REPO_TOKEN` (un
  token con il permesso di scrivere release su `MrFranz2010/ai`), la stessa
  release viene copiata anche lì con lo stesso tag e lo stesso APK. Serve
  finché ci sono telefoni con un'app precedente che legge gli aggiornamenti da
  `ai`. Quando non ce ne sono più, togli il passaggio «Copia la release nel
  repository ai» dal workflow e il secret.
- Su Android 8+ la prima installazione manuale richiede di consentire a NOKK
  l'installazione di app: l'app apre da sola la schermata giusta.

## Firma e aggiornamenti

Tutti gli APK — costruiti in locale o dalla CI — sono firmati con la stessa
chiave, `signing/nokk-release.jks` (alias `nokk`, password `nokk-mobile`). La
chiave è nel repository di proposito: senza una firma stabile Android rifiuta
l'aggiornamento sopra l'app installata con l'errore “pacchetto in conflitto con
un pacchetto esistente”, e l'aggiornamento automatico dall'app non potrebbe
funzionare. Non è una chiave segreta: serve solo a rendere ripetibile la firma
di un'app installata a mano.

Se in passato hai installato una versione firmata con la vecchia chiave di
debug (1.3 o precedenti), disinstallala una volta sola: dalla 1.4 in poi gli
aggiornamenti vanno sopra senza toccare dati e sessione.

## Requisiti

- Android 8.0 (API 26) o successivo.
- Server NOKK raggiungibile dal telefono: stessa rete locale
  (`http://192.168.x.x:8000`) oppure un indirizzo HTTPS pubblico.
- Per compilare: JDK 17 e Android SDK 35 (Android Studio li installa da solo).

## Build

```bash
./gradlew assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk` (`assembleRelease` per
quello pubblicato, `app/build/outputs/apk/release/app-release.apk`).

Installazione sul telefono collegato in USB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

In alternativa copia l'APK sul telefono e aprilo (serve consentire
l'installazione da origini sconosciute). L'APK di debug è firmato con la chiave
di debug: va bene per uso personale, non per il Play Store.

## Primo avvio

1. Apri NOKK Mobile.
2. Indirizzo del server, per esempio `http://192.168.1.10:8000`.
3. Nome utente e password impostati su NOKK.
4. Se il server usa HTTPS con certificato valido, scrivi `https://...`.

## Interfaccia

Temi chiari e scuri con superfici a schede e angoli arrotondati (il tema
predefinito segue lo sfondo del telefono); chat con fumetti distinti per NOKK
e l'utente e casella di scrittura sempre sopra la tastiera; schermata Bot con
ricerca, schede con azioni, modelli e pannello Pipeline; impostazioni
raggruppate per argomento.

L'app mobile copre le stesse operazioni del pannello web dei bot: creare,
modificare, eliminare, duplicare ed eseguire un bot, usarlo in chat e gestire
le pipeline. Restano sul computer solo le azioni che richiedono il terminale
o l'approvazione di un comando.

## Struttura

- `app/src/main/java/com/nokk/mobile/data/` — preferenze, client HTTP
  (`/api/login`, `/api/bots`, `/api/chat` + `/api/jobs/{id}`, approvazioni
  `/api/jobs/{id}/approval`), approvazioni (`Approval.kt`) e aggiornamenti
  (`Updater.kt`).
- `app/src/main/java/com/nokk/mobile/notify/ApprovalNotify.kt` — avviso locale
  per le richieste di approvazione, sullo stesso canale di lavori e bot.
- `.github/workflows/android.yml` — test, build e pubblicazione dell'APK sui
  tag `mobile-v*`.
- `app/src/main/java/com/nokk/mobile/ui/` — schermate Compose.
- `app/src/main/java/com/nokk/mobile/widget/` — widget Glance (chat rapida,
  bot, pipeline, occhio).
- `app/src/main/java/com/nokk/mobile/notify/` — controllo periodico di
  pipeline e bot (`JobWatchWorker`) e notifiche.
- `app/src/main/java/com/nokk/mobile/ski/` — calcoli dell'uscita sci
  (`SkiCalc`), calcoli della mappa (`SkiMapCalc`), servizio in primo piano
  (`SkiService`) con GPS e barometro, fine automatica (`SkiAutoStop`), export
  GPX (`SkiGpx` puro, `GpxShare` con FileProvider), record personali
  (`SkiRecords`) e confronto uscite (`SkiCompare`).
- `app/src/main/java/com/nokk/mobile/ui/SkiMap.kt` — mappa della sezione Sci
  (MapLibre): base vettoriale OpenFreeMap (`liberty` chiaro, `dark` scuro), cime con quota, piste OpenSnowMap, traccia del percorso, posizione attuale con cerchio di precisione, zoom + / −, *Ricentra* e schermo intero; senza rete restano visibili traccia e marker.
- `app/src/main/java/com/nokk/mobile/data/SkiStore.kt` — storico uscite sci
  salvato sul telefono.
- `app/src/main/java/com/nokk/mobile/voice/` — voce in cuffia: macchina a stati
  (`VoiceAssistant`), parola «hey nokk» offline con Vosk (`WakeWordEngine`,
  `VoskModel`), sessione Android con TTS, pausa/ripresa musica e audio
  Bluetooth (`VoiceSession`), componente condiviso tra Sci e cuffie
  (`VoiceHost`), servizio in primo piano per l'ascolto con le cuffie
  (`HeadsetVoiceService`) e logica pura di interruttore e cuffie (`HeadsetGate`).
- `app/src/main/res/xml/` — scorciatoie, widget e politica di rete.

## Limiti noti

- L'ascolto con le cuffie parte quando c'è una sessione, il modello voce e il
  permesso microfono: cioè dopo aver aperto l'app, fatto il login e scaricato il
  modello. Se colleghi le cuffie col telefono appena riavviato, senza aver mai
  aperto NOKK, l'ascolto si accende al primo ritorno nell'app. Con l'app in
  background il servizio resta acceso e segue le cuffie da solo.
- La parola «hey nokk» resta quella di Vosk: in vento, musica alta o in tasca
  può sbagliare; il pulsante Ascolta nella notifica è l'alternativa.
- La fine uscita automatica usa i punti GPS: se il telefono non riceve il
  segnale per più di 2 minuti (per esempio in un tunnel), la registrazione non
  si ferma da sola e riprende a contare quando torna il segnale. Con «Mai»
  l'uscita si ferma solo a mano.
- Nel GPX 1.1 la velocità non è un campo standard: NOKK la scrive
  nell'estensione `nokk:speed` (m/s) dentro `<extensions>` del punto. Quota e
  orario sono nei campi standard `<ele>` e `<time>`. I punti senza quota o
  senza velocità li omettono.
- L'avviso di una nuova richiesta di approvazione arriva solo con l'app ancora
  viva in background (il job viene interrogato dalla chat, oppure l'elenco è in
  *Occhio*). Con l'app chiusa o per job nati dal web senza chat sul telefono
  serve una notifica push (Firebase), che oggi non c'è: il server tiene una
  richiesta in attesa per 120 secondi e poi la considera scaduta.
- Le schede di approvazione sono salvate solo sul telefono: il web e gli altri
  dispositivi vedono il comando nella chat ma non la scheda con l'esito.
- Gli avvisi nativi sono controlli periodici (ogni 15 minuti, minimo di
  Android): non sono push istantanee. Per quello servirebbe FCM con un
  progetto Firebase.
- Il traffico in chiaro è consentito per l'uso in rete locale. Fuori casa usa
  HTTPS (per esempio tramite il deploy hosting).
- Questo repository resta separato dal repository web di NOKK: usa solo le API
  esistenti, senza modifiche al server.
- L'APK è firmato con la chiave pubblica del repository: l'app controlla che
  l'APK scaricato abbia la stessa firma prima di passarlo all'installer.
