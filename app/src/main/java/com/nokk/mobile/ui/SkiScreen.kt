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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.nokk.mobile.ChatViewModel
import com.nokk.mobile.UiState
import com.nokk.mobile.ski.AutoStopState
import com.nokk.mobile.ski.GpxShare
import com.nokk.mobile.ski.SkiAutoStop
import com.nokk.mobile.ski.SkiCalc
import com.nokk.mobile.ski.SkiLive
import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiService
import com.nokk.mobile.ski.SkiStats
import com.nokk.mobile.ski.compareOutings
import com.nokk.mobile.ski.computeSkiRecords
import com.nokk.mobile.voice.HeadsetVoiceService
import com.nokk.mobile.voice.VoiceState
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

@Composable
fun SkiScreen(state: UiState, viewModel: ChatViewModel) {
    val context = LocalContext.current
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

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifOk = granted
    }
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
    // Appena modello e microfono sono pronti, l'ascolto con le cuffie può partire.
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Sci", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Registra l'uscita con GPS e barometro, anche a schermo spento.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
                ) {
                    Text("Consenti permessi")
                }
            }
        }

        permissionMessage?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        live.error?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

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
            modifier = Modifier.fillMaxWidth().height(64.dp),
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

        SkiCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mappa", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        live.recording && live.points.isEmpty() -> "Cerco il GPS…"
                        live.recording -> "Percorso in diretta"
                        else -> "Piste e percorso"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            key(live.recording) {
                SkiTrackMap(
                    points = live.points,
                    live = true,
                    hint = when {
                        live.recording && live.points.isEmpty() -> "Cerco il segnale GPS…"
                        !live.recording && live.points.isEmpty() -> "Premi Avvia: la mappa segue il GPS e disegna il percorso."
                        else -> null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Mappa vettoriale nitida a ogni zoom: tocca o pizzica, usa + e − e «Ingrandisci» per tutto lo schermo. " +
                    "Percorso in rosa, partenza verde, arrivo rosso, posizione attuale blu con alone e precisione. " +
                    "Le piste da sci sono le linee colorate, le cime hanno nome e quota; con i temi scuri la mappa diventa scura.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Mappa © OpenFreeMap · © OpenMapTiles · dati © OpenStreetMap · piste © OpenSnowMap (CC-BY-SA)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val stats = live.stats
        SkiCard {
            Text(
                "Uscita in corso",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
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
            Spacer(Modifier.height(8.dp))
            if (live.recording && live.waitingForGps) {
                Text(
                    "Cerco il segnale GPS…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (live.recording) {
                val autoStop = AutoStopState(
                    enabled = live.autoStopMinutes > 0,
                    idle = live.autoStopIdle,
                    remainingMs = live.autoStopRemainingMs,
                    shouldStop = false,
                )
                SkiAutoStop.pendingLabel(autoStop, live.autoStopMinutes)?.let { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            StatGrid(
                listOf(
                    "Velocità attuale" to "${SkiCalc.formatKmh(stats.currentSpeedMps)} km/h",
                    "Velocità massima" to "${SkiCalc.formatKmh(stats.maxSpeedMps)} km/h",
                    "Media in movimento" to "${SkiCalc.formatKmh(stats.avgSpeedMps)} km/h",
                    "Tempo in movimento" to SkiCalc.formatDuration(stats.movingMs),
                    "Quota" to (stats.altitudeM?.let { "${SkiCalc.formatMeters(it)} m" } ?: "—"),
                    "Dislivello discesa" to "${SkiCalc.formatMeters(stats.descentM)} m",
                    "Dislivello salita" to "${SkiCalc.formatMeters(stats.ascentM)} m",
                    "Discese stimate" to stats.descents.toString(),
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

        SkiCard {
            Text("Voce in cuffia", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            if (live.recording) {
                Text(
                    voiceStateLabel(live.voiceState),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
            }
            if (!state.voiceAssistant) {
                Text(
                    "Voce in cuffia spenta nelle Impostazioni: la parola «hey nokk» non è attiva. " +
                        "Il pulsante Ascolta nella notifica dello Sci e il tasto play delle cuffie funzionano lo stesso.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!audioOk) {
                Text(
                    "Manca il permesso microfono: la parola «hey nokk» e la domanda a voce non sono disponibili. " +
                        "Premi Consenti permessi qui sopra.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!modelInstalled) {
                Text(
                    "Scarica una volta il modello voce italiano (circa 50 MB) con la rete: dopo, la parola " +
                        "«hey nokk» funziona senza rete mentre registri lo Sci e, con le cuffie collegate, anche " +
                        "fuori dallo Sci (Impostazioni → Hey nokk con le cuffie).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                    Text(
                        when {
                            downloadingModel -> "Download modello voce: $downloadProgress%"
                            else -> "Scarica modello voce"
                        },
                    )
                }
                if (downloadError) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Download non riuscito: controlla la rete e riprova.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                Text(
                    "Parola «hey nokk» pronta: funziona senza rete mentre registri e, con le cuffie collegate, " +
                        "anche fuori dallo Sci. Di' «hey nokk» e fai la domanda, oppure premi Ascolta nella " +
                        "notifica (o il tasto play/pausa delle cuffie). La musica va in pausa e riparte dopo la risposta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val records = remember(state.skiOutings) { computeSkiRecords(state.skiOutings) }
        SkiCard {
            Text("Record", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            if (records.isEmpty) {
                Text(
                    "I record personali compaiono dopo la prima uscita salvata.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "I migliori risultati di tutte le uscite salvate sul telefono, con la data dell'uscita.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                val recordRows = listOf(
                    Triple(
                        "Distanza massima",
                        records.maxDistanceM?.let { "${SkiCalc.formatKm(it.value)} km" },
                        records.maxDistanceM?.atMs,
                    ),
                    Triple(
                        "Dislivello positivo massimo",
                        records.maxAscentM?.let { "${SkiCalc.formatMeters(it.value)} m" },
                        records.maxAscentM?.atMs,
                    ),
                    Triple(
                        "Velocità massima",
                        records.maxSpeedMps?.let { "${SkiCalc.formatKmh(it.value)} km/h" },
                        records.maxSpeedMps?.atMs,
                    ),
                    Triple(
                        "Discesa più lunga",
                        records.longestDescentM?.let { "${SkiCalc.formatMeters(it.value)} m di dislivello" },
                        records.longestDescentM?.atMs,
                    ),
                )
                for ((label, value, atMs) in recordRows) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                value ?: "non disponibile",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (atMs != null) {
                            Text(
                                formatRecordDate(atMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Storico uscite",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (state.skiOutings.size >= 2) {
                TextButton(onClick = {
                    compareMode = !compareMode
                    compareIds = emptyList()
                }) {
                    Text(if (compareMode) "Annulla confronto" else "Confronta uscite")
                }
            }
        }
        val compareOutingsSelected = compareIds.mapNotNull { id ->
            state.skiOutings.firstOrNull { it.id == id }
        }
        if (compareMode) {
            Text(
                if (compareOutingsSelected.size < 2) {
                    "Scegli due uscite da confrontare (${compareOutingsSelected.size}/2)."
                } else {
                    "Confronto pronto: la differenza è in percentuale della prima uscita rispetto alla seconda."
                },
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
                Text(
                    "Nessuna uscita salvata. Premi Avvia prima di scendere: a fine giornata premi Ferma e l'uscita compare qui.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                        compareIds = if (outing.id in compareIds) {
                            compareIds - outing.id
                        } else if (compareIds.size < 2) {
                            compareIds + outing.id
                        } else {
                            compareIds
                        }
                    },
                    onExport = {
                        runCatching { GpxShare.share(context, outing) }.onFailure {
                            Toast.makeText(context, "Non riesco a esportare il GPX.", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SkiCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) { content() }
    }
}

@Composable
private fun StatGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in items.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in row) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.first,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            item.second,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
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
                Text(
                    formatOutingDate(outing.startedAt),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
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
            TextButton(onClick = onToggle) {
                Text(if (expanded) "Nascondi traccia" else "Mostra traccia")
            }
            TextButton(onClick = onExport) {
                Text("Esporta GPX")
            }
            Spacer(Modifier.weight(1f))
            if (outing.barometerUsed) {
                Text(
                    "Quota barometrica",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
        Text(
            "A: ${formatOutingDate(left.startedAt)} · B: ${formatOutingDate(right.startedAt)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("", modifier = Modifier.weight(1.35f))
            CompareCell("A", Modifier.weight(1f))
            CompareCell("B", Modifier.weight(1f))
            CompareCell("A vs B", Modifier.weight(0.9f))
        }
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    row.label,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1.35f),
                )
                Text(
                    row.left,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    row.right,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    row.difference,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "A vs B: differenza in percentuale di A rispetto a B. Se un dato manca: non disponibile.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CompareCell(text: String, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier = modifier,
    )
}

private fun formatOutingDate(timeMs: Long): String =
    Instant.ofEpochMilli(timeMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ITALY))

private fun formatRecordDate(timeMs: Long): String =
    Instant.ofEpochMilli(timeMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALY))
