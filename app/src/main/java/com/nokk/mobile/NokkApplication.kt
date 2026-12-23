package com.nokk.mobile

import android.app.Application
import com.nokk.mobile.data.AppUpdater
import com.nokk.mobile.data.NokkClient
import com.nokk.mobile.data.NokkPrefs
import com.nokk.mobile.data.SkiStore
import com.nokk.mobile.notify.scheduleJobWatch

class NokkApplication : Application() {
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
        prefs = NokkPrefs(this)
        client = NokkClient(prefs)
        updater = AppUpdater()
        skiStore = SkiStore(this)
        scheduleJobWatch(this)
    }
}
