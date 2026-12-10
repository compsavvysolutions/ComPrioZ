package com.compsavvy.comprioz

import android.app.*
import android.content.*
import org.json.*
import java.util.Calendar

data class Task(val id: Int, val title: String, val priority: Int, val due: Long, val done: Boolean = false, val rewarded: Boolean = false)

class Store(c: Context) {
    private val p = c.getSharedPreferences("comprioz", 0)
    var xp: Int get() = p.getInt("xp", 0); set(v) { p.edit().putInt("xp", v).apply() }
    fun load(): List<Task> {
        val a = JSONArray(p.getString("tasks", "[]"))
        return List(a.length()) { a.getJSONObject(it).run { Task(getInt("id"), getString("t"), getInt("p"), getLong("d"), getBoolean("x"), getBoolean("r")) } }
    }
    fun save(l: List<Task>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("t", it.title).put("p", it.priority).put("d", it.due).put("x", it.done).put("r", it.rewarded)) }
        p.edit().putString("tasks", a.toString()).apply()
    }
}

/** Offline English parser: priority words, today/tomorrow, "at 5:30 pm". */
fun parse(text: String, id: Int): Task {
    fun has(w: String) = Regex("\\b($w)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
    val pr = when { has("urgent|critical") -> 1; has("high priority|important") -> 2; has("low priority") -> 4; has("someday") -> 5; else -> 3 }
    val m = Regex("\\b(?:at|by|before) (\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\b", RegexOption.IGNORE_CASE).find(text)
    var due = 0L
    if (m != null || has("today|tomorrow")) {
        val c = Calendar.getInstance()
        var h = m?.groupValues?.get(1)?.toInt() ?: 18
        val ap = m?.groupValues?.get(3)?.lowercase() ?: ""
        if (ap == "pm" && h < 12) h += 12
        if (ap == "am" && h == 12) h = 0
        c.set(Calendar.HOUR_OF_DAY, h.coerceAtMost(23))
        c.set(Calendar.MINUTE, m?.groupValues?.get(2)?.toIntOrNull() ?: 0)
        c.set(Calendar.SECOND, 0)
        if (has("tomorrow") || (!has("today") && c.timeInMillis < System.currentTimeMillis())) c.add(Calendar.DATE, 1)
        due = c.timeInMillis
    }
    return Task(id, text.trim(), pr, due)
}

fun schedule(c: Context, t: Task) {
    val am = c.getSystemService(AlarmManager::class.java)
    val before = when (t.priority) { 1 -> listOf(1440, 60, 15, 0); 2 -> listOf(60, 0); 3 -> listOf(30); else -> listOf(0) }
    for (i in 0..3) {
        val pi = PendingIntent.getBroadcast(c, t.id * 10 + i, Intent(c, Reminder::class.java).putExtra("title", t.title).putExtra("id", t.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        val at = t.due - (before.getOrNull(i) ?: continue) * 60_000L
        if (!t.done && t.due > 0 && at > System.currentTimeMillis()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}

class Reminder : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) { Store(c).load().forEach { schedule(c, it) }; return }
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("tasks", "Reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(i.getIntExtra("id", 0), Notification.Builder(c, "tasks").setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("ComPrioZ reminder").setContentText(i.getStringExtra("title")).setContentIntent(open).setAutoCancel(true).build())
    }
}
