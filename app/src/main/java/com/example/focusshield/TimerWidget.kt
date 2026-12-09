package com.example.focusshield

import android.app.AlarmManager
import android.app.PendingIntent
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------- Colors (match the in-app screen) ----------
private fun fixed(c: Color) = ColorProvider(day = c, night = c)
private val CardBg = fixed(Color.White)
private val TitleColor = fixed(Color(0xFF0F172A))
private val SubtitleColor = fixed(Color(0xFF6B7280))
private val Primary = fixed(Color(0xFF5046E5))
private val Dark = fixed(Color(0xFF0F172A))
private val OnDark = fixed(Color.White)

private val TimerTickKey = longPreferencesKey("timer_tick")
private val SecsKey = ActionParameters.Key<Int>("secs")

// ---------- Timer state (kept in SharedPreferences so it survives) ----------
object TimerState {
    private const val FILE = "focusshield_timer"

    class Snap(
        val total: Long,
        val left: Long,       // time remaining (while running: until endAt)
        val endAt: Long,      // SystemClock.elapsedRealtime() when it reaches zero
        val running: Boolean,
        val finished: Boolean
    )

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun snap(c: Context): Snap {
        val p = sp(c)
        val total = p.getLong("total", 60_000L)
        var left = p.getLong("left", total)
        val endAt = p.getLong("endAt", 0L)
        var running = p.getBoolean("running", false)
        var finished = p.getBoolean("finished", false)
        if (running) {
            val remain = endAt - SystemClock.elapsedRealtime()
            when {
                remain > total + 2000 -> { // phone restarted: the clock reset, so stop
                    running = false; left = total
                    p.edit().putBoolean("running", false).putLong("left", total).apply()
                }
                remain <= 0 -> {           // time is up
                    running = false; left = 0; finished = true
                    p.edit().putBoolean("running", false).putLong("left", 0)
                        .putBoolean("finished", true).apply()
                }
                else -> left = remain
            }
        }
        return Snap(total, left, endAt, running, finished)
    }

    fun setPreset(c: Context, seconds: Int) {
        cancelAlarm(c)
        val ms = seconds.coerceIn(1, 180 * 60) * 1000L
        sp(c).edit().putLong("total", ms).putLong("left", ms)
            .putBoolean("running", false).putBoolean("finished", false).apply()
    }

    fun startPause(c: Context) {
        val s = snap(c)
        val p = sp(c)
        if (s.running) { // pause
            cancelAlarm(c)
            p.edit().putLong("left", s.left).putBoolean("running", false).apply()
        } else {         // start / resume
            val left = if (s.left <= 0L) s.total else s.left
            val endAt = SystemClock.elapsedRealtime() + left
            p.edit().putLong("left", left).putLong("endAt", endAt)
                .putBoolean("running", true).putBoolean("finished", false).apply()
            scheduleAlarm(c, endAt)
        }
    }

    fun reset(c: Context) {
        cancelAlarm(c)
        val total = sp(c).getLong("total", 60_000L)
        sp(c).edit().putLong("left", total).putBoolean("running", false)
            .putBoolean("finished", false).apply()
    }

    /** Called by the alarm. Returns true only when the timer has finished. */
    fun finishIfDue(c: Context): Boolean {
        val p = sp(c)
        if (!p.getBoolean("running", false)) return false

        val endAt = p.getLong("endAt", 0L)
        val remaining = endAt - SystemClock.elapsedRealtime()
        if (remaining > 0L) {
            // Inexact alarms can be delivered early. Schedule the remaining time again.
            scheduleAlarm(c, endAt)
            return false
        }

        p.edit()
            .putBoolean("running", false)
            .putLong("left", 0L)
            .putBoolean("finished", true)
            .apply()
        return true
    }

    private fun alarmIntent(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 4242, Intent(c, TimerAlarmReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun scheduleAlarm(c: Context, endAt: Long) {
        val am = c.getSystemService(
            Context.ALARM_SERVICE
        ) as AlarmManager

        val pi = alarmIntent(c)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    endAt,
                    pi
                )
            } else {
                android.util.Log.e(
                    "FocusShieldTimer",
                    "Exact alarm permission is not granted"
                )

                am.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    endAt,
                    pi
                )
            }
        } else {
            am.setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                endAt,
                pi
            )
        }
    }

    private fun cancelAlarm(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(alarmIntent(c))
    }
}

private fun fmt(ms: Long): String {
    val s = ((ms + 999) / 1000).toInt()
    return "%02d:%02d".format(s / 60, s % 60)
}

// ---------- Widget ----------
class TimerWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content() }
    }

    @Composable
    private fun Content() {
        val c = LocalContext.current
        currentState(key = TimerTickKey) // redraw whenever the tick changes
        val s = TimerState.snap(c)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(CardBg)
                .cornerRadius(18.dp)
                .padding(10.dp)
        ) {
            Text(
                "Timer",
                style = TextStyle(
                    color = TitleColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                    if (s.finished) "Time's up!" else "For rest breaks and timed sets",
            style = TextStyle(
                color = if (s.finished) Primary else SubtitleColor,
                fontSize = 9.sp
            ),
            modifier = GlanceModifier.padding(top = 1.dp)
            )

            // Big time. While running, Android's own countdown clock ticks by itself.
            Box(
                contentAlignment = Alignment.Center,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(55.dp)
            ) {
                if (s.running) {
                    val rv = RemoteViews(c.packageName, R.layout.widget_timer_chrono)
                    rv.setChronometerCountDown(R.id.timer_chrono, true)
                    rv.setChronometer(R.id.timer_chrono, s.endAt, null, true)
                    AndroidRemoteViews(
                        remoteViews = rv,
                        modifier = GlanceModifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        fmt(s.left),
                        style = TextStyle(
                            color = TitleColor,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }

            Row(modifier = GlanceModifier.fillMaxWidth()) {
                val presets = listOf(
                    "30s" to 30,
                    "1 min" to 60,
                    "2 min" to 120,
                    "5 min" to 300,
                    "10 min" to 600
                )

                presets.forEachIndexed { i, (label, secs) ->
                    if (i > 0) Spacer(GlanceModifier.width(10.dp))
                    Pill( label,
                        Dark,
                        OnDark,
                        10.sp,
                        6.dp,
                        GlanceModifier.defaultWeight(),
                        actionRunCallback<TimerPresetAction>(actionParametersOf(SecsKey to secs)))
                }
            }

            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(top = 5.dp)
            ) {
                val label = when {
                    s.running -> "Pause"
                    s.left in 1 until s.total -> "Resume"
                    else -> "Start"
                }
                Pill(label,
                    Primary,
                    OnDark,
                    12.sp,
                    8.dp,

                    GlanceModifier.defaultWeight(),
                    actionRunCallback<TimerStartPauseAction>())
                Spacer(GlanceModifier.width(8.dp))
                Pill("Reset",
                    Dark,
                    OnDark,
                    12.sp,
                    8.dp,
                    GlanceModifier.defaultWeight(),
                    actionRunCallback<TimerResetAction>())
            }
        }
    }

    @Composable
    private fun Pill(
        label: String,
        bg: androidx.glance.unit.ColorProvider,
        fg: androidx.glance.unit.ColorProvider,
        size: androidx.compose.ui.unit.TextUnit,
        vPad: androidx.compose.ui.unit.Dp,
        modifier: GlanceModifier,
        action: androidx.glance.action.Action
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .background(bg)
                .cornerRadius(16.dp)
                .padding(vertical = vPad)
                .clickable(action)
        ) {
            Text(
                label,
                style = TextStyle(
                    color = fg, fontSize = size,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center
                )
            )
        }
    }
}

// ---------- Button actions ----------
class TimerPresetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val secs = parameters[SecsKey] ?: return
        TimerState.setPreset(context, secs)
        redrawTimerWidgets(context)
    }
}

class TimerStartPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        TimerState.startPause(context)
        redrawTimerWidgets(context)
    }
}

class TimerResetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        TimerState.reset(context)
        redrawTimerWidgets(context)
    }
}

class TimerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimerWidget()
}

suspend fun redrawTimerWidgets(context: Context) {
    val manager = GlanceAppWidgetManager(context)
    manager.getGlanceIds(TimerWidget::class.java).forEach { id ->
        updateAppWidgetState(context, id) { prefs: MutablePreferences ->
            prefs[TimerTickKey] = System.currentTimeMillis()
        }
        TimerWidget().update(context, id)
    }
}

// ---------- Alarm: fires when the time is up ----------
class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()

        CoroutineScope(Dispatchers.Main).launch {
            var ringtone: Ringtone? = null
            try {
                // Do not play anything unless this alarm really belongs to an expired timer.
                if (TimerState.finishIfDue(app)) {
                    // Vibrate using the correct API for the Android version.
                    try {
                        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val manager = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                            manager.defaultVibrator
                        } else {
                            @Suppress("DEPRECATION")
                            app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                        }

                        if (vibrator?.hasVibrator() == true) {
                            vibrator.vibrate(
                                android.os.VibrationEffect.createWaveform(
                                    longArrayOf(0, 500, 250, 500, 250, 700), -1
                                )
                            )
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("FocusShieldTimer", "Vibration failed", e)
                    }

                    // Use the phone's configured alarm ringtone instead of a short ToneGenerator beep.
                    try {
                        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

                        if (alarmUri != null) {
                            ringtone = RingtoneManager.getRingtone(app, alarmUri)
                            ringtone?.audioAttributes = AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                ringtone?.isLooping = true
                            }
                            ringtone?.play()
                            // Keep the receiver alive while the alarm is audible.
                            delay(10_000)
                        } else {
                            android.util.Log.e("FocusShieldTimer", "No alarm or notification ringtone is configured")
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("FocusShieldTimer", "Alarm sound failed", e)
                    }
                }

                redrawTimerWidgets(app)
            } finally {
                try {
                    ringtone?.stop()
                } catch (_: Exception) {
                }
                pending.finish()
            }
        }
    }
}
