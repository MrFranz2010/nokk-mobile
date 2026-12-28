package com.nokk.mobile

import android.app.Application
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nokk.mobile.data.APPROVAL_APPROVED
import com.nokk.mobile.data.APPROVAL_CLOSED
import com.nokk.mobile.data.APPROVAL_MISSING_MESSAGE
import com.nokk.mobile.data.APPROVAL_NETWORK_ERROR
import com.nokk.mobile.data.APPROVAL_REJECTED
import com.nokk.mobile.data.APPROVAL_STALE_MESSAGE
import com.nokk.mobile.data.AppRelease
import com.nokk.mobile.data.ApprovalCard
import com.nokk.mobile.data.ApprovalRequest
import com.nokk.mobile.data.ApprovalResult
import com.nokk.mobile.data.Bot
import com.nokk.mobile.data.approvalCardFromMessage
import com.nokk.mobile.data.approvalMessage
import com.nokk.mobile.data.decidedNote
import com.nokk.mobile.data.BotTemplate
import com.nokk.mobile.data.isNewerVersion
import com.nokk.mobile.data.shouldCheckUpdates
import com.nokk.mobile.data.sameSignature
import com.nokk.mobile.data.ChatMessage
import com.nokk.mobile.data.Conversation
import com.nokk.mobile.data.mergeChats
import com.nokk.mobile.data.messageExtra
import com.nokk.mobile.data.Pipeline
import com.nokk.mobile.data.PlannerItem
import com.nokk.mobile.data.PendingMessage
import com.nokk.mobile.data.Providers
import com.nokk.mobile.data.addPending
import com.nokk.mobile.data.decodeOutbox
import com.nokk.mobile.data.decodeBots
import com.nokk.mobile.data.decodePlanner
import com.nokk.mobile.data.encodeBots
import com.nokk.mobile.data.encodePlanner
import com.nokk.mobile.data.encodeEyeCard
import com.nokk.mobile.data.eyeCard
import com.nokk.mobile.data.eyeSummary
import com.nokk.mobile.data.encodeOutbox
import com.nokk.mobile.data.removePending
import com.nokk.mobile.data.SessionExpired
import com.nokk.mobile.data.normaliseBaseUrl
import com.nokk.mobile.data.providerFormProblem
import com.nokk.mobile.ski.SkiWeather
import com.nokk.mobile.ski.decodeWeather
import com.nokk.mobile.ui.ThemeChoice
import com.nokk.mobile.voice.OfflineVoiceAnswer
import com.nokk.mobile.ui.archiveSignatureDigests
import com.nokk.mobile.ui.installedSignatureDigests
import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiLiveShare
import com.nokk.mobile.ski.skiChatContext
import com.nokk.mobile.voice.HeadsetVoiceService
import com.nokk.mobile.notify.cancelApprovalNotification
import com.nokk.mobile.notify.notifyApproval
import com.nokk.mobile.notify.scheduleJobWatch
import com.nokk.mobile.notify.stopJobWatch
import com.nokk.mobile.widget.BotsWidget
import com.nokk.mobile.widget.EyeWidget
import com.nokk.mobile.widget.PipelineWidget
import com.nokk.mobile.widget.QuickChatWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class UiState(
    val baseUrl: String = "",
    val username: String = "",
    val loggedIn: Boolean = false,
    val tab: Int = 0,
    val conversations: List<Conversation> = emptyList(),
    val activeChatId: String = "",
    val draft: String = "",
    val streaming: String = "",
    val sending: Boolean = false,
    val error: String? = null,
    val bots: List<Bot> = emptyList(),
    val botTemplates: List<BotTemplate> = emptyList(),
    val botsError: String? = null,
    val selectedBot: Bot? = null,
    val busy: Boolean = false,
    val showBotForm: Boolean = false,
    val editingBot: Bot? = null,
    val botSaving: Boolean = false,
    val botNotice: String? = null,
    val botSection: Int = 0,
    val pipelines: List<Pipeline> = emptyList(),
    val pipelinesError: String? = null,
    val pipelineSaving: Boolean = false,
    val pipelineNotice: String? = null,
    val installedVersion: String = BuildConfig.VERSION_NAME,
    val updateChannel: String = "",
    val update: AppRelease? = null,
    val updateChecking: Boolean = false,
    val updateProgress: Int? = null,
    val updateError: String? = null,
    val updateDismissed: Boolean = false,
    val updateReady: java.io.File? = null,
    val updateMessage: String? = null,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val settingsMessage: String? = null,
    val settingsError: String? = null,
    val provider: String = "",
    val providerModel: String = "",
    val providerBaseUrl: String = "",
    val providerConfigured: Boolean = false,
    val providerConfiguredProviders: Set<String> = emptySet(),
    val providerModels: Map<String, String> = emptyMap(),
    val providerLoading: Boolean = false,
    val providerSaving: Boolean = false,
    val providerChecking: Boolean = false,
    val providerError: String? = null,
    val providerNotice: String? = null,
    val providerCheck: String? = null,
    val providerCheckedModels: List<String> = emptyList(),
    val permissions: Set<String> = emptySet(),
    val knownPermissions: Set<String> = emptySet(),
    val focusComposer: Boolean = false,
    val plannerEvents: List<PlannerItem> = emptyList(),
    val plannerTasks: List<PlannerItem> = emptyList(),
    val plannerLoading: Boolean = false,
    val plannerSaving: Boolean = false,
    val plannerError: String? = null,
    val plannerNotice: String? = null,
    val outboxCount: Int = 0,
    val outboxNotice: String? = null,
    val eyeLoading: Boolean = false,
    val eyeCheckedAt: Long = 0L,
    val eyeError: String? = null,
    val notifyJobs: Boolean = true,
    val plannerFromCache: Boolean = false,
    val skiOutings: List<SkiOuting> = emptyList(),
    val skiAttachContext: Boolean = true,
    val voiceAssistant: Boolean = true,
    val headsetVoice: Boolean = true,
    val phoneVoice: Boolean = false,
    val locationSharing: Boolean = false,
    val skiAlwaysInBar: Boolean = false,
    val shortVoiceReply: Boolean = true,
    val wakeWordSound: Boolean = true,
    val localModelEnabled: Boolean = false,
    val localModelDownloaded: Boolean = false,
    val localModelDownloading: Boolean = false,
    val localModelProgress: Int = 0,
    val localModelError: String? = null,
    /** Minuti di sosta prima del fermo automatico dello Sci; 0 = mai. */
    val skiAutoStopMinutes: Int = 10,
    val pendingApprovals: List<ApprovalRequest> = emptyList(),
    val approvalBusy: Set<String> = emptySet(),
    val approvalNotice: String? = null,
    val approvalError: String? = null,
) {
    val activeConversation: Conversation?
        get() = conversations.firstOrNull { it.id == activeChatId }

    val messages: List<ChatMessage> get() = activeConversation?.messages.orEmpty()

    /**
     * Vero se l'utente può usare l'area. Con permessi non ancora letti, o con un
     * server che non conosce ancora il permesso, non si nasconde nulla.
     */
    fun can(permission: String): Boolean =
        permissions.isEmpty() || permissions.contains(permission) || permission !in knownPermissions
}

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val application = app as NokkApplication
    private val prefs = application.prefs
    private val client = application.client
    private val updater = application.updater
    private val skiStore = application.skiStore
    private val localModelManager = com.nokk.mobile.voice.LocalModelManager(application)

    /** Vero con l'app in primo piano: in background arrivano gli avvisi locali. */
    private var appInForeground = true

    fun setAppForeground(active: Boolean) {
        appInForeground = active
    }

    private val _state = MutableStateFlow(
        UiState(
            baseUrl = prefs.baseUrl,
            username = prefs.username,
            loggedIn = prefs.loggedIn,
            theme = ThemeChoice.fromId(prefs.theme),
            selectedBot = prefs.selectedBotId
                .takeIf { it.isNotBlank() }
                ?.let { Bot(id = it, name = prefs.selectedBotName.ifBlank { "Bot" }, emoji = "🤖", role = "") },
            conversations = storedConversations(),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        _state.update {
            it.copy(
                updateChannel = prefs.updateChannel,
                outboxCount = decodeOutbox(prefs.outbox).size,
                eyeCheckedAt = prefs.lastEyeCheck,
                notifyJobs = prefs.notifyJobs,
                skiAttachContext = prefs.skiAttachContext,
                skiOutings = run {
                    if (prefs.skiRecalcVersion < 149) {
                        skiStore.recalcAll()
                        prefs.skiRecalcVersion = 149
                    }
                    skiStore.load()
                },
                voiceAssistant = prefs.voiceAssistant,
                headsetVoice = prefs.headsetVoice,
                phoneVoice = prefs.phoneVoice,
                locationSharing = prefs.locationSharing,
                skiAlwaysInBar = prefs.skiAlwaysInBar,
                shortVoiceReply = prefs.shortVoiceReply,
                wakeWordSound = prefs.wakeWordSound,
                localModelEnabled = prefs.localModelEnabled,
                localModelDownloaded = localModelManager.isFileValid(),
                skiAutoStopMinutes = prefs.skiAutoStopMinutes,
            )
        }
        // La voce in cuffia della sezione Sci passa dalla chat per salvare e mostrare i messaggi.
        application.voiceAsk = { question, callback -> askFromVoice(question, callback) }
        val saved = _state.value.conversations
        if (saved.isEmpty()) {
            val first = newConversation()
            commitConversations(listOf(first), first.id)
        } else {
            val active = prefs.activeConversation
                .replace("-", "")
                .takeIf { id -> saved.any { it.id == id } }
                ?: saved.first().id
            commitConversations(saved, active)
        }
        loadCachedPlanner()
        loadCachedBots()
        if (prefs.loggedIn) {
            refreshBots()
            loadProviderSettings()
            refreshSession()
            refreshPlanner()
            syncChats()
        }
        checkForUpdates(manual = false)
    }

    /** Mostra subito i bot salvati, prima di chiedere al server. */
    private fun loadCachedBots() {
        if (_state.value.bots.isNotEmpty()) return
        val cached = decodeBots(prefs.botsCache)
        if (cached.isEmpty()) return
        _state.update { it.copy(bots = cached) }
    }

    /** Mostra subito il piano salvato, prima di chiedere al server. */
    private fun loadCachedPlanner() {
        val cached = decodePlanner(prefs.plannerCache)
        if (cached.events.isEmpty() && cached.tasks.isEmpty()) return
        _state.update {
            it.copy(
                plannerEvents = cached.events,
                plannerTasks = cached.tasks,
                plannerFromCache = true,
            )
        }
    }

    private fun storedConversations(): List<Conversation> {
        val raw = prefs.conversations
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    // Gli id vecchi avevano i trattini: il server usa 32 esadecimali.
                    val id = item.optString("id").replace("-", "").lowercase()
                    if (id.isEmpty()) continue
                    val messages = mutableListOf<ChatMessage>()
                    item.optJSONArray("messages")?.let { saved ->
                        for (position in 0 until saved.length()) {
                            val message = saved.optJSONObject(position) ?: continue
                            val role = message.optString("role")
                            if (role.isNotEmpty()) {
                                messages.add(
                                    ChatMessage(
                                        role,
                                        message.optString("content"),
                                        message.optString("extra"),
                                    ),
                                )
                            }
                        }
                    }
                    add(
                        Conversation(
                            id = id,
                            title = item.optString("title", "Nuova chat"),
                            messages = messages,
                            updatedAt = item.optLong("updated_at", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun newConversation() = Conversation(
        id = java.util.UUID.randomUUID().toString().replace("-", ""),
        title = "Nuova chat",
        updatedAt = System.currentTimeMillis(),
    )

    private fun persistConversations(list: List<Conversation>, activeId: String) {
        val array = JSONArray()
        for (conversation in list) {
            val messages = JSONArray()
            for (message in conversation.messages) {
                val item = JSONObject()
                    .put("role", message.role)
                    .put("content", message.content)
                if (message.extra.isNotBlank()) item.put("extra", message.extra)
                messages.put(item)
            }
            array.put(
                JSONObject()
                    .put("id", conversation.id)
                    .put("title", conversation.title)
                    .put("messages", messages)
                    .put("updated_at", conversation.updatedAt),
            )
        }
        prefs.conversations = array.toString()
        prefs.activeConversation = activeId
    }

    private fun commitConversations(list: List<Conversation>, activeId: String) {
        persistConversations(list, activeId)
        _state.update { it.copy(conversations = list, activeChatId = activeId) }
    }

    /** Apre una chat diversa; la cronologia di quella corrente resta salvata. */
    fun selectChat(id: String) {
        val current = _state.value
        if (current.sending || current.conversations.none { it.id == id }) return
        commitConversations(current.conversations, id)
        _state.update { it.copy(draft = "", streaming = "", error = null) }
    }

    /** Crea una chat nuova, in cima all'elenco. */
    fun newChat() {
        val current = _state.value
        if (current.sending) return
        val fresh = newConversation()
        commitConversations(listOf(fresh) + current.conversations, fresh.id)
        _state.update { it.copy(draft = "", streaming = "", error = null) }
    }

    /** Cambia il titolo di una chat e lo salva anche sul server. */
    fun renameChat(id: String, title: String) {
        val clean = title.trim().take(120).ifBlank { "Nuova chat" }
        val updated = _state.value.conversations.map { chat ->
            if (chat.id == id) chat.copy(title = clean, updatedAt = System.currentTimeMillis())
            else chat
        }
        persistConversations(updated, _state.value.activeChatId)
        _state.update { it.copy(conversations = updated) }
        pushChat(id)
    }

    fun deleteChat(id: String) {
        val current = _state.value
        if (current.sending) return
        val remaining = current.conversations.filterNot { it.id == id }.ifEmpty { listOf(newConversation()) }
        val active = if (current.activeChatId == id) remaining.first().id else current.activeChatId
        commitConversations(remaining, active)
        _state.update { it.copy(draft = "", streaming = "", error = null) }
        val base = prefs.baseUrl.ifBlank { current.baseUrl }
        if (current.loggedIn && base.isNotBlank()) {
            // Se il server non risponde, la cancellazione si riprova al prossimo sync.
            prefs.pendingDeletes = prefs.pendingDeletes + id
            prefs.syncedChats = prefs.syncedChats - id
            viewModelScope.launch {
                if (runCatching { client.deleteChat(base, id) }.isSuccess) {
                    prefs.pendingDeletes = prefs.pendingDeletes - id
                }
            }
        }
    }

    /** Apre subito la casella di scrittura, come dal widget di ricerca. */
    fun openQuickAsk() {
        _state.update { it.copy(tab = TAB_CHAT, focusComposer = true) }
    }

    fun consumeComposerFocus() {
        _state.update { it.copy(focusComposer = false) }
    }

    /**
     * Controlla l'ultima release. Automatico all'avvio e quando l'app torna in
     * primo piano, al massimo ogni sei ore; subito quando l'utente preme
     * "Controlla".
     */
    fun checkForUpdates(manual: Boolean = true) {
        if (_state.value.updateChecking) return
        // Non disturbare un download o un'installazione già in corso.
        if (_state.value.updateProgress != null) return
        val now = System.currentTimeMillis()
        if (!manual && !shouldCheckUpdates(prefs.lastUpdateCheck, now, AUTO_CHECK_INTERVAL_MILLIS)) return
        _state.update { it.copy(updateChecking = true, updateError = null, updateMessage = null) }
        viewModelScope.launch {
            try {
                val release = updater.latest(prefs.updateChannel)
                prefs.lastUpdateCheck = System.currentTimeMillis()
                val newer = release?.takeIf { isNewerVersion(it.versionName, BuildConfig.VERSION_NAME) }
                val message = if (newer != null) {
                    "Nuova versione ${newer.versionName} disponibile."
                } else {
                    "Sei già aggiornato (v${BuildConfig.VERSION_NAME})."
                }
                _state.update {
                    it.copy(
                        updateChecking = false,
                        update = newer,
                        updateDismissed = newer == null || newer.versionName == prefs.skippedUpdate,
                        updateError = null,
                        updateMessage = if (manual) message else it.updateMessage,
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        updateChecking = false,
                        updateError = error.message ?: "Aggiornamenti non disponibili.",
                        updateMessage = null,
                    )
                }
            }
        }
    }

    /** Cambia il canale di aggiornamento e ricontrolla subito. */
    fun setUpdateChannel(url: String) {
        prefs.updateChannel = url
        _state.update { it.copy(updateChannel = prefs.updateChannel) }
        checkForUpdates(manual = true)
    }

    /** L'utente rimanda: non riproponiamo questa versione a ogni avvio. */
    fun dismissUpdate() {
        prefs.skippedUpdate = _state.value.update?.versionName.orEmpty()
        _state.update { it.copy(updateDismissed = true) }
    }

    /** Scarica l'APK con verifica di dimensione e SHA-256. */
    fun downloadUpdate() {
        val release = _state.value.update ?: return
        if (_state.value.updateProgress != null) return
        _state.update { it.copy(updateProgress = 0, updateError = null, updateReady = null) }
        viewModelScope.launch {
            try {
                val file = updater.download(
                    release,
                    java.io.File(getApplication<Application>().cacheDir, "updates/nokk-${release.versionName}.apk"),
                ) { percent -> _state.update { it.copy(updateProgress = percent) } }
                val app = getApplication<Application>()
                val firmaOk = sameSignature(
                    installedSignatureDigests(app),
                    archiveSignatureDigests(app, file),
                )
                if (!firmaOk) {
                    file.delete()
                    _state.update {
                        it.copy(
                            updateProgress = null,
                            updateError = "L'APK scaricato non è firmato con la chiave di NOKK.",
                        )
                    }
                    return@launch
                }
                _state.update { it.copy(updateProgress = null, updateReady = file) }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        updateProgress = null,
                        updateError = error.message ?: "Download non riuscito.",
                    )
                }
            }
        }
    }

    /** Cambia tema e lo ricorda: vale anche al prossimo avvio e al login. */
    fun setTheme(theme: ThemeChoice) {
        prefs.theme = theme.id
        _state.update { it.copy(theme = theme) }
    }

    /** Testo JSON con le impostazioni attuali, da copiare o condividere. */
    fun exportSettings(): String = prefs.exportSettings()

    /** Importa impostazioni da JSON. Restituisce true se ok. */
    fun importSettings(text: String): Boolean {
        return try {
            val data = prefs.importSettings(text)
            _state.update {
                it.copy(
                    baseUrl = data.baseUrl,
                    username = data.username,
                    theme = ThemeChoice.fromId(data.theme),
                    updateChannel = data.updateChannel,
                    notifyJobs = data.notifyJobs,
                    voiceAssistant = data.voiceAssistant,
                    headsetVoice = data.headsetVoice,
                    phoneVoice = data.phoneVoice,
                    locationSharing = data.locationSharing,
                    skiAlwaysInBar = data.skiAlwaysInBar,
                    shortVoiceReply = data.shortVoiceReply,
                    wakeWordSound = data.wakeWordSound,
                    localModelEnabled = data.localModelEnabled,
                    skiAutoStopMinutes = data.skiAutoStopMinutes,
                    skiAttachContext = data.skiAttachContext,
                    settingsMessage = "Impostazioni importate.",
                    settingsError = null,
                )
            }
            true
        } catch (e: IllegalArgumentException) {
            _state.update { it.copy(settingsError = e.message ?: "Testo non valido.", settingsMessage = null) }
            false
        }
    }

    fun clearSettingsMessage() {
        _state.update { it.copy(settingsMessage = null, settingsError = null) }
    }

    fun clearUpdateMessage() {
        _state.update { it.copy(updateMessage = null) }
    }

    fun setTab(tab: Int) {
        _state.update { it.copy(tab = tab) }
        when (tab) {
            TAB_CHAT -> {
                syncChats()
                retryOutbox()
            }
            TAB_PLAN -> refreshPlanner()
            TAB_BOTS -> refreshBots()
            TAB_SCI -> refreshSki()
            TAB_SETTINGS -> {
                loadProviderSettings()
                refreshSession()
            }
        }
    }

    /** Carica ruolo e permessi: le sezioni non consentite spariscono dall'app. */
    fun refreshSession() {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        if (!_state.value.loggedIn || base.isBlank()) return
        viewModelScope.launch {
            try {
                val info = client.session(base)
                _state.update {
                    it.copy(
                        permissions = info.permissions,
                        knownPermissions = info.knownPermissions,
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (_: Exception) {
                // Senza permessi leggibili l'app resta completa, il server decide.
            }
        }
    }

    /** Attività e calendario dal server. */
    fun refreshPlanner() {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        if (!_state.value.loggedIn || base.isBlank() || _state.value.plannerLoading) return
        _state.update { it.copy(plannerLoading = true, plannerError = null) }
        viewModelScope.launch {
            try {
                val payload = client.planner(base)
                prefs.plannerCache = encodePlanner(payload)
                _state.update {
                    it.copy(
                        plannerEvents = payload.events,
                        plannerTasks = payload.tasks,
                        plannerLoading = false,
                        plannerError = null,
                        plannerFromCache = false,
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        plannerLoading = false,
                        plannerFromCache = it.plannerTasks.isNotEmpty() || it.plannerEvents.isNotEmpty(),
                        plannerError = error.message ?: "Piano non disponibile.",
                    )
                }
            }
        }
    }

    /** Aggiunge un'attività o un evento al piano personale. */
    fun addPlannerItem(kind: String, title: String, whenText: String, description: String) {
        val current = _state.value
        if (current.plannerSaving) return
        val cleanTitle = title.trim()
        val cleanWhen = whenText.trim()
        if (cleanTitle.isEmpty()) {
            _state.update { it.copy(plannerError = "Dai un titolo all'elemento.") }
            return
        }
        if (cleanWhen.isEmpty()) {
            _state.update {
                it.copy(
                    plannerError = if (kind == "event") {
                        "Scrivi data e ora dell'evento, per esempio 12/03/2026 18:00."
                    } else {
                        "Scrivi la scadenza, per esempio 12/03/2026."
                    },
                )
            }
            return
        }
        val base = prefs.baseUrl.ifBlank { current.baseUrl }
        if (base.isBlank()) {
            _state.update { it.copy(plannerError = "Accedi al server prima di salvare.") }
            return
        }
        _state.update { it.copy(plannerSaving = true, plannerError = null, plannerNotice = null) }
        viewModelScope.launch {
            try {
                val payload = if (kind == "event") {
                    client.saveEvent(base, null, cleanTitle, cleanWhen, description)
                } else {
                    client.saveTask(base, null, cleanTitle, cleanWhen, false, description)
                }
                _state.update {
                    it.copy(
                        plannerEvents = payload.events,
                        plannerTasks = payload.tasks,
                        plannerSaving = false,
                        plannerNotice = if (kind == "event") "Evento salvato." else "Attività salvata.",
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        plannerSaving = false,
                        plannerError = error.message ?: "Salvataggio non riuscito.",
                    )
                }
            }
        }
    }

    /** Spunta o toglie la spunta a un'attività. */
    fun togglePlannerTask(item: PlannerItem) {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        if (base.isBlank() || _state.value.plannerSaving) return
        _state.update { it.copy(plannerSaving = true, plannerError = null) }
        viewModelScope.launch {
            try {
                val payload = client.saveTask(
                    base,
                    item.id,
                    item.title,
                    item.dueDate,
                    !item.completed,
                    item.description,
                )
                _state.update {
                    it.copy(
                        plannerEvents = payload.events,
                        plannerTasks = payload.tasks,
                        plannerSaving = false,
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(plannerSaving = false, plannerError = error.message ?: "Attività non aggiornata.")
                }
            }
        }
    }

    fun deletePlannerItem(item: PlannerItem) {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        if (base.isBlank() || _state.value.plannerSaving) return
        _state.update { it.copy(plannerSaving = true, plannerError = null, plannerNotice = null) }
        viewModelScope.launch {
            try {
                val payload = client.deletePlannerItem(base, item)
                _state.update {
                    it.copy(
                        plannerEvents = payload.events,
                        plannerTasks = payload.tasks,
                        plannerSaving = false,
                        plannerNotice = "Elemento eliminato.",
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(plannerSaving = false, plannerError = error.message ?: "Elemento non eliminato.")
                }
            }
        }
    }

    /** Legge provider, modello e provider configurati dal server. */
    fun loadProviderSettings() {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        val current = _state.value
        if (!current.loggedIn || base.isBlank() || current.providerLoading) return
        _state.update { it.copy(providerLoading = true, providerError = null) }
        viewModelScope.launch {
            try {
                val settings = client.providerSettings(base)
                _state.update {
                    it.copy(
                        provider = settings.provider,
                        providerModel = settings.model,
                        providerBaseUrl = settings.baseUrl,
                        providerConfigured = settings.configured,
                        providerConfiguredProviders = settings.configuredProviders,
                        providerModels = settings.models,
                        providerLoading = false,
                        providerError = null,
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        providerLoading = false,
                        providerError = error.message ?: "Configurazione non disponibile.",
                    )
                }
            }
        }
    }

    /** Salva la connessione AI: provider, modello, indirizzo e chiave (se scritta). */
    fun saveProvider(provider: String, model: String, apiUrl: String, apiKey: String) {
        val current = _state.value
        if (current.providerSaving) return
        val problem = providerFormProblem(provider, model, apiKey, current.providerConfiguredProviders)
        if (problem != null) {
            _state.update { it.copy(providerError = problem, providerNotice = null) }
            return
        }
        val base = prefs.baseUrl.ifBlank { current.baseUrl }
        if (base.isBlank()) {
            _state.update { it.copy(providerError = "Accedi al server prima di salvare.") }
            return
        }
        _state.update {
            it.copy(
                providerSaving = true,
                providerError = null,
                providerNotice = null,
                providerCheck = null,
                providerCheckedModels = emptyList(),
            )
        }
        viewModelScope.launch {
            try {
                val saved = client.saveProvider(base, provider, model, apiUrl, apiKey)
                _state.update {
                    it.copy(
                        providerSaving = false,
                        provider = saved.provider,
                        providerModel = saved.model,
                        providerBaseUrl = saved.baseUrl,
                        providerConfigured = saved.configured,
                        providerConfiguredProviders = saved.configuredProviders,
                        providerModels = saved.models,
                        providerNotice = "Connessione salvata: NOKK usa ${Providers.label(saved.provider)} · ${saved.model}.",
                        providerError = null,
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        providerSaving = false,
                        providerError = error.message ?: "Configurazione non salvata.",
                    )
                }
            }
        }
    }

    /** Verifica la connessione e scarica l'elenco modelli del provider. */
    fun checkProvider(provider: String, model: String, apiUrl: String) {
        val current = _state.value
        if (current.providerChecking) return
        val base = prefs.baseUrl.ifBlank { current.baseUrl }
        if (base.isBlank()) {
            _state.update { it.copy(providerError = "Accedi al server prima di verificare.") }
            return
        }
        _state.update {
            it.copy(
                providerChecking = true,
                providerError = null,
                providerNotice = null,
                providerCheck = null,
                providerCheckedModels = emptyList(),
            )
        }
        viewModelScope.launch {
            try {
                val result = client.testProvider(base, provider, model, apiUrl)
                _state.update {
                    it.copy(
                        providerChecking = false,
                        providerCheck = result.message,
                        providerCheckedModels = result.models,
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        providerChecking = false,
                        providerError = error.message ?: "Verifica non riuscita.",
                    )
                }
            }
        }
    }

    fun setBotSection(section: Int) {
        _state.update { it.copy(botSection = section.coerceIn(0, 1)) }
        if (section == 1) refreshPipelines()
    }

    fun setDraft(text: String) {
        _state.update { it.copy(draft = text) }
    }

    fun clearDraft() {
        _state.update { it.copy(draft = "") }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    /** Testo arrivato da una condivisione, da un link o da una scorciatoia. */
    fun prefill(text: String) {
        if (text.isBlank()) return
        _state.update { it.copy(draft = text, tab = TAB_CHAT, focusComposer = true) }
    }

    fun logout() {
        prefs.clearSession()
        prefs.syncedChats = emptySet()
        prefs.pendingDeletes = emptySet()
        prefs.lastReply = ""
        prefs.botsSummary = ""
        prefs.pipelineSummary = ""
        val fresh = newConversation()
        commitConversations(listOf(fresh), fresh.id)
        _state.update {
            it.copy(
                loggedIn = false,
                permissions = emptySet(),
                bots = emptyList(),
                botTemplates = emptyList(),
                selectedBot = null,
                showBotForm = false,
                editingBot = null,
                botNotice = null,
                pipelines = emptyList(),
                pipelinesError = null,
                pipelineNotice = null,
            )
        }
        HeadsetVoiceService.ensure(application)
        refreshWidgets()
    }

    fun login(baseUrl: String, username: String, password: String) {
        if (_state.value.busy) return
        val base = normaliseBaseUrl(baseUrl)
        val cleanUser = username.trim()
        if (base.isEmpty()) {
            _state.update { it.copy(error = "Inserisci l'indirizzo del server.") }
            return
        }
        if (password.isBlank()) {
            _state.update { it.copy(error = "Inserisci la password.") }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val problem = client.login(base, cleanUser, password)
            if (problem != null) {
                _state.update { it.copy(busy = false, error = problem) }
                return@launch
            }
            if (prefs.username.isNotBlank() && prefs.username != cleanUser) {
                // Un'altra persona usa lo stesso telefono: le chat di prima non restano.
                prefs.syncedChats = emptySet()
                prefs.pendingDeletes = emptySet()
                val fresh = newConversation()
                commitConversations(listOf(fresh), fresh.id)
            }
            prefs.username = cleanUser
            _state.update {
                it.copy(
                    busy = false,
                    loggedIn = true,
                    baseUrl = base,
                    username = cleanUser,
                    error = null,
                )
            }
            // Con la sessione attiva può partire l'ascolto con le cuffie.
            HeadsetVoiceService.ensure(application)
            refreshBots()
            syncChats()
        }
    }

    fun refreshBots() {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        if (!_state.value.loggedIn || base.isBlank()) return
        viewModelScope.launch {
            try {
                val payload = client.botsPayload(base)
                cacheBots(payload.bots)
                prefs.botsCache = encodeBots(payload.bots)
                _state.update { current ->
                    val selected = current.selectedBot?.let { bot ->
                        payload.bots.firstOrNull { it.id == bot.id }
                    }
                    current.copy(
                        bots = payload.bots,
                        botTemplates = payload.templates,
                        botsError = null,
                        selectedBot = selected ?: current.selectedBot,
                    )
                }
                refreshWidgets()
            } catch (error: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update { it.copy(botsError = error.message ?: "Bot non disponibili.") }
            }
        }
    }

    fun selectBot(bot: Bot?) {
        prefs.selectedBotId = bot?.id.orEmpty()
        prefs.selectedBotName = bot?.name.orEmpty()
        _state.update { it.copy(selectedBot = bot, tab = TAB_CHAT, botNotice = null) }
    }

    fun openBotForm(bot: Bot? = null) {
        _state.update {
            it.copy(
                tab = TAB_BOTS,
                botSection = 0,
                showBotForm = true,
                editingBot = bot,
                botsError = null,
                botNotice = null,
            )
        }
    }

    fun closeBotForm() {
        _state.update { it.copy(showBotForm = false, editingBot = null, botSaving = false) }
    }

    fun dismissBotNotice() {
        _state.update { it.copy(botNotice = null, pipelineNotice = null) }
    }

    /** Crea o aggiorna un bot sul server con tutti i campi del pannello web. */
    fun saveBot(draft: Bot) {
        val cleanName = draft.name.trim()
        val current = _state.value
        if (current.botSaving) return
        if (cleanName.isEmpty()) {
            _state.update { it.copy(botsError = "Dai un nome al bot.") }
            return
        }
        if (draft.scheduleEnabled && draft.schedulePrompt.isBlank()) {
            _state.update {
                it.copy(botsError = "Scrivi cosa deve fare il bot quando parte da solo.")
            }
            return
        }
        if (!current.loggedIn) {
            _state.update { it.copy(botsError = "Accedi al server per salvare un bot.") }
            return
        }
        _state.update { it.copy(botSaving = true, botsError = null) }
        val editing = current.editingBot != null
        viewModelScope.launch {
            try {
                val payload = client.saveBot(prefs.baseUrl, draft.copy(name = cleanName))
                cacheBots(payload.bots)
                val saved = payload.bots.firstOrNull { it.name == cleanName }
                _state.update {
                    it.copy(
                        botSaving = false,
                        bots = payload.bots,
                        botTemplates = payload.templates,
                        showBotForm = false,
                        editingBot = null,
                        botsError = null,
                        botNotice = (if (editing) "Bot aggiornato: ${saved?.name ?: cleanName}"
                        else "Bot creato: ${saved?.name ?: cleanName}"),
                    )
                }
                if (saved != null && !editing) selectQuietly(saved)
                refreshWidgets()
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        botSaving = false,
                        botsError = error.message ?: "Non sono riuscito a salvare il bot.",
                    )
                }
            }
        }
    }

    fun deleteBot(bot: Bot) {
        if (_state.value.botSaving) return
        _state.update { it.copy(botSaving = true, botsError = null) }
        viewModelScope.launch {
            try {
                val payload = client.deleteBot(prefs.baseUrl, bot.id)
                cacheBots(payload.bots)
                _state.update { current ->
                    val selected = current.selectedBot?.takeIf { it.id != bot.id }
                    current.copy(
                        bots = payload.bots,
                        botTemplates = payload.templates,
                        botSaving = false,
                        showBotForm = false,
                        editingBot = null,
                        selectedBot = selected,
                        botNotice = "Bot eliminato: ${bot.name}",
                    )
                }
                if (_state.value.selectedBot == null) {
                    prefs.selectedBotId = ""
                    prefs.selectedBotName = ""
                }
                refreshWidgets()
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        botSaving = false,
                        botsError = error.message ?: "Non sono riuscito a eliminare il bot.",
                    )
                }
            }
        }
    }

    fun duplicateBot(bot: Bot) {
        val copy = bot.copy(
            id = "",
            name = "${bot.name.take(52)} (copia)",
            runs = emptyList(),
        )
        saveBot(copy)
    }

    fun runBot(bot: Bot) {
        if (!_state.value.loggedIn) return
        viewModelScope.launch {
            try {
                val payload = client.runBot(prefs.baseUrl, bot.id)
                cacheBots(payload.bots)
                _state.update {
                    it.copy(bots = payload.bots, botNotice = "Avviato ${bot.name}: il risultato arriva tra poco.")
                }
                refreshWidgets()
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update { it.copy(botsError = error.message ?: "Non sono riuscito ad avviare il bot.") }
            }
        }
    }

    /** Abilita il browser Playwright per i bot, come dal pannello web. */
    fun enableBrowserForBots() {
        viewModelScope.launch {
            try {
                val message = client.addPlaywrightMcp(prefs.baseUrl)
                _state.update { it.copy(botNotice = message, botsError = null) }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(botsError = error.message ?: "Browser non aggiunto.")
                }
            }
        }
    }

    /** JSON del bot da condividere con un'altra persona. */
    fun exportBot(bot: Bot): String = client.botExport(bot)

    fun refreshPipelines() {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        if (!_state.value.loggedIn || base.isBlank()) return
        viewModelScope.launch {
            try {
                val pipelines = client.pipelines(base)
                cachePipeline(pipelines)
                _state.update {
                    it.copy(pipelines = pipelines, pipelinesError = null)
                }
                refreshWidgets()
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(pipelinesError = error.message ?: "Pipeline non disponibili.")
                }
            }
        }
    }

    fun createPipeline(
        topic: String,
        ideaBot: String,
        buildBot: String,
        reviewBot: String,
        allowTerminal: Boolean,
    ) {
        if (topic.isBlank()) {
            _state.update { it.copy(pipelinesError = "Scrivi su cosa deve lavorare la pipeline.") }
            return
        }
        if (_state.value.pipelineSaving) return
        _state.update { it.copy(pipelineSaving = true, pipelinesError = null) }
        viewModelScope.launch {
            try {
                val pipelines = client.createPipeline(
                    prefs.baseUrl, topic, ideaBot, buildBot, reviewBot, allowTerminal,
                )
                cachePipeline(pipelines)
                _state.update {
                    it.copy(
                        pipelines = pipelines,
                        pipelineSaving = false,
                        pipelinesError = null,
                        pipelineNotice = "Pipeline avviata: le idee arrivano tra poco.",
                    )
                }
                refreshWidgets()
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        pipelineSaving = false,
                        pipelinesError = error.message ?: "Non sono riuscito ad avviare la pipeline.",
                    )
                }
            }
        }
    }

    fun chooseIdea(pipeline: Pipeline, number: Int) {
        viewModelScope.launch {
            try {
                val pipelines = client.chooseIdea(prefs.baseUrl, pipeline.id, number)
                cachePipeline(pipelines)
                _state.update {
                    it.copy(
                        pipelines = pipelines,
                        pipelinesError = null,
                        pipelineNotice = "Idea $number scelta: lo sviluppo è in corso.",
                    )
                }
                refreshWidgets()
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update { it.copy(pipelinesError = error.message ?: "Scelta non registrata.") }
            }
        }
    }

    fun deletePipeline(pipeline: Pipeline) {
        viewModelScope.launch {
            try {
                val pipelines = client.deletePipeline(prefs.baseUrl, pipeline.id)
                cachePipeline(pipelines)
                _state.update {
                    it.copy(
                        pipelines = pipelines,
                        pipelinesError = null,
                        pipelineNotice = "Pipeline eliminata.",
                    )
                }
                refreshWidgets()
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (error: Exception) {
                _state.update { it.copy(pipelinesError = error.message ?: "Pipeline non eliminata.") }
            }
        }
    }

    fun send(text: String = _state.value.draft) {
        val message = text.trim()
        val current = _state.value
        if (message.isEmpty() || current.sending) return
        if (!current.loggedIn) {
            _state.update { it.copy(error = "Accedi al server NOKK nelle impostazioni.") }
            return
        }
        val chatId = current.activeChatId
        val history = current.messages + ChatMessage("user", message)
        val title = current.activeConversation?.let { conversation ->
            if (conversation.messages.isEmpty()) {
                message.lineSequence().first().take(40).ifBlank { "Nuova chat" }
            } else {
                conversation.title
            }
        } ?: "Nuova chat"
        val withUser = current.conversations.map { conversation ->
            if (conversation.id == chatId) {
                conversation.copy(
                    messages = history,
                    title = title,
                    updatedAt = System.currentTimeMillis(),
                )
            } else {
                conversation
            }
        }
        persistConversations(withUser, chatId)
        _state.update {
            it.copy(conversations = withUser, draft = "", sending = true, streaming = "", error = null)
        }
        viewModelScope.launch {
            try {
                val outcome = client.chat(
                    baseUrl = prefs.baseUrl,
                    messages = outgoingMessages(history),
                    botId = current.selectedBot?.id,
                    onPartial = { partial -> _state.update { it.copy(streaming = partial) } },
                    onApproval = { request -> showApproval(chatId, request) },
                    onApprovalGone = { request -> closeApproval(chatId, request) },
                )
                if (outcome.error != null) {
                    // Qualsiasi errore del server (rete, 5xx, 530, timeout) prova prima
                    // la risposta locale del telefono. Se il telefono non può rispondere,
                    // mostra un messaggio chiaro invece del codice HTTP.
                    val result = runCatching {
                        if (prefs.localModelEnabled && localModelManager.isFileValid()) {
                            _state.update { it.copy(streaming = "Modello sul telefono in uso…") }
                        }
                        buildOfflineReply(message)
                    }.getOrNull()
                    val localReply = result?.first
                    val fromModel = result?.second ?: false
                    val replyable = localReply != null &&
                        localReply != OfflineVoiceAnswer.NOT_REACHABLE &&
                        localReply != OfflineVoiceAnswer.MODEL_DISABLED &&
                        localReply != OfflineVoiceAnswer.MODEL_NO_REPLY &&
                        !localReply.startsWith("Modello locale non pronto")
                    if (replyable) {
                        val label = if (fromModel) OfflineVoiceAnswer.PHONE_MODEL_LABEL else OfflineVoiceAnswer.OFFLINE_LABEL
                        val labeled = label + localReply!!
                        val updated = _state.value.conversations.map { conversation ->
                            if (conversation.id == chatId) {
                                conversation.copy(
                                    messages = conversation.messages + ChatMessage("assistant", labeled),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            } else {
                                conversation
                            }
                        }
                        runCatching { persistConversations(updated, _state.value.activeChatId) }
                        _state.update { it.copy(conversations = updated, sending = false, streaming = "", error = null) }
                        prefs.lastReply = labeled
                        refreshWidgets()
                        pushChat(chatId)
                        return@launch
                    }
                    val clearError = when {
                        localReply == OfflineVoiceAnswer.MODEL_DISABLED -> OfflineVoiceAnswer.MODEL_DISABLED
                        localReply?.startsWith("Modello locale non pronto") == true -> localReply!!
                        localReply == OfflineVoiceAnswer.MODEL_NO_REPLY -> OfflineVoiceAnswer.MODEL_NO_REPLY
                        localReply == OfflineVoiceAnswer.NOT_REACHABLE ->
                            com.nokk.mobile.voice.LocalModelManager.notReadyMessage(localModelManager.isFileValid())
                        com.nokk.mobile.voice.isNetworkOrServerError(outcome.error) ->
                            com.nokk.mobile.voice.LocalModelManager.notReadyMessage(localModelManager.isFileValid())
                        else -> outcome.error
                    }
                    _state.update { it.copy(sending = false, streaming = "", error = clearError) }
                } else {
                    val reply = outcome.reply.ifBlank { "Nessuna risposta." }
                    prefs.lastReply = reply
                    _state.update { state ->
                        val updated = state.conversations.map { conversation ->
                            if (conversation.id == chatId) {
                                conversation.copy(
                                    messages = conversation.messages + ChatMessage("assistant", reply),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            } else {
                                conversation
                            }
                        }
                        persistConversations(updated, state.activeChatId)
                        state.copy(conversations = updated, sending = false, streaming = "")
                    }
                    refreshWidgets()
                    pushChat(chatId)
                }
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (offline: java.io.IOException) {
                // Nessuna rete: prova prima il modello locale sul telefono.
                val result = runCatching {
                    if (prefs.localModelEnabled && localModelManager.isFileValid()) {
                        _state.update { it.copy(streaming = "Modello sul telefono in uso…") }
                    }
                    buildOfflineReply(message)
                }.getOrNull()
                val localReply = result?.first
                val fromModel = result?.second ?: false
                val replyable = localReply != null &&
                    localReply != OfflineVoiceAnswer.NOT_REACHABLE &&
                    localReply != OfflineVoiceAnswer.MODEL_DISABLED &&
                    localReply != OfflineVoiceAnswer.MODEL_NO_REPLY &&
                    !localReply.startsWith("Modello locale non pronto")
                if (replyable) {
                    val label = if (fromModel) OfflineVoiceAnswer.PHONE_MODEL_LABEL else OfflineVoiceAnswer.OFFLINE_LABEL
                    val labeled = label + localReply!!
                    val updated = _state.value.conversations.map { conversation ->
                        if (conversation.id == chatId) {
                            conversation.copy(
                                messages = conversation.messages + ChatMessage("assistant", labeled),
                                updatedAt = System.currentTimeMillis(),
                            )
                        } else {
                            conversation
                        }
                    }
                    runCatching { persistConversations(updated, _state.value.activeChatId) }
                    _state.update { it.copy(conversations = updated, sending = false, streaming = "", error = null) }
                    prefs.lastReply = labeled
                    refreshWidgets()
                    pushChat(chatId)
                    return@launch
                }
                // Nessuna risposta locale: il messaggio resta in coda e parte da solo.
                val pending = addPending(
                    decodeOutbox(prefs.outbox),
                    PendingMessage(chatId, message, System.currentTimeMillis()),
                )
                prefs.outbox = encodeOutbox(pending)
                val clearError = when {
                    localReply == null -> com.nokk.mobile.voice.LocalModelManager.notReadyMessage(localModelManager.isFileValid())
                    localReply == OfflineVoiceAnswer.MODEL_DISABLED -> OfflineVoiceAnswer.MODEL_DISABLED
                    localReply.startsWith("Modello locale non pronto") -> localReply
                    localReply == OfflineVoiceAnswer.MODEL_NO_REPLY -> OfflineVoiceAnswer.MODEL_NO_REPLY
                    localReply == OfflineVoiceAnswer.NOT_REACHABLE ->
                        com.nokk.mobile.voice.LocalModelManager.notReadyMessage(localModelManager.isFileValid())
                    else -> localReply
                }
                _state.update {
                    it.copy(
                        sending = false,
                        streaming = "",
                        error = clearError,
                        outboxCount = pending.size,
                        outboxNotice = "Sei offline: il messaggio partirà appena torna la rete.",
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        sending = false,
                        streaming = "",
                        error = error.message ?: "Richiesta non riuscita.",
                    )
                }
            }
        }
    }

    /**
     * Rimanda l'ultimo messaggio quando non è arrivata la risposta.
     * Toglie il messaggio dalla cronologia e lo invia di nuovo, così non resta doppio.
     */
    fun retryLastMessage() {
        val current = _state.value
        if (current.sending || current.outboxCount > 0) return
        val chat = current.activeConversation ?: return
        val last = chat.messages.lastOrNull() ?: return
        if (last.role != "user") return
        val trimmed = current.conversations.map {
            if (it.id == chat.id) it.copy(messages = it.messages.dropLast(1)) else it
        }
        persistConversations(trimmed, current.activeChatId)
        _state.update { it.copy(conversations = trimmed) }
        send(last.content)
    }

    /** Riprova il primo messaggio senza rete. Gli altri restano in coda. */
    fun retryOutbox() {
        val current = _state.value
        if (!current.loggedIn || current.sending) return
        val items = decodeOutbox(prefs.outbox)
        val first = items.firstOrNull() ?: run {
            if (current.outboxCount != 0) _state.update { it.copy(outboxCount = 0) }
            return
        }
        val chat = current.conversations.firstOrNull { it.id == first.chatId }
        if (chat == null) {
            val rest = removePending(items, first)
            prefs.outbox = encodeOutbox(rest)
            _state.update { it.copy(outboxCount = rest.size) }
            retryOutbox()
            return
        }
        val base = prefs.baseUrl.ifBlank { current.baseUrl }
        viewModelScope.launch {
            try {
                val outcome = client.chat(
                    baseUrl = base,
                    messages = outgoingMessages(chat.messages),
                    botId = null,
                    onPartial = { partial -> _state.update { it.copy(streaming = partial) } },
                    onApproval = { request -> showApproval(chat.id, request) },
                    onApprovalGone = { request -> closeApproval(chat.id, request) },
                )
                val rest = removePending(items, first)
                prefs.outbox = encodeOutbox(rest)
                if (outcome.error != null) {
                    val notice = if (com.nokk.mobile.voice.isNetworkOrServerError(outcome.error)) {
                        "Server NOKK non raggiungibile: messaggio in coda."
                    } else {
                        outcome.error
                    }
                    _state.update {
                        it.copy(streaming = "", outboxCount = rest.size, outboxNotice = notice)
                    }
                    return@launch
                }
                val reply = outcome.reply.ifBlank { "Nessuna risposta." }
                val updated = _state.value.conversations.map { conversation ->
                    if (conversation.id == chat.id) {
                        conversation.copy(
                            messages = conversation.messages + ChatMessage("assistant", reply),
                            updatedAt = System.currentTimeMillis(),
                        )
                    } else {
                        conversation
                    }
                }
                persistConversations(updated, _state.value.activeChatId)
                _state.update {
                    it.copy(
                        conversations = updated,
                        streaming = "",
                        outboxCount = rest.size,
                        outboxNotice = "Messaggio in attesa inviato.",
                    )
                }
                prefs.lastReply = reply
                pushChat(chat.id)
                refreshWidgets()
                if (rest.isNotEmpty()) retryOutbox()
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (_: Exception) {
                // Ancora senza rete: resta in coda.
            }
        }
    }

    fun dismissOutboxNotice() {
        _state.update { it.copy(outboxNotice = null) }
    }

    /** Porta un'attività o un evento nella chat, già scritto come domanda. */
    fun askAboutItem(item: PlannerItem) {
        val whenText = if (item.isEvent) item.startsAt else item.dueDate
        val text = buildString {
            append(if (item.isEvent) "Parlami di questo evento: " else "Aiutami con questa attività: ")
            append(item.title)
            if (whenText.isNotBlank()) append(" (").append(whenText).append(")")
            if (item.description.isNotBlank()) append("\n").append(item.description)
        }
        _state.update { it.copy(draft = text, tab = TAB_CHAT, error = null) }
    }

    /**
     * Aggiunge in coda all'ultimo messaggio utente un riassunto compatto delle
     * uscite sci (oggi e ultima uscita). Il testo mostrato nella chat resta
     * quello scritto dall'utente: il contesto parte solo verso il server.
     */
    private fun outgoingMessages(history: List<ChatMessage>): List<ChatMessage> {
        if (!prefs.skiAttachContext) return history
        val last = history.lastOrNull() ?: return history
        if (last.role != "user") return history
        val context = skiChatContext(skiStore.load())
        if (context.isBlank()) return history
        val enriched = last.copy(content = last.content + "\n\n" + context)
        return history.dropLast(1) + enriched
    }

    /** Ricarica lo storico delle uscite sci dal telefono, ricalcolando se serve. */
    fun refreshSki() {
        if (prefs.skiRecalcVersion < 149) {
            skiStore.recalcAll()
            prefs.skiRecalcVersion = 149
        }
        _state.update { it.copy(skiOutings = skiStore.load()) }
    }

    fun deleteSkiOuting(id: String) {
        skiStore.delete(id)
        _state.update { it.copy(skiOutings = skiStore.load()) }
    }

    /** Accende o spegne l'invio dei dati sci come contesto nella chat. */
    fun setSkiAttachContext(on: Boolean) {
        prefs.skiAttachContext = on
        _state.update { it.copy(skiAttachContext = on) }
    }

    /** Accende o spegne la voce in cuffia (parola "hey nokk" e risposta ad alta voce). */
    fun setVoiceAssistant(on: Boolean) {
        prefs.voiceAssistant = on
        _state.update { it.copy(voiceAssistant = on) }
    }

    /** Accende o spegne la voce Sci sempre nella barra. */
    fun setSkiAlwaysInBar(on: Boolean) {
        prefs.skiAlwaysInBar = on
        _state.update { it.copy(skiAlwaysInBar = on) }
    }

    /** Accende o spegne la condivisione posizione Sci. */
    fun setLocationSharing(on: Boolean) {
        prefs.locationSharing = on
        _state.update { it.copy(locationSharing = on) }
        if (!on) SkiLiveShare.stopSharing()
    }

    /** Accende o spegne «hey nokk» con le cuffie collegate, anche fuori dallo Sci. */
    fun setHeadsetVoice(on: Boolean) {
        prefs.headsetVoice = on
        _state.update { it.copy(headsetVoice = on) }
        HeadsetVoiceService.ensure(application)
    }

    /** Accende o spegne l'ascolto «hey nokk» anche senza cuffie, col microfono del telefono. */
    fun setPhoneVoice(on: Boolean) {
        if (on) {
            val hasMic = ContextCompat.checkSelfPermission(application, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                _state.update { it.copy(error = "Serve il permesso microfono per ascoltare senza cuffie.") }
                return
            }
        }
        prefs.phoneVoice = on
        _state.update { it.copy(phoneVoice = on, error = null) }
        HeadsetVoiceService.ensure(application)
    }

    /** Accende o spegne la risposta breve a voce. */
    fun setShortVoiceReply(on: Boolean) {
        prefs.shortVoiceReply = on
        _state.update { it.copy(shortVoiceReply = on) }
    }

    /** Accende o spegne il suono breve di conferma quando «hey nokk» viene riconosciuto. */
    fun setWakeWordSound(on: Boolean) {
        prefs.wakeWordSound = on
        _state.update { it.copy(wakeWordSound = on) }
    }

    fun setLocalModelEnabled(on: Boolean) {
        prefs.localModelEnabled = on
        _state.update { it.copy(localModelEnabled = on) }
    }

    fun downloadLocalModel() {
        if (_state.value.localModelDownloading) return
        if (localModelManager.isFileValid()) {
            _state.update { it.copy(localModelDownloaded = true, localModelProgress = 100, localModelError = null) }
            return
        }
        _state.update { it.copy(localModelDownloading = true, localModelProgress = 0, localModelError = null) }
        viewModelScope.launch {
            val result = localModelManager.download { progress ->
                _state.update { it.copy(localModelProgress = progress) }
            }
            _state.update {
                it.copy(
                    localModelDownloading = false,
                    localModelDownloaded = localModelManager.isFileValid(),
                    localModelProgress = if (result.isSuccess) 100 else it.localModelProgress,
                    localModelError = result.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun deleteLocalModel() {
        localModelManager.delete()
        _state.update {
            it.copy(
                localModelDownloaded = false,
                localModelProgress = 0,
                localModelError = null,
            )
        }
    }

    /** Prova il modello locale e mostra la risposta grezza in un messaggio impostazioni. */
    fun testLocalModel() {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.Default) { localModelManager.generateRaw("ciao") }
            val error = if (raw.isNullOrBlank()) localModelManager.lastModelError() else null
            _state.update {
                it.copy(
                    settingsMessage = if (!raw.isNullOrBlank()) {
                        "Test modello (grezzo): $raw"
                    } else if (error == null) {
                        "Test modello: nessuna risposta (modello non disponibile o errore)."
                    } else {
                        null
                    },
                    settingsError = if (raw.isNullOrBlank() && error != null) {
                        "Test modello: $error"
                    } else {
                        null
                    },
                )
            }
        }
    }

    /** Minuti di sosta prima del fermo automatico dell'uscita sci (0 = mai). */
    fun setSkiAutoStopMinutes(minutes: Int) {
        prefs.skiAutoStopMinutes = minutes
        _state.update { it.copy(skiAutoStopMinutes = minutes) }
    }

    /** Costruisce una risposta locale quando il server non è raggiungibile. Ritorna la risposta e se proviene dal modello generativo. */
    private suspend fun buildOfflineReply(question: String): Pair<String, Boolean> {
        val weather = decodeWeather(application.prefs.weatherCache)
        val batteryPercent = runCatching {
            val bm = application.getSystemService(android.content.Context.BATTERY_SERVICE) as android.os.BatteryManager
            bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrNull()
        val locationText = runCatching {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    application,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                val lm = application.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
                listOf(android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.NETWORK_PROVIDER)
                    .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                    .firstOrNull()
                    ?.let { "lat ${it.latitude}, lon ${it.longitude}" }
            } else null
        }.getOrNull()
        val context = OfflineVoiceAnswer.Context(
            nowMillis = System.currentTimeMillis(),
            outings = skiStore.load(),
            cachedWeather = weather,
            batteryPercent = batteryPercent,
            locationText = locationText,
        )
        // Prima: compiti e piano, non sci.
        if (com.nokk.mobile.voice.OfflineVoiceAnswer.isPlannerQuestion(question)) {
            val cached = decodePlanner(prefs.plannerCache)
            val tasks = cached.tasks.filter { !it.completed }
            val reply = if (tasks.isEmpty()) {
                "Oggi non ci sono compiti."
            } else {
                "Compiti di oggi: " + tasks.joinToString(", ") { it.title } + "."
            }
            return reply to false
        }
        // Primo tentativo: regole.
        val rules = OfflineVoiceAnswer.answer(question, context)
        if (rules != null) return rules to false
        // Secondo tentativo: frase normalizzata.
        val normalized = OfflineVoiceAnswer.normalize(question)
        if (normalized != question.lowercase().trim()) {
            val rules2 = OfflineVoiceAnswer.answer(normalized, context)
            if (rules2 != null) return rules2 to false
        }
        // Tentativi con il modello locale, su più forme della frase.
        if (prefs.localModelEnabled && localModelManager.isFileValid()) {
            _state.update { it.copy(streaming = "Modello sul telefono in uso…") }
            // Prima: intenzioni fisse con dati calcolati dal codice.
            val variants = listOf(question, normalized).distinct()
            for (variant in variants) {
                val intent = withContext(Dispatchers.Default) { localModelManager.classify(variant) }
                if (intent != null && intent != com.nokk.mobile.voice.LocalIntent.UNKNOWN) {
                    val intentReply = OfflineVoiceAnswer.answerForIntent(intent, context)
                    if (intentReply.isNotBlank() && intentReply != OfflineVoiceAnswer.NOT_REACHABLE) {
                        return intentReply to false
                    }
                }
            }
            // Poi: chat libera per chiacchiere e domande semplici.
            var chat = withContext(Dispatchers.Default) { localModelManager.generate(question) }
            if (chat.isNullOrBlank()) {
                // Riprova una volta ricaricando il motore/servizio.
                localModelManager.reset()
                _state.update { it.copy(streaming = "Modello sul telefono in uso…") }
                chat = withContext(Dispatchers.Default) { localModelManager.generate(question) }
            }
            if (!chat.isNullOrBlank()) {
                return chat.trim() to true
            }
            // Il modello non ha risposto: messaggio chiaro, non del PC.
            return OfflineVoiceAnswer.MODEL_NO_REPLY to false
        }
        return if (prefs.localModelEnabled) {
            com.nokk.mobile.voice.LocalModelManager.notReadyMessage(localModelManager.isFileValid()) to false
        } else {
            com.nokk.mobile.voice.OfflineVoiceAnswer.MODEL_DISABLED to false
        }
    }

    /**
     * Domanda fatta a voce durante lo Sci: usa la stessa chat e lo stesso
     * contesto sci, salva domanda e risposta nella conversazione aperta e
     * restituisce la risposta alla voce in cuffia.
     */
    fun askFromVoice(question: String, callback: (String?) -> Unit) {
        val message = question.trim()
        val current = _state.value
        if (message.isEmpty() || current.sending || !current.loggedIn) {
            callback(null)
            return
        }
        val chatId = current.activeChatId
        val history = current.messages + ChatMessage("user", message)
        val title = current.activeConversation?.let { conversation ->
            if (conversation.messages.isEmpty()) {
                message.lineSequence().first().take(40).ifBlank { "Nuova chat" }
            } else {
                conversation.title
            }
        } ?: "Nuova chat"
        val withUser = current.conversations.map { conversation ->
            if (conversation.id == chatId) {
                conversation.copy(
                    messages = history,
                    title = title,
                    updatedAt = System.currentTimeMillis(),
                )
            } else {
                conversation
            }
        }
        persistConversations(withUser, chatId)
        _state.update {
            it.copy(conversations = withUser, sending = true, streaming = "", error = null)
        }
        viewModelScope.launch {
            try {
                val outcome = client.chat(
                    baseUrl = prefs.baseUrl,
                    messages = outgoingMessages(history),
                    botId = current.selectedBot?.id,
                    onPartial = { partial -> _state.update { it.copy(streaming = partial) } },
                    onApproval = { request -> showApproval(chatId, request) },
                    onApprovalGone = { request -> closeApproval(chatId, request) },
                )
                if (outcome.error != null) {
                    val (reply, fromModel) = runCatching { buildOfflineReply(message) }.getOrDefault(OfflineVoiceAnswer.NOT_REACHABLE to false)
                    val label = if (fromModel) OfflineVoiceAnswer.PHONE_MODEL_LABEL else OfflineVoiceAnswer.OFFLINE_LABEL
                    if (reply != OfflineVoiceAnswer.NOT_REACHABLE && reply != OfflineVoiceAnswer.MODEL_NO_REPLY && reply != OfflineVoiceAnswer.MODEL_DISABLED && !reply.startsWith("Modello locale non pronto")) {
                        val chatReply = label + reply
                        val updated = _state.value.conversations.map { conversation ->
                            if (conversation.id == chatId) {
                                conversation.copy(
                                    messages = conversation.messages + ChatMessage("assistant", chatReply),
                                    updatedAt = System.currentTimeMillis(),
                                )
                            } else {
                                conversation
                            }
                        }
                        runCatching { persistConversations(updated, _state.value.activeChatId) }
                        _state.update { it.copy(conversations = updated, sending = false, streaming = "", error = null) }
                        prefs.lastReply = chatReply
                        refreshWidgets()
                        callback(if (prefs.shortVoiceReply) OfflineVoiceAnswer.shortenForVoice(reply) else reply)
                        return@launch
                    }
                    val notReadyMsg = com.nokk.mobile.voice.LocalModelManager.notReadyMessage(localModelManager.isFileValid())
                    _state.update { it.copy(sending = false, streaming = "", error = notReadyMsg) }
                    callback(null)
                    return@launch
                }
                val reply = outcome.reply.ifBlank { "Nessuna risposta." }
                prefs.lastReply = reply
                val updated = _state.value.conversations.map { conversation ->
                    if (conversation.id == chatId) {
                        conversation.copy(
                            messages = conversation.messages + ChatMessage("assistant", reply),
                            updatedAt = System.currentTimeMillis(),
                        )
                    } else {
                        conversation
                    }
                }
                persistConversations(updated, _state.value.activeChatId)
                _state.update { it.copy(conversations = updated, sending = false, streaming = "") }
                refreshWidgets()
                pushChat(chatId)
                callback(if (prefs.shortVoiceReply) OfflineVoiceAnswer.shortenForVoice(reply) else reply)
            } catch (expired: SessionExpired) {
                expireSession()
                callback(null)
            } catch (error: Exception) {
                val unreachable = error is java.io.IOException ||
                    (error.message ?: "").contains("raggiungibile", ignoreCase = true) ||
                    (error.message ?: "").contains("rete", ignoreCase = true) ||
                    (error.message ?: "").contains("timeout", ignoreCase = true)
                if (unreachable) {
                    val (reply, fromModel) = buildOfflineReply(message)
                    val label = if (fromModel) OfflineVoiceAnswer.PHONE_MODEL_LABEL else OfflineVoiceAnswer.OFFLINE_LABEL
                    val chatReply = if (reply != OfflineVoiceAnswer.NOT_REACHABLE && reply != OfflineVoiceAnswer.MODEL_NO_REPLY && reply != OfflineVoiceAnswer.MODEL_DISABLED && !reply.startsWith("Modello locale non pronto")) label + reply else reply
                    val updated = _state.value.conversations.map { conversation ->
                        if (conversation.id == chatId) {
                            conversation.copy(
                                messages = conversation.messages + ChatMessage("assistant", chatReply),
                                updatedAt = System.currentTimeMillis(),
                            )
                        } else {
                            conversation
                        }
                    }
                    persistConversations(updated, _state.value.activeChatId)
                    _state.update { it.copy(conversations = updated, sending = false, streaming = "", error = null) }
                    prefs.lastReply = chatReply
                    refreshWidgets()
                    callback(if (prefs.shortVoiceReply) OfflineVoiceAnswer.shortenForVoice(reply) else reply)
                    return@launch
                }
                _state.update {
                    it.copy(
                        sending = false,
                        streaming = "",
                        error = error.message ?: "Richiesta non riuscita.",
                    )
                }
                callback(null)
            }
        }
    }

    /**
     * Registra nella chat la richiesta di approvazione. Se l'app è in
     * background manda un avviso locale: il tocco apre questa chat.
     */
    private fun showApproval(chatId: String, request: ApprovalRequest) {
        val current = _state.value
        val chat = current.conversations.firstOrNull { it.id == chatId }
        val already = chat?.messages?.any { message ->
            approvalCardFromMessage(message)?.actionId == request.actionId
        } == true
        if (chat != null && !already) {
            val updated = current.conversations.map { conversation ->
                if (conversation.id == chatId) {
                    conversation.copy(
                        messages = conversation.messages + approvalMessage(ApprovalCard(request)),
                        updatedAt = System.currentTimeMillis(),
                    )
                } else {
                    conversation
                }
            }
            persistConversations(updated, current.activeChatId)
            _state.update { it.copy(conversations = updated) }
        }
        _state.update { state ->
            if (state.pendingApprovals.any { it.actionId == request.actionId }) state
            else state.copy(pendingApprovals = state.pendingApprovals + request)
        }
        if (!appInForeground) notifyApproval(application, chatId, ApprovalCard(request))
    }

    /** Il job non è più in attesa e nessuno l'ha deciso dal telefono: la scheda si chiude. */
    private fun closeApproval(chatId: String, request: ApprovalRequest) {
        updateApprovalCard(chatId, request.actionId) { card ->
            if (card.pending) card.copy(state = APPROVAL_CLOSED, note = APPROVAL_STALE_MESSAGE) else card
        }
        _state.update { state ->
            state.copy(pendingApprovals = state.pendingApprovals.filterNot { it.actionId == request.actionId })
        }
    }

    /** Sostituisce una scheda di approvazione nella chat, se è cambiata. */
    private fun updateApprovalCard(chatId: String, actionId: String, transform: (ApprovalCard) -> ApprovalCard) {
        val current = _state.value
        var changed = false
        val updated = current.conversations.map { conversation ->
            if (conversation.id != chatId) return@map conversation
            var cardChanged = false
            val messages = conversation.messages.map { message ->
                val card = approvalCardFromMessage(message)
                if (card == null || card.actionId != actionId) return@map message
                val next = transform(card)
                if (next == card) return@map message
                cardChanged = true
                approvalMessage(next)
            }
            if (!cardChanged) return@map conversation
            changed = true
            conversation.copy(messages = messages)
        }
        if (changed) {
            persistConversations(updated, current.activeChatId)
            _state.update { it.copy(conversations = updated) }
        }
    }

    /** Approva o rifiuta un comando: dalla scheda in chat o dall'elenco in Occhio. */
    fun respondApproval(chatId: String?, request: ApprovalRequest, approved: Boolean) {
        val key = request.actionId
        if (key in _state.value.approvalBusy) return
        _state.update {
            it.copy(approvalBusy = it.approvalBusy + key, approvalError = null, approvalNotice = null)
        }
        cancelApprovalNotification(application, key)
        viewModelScope.launch {
            val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
            val result = try {
                client.respondApproval(base, request.jobId, request.actionId, approved)
            } catch (expired: SessionExpired) {
                _state.update { it.copy(approvalBusy = it.approvalBusy - key) }
                expireSession()
                return@launch
            } catch (_: Exception) {
                ApprovalResult.Failed(APPROVAL_NETWORK_ERROR)
            }
            settleApproval(chatId, request, approved, result)
        }
    }

    private fun settleApproval(
        chatId: String?,
        request: ApprovalRequest,
        approved: Boolean,
        result: ApprovalResult,
    ) {
        val key = request.actionId
        when (result) {
            is ApprovalResult.Sent -> {
                if (chatId != null) {
                    updateApprovalCard(chatId, key) { card ->
                        card.copy(
                            state = if (approved) APPROVAL_APPROVED else APPROVAL_REJECTED,
                            note = decidedNote(approved),
                        )
                    }
                }
                _state.update { state ->
                    state.copy(
                        approvalBusy = state.approvalBusy - key,
                        pendingApprovals = state.pendingApprovals.filterNot { it.actionId == key },
                        approvalNotice = if (approved) {
                            "Approvato da telefono: il comando è in esecuzione."
                        } else {
                            "Rifiutato da telefono: il comando non è stato eseguito."
                        },
                        approvalError = null,
                    )
                }
            }
            ApprovalResult.Stale, ApprovalResult.Missing -> {
                val note = if (result == ApprovalResult.Missing) {
                    APPROVAL_MISSING_MESSAGE
                } else {
                    APPROVAL_STALE_MESSAGE
                }
                if (chatId != null) {
                    updateApprovalCard(chatId, key) { card ->
                        if (card.pending) card.copy(state = APPROVAL_CLOSED, note = note) else card
                    }
                }
                _state.update { state ->
                    state.copy(
                        approvalBusy = state.approvalBusy - key,
                        pendingApprovals = state.pendingApprovals.filterNot { it.actionId == key },
                        approvalNotice = null,
                        approvalError = note,
                    )
                }
            }
            is ApprovalResult.Failed -> {
                if (chatId != null) {
                    updateApprovalCard(chatId, key) { card ->
                        if (card.pending) card.copy(note = result.message) else card
                    }
                }
                _state.update { state ->
                    state.copy(
                        approvalBusy = state.approvalBusy - key,
                        approvalNotice = null,
                        approvalError = if (chatId == null) result.message else null,
                    )
                }
            }
        }
    }

    fun dismissApprovalNotice() {
        _state.update { it.copy(approvalNotice = null, approvalError = null) }
    }

    /** Apre una chat da un avviso, anche se un'altra risposta è in corso. */
    fun openChat(id: String) {
        val current = _state.value
        if (id.isBlank() || current.conversations.none { it.id == id }) return
        commitConversations(current.conversations, id)
        _state.update { it.copy(tab = TAB_CHAT, error = null) }
    }

    /** Accende o spegne gli avvisi di pipeline e bot. */
    fun setNotifyJobs(on: Boolean) {
        prefs.notifyJobs = on
        if (on) scheduleJobWatch(application) else stopJobWatch(application)
        _state.update { it.copy(notifyJobs = on) }
    }

    /** Carica in blocco i dati della schermata Occhio. */
    fun refreshEye() {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        if (!_state.value.loggedIn || base.isBlank() || _state.value.eyeLoading) return
        _state.update { it.copy(eyeLoading = true, eyeError = null) }
        viewModelScope.launch {
            var problems = 0
            try {
                val payload = client.planner(base)
                prefs.plannerCache = encodePlanner(payload)
                _state.update {
                    it.copy(
                        plannerEvents = payload.events,
                        plannerTasks = payload.tasks,
                        plannerFromCache = false,
                    )
                }
            } catch (expired: SessionExpired) {
                expireSession()
                return@launch
            } catch (_: Exception) {
                problems++
            }
            try {
                val payload = client.botsPayload(base)
                cacheBots(payload.bots)
                prefs.botsCache = encodeBots(payload.bots)
                _state.update {
                    current ->
                    current.copy(bots = payload.bots, botTemplates = payload.templates)
                }
            } catch (expired: SessionExpired) {
                expireSession()
                return@launch
            } catch (_: Exception) {
                problems++
            }
            try {
                val pipelines = client.pipelines(base)
                cachePipeline(pipelines)
                _state.update { it.copy(pipelines = pipelines) }
            } catch (expired: SessionExpired) {
                expireSession()
                return@launch
            } catch (_: Exception) {
                problems++
            }
            try {
                val approvals = client.pendingApprovals(base)
                _state.update { it.copy(pendingApprovals = approvals) }
            } catch (expired: SessionExpired) {
                expireSession()
                return@launch
            } catch (_: Exception) {
                problems++
            }
            try {
                val info = client.session(base)
                _state.update {
                    it.copy(permissions = info.permissions, knownPermissions = info.knownPermissions)
                }
            } catch (expired: SessionExpired) {
                expireSession()
                return@launch
            } catch (_: Exception) {
                problems++
            }
            val now = System.currentTimeMillis()
            val fresh = _state.value
            prefs.eyeSummary = encodeEyeCard(
                eyeCard(
                    eyeSummary(
                        events = fresh.plannerEvents,
                        tasks = fresh.plannerTasks,
                        pipelines = fresh.pipelines,
                        bots = fresh.bots,
                        today = java.time.LocalDate.now().toString(),
                    ),
                ),
            )
            prefs.lastEyeCheck = now
            _state.update {
                it.copy(
                    eyeLoading = false,
                    eyeCheckedAt = now,
                    eyeError = if (problems > 0) "Alcuni dati non sono arrivati: riprova." else null,
                )
            }
            refreshWidgets()
        }
    }

    /** Unisce la cronologia del server con quella del telefono. */
    fun syncChats() {
        val current = _state.value
        val base = prefs.baseUrl.ifBlank { current.baseUrl }
        if (!current.loggedIn || base.isBlank() || current.sending) return
        viewModelScope.launch {
            try {
                var pending = prefs.pendingDeletes
                for (id in pending.toList()) {
                    try {
                        client.deleteChat(base, id)
                        pending = pending - id
                    } catch (expired: SessionExpired) {
                        throw expired
                    } catch (_: Exception) {
                        // Riproviamo al prossimo sync.
                    }
                }
                prefs.pendingDeletes = pending
                val remote = client.chats(base)
                val fresh = _state.value
                if (fresh.sending) return@launch
                val synced = prefs.syncedChats
                val result = mergeChats(
                    local = fresh.conversations,
                    remote = remote,
                    activeId = fresh.activeChatId,
                    syncedIds = synced,
                    pendingDeletes = pending,
                )
                if (result.conversations.isEmpty()) {
                    // Il web ha cancellato tutto: resta una chat vuota, non quelle vecchie.
                    val blank = newConversation()
                    commitConversations(listOf(blank), blank.id)
                } else {
                    commitConversations(result.conversations, result.activeId)
                }
                var next = (synced - result.removedIds) + remote.map { it.id }
                for (chat in result.upload) {
                    try {
                        client.saveChat(base, chat)
                        next = next + chat.id
                    } catch (expired: SessionExpired) {
                        throw expired
                    } catch (_: Exception) {
                        // Riproviamo al prossimo sync.
                    }
                }
                prefs.syncedChats = next
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (_: Exception) {
                // Offline: la cronologia locale continua a funzionare.
            }
        }
    }

    private fun pushChat(chatId: String) {
        val base = prefs.baseUrl.ifBlank { _state.value.baseUrl }
        val chat = _state.value.conversations.firstOrNull { it.id == chatId } ?: return
        if (base.isBlank() || !_state.value.loggedIn || chat.messages.isEmpty()) return
        viewModelScope.launch {
            try {
                client.saveChat(base, chat)
                prefs.syncedChats = prefs.syncedChats + chat.id
            } catch (expired: SessionExpired) {
                expireSession()
            } catch (_: Exception) {
                // Riproviamo al prossimo sync.
            }
        }
    }

    private fun selectQuietly(bot: Bot) {
        prefs.selectedBotId = bot.id
        prefs.selectedBotName = bot.name
        _state.update { it.copy(selectedBot = bot) }
    }

    private fun cacheBots(bots: List<Bot>) {
        prefs.botsSummary = bots
            .take(5)
            .joinToString("\n") { "${it.emoji}|${it.name}" }
    }

    private fun cachePipeline(pipelines: List<Pipeline>) {
        val latest = pipelines.lastOrNull()
        prefs.pipelineSummary = latest?.let { "${it.topic}|${it.status}" }.orEmpty()
    }

    private fun refreshWidgets() {
        viewModelScope.launch {
            runCatching { QuickChatWidget().updateAll(application) }
            runCatching { BotsWidget().updateAll(application) }
            runCatching { PipelineWidget().updateAll(application) }
            runCatching { EyeWidget().updateAll(application) }
        }
    }

    private fun expireSession() {
        prefs.clearSession()
        _state.update {
            it.copy(
                loggedIn = false,
                sending = false,
                streaming = "",
                error = "Sessione scaduta: accedi di nuovo.",
            )
        }
    }

    companion object {
        const val TAB_CHAT = 0
        const val TAB_PLAN = 1
        const val TAB_BOTS = 2
        const val TAB_EYE = 3
        const val TAB_SETTINGS = 4
        const val TAB_SCI = 5

        /** Controllo automatico al massimo ogni sei ore. */
        private const val AUTO_CHECK_INTERVAL_MILLIS = 6L * 60 * 60 * 1000
    }
}
