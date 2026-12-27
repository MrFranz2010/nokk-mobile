package com.nokk.mobile

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import com.nokk.mobile.data.AppUpdater
import com.nokk.mobile.data.ErrorLog
import com.nokk.mobile.data.NokkClient
import com.nokk.mobile.data.NokkPrefs
import com.nokk.mobile.data.SkiStore
import com.nokk.mobile.notify.scheduleJobWatch
import com.nokk.mobile.notify.scheduleUpdateCheck

class NokkApplication : Application(), Configuration.Provider {
    lateinit var prefs: NokkPrefs
        private set
    lateinit var client: NokkClient
        private set
    lateinit var updater: AppUpdater
        private set
    lateinit var skiStore: SkiStore
        private set

    /** Domanda fatta a voce dalla sezione Sci: la chat la invia al server. */
    var voiceAsk: ((String, (String?) -> Unit) -> Unit)? = null

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            com.nokk.mobile.data.ErrorLog.log(this, "UNCAUGHT", throwable, thread.name)
            defaultHandler?.uncaughtException(thread, throwable)
        }
        // Il processo separato `:llm` non deve toccare WorkManager né lo stato
        // dell'app principale: WorkManagerInitializer non gira in quel processo.
        if (applicationInfo.processName != packageName) return
        // Inizializzazione esplicita di WorkManager: non dipendiamo dall'auto-init
        // via App Startup (InitializationProvider), che in alcune build non parte.
        runCatching { WorkManager.initialize(this, workManagerConfiguration) }
        prefs = NokkPrefs(this)
        client = NokkClient(prefs)
        updater = AppUpdater()
        skiStore = SkiStore(this)
        // scheduleJobWatch non deve poter chiudere l'app all'avvio.
        runCatching { scheduleJobWatch(this) }
            .onFailure { ErrorLog.log(this, "JobWatch", it, "scheduleJobWatch fallito all'avvio") }
        runCatching { scheduleUpdateCheck(this) }
            .onFailure { ErrorLog.log(this, "UpdateCheck", it, "scheduleUpdateCheck fallito all'avvio") }
    }
}