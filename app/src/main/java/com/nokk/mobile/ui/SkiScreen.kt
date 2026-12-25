package com.nokk.mobile.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nokk.mobile.BuildConfig
import com.nokk.mobile.ChatViewModel
import com.nokk.mobile.UiState
import com.nokk.mobile.ski.AutoStopState
import com.nokk.mobile.ski.GpxShare
import com.nokk.mobile.ski.SkiAutoStop
import com.nokk.mobile.ski.SkiCalc
import com.nokk.mobile.ski.SkiLive
import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiPisteCalc
import com.nokk.mobile.ski.SkiPisteInfo
import com.nokk.mobile.ski.SkiPisteService
import com.nokk.mobile.ski.SkiService
import com.nokk.mobile.ski.SkiWeatherParser
import com.nokk.mobile.ski.SkiOfflineMap
import com.nokk.mobile.ski.SkiLiveShare
import com.nokk.mobile.ski.encodeWeather
import com.nokk.mobile.ski.SkiStats
import com.nokk.mobile.voice.VoiceState
import com.nokk.mobile.ski.compareOutings
import com.nokk.mobile.ski.computeSkiRecords
import com.nokk.mobile.voice.HeadsetVoiceService
import com.nokk.mobile.voice.VoskModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun hasFineLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

private fun hasNotifications(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
}

private fun hasBackgroundLocation(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
}

private fun hasAudioPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

private fun voiceStateLabel(state: VoiceState): String = when (state) {
    VoiceState.OFF -> "Non in ascolto"
    VoiceState.WAKE_LISTENING -> "In ascolto di «hey nokk»"
    VoiceState.COMMAND_LISTENING -> "Ti ascolto… fai la domanda"
    VoiceState.WAITING_REPLY -> "Sto pensando alla risposta…"
    VoiceState.SPEAKING -> "Ti rispondo ad alta voce"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkiScreen(state: UiState, viewModel: ChatViewModel) {
    val context = LocalContext.current
    val offlineMap by SkiOfflineMap.state.collectAsStateWithLifecycle()
    val shareState by SkiLiveShare.state.collectAsStateWithLifecycle()
    val live by SkiLive.state.collectAsStateWithLifecycle()
    var hasLocation by remember { mutableStateOf(hasFineLocation(context)) }
    var notifOk by remember { mutableStateOf(hasNotifications(context)) }
    var backgroundOk by remember { mutableStateOf(hasBackgroundLocation(context)) }
    var audioOk by remember { mutableStateOf(hasAudioPermission(context)) }
    var modelInstalled by remember { mutableStateOf(VoskModel.isInstalled(context)) }
    var downloadingModel by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0) }
    var downloadError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var showRationale by remember { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<SkiOuting?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var wasRecording by remember { mutableStateOf(live.recording) }
    var compareMode by remember { mutableStateOf(false) }
    var compareIds by remember { mutableStateOf(listOf<String>()) }

    // Stato del pannello della pista toccata.
    var selectedPiste by remember { mutableStateOf<SkiPisteInfo?>(null) }
    var pisteLoading by remember { mutableStateOf(false) }
    var pisteError by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(
            initialValue = androidx.compose.material3.SheetValue.PartiallyExpanded,
        ),
    )

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> notifOk = granted }
    val backgroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        backgroundOk = granted
        if (!granted) {
            permissionMessage = "Posizione in background non concessa: la registrazione va avviata con l'app aperta. Con lo schermo spento il servizio continua comunque a leggere il GPS."
        }
    }
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasFineLocation(context)
        hasLocation = granted
        audioOk = hasAudioPermission(context)
        if (granted) {
            permissionMessage = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifications(context)) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasBackgroundLocation(context)) {
                backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
        } else {
            permissionMessage = "Permesso posizione negato: lo Sci non può leggere il GPS. L'app resta utilizzabile; puoi riprovare quando vuoi."
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshSki()
        modelInstalled = VoskModel.isInstalled(context)
    }
    LaunchedEffect(modelInstalled, audioOk) {
        if (modelInstalled && audioOk) HeadsetVoiceService.ensure(context)
    }
    LaunchedEffect(live.recording) {
        if (wasRecording && !live.recording) viewModel.refreshSki()
        wasRecording = live.recording
    }

    if (showRationale) {
        AlertDialog(
            onDismissRequest = { showRationale = false },
            title = { Text("Permessi per lo Sci") },
            text = {
                Text(
                    "Per registrare l'uscita NOKK legge la posizione GPS e, se il telefono ce l'ha, la pressione " +
                        "del barometro per una quota più stabile. Con lo schermo spento la registrazione continua " +
                        "con una notifica fissa. Il microfono serve per la voce in cuffia: dire «hey nokk» e fare " +
                        "la domanda. I dati restano sul telefono e vanno a NOKK solo come contesto dei messaggi in chat. " +
                        "Puoi negare i permessi: il resto dell'app funziona lo stesso.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRationale = false
                    val needed = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.RECORD_AUDIO,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        needed.add(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                    locationLauncher.launch(needed.toTypedArray())
                }) { Text("Consenti") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRationale = false
                    permissionMessage = "Permessi non concessi: lo Sci resta fermo finché non dai il permesso."
                }) { Text("Non ora") }
            },
        )
    }

    deleting?.let { outing ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Eliminare l'uscita?") },
            text = {
                Text(
                    "Uscita del ${formatOutingDate(outing.startedAt)} · ${SkiCalc.formatKm(outing.distanceM)} km. " +
                        "Verrà tolta dallo storico del telefono.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSkiOuting(outing.id)
                    if (expanded == outing.id) expanded = null
                    deleting = null
                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Annulla") }
            },
        )
    }

    BottomSheetScaffold(
        scaffoldState = sheetState,
        sheetPeekHeight = 170.dp,
        sheetContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Sci", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    if (live.recording) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE53935)),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("In corso", style = MaterialTheme.typography.labelMedium, color = Color(0xFFE53935))
                    }
                }

                // Avvia / Ferma
                Button(
                    onClick = {
                        if (live.recording) {
                            SkiService.stop(context)
                        } else {
                            if (!hasFineLocation(context)) {
                                showRationale = true
                            } else {
                                hasLocation = true
                                permissionMessage = null
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifications(context)) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                runCatching { SkiService.start(context) }.onFailure { error ->
                                    permissionMessage = "Registrazione non avviata: ${error.message ?: "errore sconosciuto"}."
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = if (live.recording) {
                        ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935), contentColor = Color.White)
                    } else {
                        ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White)
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Icon(
                        if (live.recording) Icons.Filled.Delete else Icons.Filled.Place,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (live.recording) "Ferma" else "Avvia",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (live.recording) {
                    Spacer(Modifier.height(8.dp))
                    if (!state.locationSharing) {
                        Text("Attiva «Condivisione posizione Sci» in Impostazioni per condividere.", style = MaterialTheme.typography.bodySmall)
                    } else if (!shareState.sharing) {
                        Button(onClick = {
                            val topic = SkiLiveShare.startSharing()
                            val link = SkiLiveShare.buildLink(topic)
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, link)
                            }
                            context.startActivity(android.content.Intent.createChooser(intent, "Condividi posizione"))
                        }) { Text("Condividi la mia posizione") }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Condivisione attiva", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { SkiLiveShare.stopSharing() }) { Text("Ferma condivisione") }
                        }
                    }
                }

                if (live.recording) {
                    val stats = live.stats
                    SkiCard {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                SkiCalc.formatKm(stats.distanceM),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("km", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.weight(1f))
                            Text(
                                SkiCalc.formatDuration(if (live.recording) live.elapsedMs else stats.movingMs),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Dislivello in discesa ${SkiCalc.formatMeters(stats.descentM)} m · in salita ${SkiCalc.formatMeters(stats.ascentM)} m",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (!hasLocation || !notifOk || !audioOk) {
                    SkiCard {
                        Text("Permessi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            buildString {
                                append("Posizione: ").append(if (hasLocation) "concessa" else "negata")
                                append(" · Notifiche: ").append(if (notifOk) "concesse" else "negate")
                                append(" · Microfono: ").append(if (audioOk) "concesso" else "negato")
                                append(" · Background: ").append(if (backgroundOk) "concesso" else "non concesso")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showRationale = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Consenti permessi") }
                    }
                }

                permissionMessage?.let { message ->
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                live.error?.let { message ->
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                // Uscita in corso / stats
                val stats = live.stats
                SkiCard {
                    Text("Uscita in corso", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(SkiCalc.formatKm(stats.distanceM), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(4.dp))
                        Text("km", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.weight(1f))
                        Text(SkiCalc.formatDuration(if (live.recording) live.elapsedMs else stats.movingMs), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (live.recording && live.waitingForGps) {
                        Text("Cerco il segnale GPS…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (live.recording) {
                        val autoStop = AutoStopState(
                            enabled = live.autoStopMinutes > 0,
                            idle = live.autoStopIdle,
                            remainingMs = live.autoStopRemainingMs,
                            shouldStop = false,
                        )
                        SkiAutoStop.pendingLabel(autoStop, live.autoStopMinutes)?.let { label ->
                            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    StatGrid(
                        listOf(
                            "Velocità attuale" to "${SkiCalc.formatKmh(stats.currentSpeedMps)} km/h",
                            "Velocità massima" to "${SkiCalc.formatKmh(stats.maxSpeedMps)} km/h",
                            "Media in movimento" to "${SkiCalc.formatKmh(stats.avgSpeedMps)} km/h",
                            "Tempo in movimento" to SkiCalc.formatDuration(stats.movingMs),
                            "Tempo sci" to SkiCalc.formatDuration(stats.skiMs),
                            "Tempo seggiovia" to SkiCalc.formatDuration(stats.liftMs),
                            "Tempo pausa" to SkiCalc.formatDuration(stats.pauseMs),
                            "Quota" to (stats.altitudeM?.let { "${SkiCalc.formatMeters(it)} m" } ?: "—"),
                            "Dislivello discesa" to "${SkiCalc.formatMeters(stats.descentM)} m",
                            "Dislivello salita" to "${SkiCalc.formatMeters(stats.ascentM)} m",
                            "Discese" to stats.descents.toString(),
                            "Discesa più alta" to "${SkiCalc.formatMeters(stats.maxDescentM)} m",
                            "Discesa più lunga" to "${SkiCalc.formatKm(stats.longestDescentM)} km",
                        ),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (live.barometer) "Barometro attivo: quota più stabile."
                        else "Senza barometro: quota dal GPS.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Voce
                SkiCard {
                    Text("Voce in cuffia", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    if (live.recording) {
                        Text(voiceStateLabel(live.voiceState), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                    }
                    if (!state.voiceAssistant) {
                        Text("Voce in cuffia spenta nelle Impostazioni: la parola «hey nokk» non è attiva. Il pulsante Ascolta nella notifica dello Sci e il tasto play delle cuffie funzionano lo stesso.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (!audioOk) {
                        Text("Manca il permesso microfono: la parola «hey nokk» e la domanda a voce non sono disponibili. Premi Consenti permessi qui sopra.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (!modelInstalled) {
                        Text("Scarica una volta il modello voce italiano (circa 50 MB) con la rete: dopo, la parola «hey nokk» funziona senza rete mentre registri lo Sci e, con le cuffie collegate, anche fuori dallo Sci (Impostazioni → Hey nokk con le cuffie).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                if (downloadingModel) return@OutlinedButton
                                downloadingModel = true
                                downloadProgress = 0
                                downloadError = false
                                scope.launch {
                                    val ok = VoskModel.download(context) { percent ->
                                        if (percent >= 0) downloadProgress = percent else downloadError = true
                                    }
                                    downloadingModel = false
                                    modelInstalled = VoskModel.isInstalled(context) && ok
                                    if (!modelInstalled) downloadError = true
                                }
                            },
                            enabled = !downloadingModel,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(when { downloadingModel -> "Download modello voce: $downloadProgress% — puoi chiudere l'app."; else -> "Scarica modello voce" })
                        }
                        if (downloadError) {
                            Spacer(Modifier.height(4.dp))
                            Text("Download non riuscito: controlla la rete e riprova.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Text("Parola «hey nokk» pronta: funziona senza rete mentre registri e, con le cuffie collegate, anche fuori dallo Sci. Di' «hey nokk» e fai la domanda, oppure premi Ascolta nella notifica (o il tasto play/pausa delle cuffie). La musica va in pausa e riparte dopo la risposta.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Record
                val records = remember(state.skiOutings) { computeSkiRecords(state.skiOutings) }
                SkiCard {
                    Text("Record", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    if (records.isEmpty) {
                        Text("I record personali compaiono dopo la prima uscita salvata.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("I migliori risultati di tutte le uscite salvate sul telefono, con la data dell'uscita.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        val recordRows = listOf(
                            Triple("Distanza massima", records.maxDistanceM?.let { "${SkiCalc.formatKm(it.value)} km" }, records.maxDistanceM?.atMs),
                            Triple("Dislivello positivo massimo", records.maxAscentM?.let { "${SkiCalc.formatMeters(it.value)} m" }, records.maxAscentM?.atMs),
                            Triple("Velocità massima", records.maxSpeedMps?.let { "${SkiCalc.formatKmh(it.value)} km/h" }, records.maxSpeedMps?.atMs),
                            Triple("Discesa più lunga", records.longestDescentM?.let { "${SkiCalc.formatMeters(it.value)} m di dislivello" }, records.longestDescentM?.atMs),
                        )
                        for ((label, value, atMs) in recordRows) {
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(value ?: "non disponibile", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                }
                                if (atMs != null) {
                                    Text(formatRecordDate(atMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                // Storico
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Storico uscite", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (state.skiOutings.size >= 2) {
                        TextButton(onClick = { compareMode = !compareMode; compareIds = emptyList() }) {
                            Text(if (compareMode) "Annulla confronto" else "Confronta uscite")
                        }
                    }
                }
                val compareOutingsSelected = compareIds.mapNotNull { id -> state.skiOutings.firstOrNull { it.id == id } }
                if (compareMode) {
                    Text(
                        if (compareOutingsSelected.size < 2) "Scegli due uscite da confrontare (${compareOutingsSelected.size}/2)."
                        else "Confronto pronto: la differenza è in percentuale della prima uscita rispetto alla seconda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (compareOutingsSelected.size == 2) {
                        CompareCard(left = compareOutingsSelected[0], right = compareOutingsSelected[1])
                    }
                }
                if (state.skiOutings.isEmpty()) {
                    SkiCard {
                        Text("Nessuna uscita salvata. Premi Avvia prima di scendere: a fine giornata premi Ferma e l'uscita compare qui.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    for (outing in state.skiOutings) {
                        OutingCard(
                            outing = outing,
                            expanded = expanded == outing.id,
                            onToggle = { expanded = if (expanded == outing.id) null else outing.id },
                            onDelete = { deleting = outing },
                            selectable = compareMode,
                            selected = outing.id in compareIds,
                            onSelect = {
                                compareIds = if (outing.id in compareIds) compareIds - outing.id
                                else if (compareIds.size < 2) compareIds + outing.id
                                else compareIds
                            },
                            onExport = {
                                runCatching { GpxShare.share(context, outing) }.onFailure {
                                    Toast.makeText(context, "Non riesco a esportare il GPX.", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                }

                Text(
                    "Mappa © OpenFreeMap · © OpenMapTiles · dati © OpenStreetMap · piste © OpenSnowMap (CC-BY-SA)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Card {
                    Column(Modifier.padding(12.dp)) {
                        Text("Mappa offline", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (offlineMap.hasOffline)
                                "Zone scaricate: ${offlineMap.zones.size} · spazio ${offlineMap.totalBytes / (1024 * 1024)} MB. La mappa usa i dati scaricati quando non c'è rete."
                            else "Nessuna zona scaricata: in montagna scarica prima la zona.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (offlineMap.status == com.nokk.mobile.ski.OfflineDownloadStatus.DOWNLOADING) {
                            Spacer(Modifier.height(6.dp))
                            androidx.compose.material3.LinearProgressIndicator(progress = { offlineMap.progress / 100f }, modifier = Modifier.fillMaxWidth())
                            Text("Download ${offlineMap.progress}%", style = MaterialTheme.typography.labelSmall)
                        }
                        offlineMap.error?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val last = live.points.lastOrNull()
                                val latLon = if (last != null) last.lat to last.lon
                                else {
                                    val lm = context.getSystemService(android.location.LocationManager::class.java)
                                    val loc = lm?.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                                        ?: lm?.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
                                    loc?.latitude to loc?.longitude
                                }
                                val lat = latLon?.first
                                val lon = latLon?.second
                                if (lat == null || lon == null) {
                                    Toast.makeText(context, "Posizione non disponibile: accendi il GPS.", Toast.LENGTH_SHORT).show()
                                } else {
                                    scope.launch {
                                        val d = 0.05
                                        SkiOfflineMap.downloadZone(context, lat - d, lat + d, lon - d, lon + d, 10.0, 15.0, "Zona")
                                    }
                                }
                            }, enabled = offlineMap.status != com.nokk.mobile.ski.OfflineDownloadStatus.DOWNLOADING) {
                                Text("Scarica zona intorno a me")
                            }
                            if (offlineMap.hasOffline) {
                                OutlinedButton(onClick = {
                                    offlineMap.zones.forEach { SkiOfflineMap.deleteZone(context, it.id) }
                                }) { Text("Cancella zone") }
                            }
                        }
                        Text(
                            "Stima zona ~5 km: ${SkiOfflineMap.estimateSizeBytes(0.0,0.0,0.0,0.0,10.0,15.0)/ (1024*1024)} MB (indicativa).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        },
        content = { _ ->
            Box(Modifier.fillMaxSize()) {
                key(live.recording) {
                    SkiTrackMap(
                        points = live.points,
                        live = true,
                        hint = when {
                            live.recording && live.points.isEmpty() -> "Cerco il segnale GPS…"
                            !live.recording && live.points.isEmpty() -> "Premi Avvia: la mappa segue il GPS e disegna il percorso."
                            else -> null
                        },
                        modifier = Modifier.fillMaxSize(),
                        onMapTap = { lat, lon ->
                            scope.launch {
                                pisteLoading = true
                                pisteError = null
                                selectedPiste = null
                                val pistes = SkiPisteService.fetchPistes(lat, lon)
                                val nearest = SkiPisteCalc.nearestPiste(lat, lon, pistes, 30.0)
                                if (nearest == null) {
                                    pisteLoading = false
                                    runCatching { sheetState.bottomSheetState.expand() }
                                } else {
                                    val geom = nearest.geometry
                                    val elevations = runCatching {
                                        SkiPisteService.fetchElevations(
                                            listOf(geom.first().lat to geom.first().lon, geom.last().lat to geom.last().lon),
                                        )
                                    }.getOrDefault(listOf(null, null))
                                    selectedPiste = SkiPisteInfo(
                                        piste = nearest,
                                        lengthM = SkiPisteCalc.lengthMeters(geom),
                                        startElevationM = elevations.getOrNull(0),
                                        endElevationM = elevations.getOrNull(1),
                                    )
                                    pisteLoading = false
                                    scope.launch {
                                        val w = SkiPisteService.fetchWeather(geom[geom.size / 2].lat, geom[geom.size / 2].lon)
                                        (context.applicationContext as? com.nokk.mobile.NokkApplication)?.prefs?.weatherCache =
                                            w?.encodeWeather().orEmpty()
                                        selectedPiste = selectedPiste?.copy(
                                            weather = w,
                                            weatherError = if (w == null) "Meteo non disponibile: controlla la rete." else null,
                                        )
                                    }
                                }
                            }
                        },
                        selectedPiste = selectedPiste?.piste?.geometry ?: emptyList(),
                    )
                }

                // Controlli rotondi sopra la mappa
                if (live.recording) {
                    // Ricentra handled inside SkiTrackMap? It shows Ricentra button when !follow. Keep not duplicate.
                }

                Text(
                    "Mappa © OpenFreeMap · © OpenMapTiles · dati © OpenStreetMap · piste © OpenSnowMap (CC-BY-SA)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 180.dp, end = 8.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )

                // Pannello info pista
                if (pisteLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
                pisteError?.let { err ->
                    Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                        SkiCard { Text(err, color = MaterialTheme.colorScheme.error) }
                    }
                }
                selectedPiste?.let { info ->
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(12.dp)
                            .fillMaxWidth(),
                    ) {
                        SkiCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    info.piste.name ?: "Pista senza nome",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { selectedPiste = null }) { Text("Chiudi") }
                            }
                            Text(
                                "Difficoltà: ${info.piste.difficulty ?: "non disponibile"}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                "Lunghezza: ${SkiCalc.formatMeters(info.lengthM)} m",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                "Quota partenza: ${info.startElevationM?.let { "${SkiCalc.formatMeters(it)} m" } ?: "non disponibile"} · " +
                                    "arrivo: ${info.endElevationM?.let { "${SkiCalc.formatMeters(it)} m" } ?: "non disponibile"}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            val elevGain = if (info.startElevationM != null && info.endElevationM != null) {
                                info.endElevationM - info.startElevationM
                            } else null
                            Text(
                                "Dislivello: ${elevGain?.let { "${SkiCalc.formatMeters(it)} m" } ?: "non disponibile"}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(6.dp))
                            val w = info.weather
                            if (w != null) {
                                Text("Meteo: ${SkiWeatherParser.weatherCodeLabel(w.weatherCode)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Temperatura ${w.temperatureC?.let { SkiCalc.formatMeters(it) + " °C" } ?: "non disponibile"} · " +
                                        "vento ${w.windKmh?.let { SkiCalc.formatMeters(it) + " km/h" } ?: "non disponibile"}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    "Neve fresca: ${w.snowfallCm?.let { SkiCalc.formatMeters(it) + " cm" } ?: "non disponibile"}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            } else {
                                Text(info.weatherError ?: "Meteo non disponibile.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun SkiCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) { Column(Modifier.padding(14.dp)) { content() } }
}

@Composable
private fun StatGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in items.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in row) {
                    Column(Modifier.weight(1f)) {
                        Text(item.first, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(item.second, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OutingCard(
    outing: SkiOuting,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    selectable: Boolean = false,
    selected: Boolean = false,
    onSelect: () -> Unit = {},
    onExport: () -> Unit = {},
) {
    SkiCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectable) {
                Checkbox(checked = selected, onCheckedChange = { onSelect() })
                Spacer(Modifier.width(4.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(formatOutingDate(outing.startedAt), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "${SkiCalc.formatKm(outing.distanceM)} km · discesa ${SkiCalc.formatMeters(outing.descentM)} m · " +
                        "durata ${SkiCalc.formatDuration(outing.movingMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        StatGrid(
            listOf(
                "Salita" to "${SkiCalc.formatMeters(outing.ascentM)} m",
                "Velocità massima" to "${SkiCalc.formatKmh(outing.maxSpeedMps)} km/h",
                "Velocità media" to "${SkiCalc.formatKmh(outing.avgSpeedMps)} km/h",
                "Discese stimate" to outing.descents.toString(),
            ),
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onToggle) { Text(if (expanded) "Nascondi traccia" else "Mostra traccia") }
            TextButton(onClick = onExport) { Text("Esporta GPX") }
            Spacer(Modifier.weight(1f))
            if (outing.barometerUsed) {
                Text("Quota barometrica", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Elimina uscita", tint = MaterialTheme.colorScheme.error)
            }
        }
        if (expanded) {
            Spacer(Modifier.height(4.dp))
            if (outing.points.size < 2) {
                Text("Traccia non disponibile.", style = MaterialTheme.typography.bodySmall)
            } else {
                SkiTrackMap(
                    points = outing.points,
                    live = false,
                    hint = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Mappa © OpenFreeMap · © OpenMapTiles · dati © OpenStreetMap · piste © OpenSnowMap (CC-BY-SA)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CompareCard(left: SkiOuting, right: SkiOuting) {
    val rows = remember(left.id, right.id) { compareOutings(left, right) }
    SkiCard {
        Text("Confronto uscite", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text("A: ${formatOutingDate(left.startedAt)} · B: ${formatOutingDate(right.startedAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("", modifier = Modifier.weight(1.35f))
            CompareCell("A", Modifier.weight(1f))
            CompareCell("B", Modifier.weight(1f))
            CompareCell("A vs B", Modifier.weight(0.9f))
        }
        for (row in rows) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(row.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.35f))
                Text(row.left, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text(row.right, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text(row.difference, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("A vs B: differenza in percentuale di A rispetto a B. Se un dato manca: non disponibile.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CompareCell(text: String, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = modifier)
}

private fun formatOutingDate(timeMs: Long): String =
    Instant.ofEpochMilli(timeMs).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ITALY))

private fun formatRecordDate(timeMs: Long): String =
    Instant.ofEpochMilli(timeMs).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALY))
