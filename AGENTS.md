# Istruzioni per chi lavora su NOKK Mobile

Questo repository contiene **solo** l'app Android di NOKK. Il server NOKK (le due
varianti web, desktop e hosting) vive nel repository `ai`:
<https://github.com/MrFranz2010/ai>. Non aggiungere qui file del server e non
modificare l'API: l'app usa le rotte esistenti (`/api/login`, `/api/chats`,
`/api/bots`, `/api/chat`, `/api/jobs/{id}`, `/api/planner`, `/api/updates`).

## Struttura

- `app/src/main/java/com/nokk/mobile/` — activity, view model, schermate Compose.
- `app/src/main/java/com/nokk/mobile/data/` — preferenze, client HTTP, sincronizzazione chat,
  approvazioni dei comandi (`Approval.kt`: richiesta, scheda in chat, esiti,
  errori; rotta `POST /api/jobs/{id}/approval` come NOKK CLI e web).
- `app/src/main/java/com/nokk/mobile/widget/` — widget Glance.
- `app/src/main/java/com/nokk/mobile/notify/` — controllo periodico di
  pipeline e bot con WorkManager e notifiche.
- `app/src/test/` — test unitari JVM (`ChatSyncTest`, `ProviderSettingsTest`,
  `UpdateVersionTest`, `OutboxTest`, `OverviewTest`, `SearchTest`,
  `JobSnapshotTest`, `RemindersTest`, `PlannerCacheTest`, `SignatureCheckTest`,
  `UpdateScheduleTest`, `SkiCalcTest`, `SkiMapCalcTest`, `SkiStoreTest`,
  `SkiAutoStopTest`, `SkiGpxTest`, `SkiRecordsTest`, `SkiCompareTest`,
  `ApprovalTest`, `VoiceAssistantTest`, `HeadsetVoiceTest`).
- `app/src/main/java/com/nokk/mobile/voice/` — voce in cuffia: parola "hey nokk"
  offline con Vosk, stato (`VoiceAssistant`), TTS e musica (`VoiceSession`),
  componente condiviso tra Sci e cuffie (`VoiceHost`), servizio in primo piano
  per l'ascolto con le cuffie (`HeadsetVoiceService`, `HeadsetGate`). La parola
  resta spenta senza cuffie fuori dallo Sci: non aprire il microfono a vuoto.
- `app/src/main/java/com/nokk/mobile/ski/` — calcoli dell'uscita sci (`SkiCalc`),
  calcoli della mappa (`SkiMapCalc`), servizio in primo piano (`SkiService`)
  con GPS e barometro, fine automatica (`SkiAutoStop`), export GPX (`SkiGpx`,
  `GpxShare`), record personali (`SkiRecords`) e confronto uscite
  (`SkiCompare`). Logica pura in `SkiAutoStop`/`SkiGpx`/`SkiRecords`/
  `SkiCompare`: niente Android, così si prova con tracce finte.
- `app/src/main/java/com/nokk/mobile/ui/SkiMap.kt` — mappa della sezione Sci
  (MapLibre, stili vettoriali OpenFreeMap: `liberty` col tema chiaro e `dark`
  con i temi scuri): cime con quota, piste OpenSnowMap (CC-BY-SA), traccia del
  percorso, posizione attuale con cerchio di precisione, zoom + / −, *Ricentra*
  e schermo intero. Le tessere si scaricano con la rete e restano in cache; non
  fare download in blocco (vietato dalle politiche dei server delle tessere).
  Senza rete lo stile minimo interno tiene visibili traccia e marker.
- `signing/nokk-release.jks` — chiave di firma pubblica e stabile. Deve restare
  nel repository: senza una firma stabile Android rifiuta l'aggiornamento.

## Build e test

```bash
./gradlew testDebugUnitTest assembleDebug
```

Serve JDK 17 e Android SDK 35. Il workflow `.github/workflows/android.yml` fa gli
stessi passi su ogni push e pubblica la release sui tag `mobile-v*`.

## Regole

- La versione sta in `app/build.gradle.kts` (`versionCode`, `versionName`): alza
  entrambe a ogni rilascio e aggiorna `release-notes.md`.
- Una versione si pubblica solo con un tag `mobile-vX.Y`, mai con un APK nel
  repository: l'app legge la release più recente di questo repository.
- Prima della build `.github/scripts/check-version.sh` rifiuta un tag che non
  corrisponde a `versionName` o che ripete il `versionCode` del tag precedente.
- Non inserire chiavi API, password o indirizzi del server nel codice.
