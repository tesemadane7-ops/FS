package com.example.focusshield

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.CheckboxDefaults
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.ToggleableStateKey
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// ---------- Colors (match the in-app screen) ----------
private fun fixed(c: Color) = ColorProvider(day = c, night = c)
private val CardBg = fixed(Color.White)
private val TitleColor = fixed(Color(0xFF0F172A))
private val SubtitleColor = fixed(Color(0xFF6B7280))
private val ProgressColor = fixed(Color(0xFF4F46E5))
private val ButtonBg = fixed(Color(0xFF0F172A))
private val ButtonText = fixed(Color.White)
private val BoxColor = fixed(Color(0xFF6B7280))

val HabitIdKey = ActionParameters.Key<Long>("habitId")

// Changing this value forces the widget to redraw with fresh data
private val TickKey = longPreferencesKey("tick")

class FocusShieldWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content() }
    }

    @Composable
    private fun Content() {
        val context = LocalContext.current
        currentState(key = TickKey) // reading this makes the widget redraw when the tick changes

        // Data is read here (not in provideGlance) so every redraw sees the latest values
        val habits = Prefs.habits(context)
        val done = Prefs.habitsDone(context)
        val doneCount = habits.count { it.id in done }
        android.util.Log.d("FocusShield", "DRAW: $doneCount of ${habits.size} done")

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(CardBg)
                .cornerRadius(24.dp)
                .padding(16.dp)
        ) {
            Text(
                "Daily activities",
                style = TextStyle(color = TitleColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                "Tick everything to count today on your streak.",
                style = TextStyle(color = SubtitleColor, fontSize = 12.sp),
                modifier = GlanceModifier.padding(top = 2.dp)
            )
            Text(
                "$doneCount of ${habits.size} done today",
                style = TextStyle(color = ProgressColor, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                modifier = GlanceModifier.padding(top = 8.dp, bottom = 4.dp)
            )

            habits.forEach { h ->
                CheckBox(
                    checked = h.id in done,
                    onCheckedChange = actionRunCallback<ToggleActivityAction>(
                        actionParametersOf(HabitIdKey to h.id)
                    ),
                    text = h.name,
                    colors = CheckboxDefaults.colors(
                        checkedColor = ProgressColor,
                        uncheckedColor = BoxColor
                    ),
                    style = TextStyle(color = TitleColor, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = GlanceModifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(ButtonBg)
                        .cornerRadius(16.dp)
                        .padding(vertical = 10.dp)
                        .clickable(actionStartActivity<MainActivity>())
                ) {
                    Text(
                        "+ Add activity",
                        style = TextStyle(
                            color = ButtonText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
        }
    }
}

/** Bump the tick on every widget instance and redraw. */
suspend fun redrawFocusShieldWidgets(context: Context) {
    val manager = GlanceAppWidgetManager(context)
    manager.getGlanceIds(FocusShieldWidget::class.java).forEach { id ->
        updateAppWidgetState(context, id) { prefs: androidx.datastore.preferences.core.MutablePreferences ->
            prefs[TickKey] = System.currentTimeMillis()
        }
        FocusShieldWidget().update(context, id)
    }
}

class ToggleActivityAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val id = parameters[HabitIdKey] ?: return
        try {
            val wanted = parameters[ToggleableStateKey] ?: (id !in Prefs.habitsDone(context))
            Prefs.setHabitDone(context, id, wanted) // also updates the streak
            android.util.Log.d("FocusShield", "TAP: id=$id wanted=$wanted -> ${Prefs.habitsDone(context).size} done")
            redrawFocusShieldWidgets(context)
        } catch (e: Exception) {
            android.util.Log.e("FocusShield", "Toggle failed", e)
        }
    }
}

class FocusShieldWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FocusShieldWidget()
}

/** Call from the app (Prefs.syncDay) when activities change. Safe from any thread. */
fun refreshFocusShieldWidget(c: Context) {
    val app = c.applicationContext
    CoroutineScope(Dispatchers.Default).launch {
        try {
            redrawFocusShieldWidgets(app)
        } catch (e: Exception) {
            android.util.Log.e("FocusShield", "Refresh failed", e)
        }
    }
}
