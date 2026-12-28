NOKK Mobile 1.60

Download del modello locale corretto:

- Il servizio di download usa il tipo di primo piano dataSync (richiesto su Android 14/15); prima crashava subito con InvalidForegroundServiceTypeException.
- Se il servizio non parte comunque, NOKK ripiega sul download dentro l'app, con notifica di avanzamento.
- Lo stato del download viene sempre scritto, anche in caso di errore; Impostazioni mostra il messaggio e permette di riprovare.
- Dopo il download vengono confrontati dimensione e SHA-256; se il file è già valido non viene riproposto il download.
- Avanzamento scritto al massimo ogni 500 ms e niente polling stretto, per evitare di scaldare il telefono.
- Il modello resta considerato scaricato finché il file è valido.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.


NOKK Mobile 1.59

Modello locale supportato e più leggero:

- Il modello Qwen 0.5B non è supportato da MediaPipe LLM Inference e faceva crashare il processo :llm: passaggio a Gemma 3 270M int8 (~304 MB), scaricabile da una fonte pubblica senza login.
- Il prompt passa dal formato ChatML di Qwen al formato Gemma (<start_of_turn>...).
- Log dell'esito del caricamento del modello in ErrorLog per capire se muore su create, session o generate.
- Chi ha già il vecchio file Qwen lo vede sostituito automaticamente (viene cancellato all'avvio).
- Testo e pulsante aggiornati al peso reale (~304 MB).

Installa sopra la versione precedente: uscite, storico e impostazioni restano.


NOKK Mobile 1.58

Modello locale che risponde davvero con il PC spento:

- Il limite di token del modello locale passa da 96 a 1024: prima il prompt superava il limite e il modello non rispondeva mai.
- Parametri di generazione ragionevoli per un modello piccolo (temperatura bassa, topK) e prompt di sistema più corto.
- Se generateResponse lancia un'eccezione, l'errore viene loggato in ErrorLog e il test del modello in Impostazioni lo mostra.
- Le regole offline non intercettano più frasi generiche (come «quanto fa 1+1» o «raccontami una barzelletta»): arrivano al modello locale. Le regole restano solo per saluti, ora, sci, meteo, batteria, posizione.
- Cronologia e chat restano; nessun crash.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.


NOKK Mobile 1.57

Modello locale che risponde a più domande di fila con il PC spento:

- Dopo la prima risposta il modello sul telefono continua a rispondere anche alle domande successive: il collegamento al processo del modello viene rifatto se si chiude o va in crash.
- Se il motore locale fallisce o restituisce una risposta vuota, NOKK ricarica il motore e riprova una volta.
- Se il modello non ce la fa davvero, il messaggio è «Il modello sul telefono non ha risposto, riprova.» e non parla del PC.
- Le risposte del modello hanno la nota «Risposta dal modello sul telefono:»; quelle delle regole restano «Risposta dal telefono (offline):».
- Cronologia e chat restano; nessun crash.
- Test unitari aggiornati.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.56

Chat con il modello sul telefono anche offline:

- Quando il server NOKK non risponde (rete, timeout, PC spento), il modello locale scrive lui la risposta nella chat, con la nota «Risposta dal telefono (offline)».
- Se il modello non è ancora scaricato, NOKK propone il download dall'app, con peso (~547 MB) e spazio necessario.
- Messaggi di stato chiari: modello in uso, modello non pronto, download in corso.
- Nessun crash e nessuna perdita di cronologia con il PC spento.
- Test unitari aggiornati.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.55

Chat offline più robusta con PC spento:

- «yo» e i saluti semplici hanno una risposta normale, senza tirare in mezzo PC o impostazioni.
- Se il modello locale è disattivato o il PC non risponde, NOKK lo dice una volta, chiaro, e poi continua da solo con ora e data, meteo, compiti salvati e dati sci.
- Mai due errori di fila e niente «il modello non ha capito la domanda» quando il modello non è raggiungibile.
- La risposta resta segnata «Risposta dal telefono (offline)» quando viene dal telefono.
- Nessun crash e nessuna perdita di cronologia con il PC spento.
- Test unitari aggiunti per PC spento + saluto, PC spento + domanda generica, modello disattivato.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.54

Compiti non diventano più sci:

- «Riassumi i compiti di oggi», «cosa devo fare», «to-do», «task» e «riassumi la giornata» vanno al piano/compiti, non ai dati sci.
- I dati sci si attivano solo con parole su sci, uscita, distanza, dislivello, velocità.
- Se non ci sono compiti salvati, NOKK risponde «Oggi non ci sono compiti.» senza tirare in mezzo lo sci.
- Test unitari aggiunti sul riconoscimento dell'intento.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.53

Modello locale che risponde davvero:

- Il modello locale ora non butta più la risposta: se produce testo, la chat la mostra (prima veniva scartata dal controllo "non ha capito").
- Messaggi più chiari: distingue modello disattivato, non scaricato, non caricabile, e "non ha capito".
- Nuovo pulsante "Prova modello (risposta grezza)" in Impostazioni per vedere cosa produce il modello.
- Il modello scrive i log grezzi (condivisibili dal log errori) per tracciare il percorso.
- Chat libera in italiano resta dopo le regole per ora, sci e meteo; i numeri li calcola il codice.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.52

Modello locale che chiacchiera:

- Con il PC spento, il modello locale non traduce più solo poche intenzioni: risponde anche alle chiacchiere e alle domande semplici in italiano, con un saluto per «ciao».
- Le regole veloci restano prima del modello per ora, sci e meteo: i dati li calcola il codice, il modello non inventa numeri.
- Il modello Qwen2.5-0.5B resta piccolo: risposte corte (max ~96 token) e il messaggio «Risposta dal telefono (offline)» compare mentre genera.
- Il messaggio «Il PC non risponde» compare solo se il modello non è scaricato o non si carica, con indicazione di cosa fare.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.51

Modello locale che capisce davvero:

- Il prompt al modello locale usa ora il formato chat (ChatML) atteso da Qwen2.5-Instruct, con istruzioni chiare ed esempi in italiano; prima mancava il template e il modello non seguiva le istruzioni.
- La frase viene normalizzata (minuscolo, punteggiatura, spazi) prima della classificazione, e ci sono più tentativi (frase originale e normalizzata) prima di rispondere «non ho capito».
- Le regole riconoscono più forme italiane e dialettali semplici per ora, sci e meteo.
- Il controllo del file scaricato verifica nome, dimensione esatta (546.660.344 byte) e SHA-256, così un file completo non viene chiesto di nuovo e un file corrotto viene riscaricato.
- Modello invariato: Qwen2.5-0.5B-Instruct (0,49 miliardi di parametri, instruct, non base), ~547 MB, fonte pubblica senza login.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.50

Impostazioni esportabili e tema chiaro/scuro/automatico:

- In Impostazioni c'è «Esporta e importa impostazioni»: salva le impostazioni in un file JSON o in un testo da copiare, e le rimette da quel file o testo. Errori chiari se il testo non è valido.
- Tema chiaro, scuro o automatico (segue il sistema), salvato in locale e applicato a tutta l'app.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.49

Sci: ricalcolo storico preserva la traccia e normalizza la quota:

- Il ricalcolo delle uscite già salvate (anche degli anni precedenti) non tocca più i punti GPS originali: la traccia sulla mappa resta identica, mentre i numeri (discese, metri di discesa, distanza, velocità massima, tempi) vengono ricalcolati con l'algoritmo attuale.
- Le uscite vecchie con sola quota GPS vengono normalizzate usando la quota GPS quando manca quella barometrica, così dislivello e discese tornano corretti anche per le sessioni degli anni precedenti.
- Versione di ricalcolo portata a 149: lo storico viene rianalizzato al primo avvio e all'apertura della sezione Sci.
- Esporta GPX: il pulsante «Esporta GPX» in ogni scheda dello storico salva un file GPX 1.1 valido e apre il selettore «Condividi con» di Android, compatibile con Slopes e gli altri importatori.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.48

Sci: ricalcolo automatico dello storico e versione visibile:

- Le uscite già salvate vengono rianalizzate con il calcolo attuale all'avvio e all'apertura della sezione Sci, e i record (distanza massima, dislivello positivo massimo, velocità massima, discesa più lunga) vengono ricalcolati dai valori nuovi. Non restano più numeri del vecchio calcolo.
- L'app salva i punti GPS grezzi di ogni uscita, quindi una correzione futura del calcolo si può applicare anche alle uscite vecchie.
- Nella sezione Sci compare la versione installata (v1.48), per capire subito con quale versione sta girando.
- I numeri del 24/12 vengono riallineati ai valori v1.47 (8 discese, ~2687 m di discesa, ~14,4 km). Le differenze residue rispetto a Slopes (20 discese / 4073 m sul dato salvato) erano dovute al vecchio calcolo non rilanciato sulle uscite già in archivio; se restano differenze dopo il ricalcolo, il tracciato registrato sul telefono va confrontato con il GPX esportato.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.47

Sci: dislivello e distanza dalle discese significative, pausa più precisa:

- Il dislivello in discesa e la distanza vengono calcolati solo sulle discese significative (almeno 30 m), escludendo tratti in piano, di raccordo e rumore da fermo: sul 24/12 il dislivello passa da 2791 a 2685 m (Slopes 2687) e la distanza da 14,8 a 14,4 km (Slopes 14,3).
- Il dislivello in salita viene dai tratti impianto: 2004 m (più vicino a Slopes).
- La pausa si conta solo dopo aver escluso le risalite: tempo di pausa 24,5 min (Slopes 22), tempo impianto 38,4 min (Slopes 39).
- Quota cima resta circa 50 m sopra Slopes: il GPX contiene solo quota GPS (ellissoidale); Slopes usa probabilmente quota barometrica o corretta con il geoide. Senza dati barometrici nel GPX non è possibile avvicinarsi oltre; in uso reale l'app usa il barometro se disponibile.
- Test aggiornato solo sul 24/12 (il 25/12 è stato cancellato dall'utente).

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.46

Sci: pausa rilevata con la velocità GPS e soglia discesa 30 m:

- Le soste vengono riconosciute usando la velocità riportata dal GPS (gpxtpx:speed) e non solo la velocità calcolata dai punti: pause sparse e lunghe sono ora classificate come PAUSA, anche con pochi punti.
- Le discese troppo piccole (meno di 30 m di dislivello) non vengono più contate: passa da 10 a 8 discese sulla giornata del 24/12, più vicino a Slopes.
- Tempi sci/impianto/pausa ricavati dai punti grezzi usando la velocità GPS, con intervalli lunghi (impianti) inclusi: i tempi si avvicinano ai valori di Slopes (24/12: sci ~72 min, impianto ~36 min, pausa ~27 min).
- Test con i due GPX reali di Passo Rolle (24 e 25 dic 2026) con tolleranze ragionevoli.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.45

Sci: numeri più vicini a Slopes sulle uscite reali:

- Distanza, dislivello, tempi e velocità massima vengono calcolati dai tratti classificati (sci, impianto, pausa), non più da ogni singolo punto GPS: meno km e dislivello fantasma durante le risalite e le soste.
- Discese contate solo sui tratti sci con dislivello sufficiente; risalite e pause non creano discese false.
- Altitudine lisciata prima della classificazione, per ridurre i falsi segmenti da rumore.
- Tempi sci/impianto/pausa ricavati dalla segmentazione, più coerenti con la giornata.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.44

Correzione uscite fantasma e velocità:

- Non vengono più salvate sessioni da pochi secondi con distanza quasi zero o con un solo punto GPS.
- Velocità massima calcolata solo su picchi sostenuti (almeno 2-3 punti) e con intervalli GPS plausibili; i picchi isolati vengono scartati. Limite massimo circa 140 km/h.
- Ricalcolo automatico dello storico al primo avvio: le uscite del 24/12 vengono rianalizzate e i record assurdi (162 km/h, 4071 m) vengono corretti o rimossi.
- Record personali ignorano velocità oltre il limite plausibile.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.43

Tracker sci nella notifica e nella notch:

- Notifica in primo piano aggiornata ogni 2 secondi circa con velocità attuale, quota, stato (Sci/Impianto/Pausa).
- Notifica espansa con distanza, durata, dislivello in discesa, numero di discese e velocità massima.
- Azioni sulla notifica: Pausa/Riprendi e Termina sessione; toccando si apre NOKK Sci sulla mappa.
- Canale dedicato «Tracker sci», notifica persistente, silenziosa, visibile in notch anche su HyperOS.
- Se il permesso notifiche è negato, la registrazione continua comunque senza crash.

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.42

Sci: riconoscimento migliorato di discese, risalite e pause (ispirato a Ski Tracker / OpenTracks):

- Classificazione multi-segnale: velocità verticale lisciata, velocità orizzontale, curvatura della traccia e durata, non solo soglie fisse.
- Risalita in impianto riconosciuta per salita continua con velocità costante e traccia poco curva; i lift troppo veloci o che scendono vengono riclassificati.
- Pausa riconosciuta solo se la velocità resta bassa per almeno 30 secondi; le pause corte non spezzano una discesa.
- Segmenti troppo corti vengono assorbiti nel vicino; segmenti uguali vicini vengono uniti.
- Gestione dei buchi GPS (tunnel, cabinovie): interpolazione lineare tra l'ultimo punto buono e il primo dopo il salto, senza contare km finti.
- Velocità massima lisciata su 3 punti per evitare picchi da un singolo campione.
- Quota lisciata per il conteggio delle discese e nuove funzioni pure testabili (interpolazione buchi, lisciatura quota, cambi di direzione).

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.41

Sci: statistiche corrette con risalite escluse:

- La traccia viene segmentata in tratti sci, risalita in impianto e pausa; solo i tratti sciati contano per distanza, discesa e velocità massima.
- I picchi GPS impossibili (oltre 120 km/h) vengono scartati anche nella velocità massima.
- La quota viene lisciata nel conteggio delle discese per ridurre i falsi positivi.
- Tempi separati per sci, seggiovia e pausa, più discesa più alta e più lunga.
- Test con traccia simulata (discese alternate a risalite, rumore GPS e quota).

Installa sopra la versione precedente: uscite, storico e impostazioni restano.

NOKK Mobile 1.40

Modello locale che risponde davvero:

- Il messaggio quando il server non è raggiungibile ora dipende dal modello: se è scaricato non dice più «scaricalo», ma che il PC non risponde e il modello locale non ha capito la domanda.
- `LocalModelManager.classify` non disabilita più il modello per sempre dopo un timeout o un errore: riprova alla domanda successiva e scrive il motivo in ErrorLog (timeout, crash del processo `:llm`, file non leggibile).
- Primo caricamento del modello (547 MB) ha fino a 60 s; i successivi 15 s.
- Nelle Impostazioni, accanto a «Modello scaricato», la dimensione del file e un pulsante «Elimina e riscarica» per file rotto.
- Se il processo `:llm` va in crash, il motivo è nel log condivisibile.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.39

Download del modello locale più leggero:

- Il download del modello (~547 MB) gira in un processo separato, non nel processo principale, e non tocca il motore MediaPipe durante lo scaricamento.
- L'avanzamento si aggiorna al massimo ogni mezzo secondo, senza ridisegnare tutta la schermata a ogni blocco di byte.
- Download a flusso continuo con buffer normale, senza riaprire connessioni o ricalcolare hash; nessun retry aggressivo.
- Notifica "Download in corso, puoi chiudere l'app": il telefono può restare in tasca con lo schermo spento.
- Durante il download si riducono i lavori non necessari (sensore GPS/barometro Sci e hey nokk quando non servono).

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.38

Posizione sci più stabile:

- I punti GPS con precisione peggiore di 100 m o timestamp vecchio vengono scartati.
- I salti impossibili (oltre 60 km/h in salita, 120 km/h in discesa, o oltre 30 m in meno di un secondo) non spostano la posizione: restano in attesa e vengono accettati solo se i punti successivi li confermano.
- I punti scartati non contano in distanza, velocità massima e dislivello.
- La posizione mostrata usa una media mobile breve per ridurre il tremolio.
- Il filtro è applicato anche alla traccia inviata con SkiLiveShare e la mappa non disegna il segmento di salto.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.37

Avvio senza crash (WorkManager inizializzato a mano):

- WorkManager si inizializza esplicitamente in NokkApplication (Configuration.Provider + WorkManager.initialize), senza dipendere dall'auto-init via App Startup.
- L'auto-inizializzazione di WorkManager via InitializationProvider è disattivata nel manifest unito (tools:node="remove").
- scheduleJobWatch è avvolto in runCatching: anche se WorkManager fallisce, l'app parte e l'errore è scritto nel log.
- Corregge il crash all'avvio «WorkManager is not initialized properly» segnalato sulla v1.36.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.36

Avvio senza crash (processo :llm):

- L'app non chiama più WorkManager nel processo separato `:llm`: ora parte solo nel processo principale, dove WorkManager è inizializzato.
- In `NokkApplication.onCreate` le inizializzazioni di stato e `scheduleJobWatch` girano solo nel processo principale; il processo `:llm` non tocca WorkManager né il modello.
- Corregge il crash all'avvio «Unable to create application ... WorkManager is not initialized properly» segnalato sul log della v1.35.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.35

Modello locale isolato:

- Il modello locale ora gira in un processo Android separato (`:llm`). Se il motore nativo va in crash, muore solo quel processo: la chat resta aperta e mostra «Modello locale non disponibile».
- Se il processo del modello non risponde o è morto, il modello viene disabilitato e non viene riprovato a ogni messaggio.
- Risposte locali senza modello AI per ora, data, batteria e posizione (se disponibile). «Che ore sono» risponde sempre, anche senza modello.
- In Impostazioni aggiunto «Condividi log» e «Svuota log» per mandare il log degli errori.
- Log delle eccezioni non catturate su file.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.34

Modello locale (correzione crash):

- Il motore locale Qwen gira su un solo thread dedicato, con accesso serializzato, invece di essere chiamato dal thread della UI o in parallelo.
- buildOfflineReply e classify usano questo thread dedicato.
- Se il modello fallisce o lancia un errore, viene disabilitato per la sessione e la chat resta aperta con «Modello locale non disponibile».
- La risposta vocale e «hey nokk» usano lo stesso percorso protetto e non mostrano più il 530 del server.
- Controllo del file del modello invariato (nome Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task).

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.33

Chat offline (correzione):

- Qualsiasi errore del server (rete, 530, altro 5xx, timeout) prova prima la risposta locale del telefono.
- Se il telefono può rispondere (ora, sci, meteo in cache), mostra «Risposta dal telefono (offline)».
- Se non può rispondere, il messaggio è «Modello locale non pronto: scaricalo in Impostazioni.» con pulsante, non il codice 530.
- La logica è protetta da errori interni: la chat non si chiude e resta usabile.
- Vale anche per la voce durante lo Sci e per «Riprova l'ultimo messaggio».

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.32

Chat offline:

- Quando il server NOKK non risponde (rete assente, codice 530 o altro errore 5xx), la chat passa al modello locale e risponde con «Risposta dal telefono (offline)».
- Vale anche per «Riprova l'ultimo messaggio».
- Se il modello locale non è pronto o fallisce, il messaggio di errore è chiaro («Modello locale non pronto: scaricalo in Impostazioni.») con pulsante per scaricarlo, invece del codice 530.
- Il modello Qwen2.5-0.5B resta quello scaricato in precedenza; il controllo del file non è cambiato.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.31

Barra in basso:

- Tolta la sezione «Occhio» dalla barra e dalle schermate. Le approvazioni in attesa sono ora nella scheda Bot.
- La voce «Sci» compare da sola quando c'è una sessione Sci attiva o in stagione (dicembre-aprile). Fuori da questi casi sparisce dalla barra.
- In Impostazioni c'è «Mostra sempre Sci nella barra» per tenerla accesa tutto l'anno.
- Widget home, scorciatoie dell'icona e notifiche di sessione restano come sono.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.30

Condivisione posizione Sci:

- In Sci, durante una sessione, c'è «Condividi la mia posizione»: crea un link e apre il menu di condivisione Android (WhatsApp, messaggi, ecc.).
- L'app invia la posizione al canale ogni 20 secondi circa (latitudine, longitudine, quota, velocità, ora) finché la sessione è attiva o finché non fermi la condivisione.
- L'amico apre il link in una pagina web in italiano che mostra la posizione su mappa e la traccia, aggiornandosi da sola. Se la sessione è finita dice «condivisione terminata».
- Niente account, login o chiavi: usa il servizio pubblico e gratuito ntfy.sh; il canale è un codice casuale lungo.
- Interruttore in Impostazioni «Condivisione posizione Sci», spento di default: se spento non parte nessun invio.
- Gestione dei casi brutti: rete assente, link sbagliato, nessun crash, nessun invio se la condivisione è spenta.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.29

Notifica sessione Sci:

- Quando parte una sessione Sci (da app, widget o «hey nokk») compare una notifica «Sessione Sci avviata» con distanza e velocità, aggiornate al massimo ogni 30 secondi.
- La notifica ha le azioni «Termina» e «Apri» e resta anche con l'app in secondo piano (servizio in primo piano).
- Alla fine della sessione la notifica si aggiorna con il riepilogo dell'uscita (durata, distanza, dislivello) e poi si chiude.
- Se il permesso notifiche non è concesso, la sessione funziona lo stesso senza crash; il permesso si chiede al primo avvio dall'app.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.28

Mappa Sci offline:

- Nuova sezione in Sci «Mappa offline»: scarica la zona intorno alla tua posizione (circa 5 km) per usarla in montagna senza rete. Il download mostra progresso e peso stimato.
- Le zone scaricate si usano da sole quando non c'è rete; stato chiaro «Zone scaricate» e spazio usato.
- Puoi cancellare le zone per liberare spazio; se il download si interrompe o manca spazio, la zona non viene segnata come scaricata.
- Sessione, tap sulle piste e meteo (cache) continuano a funzionare come ora.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.27

Risposta breve a voce:

- Nuovo interruttore in Impostazioni «Risposta breve» (attivo di default): quando «hey nokk» risponde a voce, usa una sola frase breve con i numeri che servono, senza preamboli. La chat tiene il testo completo.
- Vale per risposte del server e offline: se la risposta è lunga viene accorciata prima di essere letta.
- Utile in discesa: ascolti in due o tre secondi.
- Invariati: widget Sci, hey nokk senza cuffie, modello locale, chat.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.26

«Hey nokk» anche senza cuffie:

- Nuovo interruttore in Impostazioni «Ascolta anche senza cuffie» (spento di default): usa il microfono del telefono per «hey nokk», come un assistente vocale. Se le cuffie sono collegate si usa il loro microfono.
- Con il PC spento o server non raggiungibile risponde con il percorso offline esistente (regole e modello locale), risposta segnata «Risposta dal telefono (offline)»; senza modello risposta breve che il server non è raggiungibile.
- Funziona in background con servizio in primo piano e notifica; senza permesso microfono l'interruttore resta spento con messaggio chiaro. Nessun ascolto quando è spento (batteria).
- Invariati: musica in pausa, risposta a voce, ripartenza musica, Sci, widget.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.25

Widget e scorciatoie per l'uscita Sci:

- Nuovo widget per la home: stato «Fuori pista» o «In corso», con distanza e velocità durante la sessione, e un pulsante grande per avviare o fermare l'uscita Sci. Si aggiorna quando la sessione cambia.
- Se mancano i permessi di posizione, il widget apre l'app sulla schermata Sci invece di rompersi; avvio e fine usano la stessa logica del servizio Sci.
- Scorciatoie sull'icona (pressione lunga): «Avvia uscita Sci» e «Ultima uscita».

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.24

Risposta offline anche nella chat scritta:

- Quando il server non risponde e l'interruttore «Modello locale per le domande» è acceso con il modello scaricato, la chat scritta usa lo stesso cervello offline (regole prima, poi il modello) e risponde con i dati del telefono, con una risposta breve.
- La risposta offline nella chat è segnata chiaramente come «Risposta dal telefono (offline)».
- Se il modello non è scaricato o l'interruttore è spento, resta il messaggio «NOKK sul PC non è raggiungibile» come prima.
- Invariati: voce / «hey nokk», pausa musica, TTS, registrazione Sci.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.23

Correzione del modello locale (v1.22):

- Il modello scaricabile non richiede più login: si usa Qwen2.5-0.5B-Instruct (quantizzato q8, ~547 MB) da litert-community su Hugging Face, Apache 2.0, indirizzo pubblico senza autenticazione.
- Il modello Gemma 3 1B precedente era su un repo gated (401) ed è stato scartato.
- Invariato il flusso: regole prima, poi il modello sceglie solo l'intenzione; i dati li mette il codice. Senza modello scaricato o su dispositivi non supportati restano le regole e il messaggio «NOKK sul PC non è raggiungibile».

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.22

Modello locale opzionale per le domande offline:

- Nuovo interruttore in Impostazioni → «Modello locale per le domande» (spento per impostazione predefinita). Aiuta a capire le domande dette con «hey nokk» quando il PC non è raggiungibile, senza inventare numeri: i dati (ora, quote, velocità, meteo) li mette il codice.
- Il flusso resta: prima le regole veloci di OfflineVoiceAnswer (v1.21); se non capiscono, il modello sceglie una delle poche intenzioni utili (ora, dati sci, meteo, non ho capito); altrimenti il messaggio «NOKK sul PC non è raggiungibile, riprova quando è acceso».
- Download una volta del modello (~555 MB) da una fonte gratuita e pubblica, con pulsante in Impostazioni e dimensione scritta prima del download. Se il download o il caricamento falliscono, nessun crash: restano le regole e il messaggio attuale.
- Attenzione a memoria e batteria: il modello si carica solo quando serve una domanda e si scarica dopo un po' di inattività; il servizio di ascolto in primo piano non cambia.
- Motore: MediaPipe LLM Inference (Google) con Gemma 3 1B int4 (.task). Senza modello scaricato o su dispositivi non supportati, tutto torna alle regole.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.21

Risposta offline quando «hey nokk» viene riconosciuto e il PC non è raggiungibile:

- Se il server NOKK non risponde (rete assente, timeout o PC spento), «hey nokk» risponde comunque in locale con i dati già sul telefono: ora attuale, dati dell'uscita sci in corso o dell'ultima uscita (distanza, tempo in movimento, velocità massima, dislivello, quota), e meteo solo se già in cache.
- Se la domanda riguarda qualcosa che il telefono non può sapere (comandi, calendario, memoria, ricerca), risponde con un messaggio breve: «NOKK sul PC non è raggiungibile, riprova quando è acceso».
- Invariati: pausa e ripresa della musica, TTS nelle cuffie, comportamento quando il server è raggiungibile, «hey nokk» con e senza cuffie, registrazione Sci, GPX, record, confronto.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.20

Suono di conferma quando «hey nokk» viene riconosciuto:

- Breve segnale (earcon) nelle cuffie: appena «hey nokk» viene riconosciuto e NOKK inizia ad ascoltare la domanda, suona un breve segnale acuto, così Franz sa che NOKK lo sta ascoltando. Il segnale è sintetizzato dall'app, senza file da scaricare.
- Il segnale arriva prima che parta l'ascolto vero e proprio della domanda e non copre la domanda; la musica resta in pausa e riparte dopo la risposta.
- Volume e routing: il segnale suona sul flusso media, quindi segue il volume dei media e arriva alle cuffie Bluetooth (o con filo) collegate.
- Interruttore in Impostazioni → «Suono di conferma «hey nokk»» (attivo di default): spegnendolo il segnale non suona più, mentre il resto del flusso (pausa musica, domanda, risposta) resta invariato.
- Invariati: pulsante «Ascolta» nella notifica, tasto play/pausa delle cuffie, pausa e ripresa automatica della musica, risposta TTS, «hey nokk» fuori dallo Sci e durante lo Sci, accensione/spegnimento automatico con le cuffie. Senza cuffie il microfono resta chiuso.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.19

«Hey nokk» con le cuffie più affidabile:

- Meno falsi avvii: la parola non parte più su un singolo frammento instabile. Serve che Vosk la riconosca in due risultati parziali consecutivi oppure in un risultato finale; i buffer troppo silenziosi (vento, rumore di fondo) vengono ignorati e non accumulano risultati.
- Riconoscimento più mirato: Vosk usa un lessico ristretto alla parola di attivazione e alle sue varianti («hey nokk», «hey nok», «ehi nok», «nokk», ecc.), così musica e rumore disturbano meno.
- Più sensibilità quando dici davvero «hey nokk»: il riconoscimento accetta anche risultati arrivati senza spazi e scarta solo le parole più lunghe (per esempio «nokia»); il motore si riprende da soli errori di lettura del microfono invece di fermarsi.
- Invariati: pulsante «Ascolta» nella notifica, tasto play/pausa delle cuffie, pausa e ripresa automatica della musica, risposta TTS, «hey nokk» fuori dallo Sci e durante lo Sci. Senza cuffie il microfono resta chiuso.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.18

Sci a schermo intero con mappa centrale:

- Mappa centrale: entrando in Sci la mappa occupa tutto lo spazio disponibile, subito grande, senza schede da ingrandire. Tolti il pulsante Avvia gigante in cima e il blocco di crediti sotto la mappa; i crediti restano in una riga piccola sul bordo. Controlli +, − e Ricentra come pulsanti rotondi sopra la mappa.
- Pannello in basso trascinabile: chiuso occupa una fascia bassa con maniglia e titolo; si trascina in su e si richiude trascinandolo giù. Dentro: Avvia/Ferma con tempo, distanza e dislivello durante la registrazione; voci per le tue sessioni (storico) e i record. Con registrazione in corso il pannello chiuso mostra tempo, distanza e Ferma, e la mappa segue il GPS.
- Tap sulle piste: toccando una pista si evidenzia e compare un pannello con nome (se disponibile), difficoltà, lunghezza calcolata, quota di partenza e arrivo, dislivello e meteo (temperatura, vento, cielo, neve fresca). Meteo da Open-Meteo (gratuito, senza chiave), con messaggio chiaro senza rete. Se lunghezza o nome non sono disponibili: «non disponibile».
- Tap sul resto della mappa: chiude il pannello della pista e apre il pannello in basso con le voci.
- Tema scuro coerente; funziona anche senza rete (mappa vettoriale in cache, traccia rosa, partenza, arrivo, pallino blu).

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.17

Mappa Sci più nitida e dettagliata:

- Base vettoriale: la mappa della sezione Sci e dello storico ora usa MapLibre con gli stili OpenFreeMap (dati OpenMapTiles e OpenStreetMap). È vettoriale, quindi resta nitida a ogni zoom e su ogni schermo, invece di ingrandire tessere a bassa risoluzione; si può ingrandire fino allo zoom 19.
- Tema scuro nativo: con i temi scuri l'app usa lo stile scuro di OpenFreeMap al posto del filtro colore; con il tema chiaro usa lo stile chiaro.
- Più dettagli in montagna: le cime mostrano nome e quota; restano le piste da sci OpenSnowMap (linee colorate), il percorso rosa con bordo bianco e ombra, partenza verde, arrivo rosso, pallino blu con alone e cerchio di precisione.
- Funzioni invariate: trascinamento e pizzico, pulsanti + e −, «Ricentra», «Ingrandisci» a schermo intero, posizione visibile prima di Avvia. Senza rete restano visibili traccia e marker, non la mappa di base. Crediti: mappa © OpenFreeMap · © OpenMapTiles · dati © OpenStreetMap, piste © OpenSnowMap (CC-BY-SA).

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.16

Mappa Sci più grande, più chiara e comoda:

- Mappa più grande: nella sezione Sci passa da 240 a 380 dp di altezza; nello storico, con «Mostra traccia», da 220 a 330 dp. Il pulsante «Ingrandisci» apre la mappa a schermo intero, con «Riduci» per tornare indietro.
- Più comoda da usare: pulsanti + e − per lo zoom (oltre a pizzicare e trascinare), pulsante «Ricentra» se sposti la mappa, zoom massimo portato a 19 per vedere più dettagli, cache delle tessere più capiente (200 MB) per avere più mappa anche senza rete.
- Tema scuro: la mappa segue il tema dell'app. Con i temi scuri (Nokk, Ametista, Oceano, Foresta o Segui sfondo scuro) le tessere OpenStreetMap diventano scure, mentre piste, percorso e indicatori restano colorati. Con il tema chiaro la mappa resta chiara.
- Indicatore di posizione: pallino blu con anello bianco e alone, visibile anche prima di Avvia (posizione del telefono) e durante la registrazione; intorno compare il cerchio azzurro della precisione del GPS.
- Tratto percorso più leggibile: linea rosa più spessa con bordo bianco e ombra, disegnata lungo tutto il percorso (fino a 1500 punti prima di ridurla), con partenza verde e arrivo rosso.

Installa sopra la versione precedente: chat, bot, uscite sci, storico, voce in cuffia e sessione restano.

NOKK Mobile 1.15

Sezione Sci più utile dopo l'uscita:

- Fine uscita automatica: se durante la registrazione la velocità resta sotto 1 km/h per il tempo scelto, lo Sci si ferma da solo, salva l'uscita nello storico e manda la notifica «Uscita salvata» con distanza, dislivello in discesa e durata. In sosta la schermata Sci mostra che il fermo automatico è in attesa e quanto manca. La soglia si sceglie in Impostazioni → «Fine uscita automatica»: 5, 10, 20 minuti o Mai (10 minuti di default). Nessun avviso prima del fermo, solo la notifica finale. Con il segnale GPS perso la registrazione non si ferma da sola.
- Export GPX: nella scheda di ogni uscita dello storico c'è «Esporta GPX». Salva un file GPX 1.1 valido (track con punti, orario, quota e velocità dove disponibili) e apre il selettore «Condividi con» di Android. Funziona senza rete: il file nasce sul telefono.
- Record personali: nuova scheda «Record» nella sezione Sci con distanza massima, dislivello positivo massimo, velocità massima e discesa più lunga (in metri di dislivello), con il valore e la data dell'uscita in cui è stato fatto. Si aggiornano quando salvi un'uscita.
- Confronto uscite: nello storico «Confronta uscite», scegli due uscite e vedi distanza, dislivello in discesa, durata, velocità media e massima affiancate, con la differenza in percentuale della prima rispetto alla seconda. Se un dato manca: «non disponibile». I record e il confronto usano anche le uscite già salvate sul telefono.

Installa sopra la versione precedente: chat, bot, uscite sci, mappa, voce in cuffia e sessione restano.
