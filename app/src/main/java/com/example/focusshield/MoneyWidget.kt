package com.example.focusshield

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf

// ---------- Colors ----------
private fun fixed(c: Color) = ColorProvider(day = c, night = c)
private val CardBg = fixed(Color.White)
private val TitleColor = fixed(Color(0xFF0F172A))
private val SubtitleColor = fixed(Color(0xFF6B7280))
private val Accent = fixed(Color(0xFF4F46E5))
private val Good = fixed(Color(0xFF16A34A))
private val TrackColor = fixed(Color(0xFFE5E7EB))
private val ButtonBg = fixed(Color(0xFF0F172A))
private val ButtonText = fixed(Color.White)

private val MoneyTickKey = longPreferencesKey("money_tick")

class MoneyWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content() }
    }

    @Composable
    private fun Content() {
        val c = LocalContext.current
        currentState(key = MoneyTickKey) // redraw whenever the tick changes

        // Read fresh data on every draw
        val autoSaved = Prefs.autoSavedCents(c)
        val deposits = Prefs.depositsTotalCents(c)
        val total = autoSaved + deposits
        val streak = Prefs.currentStreak(c)
        val goodDays = Prefs.goodDays(c)
        val goals = Prefs.goals(c).take(3)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(CardBg)
                .cornerRadius(24.dp)
                .padding(16.dp)
        ) {
            Text(
                "Money",
                style = TextStyle(color = SubtitleColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
            Text(
                Prefs.fmt(c, total),
                style = TextStyle(color = TitleColor, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                "Auto ${Prefs.fmt(c, autoSaved)}  ·  Deposits ${Prefs.fmt(c, deposits)}",
                style = TextStyle(color = SubtitleColor, fontSize = 11.sp)
            )

            Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(
                    "Streak: $streak day${if (streak == 1) "" else "s"}",
                    style = TextStyle(color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                )
                Spacer(GlanceModifier.width(12.dp))
                Text(
                    "$goodDays good days",
                    style = TextStyle(color = Good, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                )
            }

            if (goals.isEmpty()) {
                Text(
                    "No savings goals yet. Open the app to add one.",
                    style = TextStyle(color = SubtitleColor, fontSize = 12.sp),
                    modifier = GlanceModifier.padding(top = 10.dp)
                )
            } else {
                goals.forEach { g ->
                    val saved = Prefs.goalSavedCents(c, g.id)
                    val p = if (g.targetCents > 0)
                        (saved.toFloat() / g.targetCents.toFloat()).coerceIn(0f, 1f) else 0f
                    Column(modifier = GlanceModifier.fillMaxWidth().padding(top = 10.dp)) {
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            Text(
                                g.name,
                                style = TextStyle(color = TitleColor, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                modifier = GlanceModifier.defaultWeight()
                            )
                            Text(
                                "${(p * 100).toInt()}%",
                                style = TextStyle(color = SubtitleColor, fontSize = 12.sp)
                            )
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = p,
                            modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                            color = if (p >= 1f) Good else Accent,
                            backgroundColor = TrackColor
                        )
                        Text(
                            "${Prefs.fmt(c, saved)} of ${Prefs.fmt(c, g.targetCents)}",
                            style = TextStyle(color = SubtitleColor, fontSize = 11.sp),
                            modifier = GlanceModifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(ButtonBg)
                        .cornerRadius(16.dp)
                        .padding(vertical = 9.dp)
                        .clickable(
                            actionStartActivity<MainActivity>(
                                actionParametersOf(ActionParameters.Key<String>("open") to "money")
                            )
                        )                ) {
                    Text(
                        "Open money",
                        style = TextStyle(
                            color = ButtonText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
        }
    }
}

class MoneyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MoneyWidget()
}

suspend fun redrawMoneyWidgets(context: Context) {
    val manager = GlanceAppWidgetManager(context)
    manager.getGlanceIds(MoneyWidget::class.java).forEach { id ->
        updateAppWidgetState(context, id) { prefs: MutablePreferences ->
            prefs[MoneyTickKey] = System.currentTimeMillis()
        }
        MoneyWidget().update(context, id)
    }
}

/** Call from the app whenever money data changes. Safe from any thread. */
fun refreshMoneyWidget(c: Context) {
    val app = c.applicationContext
    CoroutineScope(Dispatchers.Default).launch {
        try {
            redrawMoneyWidgets(app)
        } catch (e: Exception) {
            android.util.Log.e("FocusShield", "Money refresh failed", e)
        }
    }
}
