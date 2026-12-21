NOKK Mobile 1.14

- «Hey nokk» funziona sempre, non solo durante lo Sci: con cuffie Bluetooth o con filo collegate l'ascolto resta attivo anche fuori dallo Sci e con l'app in background. Di' «hey nokk», fai la domanda: la musica va in pausa, NOKK risponde in cuffia e la musica riparte.
- Senza cuffie collegate l'ascolto resta spento e il microfono non viene aperto.
- Il servizio in primo piano usa una notifica discreta (canale «Hey nokk con le cuffie», silenziosa) con il pulsante Ascolta. Si accende e si spegne da solo quando colleghi o scolleghi le cuffie, grazie ai cambi di uscita audio di Android (AudioDeviceCallback e AUDIO_BECOMING_NOISY).
- Nuovo interruttore in Impostazioni → «Hey nokk con le cuffie», acceso di default: spegnendolo l'ascolto si ferma subito. L'interruttore «Voce in cuffia (hey nokk)» resta per la registrazione Sci.
- Durante lo Sci la voce passa al servizio dello Sci e torna all'ascolto con le cuffie a fine registrazione. Con le cuffie il tasto play/pausa resta al lettore musicale: per la domanda si usa la parola o il pulsante Ascolta nella notifica.
- Con le cuffie Bluetooth la musica va in pausa prima del passaggio al microfono delle cuffie (SCO) e il riconoscimento aspetta un attimo che la rotta sia pronta, poi l'audio torna normale.
- Lo stesso codice della voce (parola Vosk, domanda, sintesi vocale, pausa e ripresa della musica) è condiviso tra Sci e ascolto con le cuffie. Modello Vosk e download restano come prima.

Installa sopra la versione precedente: chat, bot, uscite sci e sessione restano.
