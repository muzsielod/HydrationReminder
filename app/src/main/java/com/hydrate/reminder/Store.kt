package com.hydrate.reminder

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

data class IntakeEvent(val id:String,val at:Long,val ml:Int,val units:Int,val source:String)
data class ReminderEvent(val id:String,val deliveredAt:Long,val respondedAt:Long?,val ignoredAt:Long?=null)
data class DailyIntake(val date:String,val ml:Int)

class Store(context:Context) {
    private val p:SharedPreferences=context.applicationContext.getSharedPreferences("hydration",Context.MODE_PRIVATE)
    init { migrateLegacy() }
    var age:Int get()=p.getInt("age",0); set(v){p.edit().putInt("age",v).apply()}
    var heightCm:Float get()=p.getFloat("height",0f); set(v){p.edit().putFloat("height",v).apply()}
    var weightKg:Float get()=p.getFloat("weight",0f); set(v){p.edit().putFloat("weight",v).apply()}
    var glassMl:Int get()=p.getInt("glass",Hydration.DEFAULT_GLASS_ML); set(v){p.edit().putInt("glass",v).apply()}
    var startMin:Int get()=p.getInt("start",Hydration.DEFAULT_START); set(v){p.edit().putInt("start",v).apply()}
    var endMin:Int get()=p.getInt("end",Hydration.DEFAULT_END); set(v){p.edit().putInt("end",v).apply()}
    var remindersOn:Boolean get()=p.getBoolean("on",true); set(v){p.edit().putBoolean("on",v).apply()}
    var darkMode:Boolean get()=p.getBoolean("dark_mode",false); set(v){p.edit().putBoolean("dark_mode",v).apply()}
    val hasProfile:Boolean get()=age>0&&heightCm>0f&&weightKg>0f
    fun plan():Plan? { if(!hasProfile)return null; return Hydration.plan(Hydration.dailyGoalMl(age,heightCm.toDouble(),weightKg.toDouble()),glassMl,startMin,endMin) }

    private fun readEvents():MutableList<IntakeEvent> {
        val out=mutableListOf<IntakeEvent>(); val a=try{JSONArray(p.getString(EKEY,"[]"))}catch(_:Exception){JSONArray()}
        for(i in 0 until a.length()){val o=a.optJSONObject(i)?:continue;out.add(IntakeEvent(o.optString("id"),o.optLong("at"),o.optInt("ml"),o.optInt("units",1),o.optString("source","manual")))}
        return out
    }
    private fun readReminders():MutableList<ReminderEvent> {
        val out=mutableListOf<ReminderEvent>(); val a=try{JSONArray(p.getString(RKEY,"[]"))}catch(_:Exception){JSONArray()}
        for(i in 0 until a.length()){val o=a.optJSONObject(i)?:continue;out.add(ReminderEvent(o.optString("id"),o.optLong("deliveredAt"),if(o.isNull("respondedAt"))null else o.optLong("respondedAt"),if(!o.has("ignoredAt")||o.isNull("ignoredAt"))null else o.optLong("ignoredAt")))}
        return out
    }
    private fun saveEvents(items:List<IntakeEvent>){val a=JSONArray();items.sortedBy{it.at}.takeLast(MAX).forEach{a.put(JSONObject().put("id",it.id).put("at",it.at).put("ml",it.ml).put("units",it.units).put("source",it.source))};p.edit().putString(EKEY,a.toString()).apply()}
    private fun saveReminders(items:List<ReminderEvent>){val a=JSONArray();items.sortedBy{it.deliveredAt}.takeLast(MAX).forEach{a.put(JSONObject().put("id",it.id).put("deliveredAt",it.deliveredAt).put("respondedAt",it.respondedAt?:JSONObject.NULL).put("ignoredAt",it.ignoredAt?:JSONObject.NULL))};p.edit().putString(RKEY,a.toString()).apply()}
    private fun dateKey(at:Long):String {val c=Calendar.getInstance().apply{timeInMillis=at};return String.format(Locale.US,"%04d-%02d-%02d",c.get(Calendar.YEAR),c.get(Calendar.MONTH)+1,c.get(Calendar.DAY_OF_MONTH))}
    private fun dateKey(c:Calendar)=String.format(Locale.US,"%04d-%02d-%02d",c.get(Calendar.YEAR),c.get(Calendar.MONTH)+1,c.get(Calendar.DAY_OF_MONTH))
    private fun migrateLegacy(){
        if(p.getBoolean("event_history_migrated",false))return
        val list=readEvents();val fmt=java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US)
        for((k,v) in p.all){if(k.startsWith("intake_")&&v is Int){val d=k.removePrefix("intake_");val t=try{fmt.parse(d)?.time}catch(_:Exception){null};if(t!=null&&v>0&&list.none{dateKey(it.at)==d})list.add(IntakeEvent("legacy-$d",t+43200000L,v,0,"legacy"))}}
        val today=dateKey(System.currentTimeMillis())
        if(p.getString("day","") == Calendar.getInstance().let{"${it.get(Calendar.YEAR)}-${it.get(Calendar.DAY_OF_YEAR)}"} && p.getInt("drank",0)>0 && list.none{dateKey(it.at)==today})list.add(IntakeEvent("legacy-today",System.currentTimeMillis(),p.getInt("drank",0)*glassMl,p.getInt("drank",0),"legacy"))
        saveEvents(list);p.edit().putBoolean("event_history_migrated",true).apply()
    }
    fun intakeEvents()=readEvents().sortedByDescending{it.at}
    fun reminderEvents()=readReminders().sortedByDescending{it.deliveredAt}
    fun addDrink(ml:Int,units:Int=1,source:String="manual"){if(ml<=0||units<=0)return;val a=readEvents();a.add(IntakeEvent("${System.currentTimeMillis()}-${a.size}",System.currentTimeMillis(),ml,units,source));saveEvents(a)}
    fun addGlasses(delta:Int):Int{if(delta>0)addDrink(glassMl*delta,delta,"manual")else if(delta<0)undoLastManual();return drankToday()}
    private fun undoLastManual(){val a=readEvents();val last=a.filter{it.source=="manual"}.maxByOrNull{it.at}?:return;a.removeAll{it.id==last.id};saveEvents(a)}
    fun drankToday()=readEvents().filter{dateKey(it.at)==dateKey(System.currentTimeMillis())}.sumOf{it.units}
    fun drankMlToday()=intakeForDate(dateKey(System.currentTimeMillis()))
    fun intakeForDate(date:String)=readEvents().filter{dateKey(it.at)==date}.sumOf{it.ml}
    fun recordReminder(id:String=System.currentTimeMillis().toString()):String{val now=System.currentTimeMillis();val a=readReminders().map{if(it.respondedAt==null&&it.ignoredAt==null)it.copy(ignoredAt=now)else it}.toMutableList();if(a.none{it.id==id})a.add(ReminderEvent(id,now,null));saveReminders(a);return id}
    fun ignoreReminder(id:String?){if(id.isNullOrBlank())return;val a=readReminders();val target=a.firstOrNull{it.id==id}?:return;if(target.respondedAt==null&&target.ignoredAt==null)saveReminders(a.map{if(it.id==id)it.copy(ignoredAt=System.currentTimeMillis())else it})}
    fun respondToReminder(id:String?,ml:Int){val a=readReminders();val target=if(id.isNullOrBlank())a.lastOrNull{it.respondedAt==null}else a.firstOrNull{it.id==id};if(target!=null&&target.respondedAt==null){val now=System.currentTimeMillis();saveReminders(a.map{if(it.id==target.id)it.copy(respondedAt=now)else it});addDrink(ml,1,"notification")}else if(target==null)addDrink(ml,1,"notification")}
    fun dailyTotals(days:Int):List<DailyIntake>{
        val byDate=readEvents().groupBy { dateKey(it.at) }.mapValues { entry -> entry.value.sumOf { it.ml } }
        val c=Calendar.getInstance();val out=mutableListOf<DailyIntake>()
        repeat(days.coerceAtLeast(1)){val d=dateKey(c);out.add(DailyIntake(d,byDate[d]?:0));c.add(Calendar.DAY_OF_YEAR,-1)}
        return out.reversed()
    }
    fun recentIntake(days:Int=14)=dailyTotals(days).filter{it.ml>0}.reversed()
    fun averageForLastDays(days:Int):Int {
        val totals=dailyTotals(days)
        val first=totals.indexOfFirst { it.ml>0 }
        if(first<0)return 0
        val activeWindow=totals.drop(first)
        return activeWindow.sumOf { it.ml }/activeWindow.size
    }
    fun exportBackup():String{
        val root=JSONObject().put("format","HydrationReminderBackup").put("version",2).put("exportedAt",System.currentTimeMillis())
        root.put("settings",JSONObject().put("age",age).put("heightCm",heightCm.toDouble()).put("weightKg",weightKg.toDouble()).put("glassMl",glassMl).put("startMin",startMin).put("endMin",endMin).put("remindersOn",remindersOn).put("darkMode",darkMode))
        val ev=JSONArray();readEvents().forEach{ev.put(JSONObject().put("id",it.id).put("at",it.at).put("ml",it.ml).put("units",it.units).put("source",it.source))};root.put("intakeEvents",ev)
        val rv=JSONArray();readReminders().forEach{rv.put(JSONObject().put("id",it.id).put("deliveredAt",it.deliveredAt).put("respondedAt",it.respondedAt?:JSONObject.NULL).put("ignoredAt",it.ignoredAt?:JSONObject.NULL))};root.put("reminderEvents",rv)
        return root.toString(2)
    }
    fun restoreBackup(json:String):Int{
        val root=JSONObject(json);require(root.optString("format")=="HydrationReminderBackup"){"Not a Hydration Reminder backup."}
        val s=root.optJSONObject("settings");if(s!=null){age=s.optInt("age",age);heightCm=s.optDouble("heightCm",heightCm.toDouble()).toFloat();weightKg=s.optDouble("weightKg",weightKg.toDouble()).toFloat();glassMl=s.optInt("glassMl",glassMl);startMin=s.optInt("startMin",startMin);endMin=s.optInt("endMin",endMin);remindersOn=s.optBoolean("remindersOn",remindersOn);darkMode=s.optBoolean("darkMode",darkMode)}
        val all=readEvents();val ids=all.map{it.id}.toMutableSet();val incoming=root.optJSONArray("intakeEvents")?:JSONArray();var added=0
        for(i in 0 until incoming.length()){val o=incoming.optJSONObject(i)?:continue;val id=o.optString("id");if(id.isBlank()||id in ids)continue;all.add(IntakeEvent(id,o.optLong("at"),o.optInt("ml"),o.optInt("units",1),o.optString("source","manual")));ids.add(id);added++};saveEvents(all)
        val old=readReminders();val rids=old.map{it.id}.toMutableSet();val rin=root.optJSONArray("reminderEvents")?:JSONArray()
        for(i in 0 until rin.length()){val o=rin.optJSONObject(i)?:continue;val id=o.optString("id");if(id.isBlank()||id in rids)continue;old.add(ReminderEvent(id,o.optLong("deliveredAt"),if(o.isNull("respondedAt"))null else o.optLong("respondedAt"),if(!o.has("ignoredAt")||o.isNull("ignoredAt"))null else o.optLong("ignoredAt")));rids.add(id)};saveReminders(old)
        return added
    }
    companion object{private const val EKEY="intake_events_v2";private const val RKEY="reminder_events_v2";private const val MAX=20000}
}
