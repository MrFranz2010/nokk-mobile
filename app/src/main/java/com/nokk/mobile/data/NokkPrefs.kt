package com.nokk.mobile.data

import android.content.Context

/**
 * Preferenze private dell'app: indirizzo del server, cookie di sessione e
 * anteprime per i widget. Niente password: si usa solo il cookie.
 */
class NokkPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "nokk",
        Context.MODE_PRIVATE,
    )

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BASE_URL, value.trim().trimEnd('/')).apply()
        }

    var username: String
        get() = prefs.getString(KEY_USERNAME, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_USERNAME, value).apply()
        }

    var cookie: String?
        get() = prefs.getString(KEY_COOKIE, null)
        set(value) {
            prefs.edit().putString(KEY_COOKIE, value).apply()
        }

    var lastReply: String
        get() = prefs.getString(KEY_LAST_REPLY, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_LAST_REPLY, value).apply()
        }

    var selectedBotId: String
        get() = prefs.getString(KEY_BOT_ID, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BOT_ID, value).apply()
        }

    var selectedBotName: String
        get() = prefs.getString(KEY_BOT_NAME, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BOT_NAME, value).apply()
        }

    /** Righe "emoji|nome" separate da newline, mostrate dal widget dei bot. */
    var botsSummary: String
        get() = prefs.getString(KEY_BOTS_SUMMARY, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BOTS_SUMMARY, value).apply()
        }

    /** "topic|stato" della pipeline più recente, mostrata dal widget. */
    var pipelineSummary: String
        get() = prefs.getString(KEY_PIPELINE_SUMMARY, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_PIPELINE_SUMMARY, value).apply()
        }

    /** Indirizzo da cui leggere l'ultima release (GitHub o un JSON compatibile). */
    var updateChannel: String
        get() = prefs.getString(KEY_UPDATE_CHANNEL, DEFAULT_UPDATE_CHANNEL).orEmpty()
        set(value) {
            prefs.edit().putString(KEY_UPDATE_CHANNEL, value.trim()).apply()
        }

    /** Conversazioni locali in JSON: ognuna con titolo e messaggi. */
    var conversations: String
        get() = prefs.getString(KEY_CONVERSATIONS, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_CONVERSATIONS, value).apply()
        }

    /** Chat che si trovano già sul server: se spariscono, le ha cancellate il web. */
    var syncedChats: Set<String>
        get() = prefs.getStringSet(KEY_SYNCED_CHATS, emptySet()).orEmpty().toSet()
        set(value) {
            prefs.edit().putStringSet(KEY_SYNCED_CHATS, value).apply()
        }

    /** Cancellazioni non ancora confermate dal server: si riprovano al prossimo sync. */
    var pendingDeletes: Set<String>
        get() = prefs.getStringSet(KEY_PENDING_DELETES, emptySet()).orEmpty().toSet()
        set(value) {
            prefs.edit().putStringSet(KEY_PENDING_DELETES, value).apply()
        }

    /** Conversazione aperta all'ultimo uso. */
    var activeConversation: String
        get() = prefs.getString(KEY_ACTIVE_CONVERSATION, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_ACTIVE_CONVERSATION, value).apply()
        }

    /** Tema scelto: id di [com.nokk.mobile.ui.ThemeChoice], "system" se assente. */
    var theme: String
        get() = prefs.getString(KEY_THEME, "system").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_THEME, value).apply()
        }

    /** Ultimo controllo automatico, in millisecondi. */
    var lastUpdateCheck: Long
        get() = prefs.getLong(KEY_UPDATE_CHECK, 0L)
        set(value) {
            prefs.edit().putLong(KEY_UPDATE_CHECK, value).apply()
        }

    /** Versione che l'utente ha rimandato: non la riproponiamo a ogni avvio. */
    var skippedUpdate: String
        get() = prefs.getString(KEY_UPDATE_SKIPPED, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_UPDATE_SKIPPED, value).apply()
        }

    /** Messaggi scritti senza rete, in attesa di partire. */
    var outbox: String
        get() = prefs.getString(KEY_OUTBOX, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_OUTBOX, value).apply()
        }

    /** Ultima fotografia di pipeline e bot: serve a capire cosa è cambiato. */
    var jobSnapshot: String
        get() = prefs.getString(KEY_JOB_SNAPSHOT, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_JOB_SNAPSHOT, value).apply()
        }

    /** Chiavi `id|giorno` dei promemoria già mostrati. */
    var reminderKeys: Set<String>
        get() = prefs.getStringSet(KEY_REMINDERS, emptySet()).orEmpty().toSet()
        set(value) {
            prefs.edit().putStringSet(KEY_REMINDERS, value).apply()
        }

    /** Copia locale dei bot, per le letture senza rete. */
    var botsCache: String
        get() = prefs.getString(KEY_BOTS_CACHE, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BOTS_CACHE, value).apply()
        }

    /** Copia locale del piano, per le letture senza rete. */
    var plannerCache: String
        get() = prefs.getString(KEY_PLANNER_CACHE, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_PLANNER_CACHE, value).apply()
        }

    /** Riepilogo compatto per il widget Occhio. */
    var eyeSummary: String
        get() = prefs.getString(KEY_EYE_SUMMARY, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_EYE_SUMMARY, value).apply()
        }

    /** Ultimo controllo della schermata Occhio, in millisecondi. */
    var lastEyeCheck: Long
        get() = prefs.getLong(KEY_EYE_CHECK, 0L)
        set(value) {
            prefs.edit().putLong(KEY_EYE_CHECK, value).apply()
        }

    /** Avvisi per pipeline e bot. */
    var notifyJobs: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_JOBS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_NOTIFY_JOBS, value).apply()
        }

    /** Voce in cuffia durante lo Sci: parola "hey nokk" e risposta ad alta voce. */
    var voiceAssistant: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ASSISTANT, true)
        set(value) {
            prefs.edit().putBoolean(KEY_VOICE_ASSISTANT, value).apply()
        }

    /** Condivisione posizione Sci con un link (ntfy.sh, senza login). */
    var locationSharing: Boolean
        get() = prefs.getBoolean(KEY_LOCATION_SHARING, false)
        set(value) {
            prefs.edit().putBoolean(KEY_LOCATION_SHARING, value).apply()
        }

    /** Mostra sempre la voce Sci nella barra in basso. */
    var skiAlwaysInBar: Boolean
        get() = prefs.getBoolean(KEY_SKI_ALWAYS_BAR, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SKI_ALWAYS_BAR, value).apply()
        }

    /** Ascolto di "hey nokk" con le cuffie collegate, anche fuori dallo Sci. */
    var headsetVoice: Boolean
        get() = prefs.getBoolean(KEY_HEADSET_VOICE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_HEADSET_VOICE, value).apply()
        }

    /** Ascolto di "hey nokk" anche senza cuffie, con il microfono del telefono. */
    var phoneVoice: Boolean
        get() = prefs.getBoolean(KEY_PHONE_VOICE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PHONE_VOICE, value).apply()
        }

    /** Modello locale opzionale per capire le domande offline. */
    var localModelEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCAL_MODEL_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_LOCAL_MODEL_ENABLED, value).apply()
        }

    /** Indirizzo da cui scaricare il modello locale (modificabile). */
    var localModelUrl: String
        get() = prefs.getString(KEY_LOCAL_MODEL_URL, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_LOCAL_MODEL_URL, value.trim()).apply()
        }

    /** Risposta breve a voce: una frase, senza preamboli. */
    var shortVoiceReply: Boolean
        get() = prefs.getBoolean(KEY_SHORT_VOICE_REPLY, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SHORT_VOICE_REPLY, value).apply()
        }

    /** Suono breve di conferma quando «hey nokk» viene riconosciuto. */
    var wakeWordSound: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD_SOUND, true)
        set(value) {
            prefs.edit().putBoolean(KEY_WAKE_WORD_SOUND, value).apply()
        }

    /** Minuti di sosta (velocità sotto 1 km/h) prima del fermo automatico; 0 = mai. */
    var skiAutoStopMinutes: Int
        get() = prefs.getInt(KEY_SKI_AUTO_STOP, com.nokk.mobile.ski.SkiAutoStop.DEFAULT_MINUTES)
        set(value) {
            prefs.edit().putInt(KEY_SKI_AUTO_STOP, value).apply()
        }

    /** Versione dell'ultimo ricalcolo dello storico sci. */
    var skiRecalcVersion: Int
        get() = prefs.getInt(KEY_SKI_RECALC_VERSION, 0)
        set(value) {
            prefs.edit().putInt(KEY_SKI_RECALC_VERSION, value).apply()
        }

    /** Ultimo meteo letto, per le risposte offline (formato compatto). */
    var weatherCache: String
        get() = prefs.getString(KEY_WEATHER_CACHE, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_WEATHER_CACHE, value).apply()
        }

    /** Allega i dati sci di oggi e dell'ultima uscita ai messaggi della chat. */
    var skiAttachContext: Boolean
        get() = prefs.getBoolean(KEY_SKI_CHAT_CONTEXT, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SKI_CHAT_CONTEXT, value).apply()
        }

    val loggedIn: Boolean
        get() = !cookie.isNullOrBlank()

    fun clearSession() {
        prefs.edit().remove(KEY_COOKIE).apply()
    }

    /** Esporta le impostazioni modificabili in JSON. */
    fun exportSettings(): String = SettingsBackup.toJson(toSettingsData())

    /** Applica un blocco di impostazioni importato. */
    fun importSettings(text: String): SettingsData {
        val data = SettingsBackup.fromJson(text)
        applySettings(data)
        return data
    }

    fun toSettingsData(): SettingsData = SettingsData(
        baseUrl = baseUrl,
        username = username,
        theme = theme,
        updateChannel = updateChannel,
        notifyJobs = notifyJobs,
        voiceAssistant = voiceAssistant,
        headsetVoice = headsetVoice,
        phoneVoice = phoneVoice,
        locationSharing = locationSharing,
        skiAlwaysInBar = skiAlwaysInBar,
        shortVoiceReply = shortVoiceReply,
        wakeWordSound = wakeWordSound,
        localModelEnabled = localModelEnabled,
        localModelUrl = localModelUrl,
        skiAutoStopMinutes = skiAutoStopMinutes,
        skiAttachContext = skiAttachContext,
    )

    fun applySettings(data: SettingsData) {
        baseUrl = data.baseUrl
        username = data.username
        theme = data.theme
        updateChannel = data.updateChannel
        notifyJobs = data.notifyJobs
        voiceAssistant = data.voiceAssistant
        headsetVoice = data.headsetVoice
        phoneVoice = data.phoneVoice
        locationSharing = data.locationSharing
        skiAlwaysInBar = data.skiAlwaysInBar
        shortVoiceReply = data.shortVoiceReply
        wakeWordSound = data.wakeWordSound
        localModelEnabled = data.localModelEnabled
        localModelUrl = data.localModelUrl
        skiAutoStopMinutes = data.skiAutoStopMinutes
        skiAttachContext = data.skiAttachContext
    }

    private companion object {
        const val KEY_BASE_URL = "base_url"
        const val KEY_USERNAME = "username"
        const val KEY_COOKIE = "cookie"
        const val KEY_LAST_REPLY = "last_reply"
        const val KEY_BOT_ID = "selected_bot_id"
        const val KEY_BOT_NAME = "selected_bot_name"
        const val KEY_BOTS_SUMMARY = "bots_summary"
        const val KEY_PIPELINE_SUMMARY = "pipeline_summary"
        const val KEY_UPDATE_CHANNEL = "update_channel"
        const val KEY_UPDATE_CHECK = "update_check_at"
        const val KEY_UPDATE_SKIPPED = "update_skipped"
        const val KEY_THEME = "theme"
        const val KEY_CONVERSATIONS = "conversations"
        const val KEY_ACTIVE_CONVERSATION = "active_conversation"
        const val KEY_SYNCED_CHATS = "synced_chats"
        const val KEY_PENDING_DELETES = "pending_chat_deletes"
        const val KEY_OUTBOX = "outbox"
        const val KEY_JOB_SNAPSHOT = "job_snapshot"
        const val KEY_EYE_CHECK = "eye_checked_at"
        const val KEY_EYE_SUMMARY = "eye_summary"
        const val KEY_PLANNER_CACHE = "planner_cache"
        const val KEY_BOTS_CACHE = "bots_cache"
        const val KEY_REMINDERS = "reminder_keys"
        const val KEY_NOTIFY_JOBS = "notify_jobs"
        const val KEY_SKI_CHAT_CONTEXT = "ski_chat_context"
        const val KEY_VOICE_ASSISTANT = "voice_assistant"
        const val KEY_HEADSET_VOICE = "headset_voice"
    const val KEY_LOCATION_SHARING = "location_sharing"
    const val KEY_SKI_ALWAYS_BAR = "ski_always_bar"
    const val KEY_PHONE_VOICE = "phone_voice"
        const val KEY_WAKE_WORD_SOUND = "wake_word_sound"
    const val KEY_SHORT_VOICE_REPLY = "short_voice_reply"
        const val KEY_LOCAL_MODEL_ENABLED = "local_model_enabled"
        const val KEY_LOCAL_MODEL_URL = "local_model_url"
        const val KEY_SKI_AUTO_STOP = "ski_auto_stop_minutes"
    const val KEY_SKI_RECALC_VERSION = "ski_recalc_version"
        const val KEY_WEATHER_CACHE = "weather_cache"

        /** Release del repository del progetto: l'APK è allegato alla release. */
        const val DEFAULT_UPDATE_CHANNEL =
            "https://api.github.com/repos/MrFranz2010/nokk-mobile/releases/latest"
    }
}
