package com.nokk.mobile.widget

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.nokk.mobile.MainActivity
import com.nokk.mobile.R
import com.nokk.mobile.ski.SkiLive
import com.nokk.mobile.ski.SkiService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val SkiAccent = Color(0xFF9A8CFF)
private val SkiTextMain = Color(0xFFF0EDF7)
private val SkiTextMuted = Color(0xFFB4AEC4)

class SkiWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ui = skiWidgetUi(SkiLive.state.value)
        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(28.dp)
                        .background(ImageProvider(R.drawable.widget_background))
                        .padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = GlanceModifier
                                .size(10.dp)
                                .cornerRadius(5.dp)
                                .background(ColorProvider(SkiAccent)),
                        ) {}
                        Spacer(GlanceModifier.width(8.dp))
                        Text(
                            text = "SCI",
                            style = TextStyle(
                                color = ColorProvider(SkiAccent),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(GlanceModifier.defaultWeight())
                        Text(
                            text = ui.status,
                            style = TextStyle(
                                color = ColorProvider(SkiTextMain),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                    Spacer(GlanceModifier.height(10.dp))
                    Text(
                        text = if (ui.detail.isBlank()) "Nessuna uscita in corso." else ui.detail,
                        style = TextStyle(
                            color = ColorProvider(SkiTextMain),
                            fontSize = 13.sp,
                        ),
                        maxLines = 3,
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(18.dp)
                            .background(ColorProvider(SkiAccent))
                            .clickable(actionRunCallback<SkiToggleCallback>()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ui.buttonLabel,
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

class SkiWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SkiWidget()
}

class SkiToggleCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val hasLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val active = SkiLive.state.value.recording || SkiLive.state.value.waitingForGps
        if (!hasLocation) {
            val intent = Intent(context, MainActivity::class.java).apply {
                data = android.net.Uri.parse("nokk://ski")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(intent)
        } else if (active) {
            SkiService.stop(context)
        } else {
            SkiService.start(context)
        }
        SkiWidgetUpdater.update(context)
    }
}

object SkiWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    fun update(context: Context) {
        scope.launch {
            runCatching { SkiWidget().updateAll(context) }
        }
    }
}