package com.example.focusshield

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("focusshield", Context.MODE_PRIVATE)

    fun blocked(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("blocked", emptySet()) ?: emptySet())

    fun setBlocked(c: Context, apps: Set<String>) =
        sp(c).edit().putStringSet("blocked", HashSet(apps)).apply()

    // Manual focus session
    fun focusMinutes(c: Context): Int = sp(c).getInt("minutes", 25)
    fun setFocusMinutes(c: Context, m: Int) = sp(c).edit().putInt("minutes", m).apply()

    fun startFocus(c: Context, minutes: Int) {
        sp(c).edit().putLong("focusUntil", System.currentTimeMillis() + minutes * 60_000L).apply()
        markToday(c)
    }

    fun stopFocus(c: Context) = sp(c).edit().putLong("focusUntil", 0L).apply()
    fun focusUntil(c: Context): Long = sp(c).getLong("focusUntil", 0L)
    fun isFocusActive(c: Context) = focusUntil(c) > System.currentTimeMillis()

    // Recurring schedules
    fun schedules(c: Context): List<Schedule> = try {
        val arr = JSONArray(sp(c).getString("schedules", "[]"))
        (0 until arr.length()).map { Schedule.fromJson(arr.getJSONObject(it)) }
    } catch (e: Exception) {
        emptyList()
    }

    fun saveSchedules(c: Context, list: List<Schedule>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        sp(c).edit().putString("schedules", arr.toString()).apply()
    }

    fun isScheduleActive(c: Context): Boolean {
        val now = Calendar.getInstance()
        return schedules(c).any { it.isActive(now) }
    }

    /** True if a manual session OR any enabled schedule is running right now. */
    fun isBlockingNow(c: Context) = isFocusActive(c) || isScheduleActive(c)

    // Content blocking (Shorts, Reels, search...)
    fun enabledRules(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("rules", emptySet()) ?: emptySet())

    fun setRule(c: Context, key: String, on: Boolean) {
        val s = enabledRules(c).toMutableSet()
        if (on) s.add(key) else s.remove(key)
        sp(c).edit().putStringSet("rules", s).apply()
    }

    fun lastTrigger(c: Context): String = sp(c).getString("lastTrigger", "") ?: ""

    fun setLastTrigger(c: Context, what: String) {
        val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        sp(c).edit().putString("lastTrigger", "$what at $t").apply()
    }

    // Attendance calendar: a day counts when you start a session or something gets blocked
    fun attendedDays(c: Context): Set<LocalDate> =
        (sp(c).getStringSet("days", emptySet()) ?: emptySet())
            .mapNotNull { try { LocalDate.parse(it) } catch (e: Exception) { null } }
            .toSet()

    fun markToday(c: Context) {
        // With daily activities, a day only counts when they are all ticked
        if (habits(c).isNotEmpty()) return
        setDay(c, LocalDate.now(), true)
    }

    /** First day tracking started. Days from here to today count on the streak. */
    fun startDate(c: Context): LocalDate {
        val saved = sp(c).getString("startDate", null)?.let {
            try { LocalDate.parse(it) } catch (e: Exception) { null }
        }
        if (saved != null) return saved
        val first = (attendedDays(c) + lostDays(c)).minOrNull() ?: LocalDate.now()
        val start = if (first.isBefore(LocalDate.now())) first else LocalDate.now()
        sp(c).edit().putString("startDate", start.toString()).apply()
        return start
    }

    /** Every day since you started counts, unless you marked it as lost. */
    fun countedDays(c: Context): Set<LocalDate> {
        val lost = lostDays(c)
        val out = HashSet<LocalDate>()
        var d = startDate(c)
        val today = LocalDate.now()
        while (!d.isAfter(today)) {
            if (d !in lost) out.add(d)
            d = d.plusDays(1)
        }
        return out
    }

    // Lost days: marked by the user, can only be cleared with "Reset progress"
    fun lostDays(c: Context): Set<LocalDate> =
        (sp(c).getStringSet("lost", emptySet()) ?: emptySet())
            .mapNotNull { try { LocalDate.parse(it) } catch (e: Exception) { null } }
            .toSet()

    fun markLost(c: Context, date: LocalDate) {
        val s = HashSet(sp(c).getStringSet("lost", emptySet()) ?: emptySet())
        if (s.add(date.toString())) sp(c).edit().putStringSet("lost", s).apply()
    }

    fun resetDays(c: Context) = sp(c).edit().remove("days").remove("lost").remove("startDate").apply()

    fun currentStreak(c: Context): Int {
        val days = countedDays(c)
        var d = LocalDate.now()
        var n = 0
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }

    fun bestStreak(c: Context): Int {
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in countedDays(c).sorted()) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            if (run > best) best = run
            prev = d
        }
        return best
    }

    // Strict mode ("can't quit early")
    fun strict(c: Context): Boolean = sp(c).getBoolean("strict", false)
    fun setStrict(c: Context, on: Boolean) = sp(c).edit().putBoolean("strict", on).apply()

    /** True while strict mode is on AND a focus session or schedule is running. */
    fun isLocked(c: Context): Boolean = strict(c) && isBlockingNow(c)

    // Screen inspector (helps fix blocks for apps that changed their screens)
    fun startCapture(c: Context, seconds: Int) =
        sp(c).edit().putLong("captureUntil", System.currentTimeMillis() + seconds * 1000L)
            .putString("capture", "").apply()

    fun isCapturing(c: Context) = sp(c).getLong("captureUntil", 0L) > System.currentTimeMillis()
    fun capture(c: Context): String = sp(c).getString("capture", "") ?: ""
    fun setCapture(c: Context, s: String) = sp(c).edit().putString("capture", s).apply()

    // Custom blocked keywords (used by "Block adult content")
    fun customKeywords(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("keywords", emptySet()) ?: emptySet())

    fun addKeyword(c: Context, word: String) {
        val s = customKeywords(c).toMutableSet()
        s.add(word)
        sp(c).edit().putStringSet("keywords", s).apply()
    }

    fun removeKeyword(c: Context, word: String) {
        val s = customKeywords(c).toMutableSet()
        s.remove(word)
        sp(c).edit().putStringSet("keywords", s).apply()
    }

    // ---------- Daily activities (habits) ----------
    private fun defaultHabits() = listOf(
        Habit(1, "Wake up early"), Habit(2, "Brush teeth"), Habit(3, "Pray"),
        Habit(4, "Exercise"), Habit(5, "Learn something new")
    )

    fun habits(c: Context): List<Habit> {
        val raw = sp(c).getString("habits", null) ?: return defaultHabits()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Habit(o.getLong("id"), o.getString("name"))
            }
        } catch (e: Exception) {
            defaultHabits()
        }
    }

    private fun saveHabits(c: Context, list: List<Habit>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name)) }
        sp(c).edit().putString("habits", arr.toString()).apply()
    }

    fun addHabit(c: Context, name: String) {
        val l = habits(c).toMutableList()
        l.add(Habit(System.currentTimeMillis(), name))
        saveHabits(c, l)
        syncDay(c)
    }

    fun removeHabit(c: Context, id: Long) {
        saveHabits(c, habits(c).filter { it.id != id })
        syncDay(c)
    }

    /** Ids of the activities ticked today. Starts empty again every new day. */
    fun habitsDone(c: Context): Set<Long> {
        if (sp(c).getString("habitDay", "") != LocalDate.now().toString()) return emptySet()
        return (sp(c).getStringSet("habitDone", emptySet()) ?: emptySet())
            .mapNotNull { it.toLongOrNull() }
            .toSet()
    }

    fun setHabitDone(c: Context, id: Long, done: Boolean) {
        val s = habitsDone(c).toMutableSet()
        if (done) s.add(id) else s.remove(id)
        sp(c).edit()
            .putString("habitDay", LocalDate.now().toString())
            .putStringSet("habitDone", s.map { it.toString() }.toSet())
            .apply()
        syncDay(c)
    }

    private fun setDay(c: Context, date: LocalDate, on: Boolean) {
        val s = HashSet(sp(c).getStringSet("days", emptySet()) ?: emptySet())
        val changed = if (on) s.add(date.toString()) else s.remove(date.toString())
        if (changed) sp(c).edit().putStringSet("days", s).apply()
        refreshMoneyWidget(c)
    }

    /** Today counts on the streak only while every activity is ticked. */
    fun syncDay(c: Context) {
        refreshFocusShieldWidget(c)   // <-- add this line
        val hs = habits(c)
        if (hs.isEmpty()) return
        val done = habitsDone(c)
        setDay(c, LocalDate.now(), hs.all { it.id in done })
    }

    // ---------- Fitness ----------
    fun fitGoal(c: Context): String = sp(c).getString("fitGoal", "") ?: ""
    fun setFitGoal(c: Context, g: String) = sp(c).edit().putString("fitGoal", g).apply()

    fun weightNow(c: Context): Float = sp(c).getFloat("wNow", 0f)
    fun weightTarget(c: Context): Float = sp(c).getFloat("wTarget", 0f)
    fun setWeights(c: Context, now: Float, target: Float) =
        sp(c).edit().putFloat("wNow", now).putFloat("wTarget", target).apply()

    fun sessions(c: Context): List<Session> = try {
        val arr = JSONArray(sp(c).getString("sessions", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Session(o.getLong("id"), o.getString("date"), o.optString("type", ""), o.optInt("minutes", 0))
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun saveSessions(c: Context, list: List<Session>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("date", it.date).put("type", it.type).put("minutes", it.minutes))
        }
        sp(c).edit().putString("sessions", arr.toString()).apply()
    }

    fun addSession(c: Context, type: String, minutes: Int) {
        val l = sessions(c).toMutableList()
        l.add(Session(System.currentTimeMillis(), LocalDate.now().toString(), type, minutes))
        saveSessions(c, l)
    }

    fun removeSession(c: Context, id: Long) {
        saveSessions(c, sessions(c).filter { it.id != id })
        refreshFitnessWidget(c)
    }
    // Daily ticks and counters (they start fresh every new day). name = "fit", "nut", "water"
    fun dailyChecks(c: Context, name: String): Set<String> {
        if (sp(c).getString(name + "_day", "") != LocalDate.now().toString()) return emptySet()
        return HashSet(sp(c).getStringSet(name + "_set", emptySet()) ?: emptySet())
    }

    fun setDailyCheck(c: Context, name: String, key: String, on: Boolean) {
        val s = dailyChecks(c, name).toMutableSet()
        if (on) s.add(key) else s.remove(key)
        sp(c).edit().putString(name + "_day", LocalDate.now().toString()).putStringSet(name + "_set", s).apply()
    }

    fun dailyCount(c: Context, name: String): Int {
        if (sp(c).getString(name + "_day", "") != LocalDate.now().toString()) return 0
        return sp(c).getInt(name + "_n", 0)
    }

    fun setDailyCount(c: Context, name: String, v: Int) =
        sp(c).edit().putString(name + "_day", LocalDate.now().toString()).putInt(name + "_n", v).apply()

    // ---------- Savings goals (several at once) ----------
    fun goals(c: Context): List<Goal> {
        val raw = sp(c).getString("goals", null)
        if (raw == null) {
            val old = goalTarget(c)
            if (old > 0L) {
                val list = listOf(Goal(1L, goalName(c).ifEmpty { "My goal" }, old))
                saveGoals(c, list)
                return list
            }
            return emptyList()
        }
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Goal(o.getLong("id"), o.getString("name"), o.getLong("target"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveGoals(c: Context, list: List<Goal>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("target", it.targetCents)) }
        sp(c).edit().putString("goals", arr.toString()).apply()
        refreshMoneyWidget(c)
    }

    fun addGoal(c: Context, name: String, targetCents: Long) {
        val l = goals(c).toMutableList()
        l.add(Goal(System.currentTimeMillis(), name, targetCents))
        saveGoals(c, l)
    }

    fun updateGoal(c: Context, id: Long, name: String, targetCents: Long) =
        saveGoals(c, goals(c).map { if (it.id == id) it.copy(name = name, targetCents = targetCents) else it })

    fun removeGoal(c: Context, id: Long) {
        saveGoals(c, goals(c).filter { it.id != id })
        saveDeposits(c, deposits(c).map { if (it.goalId == id) it.copy(goalId = 0L) else it })
    }

    fun goalSavedCents(c: Context, goalId: Long): Long =
        deposits(c).filter { it.goalId == goalId }.sumOf { it.cents }

    // ---------- Settings ----------
    fun appProtect(c: Context): Boolean = sp(c).getBoolean("appProtect", false)
    fun setAppProtect(c: Context, on: Boolean) = sp(c).edit().putBoolean("appProtect", on).apply()

    fun bannerSecs(c: Context): Int = sp(c).getInt("bannerSecs", 4)
    fun setBannerSecs(c: Context, s: Int) = sp(c).edit().putInt("bannerSecs", s).apply()

    // ---------- Money ----------
    fun currency(c: Context): String = sp(c).getString("currency", "\$") ?: "\$"
    fun setCurrency(c: Context, s: String) = sp(c).edit().putString("currency", s).apply()

    fun dailyCents(c: Context): Long = sp(c).getLong("dailyCents", 0L)
    fun setDailyCents(c: Context, v: Long) {
        sp(c).edit().putLong("dailyCents", v).apply()
        refreshMoneyWidget(c)
    }


    fun goalName(c: Context): String = sp(c).getString("goalName", "") ?: ""
    fun goalTarget(c: Context): Long = sp(c).getLong("goalTarget", 0L)
    fun setGoal(c: Context, name: String, targetCents: Long) =
        sp(c).edit().putString("goalName", name).putLong("goalTarget", targetCents).apply()



    /** Days you showed up and did not mark as lost. */
    fun goodDays(c: Context): Int = (attendedDays(c) - lostDays(c)).size

    /** Automatic savings: amount per good day x number of good days. */
    fun autoSavedCents(c: Context): Long = dailyCents(c) * goodDays(c)

    fun deposits(c: Context): List<Deposit> = try {
        val arr = JSONArray(sp(c).getString("deposits", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Deposit(o.getLong("id"), o.getLong("cents"), o.optString("note", ""), o.optString("date", ""),o.optLong("goalId",0L))
        }
    } catch (e: Exception) {
        emptyList()
    }
    // Inside your Prefs object (example pattern matching addDeposit)
    fun withdrawMoney(context: Context, cents: Long, note: String) {
        // Save negative cents or record withdrawal entry, then persist
        addDeposit(context, -cents, note) // or dedicated withdrawal storage logic
    }

    private fun saveDeposits(c: Context, list: List<Deposit>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("cents", it.cents).put("note", it.note).put("date", it.date).put("goalId",it.goalId))
        }
        sp(c).edit().putString("deposits", arr.toString()).apply()
        refreshMoneyWidget(c)
    }

    fun addDeposit(c: Context, cents: Long, note: String, goalId: Long = 0L) {
        val list = deposits(c).toMutableList()
        list.add(Deposit(System.currentTimeMillis(), cents, note, LocalDate.now().toString(), goalId))
        saveDeposits(c, list)
    }

    fun removeDeposit(c: Context, id: Long) = saveDeposits(c, deposits(c).filter { it.id != id })

    fun depositsTotalCents(c: Context): Long = deposits(c).sumOf { it.cents }

    fun fmt(c: Context, cents: Long): String {
        val sym = currency(c)
        val sep = if (sym.length > 1) " " else ""
        return sym + sep + String.format(java.util.Locale.US, "%,.2f", cents / 100.0)
    }
}

data class Deposit(val id: Long, val cents: Long, val note: String, val date: String, val goalId: Long = 0L)

data class Goal(val id: Long, val name: String, val targetCents: Long)

data class Habit(val id: Long, val name: String)

data class Session(val id: Long, val date: String, val type: String, val minutes: Int)
