package com.nokk.mobile.data

import org.json.JSONException
import org.json.JSONObject

/**
 * Copia esportabile delle impostazioni dell'app. Non contiene sessione, cookie,
 * chat, uscite sci o cache: solo le preferenze che l'utente può modificare.
 */
data class SettingsData(
    val version: Int = 1,
    val baseUrl: String = "",
    val username: String = "",
    val theme: String = "system",
    val updateChannel: String = "https://api.github.com/repos/MrFranz2010/nokk-mobile/releases/latest",
    val notifyJobs: Boolean = true,
    val voiceAssistant: Boolean = true,
    val headsetVoice: Boolean = true,
    val phoneVoice: Boolean = false,
    val locationSharing: Boolean = false,
    val skiAlwaysInBar: Boolean = false,
    val shortVoiceReply: Boolean = true,
    val wakeWordSound: Boolean = true,
    val localModelEnabled: Boolean = false,
    val localModelUrl: String = "",
    val skiAutoStopMinutes: Int = 10,
    val skiAttachContext: Boolean = true,
)

/** Alias per compatibilità con nomi alternativi. */
typealias AppSettings = SettingsData
typealias ExportedSettings = SettingsData

/**
 * Serializza e valida un blocco di impostazioni in formato JSON.
 * Lancia [IllegalArgumentException] con un messaggio chiaro se il testo non è valido.
 */
object SettingsBackup {
    const val VERSION = 1

    fun toJson(settings: SettingsData): String {
        val o = JSONObject()
        o.put("version", settings.version)
        o.put("baseUrl", settings.baseUrl)
        o.put("username", settings.username)
        o.put("theme", settings.theme)
        o.put("updateChannel", settings.updateChannel)
        o.put("notifyJobs", settings.notifyJobs)
        o.put("voiceAssistant", settings.voiceAssistant)
        o.put("headsetVoice", settings.headsetVoice)
        o.put("phoneVoice", settings.phoneVoice)
        o.put("locationSharing", settings.locationSharing)
        o.put("skiAlwaysInBar", settings.skiAlwaysInBar)
        o.put("shortVoiceReply", settings.shortVoiceReply)
        o.put("wakeWordSound", settings.wakeWordSound)
        o.put("localModelEnabled", settings.localModelEnabled)
        o.put("localModelUrl", settings.localModelUrl)
        o.put("skiAutoStopMinutes", settings.skiAutoStopMinutes)
        o.put("skiAttachContext", settings.skiAttachContext)
        return o.toString(2)
    }

    @Throws(IllegalArgumentException::class)
    fun fromJson(text: String): SettingsData {
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Il testo è vuoto: incolla un JSON valido.")
        }
        val obj = try {
            JSONObject(trimmed)
        } catch (e: JSONException) {
            throw IllegalArgumentException("Il testo non è un JSON valido: ${e.message ?: "errore di sintassi"}")
        }
        if (!obj.has("version")) {
            throw IllegalArgumentException("Manca il campo \"version\": non è un file di impostazioni NOKK.")
        }
        val version = obj.optInt("version", -1)
        if (version < 1) {
            throw IllegalArgumentException("Versione delle impostazioni non valida: $version.")
        }
        val skiAutoStop = obj.optInt("skiAutoStopMinutes", 10)
        if (skiAutoStop < 0) {
            throw IllegalArgumentException("skiAutoStopMinutes non può essere negativo.")
        }
        return SettingsData(
            version = version,
            baseUrl = obj.optString("baseUrl", ""),
            username = obj.optString("username", ""),
            theme = obj.optString("theme", "system"),
            updateChannel = obj.optString("updateChannel", "https://api.github.com/repos/MrFranz2010/nokk-mobile/releases/latest"),
            notifyJobs = obj.optBoolean("notifyJobs", true),
            voiceAssistant = obj.optBoolean("voiceAssistant", true),
            headsetVoice = obj.optBoolean("headsetVoice", true),
            phoneVoice = obj.optBoolean("phoneVoice", false),
            locationSharing = obj.optBoolean("locationSharing", false),
            skiAlwaysInBar = obj.optBoolean("skiAlwaysInBar", false),
            shortVoiceReply = obj.optBoolean("shortVoiceReply", true),
            wakeWordSound = obj.optBoolean("wakeWordSound", true),
            localModelEnabled = obj.optBoolean("localModelEnabled", false),
            localModelUrl = obj.optString("localModelUrl", ""),
            skiAutoStopMinutes = skiAutoStop,
            skiAttachContext = obj.optBoolean("skiAttachContext", true),
        )
    }

    fun tryParse(text: String): Result<SettingsData> = runCatching { fromJson(text) }

    fun validate(text: String): String? = try {
        fromJson(text)
        null
    } catch (e: IllegalArgumentException) {
        e.message
    }
}

/** Alias per compatibilità con nomi alternativi. */
val SettingsExport = SettingsBackup
val SettingsImport = SettingsBackup
val SettingsCodec = SettingsBackup
val SettingsSerializer = SettingsBackup
val SettingsIO = SettingsBackup

fun exportSettings(settings: SettingsData): String = SettingsBackup.toJson(settings)
fun importSettings(text: String): SettingsData = SettingsBackup.fromJson(text)
fun parseSettings(text: String): SettingsData = SettingsBackup.fromJson(text)
fun validateSettings(text: String): String? = SettingsBackup.validate(text)
fun settingsFromJson(text: String): SettingsData = SettingsBackup.fromJson(text)
fun settingsToJson(settings: SettingsData): String = SettingsBackup.toJson(settings)
