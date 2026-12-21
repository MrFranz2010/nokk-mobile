package com.nokk.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nokk.mobile.ChatViewModel
import com.nokk.mobile.UiState
import com.nokk.mobile.data.ApprovalRequest
import com.nokk.mobile.data.EyeSummary
import com.nokk.mobile.data.eyeSummary
import com.nokk.mobile.data.pipelineLabel
import java.time.LocalDate

/**
 * "Occhio di NOKK": una sola schermata con tutto ciò che richiede attenzione.
 * I dati arrivano da piano, bot e pipeline già presenti nell'app.
 */
@Composable
fun EyeScreen(state: UiState, viewModel: ChatViewModel) {
    val today = remember(state.eyeCheckedAt) { LocalDate.now().toString() }
    val summary = remember(state.plannerEvents, state.plannerTasks, state.pipelines, state.bots, today) {
        eyeSummary(
            events = state.plannerEvents,
            tasks = state.plannerTasks,
            pipelines = state.pipelines,
            bots = state.bots,
            today = today,
        )
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Occhio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Tutto quello che conta, in un colpo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.eyeLoading) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = viewModel::refreshEye) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "Aggiorna l'occhio",
                    )
                }
            }
        }
        state.eyeError?.let { error ->
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        state.approvalNotice?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        state.approvalError?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { HealthCard(summary) }
            if (state.pendingApprovals.isNotEmpty()) {
                item { SectionTitle("Approvazioni in attesa") }
                items(state.pendingApprovals, key = { it.actionId }) { request ->
                    ApprovalRow(
                        request = request,
                        busy = request.actionId in state.approvalBusy,
                        onApprove = { viewModel.respondApproval(null, request, true) },
                        onReject = { viewModel.respondApproval(null, request, false) },
                    )
                }
            }
            if (summary.runningPipelines.isNotEmpty() || summary.waitingPipelines.isNotEmpty() ||
                summary.failingPipelines.isNotEmpty()
            ) {
                item { SectionTitle("Pipeline") }
                items(summary.runningPipelines) { pipeline ->
                    EyeRow(
                        emoji = "⚙️",
                        title = pipeline.topic.ifBlank { "Pipeline" },
                        subtitle = pipelineLabel(pipeline),
                        onClick = {
                            viewModel.setTab(ChatViewModel.TAB_BOTS)
                            viewModel.setBotSection(1)
                        },
                    )
                }
                items(summary.waitingPipelines) { pipeline ->
                    EyeRow(
                        emoji = "🤔",
                        title = pipeline.topic.ifBlank { "Pipeline" },
                        subtitle = pipelineLabel(pipeline),
                        highlight = true,
                        onClick = {
                            viewModel.setTab(ChatViewModel.TAB_BOTS)
                            viewModel.setBotSection(1)
                        },
                    )
                }
                items(summary.failingPipelines) { pipeline ->
                    EyeRow(
                        emoji = "⛔",
                        title = pipeline.topic.ifBlank { "Pipeline" },
                        subtitle = pipeline.error.ifBlank { pipelineLabel(pipeline) },
                        highlight = true,
                        onClick = {
                            viewModel.setTab(ChatViewModel.TAB_BOTS)
                            viewModel.setBotSection(1)
                        },
                    )
                }
            }
            if (summary.failingBots.isNotEmpty()) {
                item { SectionTitle("Bot da controllare") }
                items(summary.failingBots) { bot ->
                    EyeRow(
                        emoji = bot.emoji,
                        title = bot.name,
                        subtitle = bot.lastRun?.text?.replace('\n', ' ')?.take(90)
                            ?: "L'ultima esecuzione non è riuscita.",
                        highlight = true,
                        onClick = { viewModel.setTab(ChatViewModel.TAB_BOTS) },
                    )
                }
            }
            item { SectionTitle("Il tuo piano") }
            if (summary.overdueTasks.isEmpty() && summary.dueTodayTasks.isEmpty() && summary.nextEvent == null) {
                item {
                    Text(
                        "Niente in scadenza. Ottimo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            items(summary.overdueTasks) { task ->
                EyeRow(
                    emoji = "⚠️",
                    title = task.title,
                    subtitle = "In ritardo dal ${task.dueDate}",
                    highlight = true,
                    onClick = { viewModel.setTab(ChatViewModel.TAB_PLAN) },
                    onDone = { viewModel.togglePlannerTask(task) },
                )
            }
            items(summary.dueTodayTasks) { task ->
                EyeRow(
                    emoji = "📌",
                    title = task.title,
                    subtitle = "Scade oggi",
                    onClick = { viewModel.setTab(ChatViewModel.TAB_PLAN) },
                    onDone = { viewModel.togglePlannerTask(task) },
                )
            }
            summary.nextEvent?.let { event ->
                item {
                    EyeRow(
                        emoji = "📅",
                        title = event.title,
                        subtitle = "Prossimo evento: ${event.startsAt.replace('T', ' ').take(16)}",
                        onClick = { viewModel.setTab(ChatViewModel.TAB_PLAN) },
                    )
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.eyeCheckedAt == 0L) {
                        "Mai aggiornato. Tocca l'icona in alto."
                    } else {
                        "Aggiornato: ${dataLabel(state.eyeCheckedAt)} · ${state.conversations.size} chat"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** Comando in attesa di approvazione, con i pulsanti per deciderlo dal telefono. */
@Composable
private fun ApprovalRow(
    request: ApprovalRequest,
    busy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(
                "NOKK chiede di eseguire un comando",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    request.command.ifBlank { "Comando non indicato" },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
            if (request.workspace.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Cartella di lavoro: ${request.workspace}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onReject,
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Rifiuta") }
                Button(
                    onClick = onApprove,
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                ) { Text(if (busy) "Invio…" else "Approva") }
            }
        }
    }
}

@Composable
private fun HealthCard(summary: EyeSummary) {
    val container = when (summary.health) {
        "bad" -> MaterialTheme.colorScheme.errorContainer
        "warn" -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = container),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                when (summary.health) {
                    "bad" -> "Serve il tuo intervento"
                    "warn" -> "Qualcosa aspetta te"
                    else -> "Tutto tranquillo"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (summary.attentionCount == 0) {
                    "Nessun errore, nessuna scadenza arretrata."
                } else {
                    "${summary.attentionCount} cose da guardare: ${summary.runningPipelines.size} in corso, " +
                        "${summary.waitingPipelines.size} in attesa di scelta, " +
                        "${summary.failingPipelines.size} in errore, " +
                        "${summary.overdueTasks.size} in ritardo."
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
}

@Composable
private fun EyeRow(
    emoji: String,
    title: String,
    subtitle: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
    onDone: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (highlight) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surfaceContainer,
                RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onDone != null) {
            IconButton(onClick = onDone) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Segna come fatta: $title",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun dataLabel(millis: Long): String {
    val minutes = ((System.currentTimeMillis() - millis) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> "adesso"
        minutes < 60 -> "$minutes min fa"
        minutes < 24 * 60 -> "${minutes / 60} h fa"
        else -> "${minutes / (24 * 60)} g fa"
    }
}

/** Colore usato dal riepilogo per il pallino di stato. */
internal fun healthColor(health: String): Color = when (health) {
    "bad" -> Color(0xFFE5484D)
    "warn" -> Color(0xFFF5A524)
    else -> Color(0xFF30A46C)
}
