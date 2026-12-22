package com.nokk.mobile

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nokk.mobile.ski.SkiService
import com.nokk.mobile.ui.NokkApp
import com.nokk.mobile.voice.HeadsetVoiceService
import com.nokk.mobile.ui.NokkTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        askNotificationPermission()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val lightBars = state.theme.isLight(systemDark)
            val activity = LocalContext.current as? Activity
            LaunchedEffect(lightBars, activity) {
                val window = activity?.window ?: return@LaunchedEffect
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
            NokkTheme(choice = state.theme) {
                NokkApp(viewModel)
            }
        }
    }

    /** Da Android 13 gli avvisi servono un permesso esplicito. */
    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppForeground(true)
        // Con cuffie collegate e interruttore acceso, "hey nokk" resta attivo.
        HeadsetVoiceService.ensure(this)
    }

    override fun onStop() {
        viewModel.setAppForeground(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // Allinea la cronologia con il server quando si torna sull'app.
        viewModel.syncChats()
        // Cerca una versione nuova anche senza riavviare l'app.
        viewModel.checkForUpdates(manual = false)
        // I messaggi scritti senza rete partono appena c'è connessione.
        viewModel.retryOutbox()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(SkiService.EXTRA_OPEN_SCI, false)) {
            intent.removeExtra(SkiService.EXTRA_OPEN_SCI)
            viewModel.setTab(ChatViewModel.TAB_SCI)
            return
        }
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                if (shared.isNotEmpty()) viewModel.prefill(shared)
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val selected = intent
                    .getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (selected.isNotEmpty()) viewModel.prefill(selected)
            }
            Intent.ACTION_VIEW -> {
                val uri: Uri = intent.data ?: return
                when (uri.host) {
                    "bots" -> {
                        viewModel.setTab(ChatViewModel.TAB_BOTS)
                        if (uri.getQueryParameter("new") == "1") viewModel.openBotForm()
                    }
                    "pipeline", "pipelines" -> {
                        viewModel.setTab(ChatViewModel.TAB_BOTS)
                        viewModel.setBotSection(1)
                    }
                    "eye", "occhio" -> {
                        viewModel.setTab(ChatViewModel.TAB_EYE)
                        viewModel.refreshEye()
                    }
                    "planner", "plan" -> viewModel.setTab(ChatViewModel.TAB_PLAN)
                    "ski", "sci" -> {
                        viewModel.setTab(ChatViewModel.TAB_SCI)
                        if (uri.getQueryParameter("start") == "1") {
                            val hasLocation = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (hasLocation) SkiService.start(this)
                        }
                    }
                    "chat" -> {
                        viewModel.setTab(ChatViewModel.TAB_CHAT)
                        // Da un avviso di approvazione: apre direttamente quella chat.
                        val chatId = uri.getQueryParameter("id").orEmpty()
                        if (chatId.isNotBlank()) viewModel.openChat(chatId)
                        val text = uri.getQueryParameter("text").orEmpty()
                        if (text.isNotBlank()) viewModel.prefill(text)
                        if (uri.getQueryParameter("focus") == "1") viewModel.openQuickAsk()
                    }
                }
            }
        }
    }
}
