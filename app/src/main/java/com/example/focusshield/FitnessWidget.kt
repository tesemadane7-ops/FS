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
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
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
import java.time.LocalDate

// ---------- Colors (match the in-app screen) ----------
private fun fixed(c: Color) = ColorProvider(day = c, night = c)
private val CardBg = fixed(Color.White)
private val TitleColor = fixed(Color(0xFF0F172A))
private val SubtitleColor = fixed(Color(0xFF6B7280))
private val Primary = fixed(Color(0xFF5046E5))
private val BoxColor = fixed(Color(0xFF6B7280))
private val ButtonText = fixed(Color.White)

private val FitTickKey = longPreferencesKey("fit_tick")
private val FitStepKey = ActionParameters.Key<String>("fitStep")
private val FitOpenKey = ActionParameters.Key<String>("open")

class FitnessWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content() }
    }

    @Composable
    private fun Content() {
        val c = LocalContext.current
        currentState(key = FitTickKey) // redraw when the tick changes

        // Read fresh data on every draw
        val dow = LocalDate.now().dayOfWeek.value
        val plan = Fitness.plan.firstOrNull { it.dow == dow }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(CardBg)
                .cornerRadius(24.dp)
                .padding(16.dp)
        ) {
            if (plan == null) {
                val next = Fitness.plan.firstOrNull { it.dow > dow } ?: Fitness.plan.first()
                Text(
                    "Rest day",
                    style = TextStyle(color = TitleColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    "No workout planned today. Walk, stretch or rest.",
                    style = TextStyle(color = SubtitleColor, fontSize = 12.sp),
                    modifier = GlanceModifier.padding(top = 2.dp)
                )
                Text(
                    "Next workout: ${next.short} - ${next.title}",
                    style = TextStyle(color = Primary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.padding(top = 8.dp)
                )
                Box(modifier = GlanceModifier.defaultWeight()) {}
                ActionButton("Log a session anyway")
            } else {
                val ticked = Prefs.dailyChecks(c, "fit")
                val keys = plan.exercises.indices.map { "e$it" }
                val doneCount = keys.count { it in ticked }

                Text(
                    "Today: ${plan.title}",
                    style = TextStyle(color = TitleColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    plan.focus,
                    style = TextStyle(color = SubtitleColor, fontSize = 12.sp),
                    modifier = GlanceModifier.padding(top = 2.dp)
                )
                Text(
                    "$doneCount of ${keys.size} steps done",
                    style = TextStyle(color = Primary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.padding(top = 6.dp)
                )
                Text(
                    "Workout",
                    style = TextStyle(color = TitleColor, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    modifier = GlanceModifier.padding(top = 8.dp, bottom = 2.dp)
                )

                // Scrolls if the widget is resized smaller than the list
                LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    itemsIndexed(plan.exercises) { i, ex ->
                        val key = "e$i"
                        CheckBox(
                            checked = key in ticked,
                            onCheckedChange = actionRunCallback<ToggleStepAction>(
                                actionParametersOf(FitStepKey to key)
                            ),
                            text = "${ex.name}  \u00B7  ${ex.detail}",
                            colors = CheckboxDefaults.colors(
                                checkedColor = Primary,
                                uncheckedColor = BoxColor
                            ),
                            style = TextStyle(color = TitleColor, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                            modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)
                        )
                    }
                }

                ActionButton("Finish session")
            }
        }
    }

    @Composable
    private fun ActionButton(label: String) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = GlanceModifier.fillMaxWidth().padding(top = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(Primary)
                    .cornerRadius(16.dp)
                    .padding(vertical = 12.dp)
                    .clickable(
                        actionStartActivity<MainActivity>(
                            actionParametersOf(FitOpenKey to "finish")
                        )
                    )
            ) {
                Text(
                    label,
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

class ToggleStepAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val key = parameters[FitStepKey] ?: return
        try {
            val wanted = parameters[ToggleableStateKey]
                ?: (key !in Prefs.dailyChecks(context, "fit"))
            Prefs.setDailyCheck(context, "fit", key, wanted)
            redrawFitnessWidgets(context)
        } catch (e: Exception) {
            android.util.Log.e("FocusShield", "Fitness toggle failed", e)
        }
    }
}

class FitnessWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FitnessWidget()
}

suspend fun redrawFitnessWidgets(context: Context) {
    val manager = GlanceAppWidgetManager(context)
    manager.getGlanceIds(FitnessWidget::class.java).forEach { id ->
        updateAppWidgetState(context, id) { prefs: MutablePreferences ->
            prefs[FitTickKey] = System.currentTimeMillis()
        }
        FitnessWidget().update(context, id)
    }
}

/** Call from the app whenever fitness data changes. Safe from any thread. */
fun refreshFitnessWidget(c: Context) {
    val app = c.applicationContext
    CoroutineScope(Dispatchers.Default).launch {
        try {
            redrawFitnessWidgets(app)
        } catch (e: Exception) {
            android.util.Log.e("FocusShield", "Fitness refresh failed", e)
        }
    }
}
