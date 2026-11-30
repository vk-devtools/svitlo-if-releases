package com.vitalii.svitlo

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

fun hasNotifPermission(c: Context): Boolean =
    c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private class Ev(val t: LocalDateTime, val title: String, val text: String, val color: Int, val kind: String)

object Notify {
    const val CHANNEL = "outages"
    const val CHANNEL_TOMORROW = "tomorrow2"
    const val CHANNEL_CHANGES = "changes"
    private const val CHANGES_ID = 7002
    private const val TOMORROW_ID = 7001
    private const val ACTION = "com.vitalii.svitlo.NOTIFY"
    private val COLOR_OFF = 0xFFD93025.toInt()
    private val COLOR_ON = 0xFF1E9E57.toInt()

    fun ensureChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Відключення світла", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Нагадування про відключення та повернення світла"
            nm.createNotificationChannel(ch)
        }
    }

    /** Канали для сповіщень про графік: показуються на заблокованому екрані повністю, зі звуком і банером. */
    fun ensureTomorrowChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel("tomorrow") != null) nm.deleteNotificationChannel("tomorrow")
        if (nm.getNotificationChannel(CHANNEL_TOMORROW) == null) {
            val ch = NotificationChannel(CHANNEL_TOMORROW, "Графік на завтра", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Коли обленерго опублікувало графік на наступну добу"
            ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_CHANGES) == null) {
            val ch = NotificationChannel(CHANNEL_CHANGES, "Зміни в графіку на сьогодні", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Коли графік на сьогодні для вашої черги змінився"
            ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
        }
    }

    private fun dayText(outs: List<Outage>, day: LocalDate): String {
        val ds = day.atStartOfDay()
        val de = ds.plusDays(1)
        val parts = outs
            .filter { it.end.isAfter(ds) && it.start.isBefore(de) }
            .sortedBy { it.start }
            .map { o ->
                val st = if (o.start.isBefore(ds)) ds else o.start
                val en = if (o.end.isAfter(de)) de else o.end
                "${hm(st, ds)}–${hm(en, ds)}" + if (o.confirmed) "" else " (можливе)"
            }
        return if (parts.isEmpty()) "відключень немає" else parts.joinToString(", ")
    }

    /** Якщо графік на сьогодні для домашньої черги змінився — сповіщення «було / стало» (перше бачення дати мовчки). */
    private fun checkTodayChange(c: Context) {
        val home = Settings.homeQueue(c)
        val cached = ScheduleRepository.cached(c, home) ?: return
        val today = LocalDate.now(KYIV)
        if (today !in cached.parsed.days) return
        val text = dayText(cached.parsed.outages, today)
        val sp = c.getSharedPreferences("notify_state", Context.MODE_PRIVATE)
        val key = "today_$home"
        val prev = sp.getString(key, null)
        val cur = "$today|$text"
        if (prev == cur) return
        sp.edit().putString(key, cur).apply()
        if (prev == null || !prev.startsWith("$today|")) return
        if (!Settings.notifyEnabled(c) || !Settings.notifyChanges(c) || !hasNotifPermission(c)) return
        val old = prev.substringAfter('|')
        ensureTomorrowChannel(c)
        val body = "Було: $old\nСтало: $text"
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CHANNEL_CHANGES)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(COLOR_OFF)
            .setContentTitle("Графік на сьогодні змінено · черга $home")
            .setContentText("Стало: $text")
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(CHANGES_ID, n)
    }

    private fun hm(t: java.time.LocalDateTime, dayStart: java.time.LocalDateTime): String =
        if (t.isAfter(dayStart.plusDays(1).minusSeconds(1))) "24:00"
        else "%02d:%02d".format(t.hour, t.minute)

    /** Якщо для домашньої черги з'явився графік на завтра — одне сповіщення (перший запуск мовчки). */
    private fun checkTomorrow(c: Context) {
        val home = Settings.homeQueue(c)
        val cached = ScheduleRepository.cached(c, home) ?: return
        val tomorrow = LocalDate.now(KYIV).plusDays(1)
        if (tomorrow !in cached.parsed.days) return
        val sp = c.getSharedPreferences("notify_state", Context.MODE_PRIVATE)
        val key = "tomorrow_$home"
        val last = sp.getString(key, null)
        if (last == tomorrow.toString()) return
        sp.edit().putString(key, tomorrow.toString()).apply()
        if (last == null) return // перший запуск для цієї черги — не сповіщаємо про вже відомий графік
        if (!Settings.notifyEnabled(c) || !Settings.notifyTomorrow(c) || !hasNotifPermission(c)) return

        val ds = tomorrow.atStartOfDay()
        val de = ds.plusDays(1)
        val parts = cached.parsed.outages
            .filter { it.confirmed && it.end.isAfter(ds) && it.start.isBefore(de) }
            .map { (if (it.start.isBefore(ds)) ds else it.start) to (if (it.end.isAfter(de)) de else it.end) }
            .map { "${hm(it.first, ds)}–${hm(it.second, ds)}" }
        val maybe = cached.parsed.outages.any { !it.confirmed && it.end.isAfter(ds) && it.start.isBefore(de) }
        val text = (if (parts.isEmpty()) "Відключень не заплановано" else "Відключення: " + parts.joinToString(", ")) +
            if (maybe) ". Також є можливі відключення." else ""
        ensureTomorrowChannel(c)
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CHANNEL_TOMORROW)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(COLOR_ON)
            .setContentTitle("Графік на завтра · черга $home")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(TOMORROW_ID, n)
    }

    private fun intentFor(c: Context, title: String?, text: String?, color: Int = 0, kind: String? = null): Intent =
        Intent(c, NotifyReceiver::class.java).setAction(ACTION).apply {
            if (title != null) putExtra("title", title)
            if (text != null) putExtra("text", text)
            if (kind != null) putExtra("kind", kind)
            putExtra("color", color)
        }

    /** Скасовує старі будильники й ставить нові за кешованим графіком домашньої черги (на 48 год). */
    @Synchronized
    fun reschedule(c: Context) {
        try { checkTomorrow(c) } catch (_: Exception) { }
        try { checkTodayChange(c) } catch (_: Exception) { }
        val am = c.getSystemService(AlarmManager::class.java)
        val sp = c.getSharedPreferences("notify_state", Context.MODE_PRIVATE)

        for (code in sp.getStringSet("codes", emptySet()) ?: emptySet()) {
            val pi = PendingIntent.getBroadcast(
                c, code.toInt(), intentFor(c, null, null),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
        sp.edit().remove("codes").apply()

        if (!Settings.notifyEnabled(c) || !hasNotifPermission(c)) return
        val home = Settings.homeQueue(c)
        val cached = ScheduleRepository.cached(c, home) ?: return
        val now = LocalDateTime.now(KYIV)
        val today = now.toLocalDate()
        val horizon = now.plusHours(48)
        val minutes = Settings.offMinutes(c)
        val notifyOn = Settings.notifyOn(c)
        val events = mutableListOf<Ev>()
        val confirmed = cached.parsed.outages.filter { it.confirmed }

        for (o in confirmed) {
            if (o.start.isAfter(now) && o.start.isBefore(horizon)) {
                val dur = humanDuration(Duration.between(o.start, o.end).toMinutes())
                for (m in minutes) {
                    val t = o.start.minusMinutes(m.toLong())
                    if (!t.isAfter(now)) continue
                    val text = if (m == 0) {
                        "Світло вимкнено. Увімкнуть орієнтовно ${fmtAt(o.end, today)}"
                    } else {
                        "Через $m " + pluralUa(m, "хвилину", "хвилини", "хвилин") + " вимкнуть світло на $dur"
                    }
                    events.add(Ev(t, "Черга $home", text, COLOR_OFF, "off:$m"))
                }
            }
            if (notifyOn && o.end.isAfter(now) && o.end.isBefore(horizon)) {
                val unknownNext = o.end.toLocalTime() == LocalTime.MIDNIGHT && o.end.toLocalDate() !in cached.parsed.days
                if (!unknownNext) {
                    val next = confirmed.firstOrNull { it.start.isAfter(o.end) }
                    val tail = if (next != null) " Наступне відключення ${fmtAt(next.start, today)}." else ""
                    events.add(Ev(o.end, "Черга $home", "Світло має з'явитися.$tail", COLOR_ON, "on"))
                }
            }
        }

        val codes = mutableSetOf<String>()
        for (ev in events.take(40)) {
            val ms = ev.t.atZone(KYIV).toInstant().toEpochMilli()
            val code = "$ms${ev.text}".hashCode()
            val pi = PendingIntent.getBroadcast(
                c, code, intentFor(c, ev.title, ev.text, ev.color, ev.kind),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            }
            codes.add(code.toString())
        }
        sp.edit().putStringSet("codes", codes).apply()
    }
}

class NotifyReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val title = i.getStringExtra("title") ?: return
        val text = i.getStringExtra("text") ?: return
        if (!hasNotifPermission(c)) return
        // страховка від «застарілих» будильників: перевіряємо, що саме це сповіщення досі ввімкнене в налаштуваннях
        val kind = i.getStringExtra("kind") ?: return
        if (!Settings.notifyEnabled(c)) return
        if (kind == "on") {
            if (!Settings.notifyOn(c)) return
        } else if (kind.startsWith("off:")) {
            val m = kind.removePrefix("off:").toIntOrNull() ?: return
            if (m !in Settings.offMinutes(c)) return
        } else return
        Notify.ensureChannel(c)
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, Notify.CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(i.getIntExtra("color", 0))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        c.getSystemService(NotificationManager::class.java).notify((title + text).hashCode(), n)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) {
            Notify.reschedule(c)
            Tick.schedule(c)
        }
    }
}
