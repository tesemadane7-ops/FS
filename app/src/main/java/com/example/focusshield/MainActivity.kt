package com.example.focusshield

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf

class MainActivity : Activity() {

    private class AppItem(val label: String, val pkg: String)
    private class AppRow(
        val root: LinearLayout,
        val icon: ImageView,
        val name: TextView,
        val sw: Switch
    )

    private class ContentRow(
        val root: LinearLayout,
        val title: TextView,
        val sub: TextView,
        val sw: Switch
    )

    private class SchedRow(
        val root: LinearLayout,
        val title: TextView,
        val sub: TextView,
        val sw: Switch,
        val del: TextView
    )

    // Colors
    private val cBg = Color.parseColor("#F4F6FB")
    private val cPrimary = Color.parseColor("#4F46E5")
    private val cDanger = Color.parseColor("#DC2626")
    private val cInk = Color.parseColor("#111827")
    private val cMuted = Color.parseColor("#6B7280")
    private val cWarn = Color.parseColor("#FEF3C7")
    private val cChip = Color.parseColor("#E5E7EB")
    private val cGood = Color.parseColor("#16A34A")

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            bannerTicks++
            val secs = Prefs.bannerSecs(this@MainActivity)
            if (secs > 0 && bannerTicks >= secs) {
                bannerTicks = 0
                autoNextBanner()
            }
            handler.postDelayed(this, 1000)
        }
    }

    private lateinit var statusTitle: TextView
    private lateinit var statusSub: TextView
    private lateinit var focusBtn: Button
    private lateinit var setupCard: LinearLayout
    private lateinit var chips: List<TextView>
    private lateinit var tabApps: TextView
    private lateinit var tabSched: TextView
    private lateinit var tabContent: TextView
    private lateinit var contentPane: LinearLayout
    private lateinit var lastText: TextView
    private lateinit var kwBtn: Button
    private lateinit var bannerBox: FrameLayout
    private lateinit var bannerImg: ImageView
    private lateinit var bannerHint: TextView
    private lateinit var swipeDetector: GestureDetector
    private var currentTab = 0
    private lateinit var tabMoney: TextView
    private lateinit var tabFit: TextView
    private lateinit var fitPane: LinearLayout
    private lateinit var fitBox: LinearLayout
    private lateinit var pager: FrameLayout
    private lateinit var galleryBox: LinearLayout
    private lateinit var galleryScroll: ScrollView
    private lateinit var habitBox: LinearLayout
    private lateinit var habitStatus: TextView
    private lateinit var moneyPane: LinearLayout
    private lateinit var moneyBox: LinearLayout
    private lateinit var rootView: LinearLayout
    private var lockShowing = false
    private var bannerIndex = 0
    private var bannerTicks = 0
    private lateinit var bannerCount: TextView
    private lateinit var schedRows: LinearLayout
    private lateinit var calBox: LinearLayout
    private var calMonth: java.time.YearMonth = java.time.YearMonth.now()
    private lateinit var appSearch: EditText
    private lateinit var appListView: ListView
    private var appsOpen = false
    private lateinit var strictSwitch: Switch
    private var updatingStrict = false
    private lateinit var appsPane: LinearLayout
    private lateinit var schedPane: LinearLayout
    private lateinit var countText: TextView
    private lateinit var emptySched: TextView

    private val durations = listOf(15, 25, 45, 60)
    private var allApps = listOf<AppItem>()
    private var shownApps = listOf<AppItem>()
    private var blocked = mutableSetOf<String>()
    private var schedules = mutableListOf<Schedule>()
    private val icons = HashMap<String, Drawable?>()
    private val appAdapter = AppAdapter()
    private val schedAdapter = SchedAdapter()
    private val contentAdapter = ContentAdapter()

    // ---------- small helpers ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    private fun round(color: Int, radius: Int = 16): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = t
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun bigButton(t: String): Button = Button(this).apply {
        text = t
        isAllCaps = false
        textSize = 16f
        setTextColor(Color.WHITE)
        stateListAnimator = null
        background = round(cPrimary, 20)
    }

    // ---------- screen ----------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        // Swipe left/right to move between the tabs
        swipeDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (Math.abs(dx) > dp(80) && Math.abs(dx) > Math.abs(dy) * 1.5f && Math.abs(
                        velocityX
                    ) > 300
                ) {
                    if (dx < 0 && currentTab < 4) showTab(currentTab + 1)
                    else if (dx > 0 && currentTab > 0) showTab(currentTab - 1)
                    return true
                }
                return false
            }
        })
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        )
        blocked = Prefs.blocked(this).toMutableSet()
        schedules = Prefs.schedules(this).toMutableList()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(cBg)
        root.setPadding(dp(12), dp(12), dp(12), 0)
        root.isFocusableInTouchMode = true
        rootView = root

        // Header card: status + the one big button
        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        header.background = round(Color.WHITE, 20)
        header.setPadding(dp(12), dp(12), dp(12), dp(12))
        header.elevation = dp(2).toFloat()
        statusTitle = tv("", 16f, cInk, true)
        statusSub = tv("", 12f, cMuted)
        focusBtn = bigButton("")
        focusBtn.textSize = 16f
        focusBtn.setOnClickListener { toggleFocus() }
        // Picture space at the top of the card (tap to add / change)
        bannerBox = FrameLayout(this)
        bannerImg = ImageView(this)
        bannerImg.scaleType = ImageView.ScaleType.CENTER_CROP
        bannerImg.background = round(cChip, 22)
        bannerImg.clipToOutline = true
        bannerHint = tv("+  Tap to add a picture", 14f, cMuted)
        bannerHint.gravity = Gravity.CENTER
        bannerBox.addView(bannerImg, FrameLayout.LayoutParams(MATCH, MATCH))
        bannerBox.addView(bannerHint, FrameLayout.LayoutParams(MATCH, MATCH))
        bannerCount = tv("", 10f, Color.RED)
        bannerCount.setPadding(dp(0), dp(4), dp(10), dp(4))
        bannerCount.background = round(Color.parseColor("#99000000"), 12)
        bannerBox.addView(
            bannerCount,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(0, 0, dp(10), dp(10)) }
        )
        bannerBox.setOnClickListener { onBannerTapped() }
        bannerBox.setOnLongClickListener { onBannerMenu(); true }
        val gear = tv("\u2699", 25f, Color.RED)
        gear.gravity = Gravity.CENTER
        gear.background = dot(Color.parseColor("#99000000"))
        gear.setOnClickListener { openSettings() }
        bannerBox.addView(
            gear,
            FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP or Gravity.END)
                .apply { setMargins(0, dp(10), dp(10), 0) }
        )
        header.addView(bannerBox, lp(MATCH, dp(140)).apply { bottomMargin = dp(14) })
        loadBanner()
        header.addView(statusTitle)
        header.addView(statusSub)
        header.addView(focusBtn, lp(MATCH, dp(56)).apply { topMargin = dp(14) })
        val chipRow = LinearLayout(this)
        chips = durations.map { m ->
            val c = tv("$m min", 14f, cInk)
            c.gravity = Gravity.CENTER
            c.setPadding(0, dp(8), 0, dp(8))
            c.setOnClickListener { Prefs.setFocusMinutes(this, m); refresh() }
            chipRow.addView(c, lp(0, WRAP, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
            c
        }
        header.addView(chipRow, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        strictSwitch = Switch(this)
        strictSwitch.text = "Strict mode: can't quit early"
        strictSwitch.textSize = 14f
        strictSwitch.setTextColor(cInk)
        strictSwitch.isChecked = Prefs.strict(this)
        strictSwitch.setOnCheckedChangeListener { _, on ->
            if (!updatingStrict) {
                if (!on && Prefs.isLocked(this)) {
                    Toast.makeText(this, "Locked until the session ends", Toast.LENGTH_SHORT).show()
                    setStrictQuiet(true)
                } else {
                    Prefs.setStrict(this, on)
                }
                refresh()
            }
        }
        header.addView(strictSwitch, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        root.addView(header, lp(MATCH, WRAP))

        // Setup card (only shown until the blocker is switched on)
        setupCard = LinearLayout(this)
        setupCard.orientation = LinearLayout.HORIZONTAL
        setupCard.gravity = Gravity.CENTER_VERTICAL
        setupCard.background = round(cWarn, 16)
        setupCard.setPadding(dp(12), dp(12), dp(12), dp(12))
        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        textColumn.addView(tv("One-time setup", size = 15f, color = cInk, bold = true))
        textColumn.addView(
            tv(
                "Tap below, find FocusShield in the list and turn it on.",
                size = 10f,
                color = cInk
            )
        )

        setupCard.addView(
            textColumn,
            LinearLayout.LayoutParams(0, dp(50), 1f)
        )
        val setupBtn = bigButton("Turn on blocker")
        setupBtn.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        setupCard.addView(setupBtn, lp(400, dp(50)).apply { gravity = Gravity.END })
        root.addView(setupCard, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        // Tabs
        tabApps = tv("Apps", 16f, cInk, true)
        tabSched = tv("Schedules", 16f, cInk, true)
        tabContent = tv("Content", 16f, cInk, true)
        tabMoney = tv("Money", 16f, cInk, true)
        tabFit = tv("Fitness", 16f, cInk, true)
        val tabs = LinearLayout(this)
        for (t in listOf(tabApps, tabSched, tabContent, tabMoney, tabFit)) {
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(10), 0, dp(10))
            tabs.addView(t, lp(0, WRAP, 1f))
        }
        tabApps.setOnClickListener { showTab(0) }
        tabSched.setOnClickListener { showTab(1) }
        tabContent.setOnClickListener { showTab(2) }
        tabMoney.setOnClickListener { showTab(3) }
        tabFit.setOnClickListener { showTab(4) }
        root.addView(tabs, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        pager = FrameLayout(this)
        root.addView(pager, lp(MATCH, 0, 1f))

        // Apps tab
        appsPane = LinearLayout(this)
        appsPane.orientation = LinearLayout.VERTICAL
        val search = EditText(this)
        search.hint = "Search apps"
        search.textSize = 15f
        search.isSingleLine = true
        search.inputType = InputType.TYPE_CLASS_TEXT
        search.background = round(Color.WHITE, 14)
        search.setPadding(dp(16), dp(12), dp(16), dp(12))
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilter(s?.toString() ?: "")
            }
        })
        countText = tv("", 13f, cMuted)
        val appList = ListView(this)
        appList.adapter = appAdapter
        appList.divider = ColorDrawable(Color.TRANSPARENT)
        appList.dividerHeight = dp(8)
        appList.clipToPadding = false
        appList.setPadding(0, 0, 0, dp(16))
        appList.setOnItemClickListener { _, _, pos, _ ->
            val p = shownApps[pos].pkg
            if (p in blocked && Prefs.isLocked(this)) {
                lockedToast()
                return@setOnItemClickListener
            }
            if (!blocked.add(p)) blocked.remove(p)
            Prefs.setBlocked(this, blocked)
            appAdapter.notifyDataSetChanged()
            updateCount()
        }
        // The count line is also the show/hide button for the app list
        countText.textSize = 15f
        countText.setTypeface(null, Typeface.BOLD)
        countText.setTextColor(cInk)
        countText.background = round(Color.WHITE, 14)
        countText.setPadding(dp(16), dp(14), dp(16), dp(14))
        countText.setOnClickListener { setAppsOpen(!appsOpen) }
        appSearch = search
        appListView = appList
        appsPane.addView(countText, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        appsPane.addView(search, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        appsPane.addView(appList, lp(MATCH, 0, 1f).apply { topMargin = dp(8) })

        // Picture holder (shown while the app list is hidden)
        galleryBox = LinearLayout(this)
        galleryBox.orientation = LinearLayout.VERTICAL
        galleryScroll = ScrollView(this)
        galleryScroll.addView(galleryBox, ViewGroup.LayoutParams(MATCH, WRAP))
        appsPane.addView(galleryScroll, lp(MATCH, 0, 1f))

        pager.addView(appsPane, FrameLayout.LayoutParams(MATCH, MATCH))

        // Schedules tab
        schedPane = LinearLayout(this)
        schedPane.orientation = LinearLayout.VERTICAL
        val addBtn = bigButton("+ Add schedule")
        addBtn.setOnClickListener { addSchedule() }
        emptySched =
            tv("No schedules yet.\nExample: block every weekday 09:00 \u2013 17:00.", 14f, cMuted)
        emptySched.gravity = Gravity.CENTER
        emptySched.setPadding(0, dp(12), 0, dp(12))
        schedRows = LinearLayout(this)
        schedRows.orientation = LinearLayout.VERTICAL
        calBox = LinearLayout(this)
        calBox.orientation = LinearLayout.VERTICAL
        calBox.background = round(Color.WHITE, 20)
        calBox.setPadding(dp(16), dp(16), dp(16), dp(16))
        val inner = LinearLayout(this)
        inner.orientation = LinearLayout.VERTICAL
        inner.addView(addBtn, lp(MATCH, dp(50)).apply { topMargin = dp(8); bottomMargin = dp(8) })
        inner.addView(emptySched, lp(MATCH, WRAP))
        inner.addView(schedRows, lp(MATCH, WRAP))
        habitBox = LinearLayout(this)
        habitBox.orientation = LinearLayout.VERTICAL
        habitBox.background = round(Color.WHITE, 20)
        habitBox.setPadding(dp(16), dp(16), dp(16), dp(16))
        inner.addView(habitBox, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        inner.addView(calBox, lp(MATCH, WRAP).apply { topMargin = dp(12); bottomMargin = dp(20) })
        val scroll = ScrollView(this)
        scroll.addView(inner, ViewGroup.LayoutParams(MATCH, WRAP))
        schedPane.addView(scroll, lp(MATCH, 0, 1f))
        pager.addView(schedPane, FrameLayout.LayoutParams(MATCH, MATCH))

        // Content tab
        contentPane = LinearLayout(this)
        contentPane.orientation = LinearLayout.VERTICAL
        lastText = tv("", 13f, cMuted)
        val contentList = ListView(this)
        contentList.adapter = contentAdapter
        contentList.divider = ColorDrawable(Color.TRANSPARENT)
        contentList.dividerHeight = dp(8)
        contentList.clipToPadding = false
        contentList.setPadding(0, 0, 0, dp(16))
        contentPane.addView(
            tv("Works all the time, no focus session needed.", 13f, cMuted),
            lp(MATCH, WRAP).apply { topMargin = dp(8) }
        )
        kwBtn = bigButton("")
        kwBtn.setOnClickListener { showKeywords() }
        contentPane.addView(kwBtn, lp(MATCH, dp(48)).apply { topMargin = dp(8) })
        contentPane.addView(
            lastText,
            lp(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(8) })
        contentPane.addView(contentList, lp(MATCH, 0, 1f))
        pager.addView(contentPane, FrameLayout.LayoutParams(MATCH, MATCH))

        // Money tab
        moneyBox = LinearLayout(this)
        moneyBox.orientation = LinearLayout.VERTICAL
        moneyPane = LinearLayout(this)
        moneyPane.orientation = LinearLayout.VERTICAL
        val moneyScroll = ScrollView(this)
        moneyScroll.addView(moneyBox, ViewGroup.LayoutParams(MATCH, WRAP))
        moneyPane.addView(moneyScroll, lp(MATCH, 0, 1f))
        pager.addView(moneyPane, FrameLayout.LayoutParams(MATCH, MATCH))

        // Fitness tab
        fitBox = LinearLayout(this)
        fitBox.orientation = LinearLayout.VERTICAL
        fitPane = LinearLayout(this)
        fitPane.orientation = LinearLayout.VERTICAL
        val fitScroll = ScrollView(this)
        fitScroll.addView(fitBox, ViewGroup.LayoutParams(MATCH, WRAP))
        fitPane.addView(fitScroll, lp(MATCH, 0, 1f))
        pager.addView(fitPane, FrameLayout.LayoutParams(MATCH, MATCH))

        setContentView(root)
        root.requestFocus()
        loadApps()
        showTab(0)
        setAppsOpen(false)
        rebuildGallery()
        updateSchedEmpty()
        rebuildSchedRows()
        rebuildHabits()
        Prefs.startDate(this)
        rebuildCalendar()
        rebuildFitness()
        openTabFromIntent(intent)   // <-- needs to be here
    }

    private fun loadApps() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        allApps = packageManager.queryIntentActivities(intent, 0)
            .map { AppItem(it.loadLabel(packageManager).toString(), it.activityInfo.packageName) }
            .filter { it.pkg != packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
        shownApps = allApps
        appAdapter.notifyDataSetChanged()
    }

    private fun applyFilter(q: String) {
        val s = q.trim().lowercase()
        shownApps =
            if (s.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(s) }
        appAdapter.notifyDataSetChanged()
    }

    private fun setAppsOpen(open: Boolean) {
        appsOpen = open
        val v = if (open) View.VISIBLE else View.GONE
        appSearch.visibility = v
        appListView.visibility = v
        if (::galleryScroll.isInitialized) galleryScroll.visibility = if(open) View.GONE else View.VISIBLE
        updateCount()
    }

    private fun updateCount() {
        val arrow = if (appsOpen) "\u25B2" else "\u25BC"
        val label =
            if (blocked.isEmpty()) "Choose apps to block" else "${blocked.size} app(s) blocked"
        countText.text = "$label    $arrow"
    }

    private fun updateSchedEmpty() {
        emptySched.visibility = if (schedules.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun panes() = listOf(appsPane, schedPane, contentPane, moneyPane, fitPane)

    private fun showTab(i: Int) {
        val old = currentTab
        currentTab = i
        val ps = panes()
        if (old == i || pager.width == 0) {
            // First draw or same tab: no animation
            ps.forEachIndexed { idx, p ->
                p.animate().cancel()
                p.translationX = 0f
                p.visibility = if (idx == i) View.VISIBLE else View.GONE
            }
        } else {
            // Smooth slide: the new screen glides in, the old one glides out
            val w = pager.width.toFloat()
            val dir = if (i > old) 1f else -1f
            ps.forEachIndexed { idx, p ->
                if (idx != old && idx != i) {
                    p.animate().cancel()
                    p.visibility = View.GONE
                }
            }
            val inP = ps[i]
            val outP = ps[old]
            inP.animate().cancel()
            outP.animate().cancel()
            inP.translationX = dir * w
            inP.visibility = View.VISIBLE
            inP.animate().translationX(0f).setDuration(280)
                .setInterpolator(DecelerateInterpolator()).start()
            outP.animate().translationX(-dir * w).setDuration(280)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    if (currentTab != old) {
                        outP.visibility = View.GONE
                        outP.translationX = 0f
                    }
                }
                .start()
        }
        styleTab(tabApps, i == 0)
        styleTab(tabSched, i == 1)
        styleTab(tabContent, i == 2)
        styleTab(tabMoney, i == 3)
        styleTab(tabFit, i == 4)
    }

    private fun styleTab(t: TextView, on: Boolean) {
        t.background = if (on) round(Color.WHITE, 14) else null
        t.setTextColor(if (on) cPrimary else cMuted)
    }

    // ---------- focus session ----------
    private fun setStrictQuiet(v: Boolean) {
        updatingStrict = true
        strictSwitch.isChecked = v
        updatingStrict = false
    }

    private fun lockedToast() =
        Toast.makeText(this, "Locked until the session ends", Toast.LENGTH_SHORT).show()

    private fun scheduleLocked(s: Schedule) =
        Prefs.isLocked(this) && s.isActive(java.util.Calendar.getInstance())

    private fun toggleFocus() {
        if (Prefs.isFocusActive(this)) {
            if (Prefs.strict(this)) lockedToast() else Prefs.stopFocus(this)
            refresh()
            return
        }
        val mins = Prefs.focusMinutes(this)
        if (Prefs.strict(this)) {
            AlertDialog.Builder(this)
                .setTitle("Start strict session?")
                .setMessage("You will not be able to stop it for $mins minutes.")
                .setPositiveButton("Start") { _, _ ->
                    Prefs.startFocus(
                        this,
                        mins
                    ); refresh(); rebuildCalendar()
                }
                .setNegativeButton("Cancel", null)
                .show()
        } else {
            Prefs.startFocus(this, mins)
            refresh()
            rebuildCalendar()
        }
    }

    private fun serviceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        return enabled.contains("$packageName/${BlockerService::class.java.name}")
    }

    private fun refresh() {
        setupCard.visibility = if (serviceEnabled()) View.GONE else View.VISIBLE
        val manual = Prefs.isFocusActive(this)
        val scheduled = Prefs.isScheduleActive(this)
        val mins = Prefs.focusMinutes(this)

        if (manual) {
            val left =
                ((Prefs.focusUntil(this) - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            statusTitle.text = "Focus on \u00B7 %d:%02d left".format(left / 60, left % 60)
            if (Prefs.strict(this)) {
                focusBtn.text = "\uD83D\uDD12 Locked until the timer ends"
                focusBtn.background = round(cMuted, 14)
            } else {
                focusBtn.text = "Stop focus session"
                focusBtn.background = round(cDanger, 14)
            }
        } else {
            statusTitle.text = if (scheduled) "Scheduled block is active" else "Ready to focus"
            focusBtn.text = "Start $mins-min focus"
            focusBtn.background = round(cPrimary, 14)
        }
        statusSub.text = if (blocked.isEmpty()) "Pick apps to block in the Apps tab"
        else "${blocked.size} app(s) blocked"

        kwBtn.text = "Your blocked keywords (${Prefs.customKeywords(this).size})"
        val last = Prefs.lastTrigger(this)
        lastText.text = if (last.isEmpty()) "Nothing blocked yet" else "Last blocked: $last"

        chips.forEachIndexed { i, c ->
            val sel = durations[i] == mins
            c.background = round(if (sel) cPrimary else cChip, 14)
            c.setTextColor(if (sel) Color.WHITE else cInk)
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openTabFromIntent(intent)
    }

    private fun openTabFromIntent(i: Intent?) {
        when (i?.getStringExtra("open")) {
            "money" -> {
                showTab(3)
                rebuildMoney()
            }
            "finish" -> {
                showTab(4)
                rebuildFitness()
                val dow = java.time.LocalDate.now().dayOfWeek.value
                val title = Fitness.plan.firstOrNull { it.dow == dow }?.title ?: "Extra session"
                window.decorView.post { finishSession(title) }
            }
            else -> return
        }
        i?.removeExtra("open")
    }

    override fun onResume() {
        super.onResume()
        // Reload everything that Settings may have changed
        blocked = Prefs.blocked(this).toMutableSet()
        schedules = Prefs.schedules(this).toMutableList()
        appAdapter.notifyDataSetChanged()
        schedAdapter.notifyDataSetChanged()
        updateCount()
        updateSchedEmpty()
        loadBanner()
        setStrictQuiet(Prefs.strict(this))
        handler.post(ticker)
        rebuildHabits()
        rebuildCalendar()
        rebuildFitness()
        checkLock()
    }

    override fun onPause() {
        super.onPause()
        refreshFocusShieldWidget(this)
        refreshMoneyWidget(this)
        refreshFitnessWidget(this)
        Lock.lastActive = SystemClock.elapsedRealtime()
        handler.removeCallbacks(ticker)
    }

    // ---------- settings, PIN lock, money ----------
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun openSettings() {
        if (Pin.has(this)) {
            askPin(this, "Enter PIN for Settings", true, onOk = {
                startActivity(Intent(this, SettingsActivity::class.java))
            })
        } else {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun checkLock() {
        if (lockShowing) return
        if (!Prefs.appProtect(this) || !Pin.has(this)) {
            rootView.visibility = View.VISIBLE
            return
        }
        if (SystemClock.elapsedRealtime() - Lock.lastActive < 30_000) return
        lockShowing = true
        rootView.visibility = View.INVISIBLE
        askPin(
            this, "Enter PIN", false,
            onOk = {
                lockShowing = false
                Lock.lastActive = SystemClock.elapsedRealtime()
                rootView.visibility = View.VISIBLE
            },
            onCancel = {
                lockShowing = false
                finish()
            })
    }

    private fun m(cents: Long) = Prefs.fmt(this, cents)

    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = round(Color.WHITE, 20)
        c.setPadding(dp(16), dp(16), dp(16), dp(16))
        return c
    }

    private fun smallBtn(label: String, color: Int, onClick: () -> Unit): Button {
        val b = bigButton(label)
        b.background = round(color, 12)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun field(hint: String, decimal: Boolean): EditText {
        val e = EditText(this)
        e.hint = hint
        e.isSingleLine = true
        e.inputType = if (decimal) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        else InputType.TYPE_CLASS_TEXT
        return e
    }

    private fun formBox(vararg fields: EditText): LinearLayout {
        val b = LinearLayout(this)
        b.orientation = LinearLayout.VERTICAL
        b.setPadding(dp(20), dp(8), dp(20), 0)
        for (f in fields) b.addView(f)
        return b
    }

    private fun parseCents(t: String): Long? {
        val v = t.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return if (v >= 0) Math.round(v * 100) else null
    }

    private fun rebuildMoney() {
        if (!::moneyBox.isInitialized) return
        moneyBox.removeAllViews()
        val dep = Prefs.depositsTotalCents(this)
        val total = dep

        // Total
        val sum = card()
        sum.addView(tv("Total saved", 20f, cPrimary, true))
        sum.addView(tv(m(total), 38f, cPrimary, true))
        sum.addView(tv("${Prefs.deposits(this).size} Transaction(s) added so far", 13f, cMuted))
        moneyBox.addView(sum, lp(MATCH, WRAP).apply { topMargin = dp(8) })

        // Add money: type the amount whenever you get some and it keeps adding up
        val addCard = card()
        addCard.addView(tv("Add money", 16f, cInk, true))
        addCard.addView(
            tv(
                "Got some money? Type the amount and it is added to your total.",
                13f,
                cMuted
            )
        )
        val amountIn = field("Amount, e.g. 50", true)
        val noteIn = field("Note (optional), e.g. salary", false)
        addCard.addView(amountIn, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        addCard.addView(noteIn, lp(MATCH, WRAP))
        addCard.addView(
            smallBtn("Add to savings", cPrimary) {
                val c = parseCents(amountIn.text.toString())
                if (c == null || c <= 0L) {
                    toast("Enter an amount")
                } else {
                    Prefs.addDeposit(this, c, noteIn.text.toString().trim())
                    val imm =
                        getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                    imm.hideSoftInputFromWindow(rootView.windowToken, 0)
                    rebuildMoney()
                }
            },
            lp(MATCH, dp(48)).apply { topMargin = dp(10) }
        )
        moneyBox.addView(addCard, lp(MATCH, WRAP).apply { topMargin = dp(12) })


        // Goals (you can add as many as you like)
        val goals = Prefs.goals(this)
        val goalsHead = card()
        goalsHead.addView(tv("Savings goals", 16f, cInk, true))
        goalsHead.addView(
            tv(if (goals.isEmpty()) "No goals yet. Add one, then put money into it." else "Each goal has its own saved amount.", 13f, cMuted)
        )
        goalsHead.addView(smallBtn("+ New goal", cPrimary) { goalDialog(null) }, lp(MATCH, dp(44)).apply { topMargin = dp(10) })
        moneyBox.addView(goalsHead, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        for (g in goals) {
            val saved = Prefs.goalSavedCents(this, g.id)
            val pct = if (g.targetCents > 0L) ((saved * 100) / g.targetCents).coerceIn(0L, 100L) else 0L
            val gc = card()
            gc.addView(tv(g.name, 16f, cInk, true))
            gc.addView(tv("${m(saved)} of ${m(g.targetCents)}", 14f, cInk))
            val bar = LinearLayout(this)
            bar.background = round(cChip, 8)
            val fill = View(this)
            fill.background = round(cPrimary, 8)
            bar.addView(fill, lp(0, MATCH, pct.toFloat()))
            bar.addView(View(this), lp(0, MATCH, (100 - pct).toFloat()))
            gc.addView(bar, lp(MATCH, dp(12)).apply { topMargin = dp(8) })
            gc.addView(tv(if (pct >= 100L) "Goal reached!" else "$pct%", 13f, cMuted))
            val btns = LinearLayout(this)
            btns.addView(
                smallBtn("Add money", cPrimary) { addMoneyToGoal(g) }.apply { textSize = 14f },
                lp(0, dp(44), 1f).apply { rightMargin = dp(4) }
            )
            btns.addView(
                smallBtn("Edit", cInk) { goalDialog(g) }.apply { textSize = 14f },
                lp(0, dp(44), 1f).apply { leftMargin = dp(4); rightMargin = dp(4) }
            )
            btns.addView(
                smallBtn("Delete", cDanger) { confirmDeleteGoal(g) }.apply { textSize = 14f },
                lp(0, dp(44), 1f).apply { leftMargin = dp(4) }
            )
            gc.addView(btns, lp(MATCH, WRAP).apply { topMargin = dp(10) })
            moneyBox.addView(gc, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        }

        val withdrawCard = card()
        withdrawCard.addView(tv("Withdrawals", 16f, cInk, true))
        withdrawCard.addView(tv("Take money out with a note.", 13f, cMuted))
        withdrawCard.addView(
            smallBtn("- Withdraw money", cPrimary) { withdrawMoney() },
            lp(MATCH, dp(44)).apply { topMargin = dp(8) }
        )
        moneyBox.addView(withdrawCard, lp(MATCH, WRAP).apply { topMargin = dp(12) })




        // Deposits
        val depositCard = card()
        depositCard.addView(tv("Deposits", 16f, cInk, true))
        depositCard.addView(tv("Add money together with a note.", 13f, cMuted))
        depositCard.addView(
            smallBtn("+ Add deposit", cPrimary) { addDeposit() },
            lp(MATCH, dp(44)).apply { topMargin = dp(8) })
        moneyBox.addView(depositCard, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        // History
        val depCard = card()
        depCard.addView(tv("History", 16f, cInk, true))
        val list = Prefs.deposits(this).sortedByDescending { it.id }.take(50)
        if (list.isEmpty()) {
            depCard.addView(tv("Nothing added yet.", 13f, cMuted))
        } else {
            for (d in list) {
                val r = LinearLayout(this)
                r.gravity = Gravity.CENTER_VERTICAL
                r.setPadding(0, dp(10), 0, dp(10))
                val left = LinearLayout(this)
                left.orientation = LinearLayout.VERTICAL
                left.addView(tv("+" + m(d.cents), 15f, cInk, true))
                val gname = goals.firstOrNull { it.id == d.goalId }?.name
                val goalLabel = if (gname == null) "" else "  \u00B7  $gname"
                left.addView(tv((if (d.note.isEmpty()) "" else d.note + "  \u00B7  ") + d.date + goalLabel, 12f, cMuted))
                r.addView(left, lp(0, WRAP, 1f))
                r.addView(tv("\u2715", 16f, cMuted))
                r.setOnClickListener { confirmDeleteDeposit(d) }
                depCard.addView(r)
            }
            depCard.addView(tv("Tap an entry to delete it.", 12f, cMuted))
        }
        moneyBox.addView(
            depCard,
            lp(MATCH, WRAP).apply { topMargin = dp(12); bottomMargin = dp(20) })
    }

    private fun withdrawMoney() {
        val amount = field(hint = "Amount, e.g. 10", decimal = true)
        val note = field(hint = "Note (optional)", decimal = false)
        AlertDialog.Builder(this)
            .setTitle("Withdraw money")
            .setView(formBox(amount, note))
            .setPositiveButton("Withdraw") { _, _ ->
                val c = parseCents(amount.text.toString())
                if (c == null || c <= 0L) {
                    toast("Enter an amount")
                } else {
                    Prefs.withdrawMoney(this, c, note.text.toString().trim())
                    rebuildMoney()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun goalDialog(existing: Goal?) {
        val name = field("Goal name, e.g. New phone", false)
        val target = field("Target amount", true)
        if (existing != null) {
            name.setText(existing.name)
            target.setText(String.format(java.util.Locale.US, "%.2f", existing.targetCents / 100.0))
        }
        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "New goal" else "Edit goal")
            .setView(formBox(name, target))
            .setPositiveButton("Save") { _, _ ->
                val c = parseCents(target.text.toString())
                val n = name.text.toString().trim()
                if (n.isEmpty()) {
                    toast("Type a goal name")
                } else if (c == null || c <= 0L) {
                    toast("Enter a target amount")
                } else {
                    if (existing == null) {
                        Prefs.addGoal(this, n, c)
                    } else {
                        Prefs.updateGoal(this, existing.id, n, c)
                    }
                    rebuildMoney()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addMoneyToGoal(g: Goal) {
        val amount = field("Amount, e.g. 10", true)
        val note = field("Note (optional)", false)
        AlertDialog.Builder(this)
            .setTitle("Add to ${g.name}")
            .setView(formBox(amount, note))
            .setPositiveButton("Add") { _, _ ->
                val c = parseCents(amount.text.toString())
                if (c == null || c <= 0L) {
                    toast("Enter an amount")
                } else {
                    Prefs.addDeposit(this, c, note.text.toString().trim(), g.id)
                    rebuildMoney()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteGoal(g: Goal) {
        AlertDialog.Builder(this)
            .setTitle("Delete ${g.name}?")
            .setMessage("The money you saved for it stays in your total.")
            .setPositiveButton("Delete") { _, _ ->
                Prefs.removeGoal(this, g.id)
                rebuildMoney()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addDeposit() {
        val amount = field("Amount, e.g. 10", true)
        val note = field("Note (optional)", false)
        AlertDialog.Builder(this)
            .setTitle("Add deposit")
            .setView(formBox(amount, note))
            .setPositiveButton("Add") { _, _ ->
                val c = parseCents(amount.text.toString())
                if (c == null || c <= 0L) {
                    toast("Enter an amount")
                } else {
                    Prefs.addDeposit(this, c, note.text.toString().trim())
                    rebuildMoney()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }



    private fun confirmDeleteDeposit(d: Deposit) {
        AlertDialog.Builder(this)
            .setTitle("Delete this deposit?")
            .setMessage("+" + m(d.cents))
            .setPositiveButton("Delete") { _, _ ->
                Prefs.removeDeposit(this, d.id)
                rebuildMoney()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- swipe + picture ----------
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::swipeDetector.isInitialized) swipeDetector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun bannerDir(): java.io.File {
        val d = java.io.File(filesDir, "banners")
        if (!d.exists()) d.mkdirs()
        val old = java.io.File(filesDir, "banner.jpg")
        if (old.exists()) old.renameTo(java.io.File(d, "pic_0.jpg"))
        return d
    }

    private fun bannerFiles(): List<java.io.File> =
        (bannerDir().listFiles() ?: emptyArray<java.io.File>()).sortedBy { it.name }

    /** Pictures built into the app: res/drawable-nodpi/banner_1.jpg, banner_2.jpg ... */
    private fun bundledBanners(): List<Int> {
        val ids = ArrayList<Int>()
        for (i in 1..30) {
            val id = resources.getIdentifier("banner_$i", "drawable", packageName)
            if (id == 0) break
            ids.add(id)
        }
        return ids
    }

    private fun autoNextBanner() {
        val bundled = bundledBanners().size
        val count = if (bundled > 0) bundled else bannerFiles().size
        if (count > 1) {
            bannerIndex = (bannerIndex + 1) % count
            loadBanner()
        }
    }

    private fun onBannerTapped() {
        bannerTicks = 0
        val bundled = bundledBanners()
        if (bundled.isNotEmpty()) {
            bannerIndex = (bannerIndex + 1) % bundled.size
            loadBanner()
            return
        }
        val files = bannerFiles()
        if (files.isEmpty()) {
            pickPicture()
        } else {
            bannerIndex = (bannerIndex + 1) % files.size
            loadBanner()
        }
    }

    private fun onBannerMenu() {
        if (bundledBanners().isNotEmpty()) {
            Toast.makeText(this, "These pictures are built into the app", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setItems(arrayOf("Add a picture", "Remove this picture")) { _, i ->
                if (i == 0) {
                    pickPicture()
                } else {
                    val files = bannerFiles()
                    if (files.isNotEmpty()) {
                        files[bannerIndex.coerceIn(0, files.size - 1)].delete()
                        bannerIndex = 0
                        loadBanner()
                    }
                }
            }
            .show()
    }

    private fun pickPicture() {
        if (bannerFiles().size >= 8) {
            Toast.makeText(this, "Max 8 pictures. Remove one first.", Toast.LENGTH_SHORT).show()
            return
        }
        val i = Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
        startActivityForResult(Intent.createChooser(i, "Choose a picture"), 41)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) {
            data?.data?.let { savePicture(it) }
        }else if (requestCode == 42 && resultCode == RESULT_OK) {
            handleGalleryResult(data)
        }
    }

    private fun savePicture(uri: android.net.Uri) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 1600) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            var bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return
            val orientation = contentResolver.openInputStream(uri)?.use {
                android.media.ExifInterface(it).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            } ?: android.media.ExifInterface.ORIENTATION_NORMAL
            val deg = when (orientation) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (deg != 0f) {
                val m = Matrix()
                m.postRotate(deg)
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            val f = java.io.File(bannerDir(), "pic_${System.currentTimeMillis()}.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bannerIndex = bannerFiles().indexOfFirst { it.name == f.name }.coerceAtLeast(0)
            loadBanner()
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't load that picture", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadBanner() {
        if (!::bannerCount.isInitialized) return
        try {
            val bundled = bundledBanners()
            if (bundled.isNotEmpty()) {
                bannerIndex = bannerIndex.coerceIn(0, bundled.size - 1)
                bannerImg.setImageResource(bundled[bannerIndex])
                bannerHint.visibility = View.GONE
                bannerCount.visibility = if (bundled.size > 1) View.VISIBLE else View.GONE
                bannerCount.text = "${bannerIndex + 1}/${bundled.size}"
                return
            }
            val files = bannerFiles()
            if (files.isEmpty()) {
                bannerImg.setImageBitmap(null)
                bannerHint.visibility = View.VISIBLE
                bannerCount.visibility = View.GONE
                return
            }
            bannerIndex = bannerIndex.coerceIn(0, files.size - 1)
            bannerImg.setImageBitmap(BitmapFactory.decodeFile(files[bannerIndex].path))
            bannerHint.visibility = View.GONE
            bannerCount.visibility = View.VISIBLE
            bannerCount.text = "${bannerIndex + 1}/${files.size}"
        } catch (e: Exception) {
            bannerHint.visibility = View.VISIBLE
        }
    }

    // ---------- fitness ----------
    private fun f1(v: Float): String = String.format(java.util.Locale.US, "%.1f", v)

    private fun showList(title: String, lines: List<String>) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(lines.joinToString("\n") { "\u2022 $it" })
            .setPositiveButton("OK", null)
            .show()
    }

    private fun dailyCheck(parent: LinearLayout, label: String, name: String, key: String, onChange: () -> Unit) {
        val cb = CheckBox(this)
        cb.text = label
        cb.textSize = 15f
        cb.setTextColor(cInk)
        cb.isChecked = key in Prefs.dailyChecks(this, name)
        cb.setOnCheckedChangeListener { _, on ->
            Prefs.setDailyCheck(this, name, key, on)
            onChange()
        }
        parent.addView(cb, lp(MATCH, WRAP))
    }

    private fun rebuildFitness() {
        if (!::fitBox.isInitialized) return
        fitBox.removeAllViews()
        val today = java.time.LocalDate.now()
        val dow = today.dayOfWeek.value
        val todayPlan = Fitness.plan.firstOrNull { it.dow == dow }
        val sessions = Prefs.sessions(this)
        val weekStart = today.minusDays((dow - 1).toLong())
        val sessionDates = sessions.mapNotNull {
            try { java.time.LocalDate.parse(it.date) } catch (e: Exception) { null }
        }
        val weekCount = sessionDates.count { !it.isBefore(weekStart) && !it.isAfter(weekStart.plusDays(6)) }
        val target = Fitness.plan.size

        // 1) This week + session tracker
        val week = card()
        week.addView(tv("This week", 16f, cInk, true))
        week.addView(tv("$weekCount of $target sessions done", 14f, cPrimary, true))
        val pct = ((weekCount * 100) / target).coerceIn(0, 100)
        val bar = LinearLayout(this)
        bar.background = round(cChip, 8)
        val fill = View(this)
        fill.background = round(cPrimary, 8)
        bar.addView(fill, lp(0, MATCH, pct.toFloat()))
        bar.addView(View(this), lp(0, MATCH, (100 - pct).toFloat()))
        week.addView(bar, lp(MATCH, dp(10)).apply { topMargin = dp(8) })
        val row = LinearLayout(this)
        val letters = listOf("M", "T", "W", "T", "F", "S", "S")
        for (i in 0 until 7) {
            val date = weekStart.plusDays(i.toLong())
            val planned = Fitness.plan.any { it.dow == i + 1 }
            val done = sessionDates.contains(date)
            val cell = tv(letters[i], 14f, cInk, date == today)
            cell.gravity = Gravity.CENTER
            if (done) {
                cell.background = dot(cPrimary)
                cell.setTextColor(Color.WHITE)
            } else if (planned) {
                cell.background = dot(Color.parseColor("#E0E7FF"))
            } else {
                cell.setTextColor(cMuted)
            }
            val wrap = FrameLayout(this)
            wrap.addView(cell, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
            row.addView(wrap, lp(0, dp(40), 1f))
        }
        week.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        week.addView(tv("Filled = done, light = planned. Total sessions: ${sessions.size}", 12f, cMuted))
        fitBox.addView(week, lp(MATCH, WRAP).apply { topMargin = dp(8) })

        // 2) Goal
        val goalCard = card()
        goalCard.addView(tv("Fitness goal", 16f, cInk, true))
        val goal = Prefs.fitGoal(this)
        if (goal.isEmpty()) {
            goalCard.addView(tv("No goal yet. Choose one to get matching nutrition tips.", 13f, cMuted))
        } else {
            goalCard.addView(tv(goal, 18f, cPrimary, true))
            val now = Prefs.weightNow(this)
            val tgt = Prefs.weightTarget(this)
            if (now > 0f || tgt > 0f) {
                goalCard.addView(tv("Weight: ${f1(now)} kg  \u2192  target ${f1(tgt)} kg", 13f, cMuted))
            }
        }
        goalCard.addView(
            smallBtn(if (goal.isEmpty()) "Set goal" else "Edit goal", cInk) { pickFitGoal() },
            lp(MATCH, dp(44)).apply { topMargin = dp(10) }
        )
        fitBox.addView(goalCard, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        // 3) Today's workout
        val todayCard = card()
        if (todayPlan != null) {
            todayCard.addView(tv("Today: ${todayPlan.title}", 18f, cInk, true))
            todayCard.addView(tv(todayPlan.focus, 13f, cMuted))
            val progress = tv("", 14f, cPrimary, true)
            todayCard.addView(progress, lp(MATCH, WRAP).apply { topMargin = dp(6) })
            val keys = ArrayList<String>()
            fun refresh() {
                val ticked = Prefs.dailyChecks(this, "fit")
                progress.text = "${keys.count { it in ticked }} of ${keys.size} steps done"
            }
            fun addGroup(title: String, labels: List<String>, prefix: String) {
                todayCard.addView(tv(title, 15f, cInk, true), lp(MATCH, WRAP).apply { topMargin = dp(10) })
                labels.forEachIndexed { i, label ->
                    keys.add("$prefix$i")
                    dailyCheck(todayCard, label, "fit", "$prefix$i") { refresh() }
                }
            }
           // addGroup("Warm-up (5-8 min)", Fitness.warmUp, "w")
            addGroup("Workout", todayPlan.exercises.map { it.name + "       \u00B7       " + it.detail }, "e")
           // addGroup("Cool-down (5 min)", Fitness.coolDown, "c")
            refresh()
            todayCard.addView(
                smallBtn("Finish session", cPrimary) { finishSession(todayPlan.title) },
                lp(MATCH, dp(48)).apply { topMargin = dp(12) }
            )
        } else {
            todayCard.addView(tv("Rest day", 18f, cInk, true))
            todayCard.addView(tv("No workout planned today. Walk, stretch or rest.", 13f, cMuted))
            val next = Fitness.plan.firstOrNull { it.dow > dow } ?: Fitness.plan.first()
            todayCard.addView(tv("Next workout: ${next.short} - ${next.title}", 14f, cPrimary, true), lp(MATCH, WRAP).apply { topMargin = dp(6) })
            todayCard.addView(
                smallBtn("Log a session anyway", cInk) { finishSession("Extra session") },
                lp(MATCH, dp(44)).apply { topMargin = dp(10) }
            )
        }
        fitBox.addView(todayCard, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        // ----- Timer card -----
        val timerCard = card()
        timerCard.addView(tv("Timer", 18f, cInk, true))
        timerCard.addView(tv("For rest breaks and timed sets", 13f, cMuted))

        val tt = tv("", 44f, cInk, true)
        tt.gravity = Gravity.CENTER
        timerCard.addView(tt, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        timerText = tt

        val presets = LinearLayout(this)
        for ((label, secs) in listOf("30s" to 30, "1 min" to 60, "2 min" to 120, "5 min" to 300)) {
            val b = smallBtn(label, cInk) { setTimerPreset(secs) }
            b.textSize = 12f
            presets.addView(b, lp(0, dp(40), 1f).apply { marginEnd = dp(6) })
        }
        val customBtn = smallBtn("Custom", cInk) { customTimerDialog() }
        customBtn.textSize = 12f
        presets.addView(customBtn, lp(0, dp(40), 1f))
        timerCard.addView(presets, lp(MATCH, WRAP).apply { topMargin = dp(8) })

        val controls = LinearLayout(this)
        val startBtn = smallBtn("Start", cPrimary) { startPauseTimer() }
        timerStartBtn = startBtn
        val resetBtn = smallBtn("Reset", cInk) { resetTimer() }
        controls.addView(startBtn, lp(0, dp(48), 2f).apply { marginEnd = dp(8) })
        controls.addView(resetBtn, lp(0, dp(48), 1f))
        timerCard.addView(controls, lp(MATCH, WRAP).apply { topMargin = dp(10) })

        showTimer()
        fitBox.addView(timerCard, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        // 5) Warm-up and cool-down habits
        val habitCard = card()
        habitCard.addView(tv("Warm-up and cool-down", 16f, cInk, true))
        habitCard.addView(tv("Do both every session. They protect your joints and help recovery.", 13f, cMuted))
        val wu = smallBtn("Warm-up routine", cInk) { showList("Warm-up (5-8 min)", Fitness.warmUp) }
        val cd = smallBtn("Cool-down routine", cInk) { showList("Cool-down (5 min)", Fitness.coolDown) }
        habitCard.addView(wu, lp(MATCH, dp(44)).apply { topMargin = dp(8) })
        habitCard.addView(cd, lp(MATCH, dp(44)).apply { topMargin = dp(8) })
        fitBox.addView(habitCard, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        // 7) Nutrition
        val nut = card()
        nut.addView(tv("Nutrition", 16f, cInk, true))
        nut.addView(tv("Tips for: " + (if (goal.isEmpty()) "Stay fit" else goal), 13f, cMuted))
        for (t in Fitness.tips(goal)) {
            nut.addView(tv("\u2022 $t", 13f, cInk), lp(MATCH, WRAP).apply { topMargin = dp(4) })
        }
        nut.addView(tv("Today", 15f, cInk, true), lp(MATCH, WRAP).apply { topMargin = dp(12) })
        val waterText = tv("", 16f, cInk, true)
        waterText.gravity = Gravity.CENTER
        fun showWater() {
            waterText.text = "Water: ${Prefs.dailyCount(this, "water")} / ${Fitness.waterGoal} glasses"
        }
        val minus = smallBtn("-", cInk) {
            Prefs.setDailyCount(this, "water", (Prefs.dailyCount(this, "water") - 1).coerceAtLeast(0))
            showWater()
        }
        val plus = smallBtn("+", cPrimary) {
            Prefs.setDailyCount(this, "water", Prefs.dailyCount(this, "water") + 1)
            showWater()
        }
        val waterRow = LinearLayout(this)
        waterRow.gravity = Gravity.CENTER_VERTICAL
        waterRow.addView(minus, lp(dp(56), dp(44)))
        waterRow.addView(waterText, lp(0, WRAP, 1f))
        waterRow.addView(plus, lp(dp(56), dp(44)))
        nut.addView(waterRow, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        showWater()
        Fitness.nutritionChecks.forEachIndexed { i, label -> dailyCheck(nut, label, "nut", "n$i") { } }
        nut.addView(tv(Fitness.DISCLAIMER, 12f, cMuted), lp(MATCH, WRAP).apply { topMargin = dp(8) })
        fitBox.addView(nut, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        // 8) Session history
        val hist = card()
        hist.addView(tv("Session history", 16f, cInk, true))
        val latest = sessions.sortedByDescending { it.id }.take(10)
        if (latest.isEmpty()) {
            hist.addView(tv("No sessions logged yet. Finish a workout to add one.", 13f, cMuted))
        } else {
            for (s in latest) {
                val dayName = try {
                    java.time.LocalDate.parse(s.date).dayOfWeek.getDisplayName(
                        java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()
                    )
                } catch (e: Exception) { "" }
                val mins = if (s.minutes > 0) "  \u00B7  ${s.minutes} min" else ""
                val r = LinearLayout(this)
                r.orientation = LinearLayout.VERTICAL
                r.setPadding(0, dp(8), 0, dp(8))
                r.addView(tv(s.type, 15f, cInk, true))
                r.addView(tv("$dayName ${s.date}$mins", 12f, cMuted))
                r.setOnClickListener { confirmDeleteSession(s) }
                hist.addView(r)
            }
            hist.addView(tv("Tap a session to delete it.", 12f, cMuted))
        }
        fitBox.addView(hist, lp(MATCH, WRAP).apply { topMargin = dp(12); bottomMargin = dp(20) })
    }

    // ---------- Workout timer (countdown) ----------
    private var timerTotalMs = 60_000L
    private var timerLeftMs = 60_000L
    private var timerEndAt = 0L          // SystemClock.elapsedRealtime() when it hits zero
    private var timerRunning = false
    private var timerText: TextView? = null
    private var timerStartBtn: Button? = null

    private val timerTick = object : Runnable {
        override fun run() {
            if (!timerRunning) return
            timerLeftMs = (timerEndAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            showTimer()
            if (timerLeftMs <= 0L) {
                timerFinished()
            } else {
                handler.postDelayed(this, 200)
            }
        }
    }

    private fun fmtTimer(ms: Long): String {
        val s = ((ms + 999) / 1000).toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }

    private fun showTimer() {
        timerText?.text = fmtTimer(timerLeftMs)
        timerStartBtn?.text = when {
            timerRunning -> "Pause"
            timerLeftMs in 1 until timerTotalMs -> "Resume"
            else -> "Start"
        }
    }

    private fun startPauseTimer() {
        if (timerRunning) {
            // pause
            timerLeftMs = (timerEndAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            timerRunning = false
            handler.removeCallbacks(timerTick)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            if (timerLeftMs <= 0L) timerLeftMs = timerTotalMs
            timerEndAt = SystemClock.elapsedRealtime() + timerLeftMs
            timerRunning = true
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            handler.removeCallbacks(timerTick)
            handler.post(timerTick)
        }
        showTimer()
    }

    private fun resetTimer() {
        timerRunning = false
        handler.removeCallbacks(timerTick)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        timerLeftMs = timerTotalMs
        showTimer()
    }

    private fun setTimerPreset(seconds: Int) {
        val s = seconds.coerceIn(1, 180 * 60)
        timerTotalMs = s * 1000L
        resetTimer()
    }

    private fun timerFinished() {
        timerRunning = false
        handler.removeCallbacks(timerTick)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        timerLeftMs = 0L
        showTimer()
        try {
            val vib = getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator
            vib.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1))
        } catch (_: Exception) {
        }
        try {
            val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM, 100)
            tone.startTone(android.media.ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 800)
            handler.postDelayed({ tone.release() }, 1500)
        } catch (_: Exception) {
        }
        toast("Time's up!")
    }

    private fun customTimerDialog() {
        val min = field("Minutes (e.g. 1.5)", true)
        AlertDialog.Builder(this)
            .setTitle("Custom timer")
            .setView(formBox(min))
            .setPositiveButton("Set") { _, _ ->
                val m = min.text.toString().trim().replace(',', '.').toDoubleOrNull()
                if (m != null && m > 0) setTimerPreset(Math.round(m * 60).toInt())
                else toast("Enter the minutes")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        handler.removeCallbacks(timerTick)
        super.onDestroy()
    }

    private fun finishSession(type: String) {
        val mins = field("Minutes (optional)", true)
        AlertDialog.Builder(this)
            .setTitle("Log session: $type")
            .setView(formBox(mins))
            .setPositiveButton("Save") { _, _ ->
                val m = mins.text.toString().trim().toDoubleOrNull()?.toInt() ?: 0
                Prefs.addSession(this, type, m)
                toast("Session logged")
                rebuildFitness()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteSession(s: Session) {
        AlertDialog.Builder(this)
            .setTitle("Delete this session?")
            .setMessage(s.type + "  " + s.date)
            .setPositiveButton("Delete") { _, _ ->
                Prefs.removeSession(this, s.id)
                rebuildFitness()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickFitGoal() {
        AlertDialog.Builder(this)
            .setTitle("Fitness goal")
            .setItems(Fitness.goals.toTypedArray()) { _, i ->
                Prefs.setFitGoal(this, Fitness.goals[i])
                askWeights()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun askWeights() {
        val now = field("Current weight in kg (optional)", true)
        val tgt = field("Target weight in kg (optional)", true)
        if (Prefs.weightNow(this) > 0f) now.setText(f1(Prefs.weightNow(this)))
        if (Prefs.weightTarget(this) > 0f) tgt.setText(f1(Prefs.weightTarget(this)))
        AlertDialog.Builder(this)
            .setTitle("Your weight")
            .setView(formBox(now, tgt))
            .setPositiveButton("Save") { _, _ ->
                val a = now.text.toString().trim().replace(',', '.').toFloatOrNull() ?: 0f
                val b = tgt.text.toString().trim().replace(',', '.').toFloatOrNull() ?: 0f
                Prefs.setWeights(this, a, b)
                rebuildFitness()
            }
            .setNegativeButton("Skip") { _, _ -> rebuildFitness() }
            .setOnCancelListener { rebuildFitness() }
            .show()
    }

    // ---------- my pictures (gallery) ----------
    private fun galleryDir(): java.io.File {
        val d = java.io.File(filesDir, "gallery")
        if (!d.exists()) d.mkdirs()
        return d
    }

    private fun galleryFiles(): List<java.io.File> =
        (galleryDir().listFiles() ?: emptyArray<java.io.File>()).sortedByDescending { it.name }

    private fun decodePicture(uri: android.net.Uri, maxWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxWidth) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orientation = contentResolver.openInputStream(uri)?.use {
            android.media.ExifInterface(it).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )
        } ?: android.media.ExifInterface.ORIENTATION_NORMAL
        val deg = when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg != 0f) {
            val matrix = Matrix()
            matrix.postRotate(deg)
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        }
        return bmp
    }

    private fun saveGalleryPicture(uri: android.net.Uri): Boolean {
        return try {
            val bmp = decodePicture(uri, 1200) ?: return false
            val f = java.io.File(galleryDir(), "pic_${System.currentTimeMillis()}_${(0..999).random()}.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun pickGalleryPicture() {
        if (galleryFiles().size >= 30) {
            toast("Max 30 pictures. Delete one first.")
            return
        }
        val i = Intent(Intent.ACTION_GET_CONTENT).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(Intent.createChooser(i, "Choose pictures"), 42)
    }

    private fun handleGalleryResult(data: Intent?) {
        val uris = ArrayList<android.net.Uri>()
        val clip = data?.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri)
        } else {
            data?.data?.let { uris.add(it) }
        }
        var added = 0
        for (u in uris) {
            if (galleryFiles().size >= 30) break
            if (saveGalleryPicture(u)) added++
        }
        toast(if (added == 0) "Couldn't add those pictures" else "$added picture(s) added")
        rebuildGallery()
    }

    private fun thumbnail(f: java.io.File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 400) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun rebuildGallery() {
        if (!::galleryBox.isInitialized) return
        galleryBox.removeAllViews()
        val card = card()
        card.addView(tv("My pictures", 16f, cInk, true))
        card.addView(tv("Add photos that motivate you. Tap one to view it, hold to delete.", 13f, cMuted))
        val tile = (resources.displayMetrics.widthPixels - dp(64)) / 3 - dp(8)
        val views = ArrayList<View>()
        val add = tv("+", 34f, cMuted)
        add.gravity = Gravity.CENTER
        add.background = round(cChip, 12)
        add.setOnClickListener { pickGalleryPicture() }
        views.add(add)
        for (f in galleryFiles()) {
            val iv = ImageView(this)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.background = round(cChip, 12)
            iv.clipToOutline = true
            iv.setImageBitmap(thumbnail(f))
            iv.setOnClickListener { showPicture(f) }
            iv.setOnLongClickListener {
                confirmDeletePicture(f)
                true
            }
            views.add(iv)
        }
        var i = 0
        while (i < views.size) {
            val row = LinearLayout(this)
            for (j in i until minOf(i + 3, views.size)) {
                row.addView(views[j], lp(tile, tile).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
            card.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(4) })
            i += 3
        }
        galleryBox.addView(card, lp(MATCH, WRAP).apply { topMargin = dp(8); bottomMargin = dp(20) })
    }

    private fun showPicture(f: java.io.File) {
        val iv = ImageView(this)
        iv.adjustViewBounds = true
        iv.setImageBitmap(BitmapFactory.decodeFile(f.path))
        AlertDialog.Builder(this)
            .setView(iv)
            .setPositiveButton("Close", null)
            .setNeutralButton("Delete") { _, _ -> confirmDeletePicture(f) }
            .show()
    }

    private fun confirmDeletePicture(f: java.io.File) {
        AlertDialog.Builder(this)
            .setTitle("Delete this picture?")
            .setPositiveButton("Delete") { _, _ ->
                f.delete()
                rebuildGallery()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- daily activities ----------
    private fun rebuildHabits() {
        if (!::habitBox.isInitialized) return
        habitBox.removeAllViews()
        habitBox.addView(tv("Daily activities", 18f, cInk, true))
        habitBox.addView(tv("Tick everything to count today on your streak.", 13f, cMuted))
        habitStatus = tv("", 14f, cPrimary, true)
        habitBox.addView(habitStatus, lp(MATCH, WRAP).apply { topMargin = dp(8) })

        val done = Prefs.habitsDone(this)
        for (h in Prefs.habits(this)) {
            val cb = CheckBox(this)
            cb.text = h.name
            cb.textSize = 16f
            cb.setTextColor(cInk)
            cb.setPadding(dp(8), dp(10), dp(8), dp(10))
            cb.isChecked = h.id in done
            cb.setOnCheckedChangeListener { _, on ->
                Prefs.setHabitDone(this, h.id, on)
                updateHabitStatus()
                rebuildCalendar()
            }
            cb.setOnLongClickListener {
                confirmRemoveHabit(h)
                true
            }
            habitBox.addView(cb, lp(MATCH, WRAP))
        }
        habitBox.addView(
            smallBtn("+ Add activity", cInk) { addHabitDialog() },
            lp(MATCH, dp(44)).apply { topMargin = dp(8) }
        )
        habitBox.addView(tv("Long-press an activity to remove it.", 12f, cMuted))
        updateHabitStatus()
    }

    private fun updateHabitStatus() {
        if (!::habitStatus.isInitialized) return
        val hs = Prefs.habits(this)
        if (hs.isEmpty()) {
            habitStatus.text = "No activities yet. Add one below."
            return
        }
        val done = Prefs.habitsDone(this)
        val n = hs.count { it.id in done }
        habitStatus.text = if (n == hs.size) "All done! Today counts on your streak." else "$n of ${hs.size} done today"
    }

    private fun confirmRemoveHabit(h: Habit) {
        AlertDialog.Builder(this)
            .setTitle("Remove ${h.name}?")
            .setPositiveButton("Remove") { _, _ ->
                Prefs.removeHabit(this, h.id)
                rebuildHabits()
                rebuildCalendar()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addHabitDialog() {
        val name = field("e.g. Drink water", false)
        AlertDialog.Builder(this)
            .setTitle("New daily activity")
            .setView(formBox(name))
            .setPositiveButton("Add") { _, _ ->
                val t = name.text.toString().trim()
                if (t.isEmpty()) {
                    toast("Type a name")
                } else {
                    Prefs.addHabit(this, t)
                    rebuildHabits()
                    rebuildCalendar()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }



    // ---------- schedule rows + attendance calendar ----------
    private fun rebuildSchedRows() {
        schedRows.removeAllViews()
        for (i in 0 until schedAdapter.count) {
            val v = schedAdapter.getView(i, null, schedRows)
            schedRows.addView(v, lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
        }
    }

    private fun dot(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun rebuildCalendar() {
        calBox.removeAllViews()
        val days = Prefs.attendedDays(this)
        val lost = Prefs.lostDays(this)
        val counted = Prefs.countedDays(this)
        val today = java.time.LocalDate.now()

        calBox.addView(tv("Attendance", 18f, cInk, true))
        calBox.addView(
            tv("${Prefs.currentStreak(this)}-day streak", 28f, cPrimary, true),
            lp(MATCH, WRAP).apply { topMargin = dp(6) }
        )
        calBox.addView(tv("Best: ${Prefs.bestStreak(this)} day(s)  \u00B7  ${days.size} day(s) total  \u00B7  ${lost.size} lost", 13f, cMuted))
        calBox.addView(
            tv("A day counts when all your daily activities are ticked. Tap a day to mark it as lost.", 12f, cMuted),
            lp(MATCH, WRAP).apply { topMargin = dp(2) }
        )

        // Month header with arrows
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        val prevBtn = tv("\u25C0", 18f, cInk)
        prevBtn.setPadding(dp(16), dp(8), dp(16), dp(8))
        prevBtn.setOnClickListener { calMonth = calMonth.minusMonths(1); rebuildCalendar() }
        val nextBtn = tv("\u25B6", 18f, cInk)
        nextBtn.setPadding(dp(16), dp(8), dp(16), dp(8))
        nextBtn.setOnClickListener { calMonth = calMonth.plusMonths(1); rebuildCalendar() }
        val monthName = calMonth.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
        val title = tv("$monthName ${calMonth.year}", 16f, cInk, true)
        title.gravity = Gravity.CENTER
        head.addView(prevBtn)
        head.addView(title, lp(0, WRAP, 1f))
        head.addView(nextBtn)
        calBox.addView(head, lp(MATCH, WRAP).apply { topMargin = dp(12) })

        // Weekday names (Monday first)
        val names = LinearLayout(this)
        for (n in listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")) {
            val t = tv(n, 12f, cMuted)
            t.gravity = Gravity.CENTER
            names.addView(t, lp(0, WRAP, 1f))
        }
        calBox.addView(names, lp(MATCH, WRAP).apply { topMargin = dp(4); bottomMargin = dp(4) })

        // Day grid
        val total = calMonth.lengthOfMonth()
        var day = 1 - (calMonth.atDay(1).dayOfWeek.value - 1)
        while (day <= total) {
            val row = LinearLayout(this)
            for (col in 0 until 7) {
                val cell = FrameLayout(this)
                if (day in 1..total) {
                    val date = calMonth.atDay(day)
                    val t = tv(day.toString(), 14f, cInk)
                    t.gravity = Gravity.CENTER
                    if (date in lost) {
                        t.background = dot(cDanger)
                        t.setTextColor(Color.WHITE)
                        t.setTypeface(null, Typeface.BOLD)
                    } else if (date in days) {
                        t.background = dot(cPrimary)          // all finished: blue, unchanged
                        t.setTextColor(Color.WHITE)
                        t.setTypeface(null, Typeface.BOLD)
                    } else if (date in counted) {
                        t.background = dot(cGood)             // not finished: green, still counts
                        t.setTextColor(Color.WHITE)
                        t.setTypeface(null, Typeface.BOLD)
                    } else if (date == today) {
                        t.background = dot(Color.parseColor("#FEE2E2"))
                    } else if (date.isAfter(today)) {
                        t.setTextColor(Color.parseColor("#9CA3AF"))
                    }
                    cell.addView(t, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))
                    cell.setOnClickListener { onDayTapped(date) }
                }
                row.addView(cell, lp(0, dp(42), 1f))
                day++
            }
            calBox.addView(row)
        }

        val reset = bigButton("Reset progress")
        reset.background = round(cDanger, 14)
        reset.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reset all progress?")
                .setMessage("This clears your streak and calendar.")
                .setPositiveButton("Reset") { _, _ -> Prefs.resetDays(this); rebuildCalendar() }
                .setNegativeButton("Cancel", null)
                .show()
        }
        calBox.addView(reset, lp(MATCH, dp(46)).apply { topMargin = dp(12) })
        rebuildMoney()
    }

    private fun onDayTapped(date: java.time.LocalDate) {
        val today = java.time.LocalDate.now()
        if (date.isAfter(today)) {
            Toast.makeText(this, "You can't mark a future day", Toast.LENGTH_SHORT).show()
        } else if (date in Prefs.lostDays(this)) {
            Toast.makeText(this, "Already marked as lost", Toast.LENGTH_SHORT).show()
        } else {
            val short = date.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
            AlertDialog.Builder(this)
                .setTitle("Mark ${date.dayOfMonth} $short as a lost day?")
                .setMessage("This breaks your streak and can't be undone. Only \"Reset progress\" clears it.")
                .setPositiveButton("Mark as lost") { _, _ -> Prefs.markLost(this, date); rebuildCalendar() }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    // ---------- schedules ----------
    private fun saveSchedules() = Prefs.saveSchedules(this, schedules)

    private fun addSchedule() {
        val names = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        val checked = BooleanArray(7) { it in 1..5 }
        AlertDialog.Builder(this)
            .setTitle("Which days?")
            .setMultiChoiceItems(names, checked) { _, i, v -> checked[i] = v }
            .setPositiveButton("Next") { _, _ ->
                var mask = 0
                checked.forEachIndexed { i, b -> if (b) mask = mask or (1 shl i) }
                if (mask == 0) {
                    Toast.makeText(this, "Pick at least one day", Toast.LENGTH_SHORT).show()
                } else {
                    pickTime("Start time", 9, 0) { sh, sm ->
                        pickTime("End time", 17, 0) { eh, em ->
                            val s = sh * 60 + sm
                            val e = eh * 60 + em
                            if (s == e) {
                                Toast.makeText(this, "Start and end can't be the same", Toast.LENGTH_SHORT).show()
                            } else {
                                schedules.add(Schedule(System.currentTimeMillis(), mask, s, e))
                                saveSchedules()
                                schedAdapter.notifyDataSetChanged()
                                updateSchedEmpty()
                            }
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickTime(title: String, h: Int, m: Int, onPicked: (Int, Int) -> Unit) {
        val dialog = TimePickerDialog(this, { _, hh, mm -> onPicked(hh, mm) }, h, m, false)
        dialog.setTitle(title)
        dialog.show()
    }

    // ---------- adapters ----------
    private fun makeAppRow(): AppRow {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.gravity = Gravity.CENTER_VERTICAL
        root.background = round(Color.WHITE, 14)
        root.setPadding(dp(14), dp(10), dp(14), dp(10))
        val icon = ImageView(this)
        val name = tv("", 16f, cInk)
        val sw = Switch(this)
        sw.isClickable = false
        sw.isFocusable = false
        root.addView(icon, lp(dp(40), dp(40)))
        root.addView(name, lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
        root.addView(sw, lp(WRAP, WRAP))
        val h = AppRow(root, icon, name, sw)
        root.tag = h
        return h
    }

    private inner class AppAdapter : BaseAdapter() {
        override fun getCount() = shownApps.size
        override fun getItem(position: Int): Any = shownApps[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val h = (convertView?.tag as? AppRow) ?: makeAppRow()
            val a = shownApps[position]
            h.name.text = a.label
            h.sw.isChecked = a.pkg in blocked
            val icon = icons.getOrPut(a.pkg) {
                try { packageManager.getApplicationIcon(a.pkg) } catch (e: Exception) { null }
            }
            h.icon.setImageDrawable(icon)
            return h.root
        }
    }


    // ---------- custom keywords ----------
    private fun showKeywords() {
        val words = Prefs.customKeywords(this).sorted()
        val b = AlertDialog.Builder(this)
        if (words.isEmpty()) {
            b.setTitle("Your blocked keywords")
            b.setMessage("No keywords yet.\nAdd a word or site name. Any web address containing it will be blocked while \"Block adult content\" is on.")
        } else {
            b.setTitle("Tap a keyword to remove it")
            b.setItems(words.toTypedArray()) { _, i -> confirmRemove(words[i]) }
        }
        b.setPositiveButton("Add keyword") { _, _ -> addKeyword() }
        b.setNegativeButton("Close", null)
        b.show()
    }

    private fun addKeyword() {
        val input = EditText(this)
        input.hint = "e.g. badsite"
        input.isSingleLine = true
        input.setPadding(dp(24), dp(16), dp(24), dp(16))
        val dialog = AlertDialog.Builder(this)
            .setTitle("Add keyword")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val w = input.text.toString().trim().lowercase()
                if (w.length < 3) {
                    Toast.makeText(this, "Use at least 3 characters", Toast.LENGTH_SHORT).show()
                } else {
                    Prefs.addKeyword(this, w)
                    refresh()
                    showKeywords()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
    }

    private fun confirmRemove(word: String) {
        if (Prefs.isLocked(this)) {
            lockedToast()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Remove \"$word\"?")
            .setPositiveButton("Remove") { _, _ ->
                Prefs.removeKeyword(this, word)
                refresh()
                showKeywords()
            }
            .setNegativeButton("Cancel") { _, _ -> showKeywords() }
            .show()
    }

    private fun makeContentRow(): ContentRow {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.gravity = Gravity.CENTER_VERTICAL
        root.background = round(Color.WHITE, 14)
        root.setPadding(dp(16), dp(12), dp(14), dp(12))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val title = tv("", 16f, cInk, true)
        val sub = tv("", 13f, cMuted)
        col.addView(title)
        col.addView(sub)
        val sw = Switch(this)
        sw.isFocusable = false
        root.addView(col, lp(0, WRAP, 1f))
        root.addView(sw, lp(WRAP, WRAP))
        val h = ContentRow(root, title, sub, sw)
        root.tag = h
        return h
    }

    private inner class ContentAdapter : BaseAdapter() {
        override fun getCount() = ContentRules.all.size
        override fun getItem(position: Int): Any = ContentRules.all[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val h = (convertView?.tag as? ContentRow) ?: makeContentRow()
            val rule = ContentRules.all[position]
            h.title.text = rule.title
            h.sub.text = rule.desc
            h.sw.setOnCheckedChangeListener(null)
            h.sw.isChecked = rule.key in Prefs.enabledRules(this@MainActivity)
            h.sw.setOnCheckedChangeListener { _, on ->
                if (!on && Prefs.isLocked(this@MainActivity)) {
                    lockedToast()
                    handler.post { notifyDataSetChanged() }
                } else {
                    Prefs.setRule(this@MainActivity, rule.key, on)
                }
            }
            return h.root
        }
    }

    private fun makeSchedRow(): SchedRow {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.gravity = Gravity.CENTER_VERTICAL
        root.background = round(Color.WHITE, 14)
        root.setPadding(dp(16), dp(12), dp(10), dp(12))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val title = tv("", 16f, cInk, true)
        val sub = tv("", 13f, cMuted)
        col.addView(title)
        col.addView(sub)
        val sw = Switch(this)
        sw.isFocusable = false
        val del = tv("\u2715", 18f, cMuted)
        del.setPadding(dp(14), dp(6), dp(6), dp(6))
        root.addView(col, lp(0, WRAP, 1f))
        root.addView(sw, lp(WRAP, WRAP))
        root.addView(del, lp(WRAP, WRAP))
        val h = SchedRow(root, title, sub, sw, del)
        root.tag = h
        return h
    }

    private inner class SchedAdapter : BaseAdapter() {
        override fun notifyDataSetChanged() {
            super.notifyDataSetChanged()
            if (::schedRows.isInitialized) rebuildSchedRows()
        }
        override fun getCount() = schedules.size
        override fun getItem(position: Int): Any = schedules[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val h = (convertView?.tag as? SchedRow) ?: makeSchedRow()
            val s = schedules[position]
            h.title.text = s.daysLabel()
            h.sub.text = s.timeLabel()
            h.sw.setOnCheckedChangeListener(null)
            h.sw.isChecked = s.enabled
            h.sw.setOnCheckedChangeListener { _, on ->
                if (!on && scheduleLocked(s)) {
                    lockedToast()
                    handler.post { notifyDataSetChanged() }
                } else {
                    schedules[position] = s.copy(enabled = on)
                    saveSchedules()
                }
            }
            h.del.setOnClickListener {
                if (scheduleLocked(s)) {
                    lockedToast()
                } else {
                    schedules.removeAt(position)
                    saveSchedules()
                    notifyDataSetChanged()
                    updateSchedEmpty()
                }
            }
            return h.root
        }
    }
}
