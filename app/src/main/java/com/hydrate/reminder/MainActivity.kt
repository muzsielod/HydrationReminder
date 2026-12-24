package com.hydrate.reminder

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var root: LinearLayout
    private lateinit var content: FrameLayout
    private lateinit var title: TextView
    private lateinit var age: EditText
    private lateinit var height: EditText
    private lateinit var weight: EditText
    private lateinit var glass: EditText
    private lateinit var reminders: Switch
    private lateinit var fromButton: Button
    private lateinit var toButton: Button
    private lateinit var feedback: TextView
    private var startMin = Hydration.DEFAULT_START
    private var endMin = Hydration.DEFAULT_END
    private var tab = 0
    private var period = 0
    private var receiverRegistered = false
    private var dark = false
    private var bg = 0
    private var panel = 0
    private var fg = 0
    private var muted = 0
    private var accent = 0
    private var soft = 0
    private var dividerColor = 0
    private var green = Color.rgb(22,163,74)
    private var orange = Color.rgb(217,119,6)

    private val drinkReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (tab in 0..2) showTab(tab)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        startMin = store.startMin
        endMin = store.endMin
        palette()
        Notifier.ensureChannel(this)
        shell()
        showTab(tab)
    }

    override fun onResume() {
        super.onResume()
        if (!receiverRegistered) {
            val f = IntentFilter(DrinkReceiver.ACTION_DRINK_LOGGED)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(drinkReceiver, f, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(drinkReceiver, f)
            receiverRegistered = true
        }
        Scheduler.scheduleNext(this)
    }

    override fun onPause() {
        if (receiverRegistered) { unregisterReceiver(drinkReceiver); receiverRegistered = false }
        super.onPause()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        try {
            val uri = data.data!!
            if (requestCode == 701) {
                contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(store.exportBackup()) }
                toast("Backup saved.")
            } else if (requestCode == 702) {
                val json = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("Unable to read file")
                val count = store.restoreBackup(json)
                startMin = store.startMin; endMin = store.endMin
                palette(); toast("Backup restored. " + count + " new intake records added."); recreate()
            }
        } catch (e: Exception) { toast("Backup error: " + (e.message ?: "Unknown error")) }
    }

    private fun palette() {
        dark = store.darkMode
        bg = if (dark) Color.rgb(15,23,32) else Color.rgb(239,247,251)
        panel = if (dark) Color.rgb(27,39,51) else Color.WHITE
        fg = if (dark) Color.rgb(235,243,249) else Color.rgb(11,60,93)
        muted = if (dark) Color.rgb(169,187,201) else Color.rgb(79,101,115)
        accent = if (dark) Color.rgb(74,169,235) else Color.rgb(22,120,194)
        soft = if (dark) Color.rgb(44,63,79) else Color.rgb(220,235,245)
        dividerColor = if (dark) Color.rgb(55,74,90) else Color.rgb(208,224,233)
        window.statusBarColor = if (dark) Color.rgb(10,17,25) else Color.rgb(11,60,93)
        window.navigationBarColor = window.statusBarColor
        if (Build.VERSION.SDK_INT >= 23) window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    }

    private fun shell() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        title = label("Hydration",24f,fg).apply { setTypeface(null,Typeface.BOLD) }
        root.addView(title,lp(MATCH,WRAP,20,14,20,10))
        content = FrameLayout(this)
        root.addView(content,LinearLayout.LayoutParams(MATCH,0,1f))
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(panel) }
        listOf("Home","History","Statistics","Settings").forEachIndexed { i,s ->
            nav.addView(TextView(this).apply {
                text=s; gravity=Gravity.CENTER; textSize=12f; setPadding(dp(2),dp(15),dp(2),dp(15))
                setOnClickListener { showTab(i) }; tag=i
            },LinearLayout.LayoutParams(0,WRAP,1f))
        }
        root.addView(nav,lp(MATCH,WRAP))
        setContentView(root)
        updateNav()
    }

    private fun updateNav() {
        if (!::root.isInitialized || root.childCount < 3) return
        val nav = root.getChildAt(2) as LinearLayout
        for (i in 0 until nav.childCount) {
            val v = nav.getChildAt(i) as TextView
            v.setTextColor(if(i==tab)accent else muted)
            v.setTypeface(null,if(i==tab)Typeface.BOLD else Typeface.NORMAL)
            v.setBackgroundColor(if(i==tab)soft else panel)
        }
    }

    private fun showTab(i:Int) {
        tab=i
        title.text=listOf("Hydration","History","Statistics","Settings")[i]
        content.removeAllViews()
        val scroll=ScrollView(this).apply { isFillViewport=true; setBackgroundColor(bg) }
        val c=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(20),dp(8),dp(20),dp(24)); setBackgroundColor(bg) }
        scroll.addView(c,ViewGroup.LayoutParams(MATCH,WRAP))
        when(i){0->home(c);1->history(c);2->statistics(c);else->settings(c)}
        content.addView(scroll,FrameLayout.LayoutParams(MATCH,MATCH))
        updateNav()
    }

    private fun home(c:LinearLayout) {
        if (notificationsBlocked()) {
            val warn=card(); warn.addView(label("Notifications are disabled. Reminders cannot appear.",15f,fg))
            warn.addView(button("Enable notifications",false){notificationSettings()})
            c.addView(warn,lp(MATCH,WRAP,0,0,0,14))
        }
        val plan=store.plan()
        if(plan==null) {
            val welcome=card();welcome.addView(label("Welcome to Hydration Reminder",20f,fg))
            welcome.addView(label("Set your age, height and weight in Settings to calculate your daily target.",15f,muted))
            welcome.addView(button("Open Settings",true){showTab(3)})
            c.addView(welcome);return
        }
        val done=store.drankToday();val ml=store.drankMlToday()
        val box=card()
        box.addView(label("TODAY'S PROGRESS",13f,muted))
        box.addView(label(done.toString()+" / "+plan.glasses+" glasses",30f,fg).apply{setTypeface(null,Typeface.BOLD)},lp(MATCH,WRAP,0,6))
        box.addView(label(ml.toString()+" ml consumed · "+plan.goalMl+" ml daily goal",15f,muted))
        val track=FrameLayout(this).apply{background=round(soft,10)}
        val ratio=(ml.toFloat()/plan.goalMl).coerceIn(0f,1f)
        track.addView(View(this).apply{background=round(accent,10)},FrameLayout.LayoutParams((resources.displayMetrics.widthPixels*.78f*ratio).toInt().coerceAtLeast(dp(2)),dp(10)))
        box.addView(track,lp(MATCH,dp(10),0,15,0,10))
        val glasses=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
        repeat(plan.glasses.coerceAtMost(12)){n->glasses.addView(label(if(n<done)"●" else "○",22f,if(n<done)accent else muted),LinearLayout.LayoutParams(0,WRAP,1f))}
        box.addView(glasses)
        box.addView(label(if(done>=plan.glasses)"Daily goal reached. Well done!" else if(!store.remindersOn)"Reminders are off." else "Keep going, one glass at a time.",14f,muted),lp(MATCH,WRAP,0,8))
        val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        actions.addView(button("I drank a glass",true){store.addDrink(store.glassMl);Scheduler.scheduleNext(this@MainActivity);Notifier.dismiss(this@MainActivity);showTab(0)},LinearLayout.LayoutParams(0,WRAP,2f))
        actions.addView(button("Undo",false){store.addGlasses(-1);showTab(0)},LinearLayout.LayoutParams(0,WRAP,1f).apply{leftMargin=dp(8)})
        box.addView(actions,lp(MATCH,WRAP,0,12))
        c.addView(box,lp(MATCH,WRAP,0,0,0,16))
        c.addView(section("Recent intake"))
        store.recentIntake(7).forEach { d -> c.addView(pair(d.date,d.ml.toString()+" ml")) }
    }

    private fun history(c:LinearLayout) {
        val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        actions.addView(button("Back up",true){backup()},LinearLayout.LayoutParams(0,WRAP,1f))
        actions.addView(button("Restore",false){restore()},LinearLayout.LayoutParams(0,WRAP,1f).apply{leftMargin=dp(8)})
        c.addView(actions,lp(MATCH,WRAP,0,0,0,12))
        c.addView(label("Backups can be saved on this phone or in Google Drive using the Android file picker.",13f,muted),lp(MATCH,WRAP,0,0,0,16))
        val events=store.intakeEvents()
        if(events.isEmpty()) { val empty=card();empty.addView(label("No history yet",18f,fg));empty.addView(label("Your drinks will appear here as you log them.",14f,muted));c.addView(empty) }
        var previous=""
        events.forEach { e ->
            val day=SimpleDateFormat("EEEE, d MMMM yyyy",Locale.getDefault()).format(Date(e.at))
            if(day!=previous){previous=day;c.addView(section(day))}
            val box=card()
            box.addView(pair(SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(e.at)),"+"+e.ml+" ml"))
            box.addView(label(when(e.source){"notification"->"From reminder";"legacy"->"Previous history";else->"Manual entry"},12f,muted))
            c.addView(box,lp(MATCH,WRAP,0,4,0,4))
        }
        c.addView(section("Reminder responses"),lp(MATCH,WRAP,0,18))
        val records=store.reminderEvents()
        if(records.isEmpty())c.addView(label("No delivered reminders recorded yet.",14f,muted))
        records.take(40).forEach { e ->
            val time=SimpleDateFormat("d MMM, HH:mm",Locale.getDefault()).format(Date(e.deliveredAt))
            c.addView(pair(time,if(e.respondedAt!=null)"Drank" else "No response",if(e.respondedAt!=null)green else orange))
        }
    }

    private fun statistics(c:LinearLayout) {
        val summary=card();summary.addView(label("AVERAGE DAILY CONSUMPTION",13f,muted))
        listOf(7,30,365).forEachIndexed { i,days ->
            summary.addView(pair(listOf("Last week","Last month","Last year")[i],store.averageForLastDays(days).toString()+" ml/day"))
        }
        c.addView(summary,lp(MATCH,WRAP,0,0,0,14))
        c.addView(section("Consumption trend"))
        val choices=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        listOf("Week","Month","Year").forEachIndexed{i,s->choices.addView(button(s,i==period){period=i;showTab(2)},LinearLayout.LayoutParams(0,WRAP,1f).apply{if(i>0)leftMargin=dp(4)})}
        c.addView(choices,lp(MATCH,WRAP,0,4,0,8))
        val values:List<Int>;val xLabels:List<String>
        when(period){
            0->{val d=store.dailyTotals(7);values=d.map{it.ml};xLabels=d.map{it.date.takeLast(2)}}
            1->{val d=store.dailyTotals(28).chunked(7);values=d.map{g->g.sumOf{it.ml}/max(1,g.size)};xLabels=listOf("W1","W2","W3","W4")}
            else->{values=monthlyTotals();xLabels=listOf("Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec")}
        }
        c.addView(BarChart(this,values,xLabels,muted,accent,dividerColor,bg),lp(MATCH,dp(225),0,0,0,16))
        val records=store.reminderEvents();val answered=records.count{it.respondedAt!=null};val missed=records.size-answered
        val rate=if(records.isEmpty())0 else answered*100/records.size
        val response=card();response.addView(label("REMINDER RESPONSE",13f,muted))
        response.addView(label(if(records.isEmpty())"No reminder data yet" else rate.toString()+"% response rate",26f,fg).apply{setTypeface(null,Typeface.BOLD)},lp(MATCH,WRAP,0,6))
        response.addView(label(answered.toString()+" responses · "+missed.toString()+" without response · "+records.size+" delivered",14f,muted))
        val bar=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;background=round(dividerColor,8)}
        if(records.isNotEmpty()){
            bar.addView(View(this).apply{setBackgroundColor(green)},LinearLayout.LayoutParams(0,dp(12),answered.toFloat()))
            if(missed>0)bar.addView(View(this).apply{setBackgroundColor(orange)},LinearLayout.LayoutParams(0,dp(12),missed.toFloat()))
        }
        response.addView(bar,lp(MATCH,dp(12),0,14))
        response.addView(label("A response is recorded only when the notification's “I drank it” action is pressed. Manual entries are kept separate.",12f,muted),lp(MATCH,WRAP,0,10))
        c.addView(response)
    }

    private fun monthlyTotals():List<Int> {
        val now=Calendar.getInstance()
        return (11 downTo 0).map { offset ->
            val target=Calendar.getInstance().apply{timeInMillis=now.timeInMillis;add(Calendar.MONTH,-offset)}
            store.intakeEvents().filter { e ->
                val d=Calendar.getInstance().apply{timeInMillis=e.at}
                d.get(Calendar.YEAR)==target.get(Calendar.YEAR)&&d.get(Calendar.MONTH)==target.get(Calendar.MONTH)
            }.sumOf{it.ml}
        }
    }

    private fun settings(c:LinearLayout) {
        c.addView(section("Appearance"))
        c.addView(Switch(this).apply{text="Dark mode";setTextColor(fg);isChecked=store.darkMode;setOnCheckedChangeListener{_,v->store.darkMode=v;recreate()}},lp(MATCH,WRAP,0,4,0,16))
        c.addView(section("Personal details"))
        val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        age=input("years",false);height=input("cm",true);weight=input("kg",true)
        if(store.hasProfile){age.setText(store.age.toString());height.setText(plain(store.heightCm));weight.setText(plain(store.weightKg))}
        row.addView(field("Age",age),LinearLayout.LayoutParams(0,WRAP,1f))
        row.addView(field("Height",height),LinearLayout.LayoutParams(0,WRAP,1f).apply{leftMargin=dp(8)})
        row.addView(field("Weight",weight),LinearLayout.LayoutParams(0,WRAP,1f).apply{leftMargin=dp(8)})
        c.addView(row,lp(MATCH,WRAP,0,8))
        glass=input("ml",false).apply{setText(store.glassMl.toString())}
        c.addView(field("Glass size (ml)",glass),lp(dp(160),WRAP,0,10))
        feedback=label("",15f,accent);c.addView(feedback,lp(MATCH,WRAP,0,8))
        c.addView(divider(),lp(MATCH,dp(1),0,18,0,16))
        c.addView(section("Reminders"))
        reminders=Switch(this).apply{text="Remind me to drink water";setTextColor(fg);isChecked=store.remindersOn}
        c.addView(reminders,lp(MATCH,WRAP,0,4))
        val timeRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        fromButton=button(Hydration.timeLabel(this,startMin),false){pickTime(true)}
        toButton=button(Hydration.timeLabel(this,endMin),false){pickTime(false)}
        timeRow.addView(field("From",fromButton),LinearLayout.LayoutParams(0,WRAP,1f))
        timeRow.addView(field("To",toButton),LinearLayout.LayoutParams(0,WRAP,1f).apply{leftMargin=dp(8)})
        c.addView(timeRow,lp(MATCH,WRAP,0,10))
        c.addView(button("Send a test notification",false){
            val id=store.recordReminder("test-"+System.currentTimeMillis())
            Notifier.showReminder(this,0,1,store.glassMl,id)
        },lp(MATCH,WRAP,0,12))
        c.addView(button("Save settings",true){saveSettings()},lp(MATCH,WRAP,0,8,0,18))
        c.addView(divider(),lp(MATCH,dp(1),0,6,0,14))
        c.addView(section("Device settings"))
        c.addView(button("Notification permissions",false){notificationSettings()},lp(MATCH,WRAP,0,8))
        c.addView(button("Battery optimization",false){batterySettings()},lp(MATCH,WRAP,0,8))
        c.addView(label("Hydration estimates are informational, not medical advice. Follow clinician-directed fluid limits.",12f,muted),lp(MATCH,WRAP,0,18))
        updatePreview()
    }

    private fun updatePreview() {
        if(!::feedback.isInitialized)return
        val a=age.text.toString().toIntOrNull()?:return
        val h=number(height)?:return;val w=number(weight)?:return;val g=glass.text.toString().toIntOrNull()?:return
        if(a<=0||h<=0||w<=0||g<=0)return
        val target=Hydration.dailyGoalMl(a,h,w)
        feedback.text="Estimated daily target: "+target+" ml (about "+((target+g-1)/g)+" glasses)"
    }

    private fun saveSettings() {
        val a=age.text.toString().toIntOrNull();val h=number(height);val w=number(weight);val g=glass.text.toString().toIntOrNull()
        val issue=when{
            a==null||h==null||w==null||g==null->"Enter age, height, weight and glass size."
            a !in 4..110->"Age must be between 4 and 110."
            h !in 90.0..230.0->"Height must be between 90 and 230 cm."
            w !in 15.0..250.0->"Weight must be between 15 and 250 kg."
            g !in 100..1000->"Glass size must be between 100 and 1000 ml."
            endMin-startMin<60->"The reminder window must be at least one hour."
            else->null
        }
        if(issue!=null){feedback.text=issue;return}
        store.age=a!!;store.heightCm=h!!.toFloat();store.weightKg=w!!.toFloat();store.glassMl=g!!
        store.startMin=startMin;store.endMin=endMin;store.remindersOn=reminders.isChecked
        if(store.remindersOn)askPermission()
        Scheduler.scheduleNext(this);toast("Settings saved.");showTab(3)
    }

    private fun pickTime(isStart:Boolean) {
        val current=if(isStart)startMin else endMin
        TimePickerDialog(this,{_,hour,minute->
            if(isStart)startMin=hour*60+minute else endMin=hour*60+minute
            fromButton.text=Hydration.timeLabel(this,startMin);toButton.text=Hydration.timeLabel(this,endMin)
        },current/60,current%60,DateFormat.is24HourFormat(this)).show()
    }

    private fun backup() {
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE);type="application/json";putExtra(Intent.EXTRA_TITLE,"HydrationReminder-backup.json")
        },701)
    }
    private fun restore() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE);type="application/json";addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        },702)
    }

    private fun card()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(16),dp(16),dp(16));background=round(panel,16)}
    private fun section(s:String)=label(s,18f,fg).apply{setTypeface(null,Typeface.BOLD);setPadding(0,dp(8),0,dp(4))}
    private fun pair(left:String,right:String,color:Int=fg)=LinearLayout(this).apply{
        orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
        addView(label(left,14f,muted),LinearLayout.LayoutParams(0,WRAP,1f))
        addView(label(right,14f,color).apply{setTypeface(null,Typeface.BOLD)})
    }.also { it.setPadding(0,dp(6),0,dp(6)) }
    private fun divider()=View(this).apply{setBackgroundColor(dividerColor)}
    private fun round(color:Int,radius:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(radius).toFloat()}
    private fun label(s:String,size:Float,color:Int)=TextView(this).apply{text=s;setTextSize(TypedValue.COMPLEX_UNIT_SP,size);setTextColor(color)}
    private fun button(s:String,primary:Boolean,action:()->Unit)=Button(this).apply{
        text=s;isAllCaps=false;textSize=14f;setTextColor(if(primary)Color.WHITE else fg)
        backgroundTintList=android.content.res.ColorStateList.valueOf(if(primary)accent else soft);setOnClickListener{action()}
    }
    private fun input(hintText:String,decimal:Boolean)=EditText(this).apply{
        hint=hintText;inputType=if(decimal)InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_NUMBER
        setSingleLine(true);setTextColor(fg);setHintTextColor(muted);setTextSize(17f)
    }
    private fun field(s:String,v:View)=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;addView(label(s,13f,muted));addView(v,lp(MATCH,WRAP,0,2))}
    private fun lp(w:Int,h:Int,l:Int=0,t:Int=0,r:Int=0,b:Int=0)=LinearLayout.LayoutParams(w,h).apply{setMargins(dp(l),dp(t),dp(r),dp(b))}
    private fun dp(v:Int)=(v*resources.displayMetrics.density+0.5f).toInt()
    private fun plain(v:Float)=if(v==v.toInt().toFloat())v.toInt().toString() else v.toString()
    private fun number(v:EditText)=v.text.toString().trim().replace(',','.').toDoubleOrNull()
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private fun notificationsBlocked():Boolean=if(Build.VERSION.SDK_INT>=24)!(getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).areNotificationsEnabled() else false
    private fun askPermission(){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),1)}
    private fun notificationSettings(){
        val i=Intent().apply{if(Build.VERSION.SDK_INT>=26){action=Settings.ACTION_APP_NOTIFICATION_SETTINGS;putExtra(Settings.EXTRA_APP_PACKAGE,packageName)}else{action=Settings.ACTION_APPLICATION_DETAILS_SETTINGS;data=Uri.parse("package:"+packageName)}}
        try{startActivity(i)}catch(_:Exception){toast("Enable notifications for this app in Android Settings.")}
    }
    private fun batterySettings(){
        val i=Intent(if(Build.VERSION.SDK_INT>=23)Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS else Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        if(Build.VERSION.SDK_INT<23)i.data=Uri.parse("package:"+packageName)
        try{startActivity(i)}catch(_:Exception){toast("Allow background activity in Battery settings.")}
    }

    private class BarChart(context:Context,private val values:List<Int>,private val labels:List<String>,private val labelColor:Int,private val barColor:Int,private val gridColor:Int,private val backgroundColor:Int):View(context){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas:Canvas){
            super.onDraw(canvas);canvas.drawColor(backgroundColor)
            val left=dp(36f);val right=width-dp(8f);val top=dp(14f);val bottom=height-dp(30f)
            val maxValue=max(500,values.maxOrNull()?:0).toFloat()
            p.color=gridColor;p.strokeWidth=dp(1f)
            for(i in 0..4){val y=bottom-(bottom-top)*i/4f;canvas.drawLine(left,y,right,y,p)}
            val slot=(right-left)/max(1,values.size);val barWidth=slot*.58f
            values.forEachIndexed{index,value->
                val h=(bottom-top)*(value/maxValue);val x=left+slot*index+(slot-barWidth)/2
                p.color=barColor;canvas.drawRoundRect(x,bottom-h,x+barWidth,bottom,dp(4f),dp(4f),p)
                p.color=labelColor;p.textSize=dp(10f);p.textAlign=Paint.Align.CENTER
                canvas.drawText(labels.getOrNull(index)?: "",x+barWidth/2,height-dp(7f),p)
            }
            p.color=labelColor;p.textSize=dp(9f);p.textAlign=Paint.Align.RIGHT
            canvas.drawText(maxValue.toInt().toString()+" ml",left-dp(4f),top+dp(4f),p)
        }
        private fun dp(v:Float)=v*resources.displayMetrics.density
    }
}
