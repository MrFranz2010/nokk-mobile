package com.nokk.mobile.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.nokk.mobile.MainActivity
import com.nokk.mobile.R
import com.nokk.mobile.data.NokkPrefs
import com.nokk.mobile.data.decodeEyeCard

private val EyeText = Color(0xFFF0EDF7)
private val EyeMuted = Color(0xFFB4AEC4)
private val EyeGood = Color(0xFF5FD3C4)
private val EyeWarn = Color(0xFFF5A524)
private val EyeBad = Color(0xFFE5484D)

/**
 * Widget "Occhio": dice subito se serve fare qualcosa.
 * Legge il riepilogo salvato dall'app, quindi non usa la rete da solo.
 */
class EyeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val card = decodeEyeCard(NokkPrefs(context).eyeSummary)
        val color = when (card?.health) {
            "bad" -> EyeBad
            "warn" -> EyeWarn
            else -> EyeGood
        }
        val title = when (card?.health) {
            "bad" -> "Serve il tuo intervento"
            "warn" -> "Qualcosa aspetta te"
            else -> "Tutto tranquillo"
        }
        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(28.dp)
                        .background(ImageProvider(R.drawable.widget_background))
                        .padding(18.dp)
                        .clickable(actionStartActivity(openEye(context))),
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.glance.layout.Box(
                            modifier = GlanceModifier
                                .size(10.dp)
                                .cornerRadius(5.dp)
                                .background(ColorProvider(color)),
                        ) {}
                        Spacer(GlanceModifier.size(8.dp))
                        Text(
                            text = "NOKK · occhio",
                            style = TextStyle(
                                color = ColorProvider(EyeMuted),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    Spacer(GlanceModifier.height(10.dp))
                    Text(
                        text = title,
                        style = TextStyle(
                            color = ColorProvider(EyeText),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    val lines = card?.lines.orEmpty().take(3)
                    if (lines.isEmpty()) {
                        Text(
                            text = "Apri Occhio per aggiornare il riepilogo.",
                            style = TextStyle(color = ColorProvider(EyeMuted), fontSize = 12.sp),
                            maxLines = 2,
                        )
                    } else {
                        for ((emoji, text) in lines) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth().padding(bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(text = emoji, style = TextStyle(fontSize = 12.sp))
                                Spacer(GlanceModifier.size(6.dp))
                                Text(
                                    text = text,
                                    style = TextStyle(color = ColorProvider(EyeText), fontSize = 12.sp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.glance.layout.Box(
                            modifier = GlanceModifier
                                .cornerRadius(16.dp)
                                .background(ImageProvider(R.drawable.widget_pill))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .clickable(actionStartActivity(openEye(context))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Apri Occhio",
                                style = TextStyle(
                                    color = ColorProvider(EyeText),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun openEye(context: Context): Intent =
    Intent(context, MainActivity::class.java).setData(Uri.parse("nokk://eye"))

class EyeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EyeWidget()
}
