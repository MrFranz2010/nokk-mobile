package com.nokk.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nokk.mobile.ChatViewModel
import com.nokk.mobile.UiState
import com.nokk.mobile.data.SearchHit
import com.nokk.mobile.data.searchEverything

/**
 * Ricerca unica in chat, piano e bot. Toccando un risultato si apre la sezione.
 */
@Composable
fun SearchDialog(state: UiState, viewModel: ChatViewModel, onClose: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val hits = remember(query, state.conversations, state.plannerTasks, state.bots) {
        searchEverything(
            query = query,
            conversations = state.conversations,
            plannerTasks = state.plannerTasks,
            bots = state.bots,
        )
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Cerca chat, attività, bot") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (query.trim().length < 2) {
                    item {
                        Text(
                            "Scrivi almeno due lettere.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (hits.isEmpty()) {
                    item {
                        Text(
                            "Nessun risultato per \"${query.trim()}\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(hits) { hit ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                when (hit) {
                                    is SearchHit.Chat -> {
                                        viewModel.selectChat(hit.id)
                                        viewModel.setTab(ChatViewModel.TAB_CHAT)
                                    }
                                    is SearchHit.Task -> viewModel.setTab(ChatViewModel.TAB_PLAN)
                                    is SearchHit.Bot -> viewModel.setTab(ChatViewModel.TAB_BOTS)
                                }
                                onClose()
                            }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            when (hit) {
                                is SearchHit.Chat -> "💬"
                                is SearchHit.Task -> "📌"
                                is SearchHit.Bot -> "🤖"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(
                                hit.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                hit.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text("Chiudi") }
        },
    )
}
