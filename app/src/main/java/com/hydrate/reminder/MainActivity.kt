package com.hydrate.reminder

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

private class Watcher(private val onChange: () -> Unit) : TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    override fun afterTextChanged(s: Editable?) {
        onChange()
    }
}

/**
 * One screen, built in code (no layout files, no libraries).
 * The row of glasses is the hero: each glass you drink fills one in.
 */
class MainActivity : Activity() {

    // Palette: tide (page), deep (text and outlines), water (full glasses), action (buttons)
    private val tide = Color.parseColor("#EEF6FA")
    private val deep = Color.parseColor("#0B3C5D")
    private val water = Color.parseColor("#2B9BE3")
    private val action = Color.parseColor("#1678C2")
    private val soft = Color.parseColor("#DCEBF5")
    private val muted = Color.parseColor("#4F6573")
    private val rule = Color.parseColor("#D0E0E9")
    private val amber = Color.parseColor("#FFF1D6")
    private val danger = Color.parseColor("#B3261E")

    private lateinit var store: Store
    private var loading = false
    private var startMin = Hydration.DEFAULT_START
    private var endMin = Hydration.DEFAULT_END

    private lateinit var scroll: ScrollView
    private lateinit var warnPanel: LinearLayout
    private lateinit var hero: LinearLayout
    private lateinit var emptyHint: TextView
    private lateinit var tallyText: TextView
    private lateinit var amountText: TextView
    private lateinit var glassArea: LinearLayout
    private lateinit var nextText: TextView
    private lateinit var historyArea: LinearLayout

    private lateinit var ageInput: EditText
    private lateinit var heightInput: EditText
    private lateinit var weightInput: EditText
    private lateinit var glassInput: EditText
    private lateinit var goalText: TextView

    private lateinit var remindSwitch: Switch
    private lateinit var startBtn: Button
    private lateinit var endBtn: Button
    private lateinit var timesText: TextView

    private lateinit var errorText: TextView

    // ------------------------------------------------------------ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        startMin = store.startMin
        endMin = store.endMin
        setContentView(buildUi())
        loadSaved()
        Notifier.ensureChannel(this)
    }

    private val drinkLoggedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // The notification action updated SharedPreferences; redraw the live tally.
            refreshToday()
        }
    }

    @Suppress("UnspecifiedRegisterReceiverFlag")
    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(DrinkReceiver.ACTION_DRINK_LOGGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(drinkLoggedReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(drinkLoggedReceiver, filter)
        }
        Scheduler.scheduleNext(this) // keeps the reminder chain alive
        refreshToday()
    }

    override fun onPause() {
        unregisterReceiver(drinkLoggedReceiver)
        super.onPause()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshToday()
    }

    // ------------------------------------------------------------ screen

    private fun buildUi(): View {
        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.setBackgroundColor(tide)
        page.setPadding(dp(20), dp(8), dp(20), dp(32))

        val title = text("Hydration", 24f, deep)
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        page.addView(title, lp(WRAP, WRAP, 0, 12, 0, 16))

        // Only visible when notifications are blocked for this app
        warnPanel = LinearLayout(this)
        warnPanel.orientation = LinearLayout.VERTICAL
        warnPanel.setPadding(dp(16), dp(14), dp(16), dp(14))
        warnPanel.background = rounded(amber, 12)
        warnPanel.addView(text("Notifications are off for this app, so reminders can't appear.", 15f, deep))
        val warnBtn = button("Turn notifications on", false)
        warnBtn.setOnClickListener { openNotificationSettings() }
        warnPanel.addView(warnBtn, lp(WRAP, WRAP, 0, 10))
        page.addView(warnPanel, lp(MATCH, WRAP, 0, 0, 0, 16))

        // Today: the glasses
        hero = LinearLayout(this)
        hero.orientation = LinearLayout.VERTICAL
        hero.addView(text("Today", 14f, muted))
        tallyText = text("", 20f, muted)
        tallyText.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL))
        hero.addView(tallyText, lp(WRAP, WRAP, 0, 2))
        amountText = text("", 15f, muted)
        hero.addView(amountText)
        glassArea = LinearLayout(this)
        glassArea.orientation = LinearLayout.VERTICAL
        hero.addView(glassArea, lp(WRAP, WRAP, 0, 16))
        nextText = text("", 14f, muted)
        hero.addView(nextText, lp(WRAP, WRAP, 0, 4))
        val heroButtons = LinearLayout(this)
        heroButtons.orientation = LinearLayout.HORIZONTAL
        val drankBtn = button("I drank a glass", true)
        drankBtn.setOnClickListener { logGlass(1) }
        val undoBtn = button("Undo", false)
        undoBtn.setOnClickListener { logGlass(-1) }
        heroButtons.addView(drankBtn, weighted(2f, 0))
        heroButtons.addView(undoBtn, weighted(1f, 10))
        hero.addView(heroButtons, lp(MATCH, WRAP, 0, 14))
        page.addView(hero, lp(MATCH, WRAP))

        page.addView(divider(), lp(MATCH, dp(1), 0, 22, 0, 18))
        page.addView(sectionTitle("Recent days"))
        historyArea = LinearLayout(this)
        historyArea.orientation = LinearLayout.VERTICAL
        page.addView(historyArea, lp(MATCH, WRAP, 0, 8))

        emptyHint = text(
            "Tell me a little about you. I'll work out how much to drink each day and remind you glass by glass.",
            16f, muted
        )
        page.addView(emptyHint, lp(MATCH, WRAP, 0, 0, 0, 4))

        // About you
        page.addView(divider(), lp(MATCH, dp(1), 0, 24, 0, 20))
        page.addView(sectionTitle("About you"))
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        ageInput = input("years", false)
        heightInput = input("cm", true)
        weightInput = input("kg", true)
        row.addView(field("Age", ageInput), weighted(1f, 0))
        row.addView(field("Height", heightInput), weighted(1f, 12))
        row.addView(field("Weight", weightInput), weighted(1f, 12))
        page.addView(row, lp(MATCH, WRAP, 0, 8))
        glassInput = input("ml", false)
        page.addView(field("Glass size (ml)", glassInput), lp(dp(150), WRAP, 0, 12))
        goalText = text("", 17f, deep)
        goalText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        page.addView(goalText, lp(MATCH, WRAP, 0, 16))

        // Reminders
        page.addView(divider(), lp(MATCH, dp(1), 0, 24, 0, 20))
        page.addView(sectionTitle("Reminders"))
        remindSwitch = Switch(this)
        remindSwitch.text = "Remind me to drink water"
        remindSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        remindSwitch.setTextColor(deep)
        remindSwitch.setOnCheckedChangeListener { _, checked -> onSwitch(checked) }
        page.addView(remindSwitch, lp(MATCH, WRAP, 0, 8))
        val timeRow = LinearLayout(this)
        timeRow.orientation = LinearLayout.HORIZONTAL
        startBtn = button("", false)
        endBtn = button("", false)
        startBtn.setOnClickListener { pickTime(true) }
        endBtn.setOnClickListener { pickTime(false) }
        timeRow.addView(field("From", startBtn), weighted(1f, 0))
        timeRow.addView(field("To", endBtn), weighted(1f, 12))
        page.addView(timeRow, lp(MATCH, WRAP, 0, 12))
        timesText = text("", 14f, muted)
        page.addView(timesText, lp(MATCH, WRAP, 0, 12))
        val testBtn = button("Send a test notification", false)
        testBtn.setOnClickListener { sendTest() }
        page.addView(testBtn, lp(WRAP, WRAP, 0, 12))

        // Save
        errorText = text("", 15f, danger)
        errorText.visibility = View.GONE
        page.addView(errorText, lp(MATCH, WRAP, 0, 24))
        val saveBtn = button("Save and start reminders", true)
        saveBtn.setOnClickListener { saveAll() }
        page.addView(saveBtn, lp(MATCH, WRAP, 0, 12))
        page.addView(
            text(
                "An estimate for healthy people. Needs change with heat, exercise, pregnancy and some " +
                    "health conditions. If a doctor has told you to limit fluids, follow that advice.",
                12f, muted
            ),
            lp(MATCH, WRAP, 0, 20)
        )
        val battery = text("Reminders late or missing? Check battery settings", 14f, action)
        battery.setPadding(0, dp(10), 0, dp(10))
        battery.setOnClickListener { openBatterySettings() }
        page.addView(battery, lp(WRAP, WRAP, 0, 8))
        page.addView(
            text(
                "For Xiaomi/Redmi: enable Autostart for this app and set Battery saver to No restrictions. " +
                    "Android stops scheduled reminders after a force-stop; open the app again to resume them.",
                12f, muted
            ),
            lp(MATCH, WRAP, 0, 0, 0, 12)
        )

        scroll = ScrollView(this)
        scroll.setBackgroundColor(tide)
        scroll.isFillViewport = true
        scroll.addView(page, ViewGroup.LayoutParams(MATCH, WRAP))
        return scroll
    }

    private fun loadSaved() {
        loading = true
        if (store.hasProfile) {
            ageInput.setText(store.age.toString())
            heightInput.setText(plain(store.heightCm))
            weightInput.setText(plain(store.weightKg))
        }
        glassInput.setText(store.glassMl.toString())
        remindSwitch.isChecked = store.remindersOn
        loading = false
        updateTimeButtons()
        refreshPreview()
        refreshToday()
    }

    private fun plain(v: Float): String =
        if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString()

    // ------------------------------------------------------------ refresh

    /** The top part: today's glasses, built from what is saved. */
    private fun refreshToday() {
        warnPanel.visibility = if (notificationsBlocked()) View.VISIBLE else View.GONE
        refreshHistory()

        val plan = store.plan()
        if (plan == null) {
            hero.visibility = View.GONE
            emptyHint.visibility = View.VISIBLE
            return
        }
        hero.visibility = View.VISIBLE
        emptyHint.visibility = View.GONE

        val drank = store.drankToday()
        tallyText.text = tally(drank, plan.glasses)
        amountText.text = "${volumeLabel(store.drankMlToday())} of ${plan.goalMl} ml"
        rebuildGlasses(plan.glasses, drank)

        val next = Scheduler.nextTrigger(this)
        nextText.text = when {
            drank >= plan.glasses -> "Goal reached for today \uD83C\uDF89"
            !store.remindersOn -> "Reminders are off"
            next != null -> "Next reminder: " + whenLabel(next.at)
            else -> ""
        }
    }

    private fun volumeLabel(ml: Int): String = if (ml >= 1000) {
        String.format(Locale.getDefault(), "%.2f L (%d ml)", ml / 1000.0, ml)
    } else {
        "$ml ml"
    }

    private fun refreshHistory() {
        historyArea.removeAllViews()
        val entries = store.recentIntake(14)
        if (entries.isEmpty()) {
            historyArea.addView(text("Your daily totals will appear here as you log drinks.", 14f, muted))
            return
        }
        val dateFormat = java.text.SimpleDateFormat("EEE, d MMM", Locale.getDefault())
        for (entry in entries) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = android.view.Gravity.CENTER_VERTICAL
            val parts = entry.date.split("-")
            val date = Calendar.getInstance()
            date.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
            val dateText = text(dateFormat.format(date.time), 14f, muted)
            val amount = text(volumeLabel(entry.ml), 14f, deep)
            amount.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            row.addView(dateText, LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(amount, lp(WRAP, WRAP))
            historyArea.addView(row, lp(MATCH, WRAP, 0, 5, 0, 5))
        }
    }

    /** The "About you" preview: recalculated while you type, nothing is saved yet. */
    private fun refreshPreview() {
        if (problem() != null) {
            goalText.text = "Add your age, height and weight to see your daily goal."
            timesText.text = ""
            return
        }
        val plan = currentPlan()
        goalText.text = "Daily goal: ${plan.goalMl} ml, about ${plan.glasses} glasses of ${plan.glassMl} ml"
        timesText.text = "Reminders at " + plan.times.joinToString(", ") { Hydration.timeLabel(this, it) }
    }

    private fun updateTimeButtons() {
        startBtn.text = Hydration.timeLabel(this, startMin)
        endBtn.text = Hydration.timeLabel(this, endMin)
    }

    private fun tally(done: Int, total: Int): CharSequence {
        val big = done.toString()
        val unit = if (total == 1) "glass" else "glasses"
        val sb = SpannableStringBuilder(big + " / " + total + " " + unit)
        sb.setSpan(RelativeSizeSpan(3.2f), 0, big.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(deep), 0, big.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        return sb
    }

    private fun rebuildGlasses(total: Int, filled: Int) {
        glassArea.removeAllViews()
        val rows = (total + 5) / 6
        val cols = (total + rows - 1) / rows
        var index = 0
        for (r in 0 until rows) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (c in 0 until cols) {
                if (index >= total) break
                row.addView(glassView(index < filled), lp(dp(30), dp(44), 0, 0, 10, 0))
                index++
            }
            glassArea.addView(row, lp(WRAP, WRAP, 0, 0, 0, 10))
        }
    }

    private fun glassView(filled: Boolean): View {
        val edge = dp(2)
        val bottom = dp(12).toFloat()
        val top = dp(3).toFloat()
        val cell = FrameLayout(this)
        val outline = GradientDrawable()
        outline.setColor(Color.WHITE)
        outline.setStroke(edge, deep)
        outline.setCornerRadii(floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom))
        cell.background = outline
        if (filled) {
            val fill = View(this)
            val g = GradientDrawable()
            g.setColor(water)
            val inner = bottom - edge
            g.setCornerRadii(floatArrayOf(0f, 0f, 0f, 0f, inner, inner, inner, inner))
            fill.background = g
            val p = FrameLayout.LayoutParams(MATCH, MATCH)
            p.setMargins(edge, dp(14), edge, edge)
            cell.addView(fill, p)
        }
        return cell
    }

    private fun whenLabel(at: Long): String {
        val now = Calendar.getInstance()
        val t = Calendar.getInstance()
        t.timeInMillis = at
        val time = DateFormat.getTimeFormat(this).format(Date(at))
        return if (t.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)) time else "tomorrow $time"
    }

    // ------------------------------------------------------------ actions

    private fun logGlass(delta: Int) {
        store.addGlasses(delta)
        Scheduler.scheduleNext(this)
        Notifier.dismiss(this)
        refreshToday()
    }

    private fun onSwitch(checked: Boolean) {
        if (loading) return
        store.remindersOn = checked
        if (checked) askNotificationPermission()
        Scheduler.scheduleNext(this)
        refreshToday()
    }

    private fun pickTime(isStart: Boolean) {
        val current = if (isStart) startMin else endMin
        val listener = TimePickerDialog.OnTimeSetListener { _, hour, minute ->
            val value = hour * 60 + minute
            if (isStart) startMin = value else endMin = value
            updateTimeButtons()
            refreshPreview()
        }
        TimePickerDialog(this, listener, current / 60, current % 60, DateFormat.is24HourFormat(this)).show()
    }

    private fun saveAll() {
        val msg = problem()
        if (msg != null) {
            errorText.text = msg
            errorText.visibility = View.VISIBLE
            return
        }
        errorText.visibility = View.GONE

        store.age = num(ageInput)!!.toInt()
        store.heightCm = num(heightInput)!!.toFloat()
        store.weightKg = num(weightInput)!!.toFloat()
        store.glassMl = num(glassInput)!!.toInt()
        store.startMin = startMin
        store.endMin = endMin
        store.remindersOn = remindSwitch.isChecked

        if (remindSwitch.isChecked) askNotificationPermission()
        Scheduler.scheduleNext(this)
        refreshToday()

        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(window.decorView.windowToken, 0)
        scroll.post { scroll.smoothScrollTo(0, 0) }
        val saved = if (remindSwitch.isChecked) "Saved. Reminders are on." else "Saved. Reminders are off."
        Toast.makeText(this, saved, Toast.LENGTH_SHORT).show()
    }

    private fun sendTest() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotificationPermission()
            Toast.makeText(this, "Allow notifications, then tap this button again.", Toast.LENGTH_LONG).show()
            return
        }
        val plan = store.plan()
        Notifier.showReminder(this, 0, plan?.glasses ?: 8, store.glassMl)
        refreshToday()
    }

    // ------------------------------------------------------------ input checks

    private fun num(e: EditText): Double? =
        e.text.toString().trim().replace(',', '.').toDoubleOrNull()

    /** A message for the person when something is off, or null when everything is fine. */
    private fun problem(): String? {
        val age = num(ageInput)
        val h = num(heightInput)
        val w = num(weightInput)
        val g = num(glassInput)
        if (age == null || h == null || w == null || g == null) {
            return "Fill in age, height, weight and glass size."
        }
        if (age < 4 || age > 110) return "Age must be between 4 and 110 years."
        if (h < 90 || h > 230) return "Height must be between 90 and 230 cm."
        if (w < 15 || w > 250) return "Weight must be between 15 and 250 kg."
        if (g < 100 || g > 1000) return "Glass size must be between 100 and 1000 ml."
        if (endMin - startMin < 60) return "Set the end time at least one hour after the start time."
        val plan = Hydration.plan(Hydration.dailyGoalMl(age.toInt(), h, w), g.toInt(), startMin, endMin)
        if (plan.glasses > 1 && (endMin - startMin).toDouble() / (plan.glasses - 1) < 10.0) {
            return "That is too many glasses for this time window. Use a bigger glass or a longer window."
        }
        return null
    }

    /** Only call when problem() is null. */
    private fun currentPlan(): Plan {
        val age = num(ageInput)!!.toInt()
        val h = num(heightInput)!!
        val w = num(weightInput)!!
        val g = num(glassInput)!!.toInt()
        return Hydration.plan(Hydration.dailyGoalMl(age, h, w), g, startMin, endMin)
    }

    // ------------------------------------------------------------ permissions and settings

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun notificationsBlocked(): Boolean {
        if (Build.VERSION.SDK_INT >= 24) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            return !nm.areNotificationsEnabled()
        }
        return false
    }

    private fun openNotificationSettings() {
        val i = Intent()
        if (Build.VERSION.SDK_INT >= 26) {
            i.action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
            i.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            i.action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            i.data = Uri.parse("package:$packageName")
        }
        try {
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "Open Settings, find this app and allow notifications.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openBatterySettings() {
        val i = Intent()
        if (Build.VERSION.SDK_INT >= 23) {
            i.action = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
        } else {
            i.action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            i.data = Uri.parse("package:$packageName")
        }
        try {
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "Open Settings > Battery and let this app run in the background.", Toast.LENGTH_LONG).show()
        }
    }

    // ------------------------------------------------------------ view helpers

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    /** Layout params: w/h in pixels (or MATCH/WRAP), margins in dp. */
    private fun lp(w: Int, h: Int, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h)
        p.setMargins(dp(l), dp(t), dp(r), dp(b))
        return p
    }

    private fun weighted(weight: Float, leftDp: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(0, WRAP, weight)
        p.setMargins(dp(leftDp), 0, 0, 0)
        return p
    }

    private fun text(s: String, sp: Float, color: Int): TextView {
        val t = TextView(this)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        return t
    }

    private fun sectionTitle(s: String): TextView {
        val t = text(s, 18f, deep)
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        return t
    }

    private fun divider(): View {
        val v = View(this)
        v.setBackgroundColor(rule)
        return v
    }

    private fun rounded(color: Int, radiusDp: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.setCornerRadius(dp(radiusDp).toFloat())
        return g
    }

    private fun input(hint: String, decimal: Boolean): EditText {
        val e = EditText(this)
        e.hint = hint
        e.inputType = if (decimal) {
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        } else {
            InputType.TYPE_CLASS_NUMBER
        }
        e.setSingleLine(true)
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        e.setTextColor(deep)
        e.setHintTextColor(Color.parseColor("#7F97A6"))
        e.addTextChangedListener(Watcher { refreshPreview() })
        return e
    }

    private fun field(title: String, v: View): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.addView(text(title, 13f, muted))
        c.addView(v, lp(MATCH, WRAP, 0, 2))
        return c
    }

    private fun button(label: String, primary: Boolean): Button {
        val b = Button(this)
        b.text = label
        b.setAllCaps(false)
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        b.setTextColor(if (primary) Color.WHITE else deep)
        b.backgroundTintList = ColorStateList.valueOf(if (primary) action else soft)
        return b
    }
}
