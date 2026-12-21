NOKK Mobile 1.13

- Approva o rifiuta i comandi che richiedono il via libera direttamente dal telefono. In chat, quando un job è in attesa, compare la richiesta con il comando, la cartella di lavoro e i pulsanti Approva e Rifiuta.
- Dopo la scelta la scheda si aggiorna subito con l'esito («Approvato da telefono» o «Rifiutato da telefono») e la chat continua a mostrare l'avanzamento fino alla risposta. La stessa rotta del server usata da NOKK CLI e dal web (`POST /api/jobs/{id}/approval` con `action_id` e `approved`).
- Errori chiari in italiano, senza chiudere la chat: niente rete o server spento (la richiesta resta e puoi riprovare), richiesta già decisa da un altro dispositivo o scaduta, richiesta non più esistente.
- Nuova sezione «Approvazioni in attesa» nella schermata Occhio, con il comando e i pulsanti Approva e Rifiuta accanto. L'elenco arriva da `GET /api/jobs` e `GET /api/jobs/{id}`; il pallino di Occhio conta anche queste richieste.
- Avviso locale quando arriva una richiesta di approvazione con l'app aperta in background: usa il canale già presente di lavori e bot e il tocco apre direttamente quella chat. Nessun Firebase.
- Le schede di approvazione restano salvate sul telefono insieme alla chat e non vengono inviate al server.

Installa sopra la versione precedente: chat, bot, uscite sci e sessione restano.
