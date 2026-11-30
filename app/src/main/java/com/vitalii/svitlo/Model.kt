package com.vitalii.svitlo

import org.json.JSONArray
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

val KYIV: ZoneId = ZoneId.of("Europe/Kyiv")
val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
val DMY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val DAY_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM HH:mm")

val ALL_QUEUES = listOf("1.1", "1.2", "2.1", "2.2", "3.1", "3.2", "4.1", "4.2", "5.1", "5.2", "6.1", "6.2")

/** Інтервал відключення. confirmed = status == 1 (припущення), інакше «можливе». */
data class Outage(val start: LocalDateTime, val end: LocalDateTime, val confirmed: Boolean)

/** days — дати, для яких обленерго опублікувало графік (навіть якщо для черги порожньо). */
data class Parsed(val days: Set<LocalDate>, val outages: List<Outage>)

object ScheduleParser {

    fun parse(json: String, queue: String): Parsed {
        val days = mutableSetOf<LocalDate>()
        val outages = mutableListOf<Outage>()
        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            val day = arr.getJSONObject(i)
            val date = LocalDate.parse(day.getString("eventDate"), DATE_FMT)
            days.add(date)
            val items = day.optJSONObject("queues")?.optJSONArray(queue) ?: continue
            for (j in 0 until items.length()) {
                val item = items.getJSONObject(j)
                outages.add(
                    Outage(
                        start = toDateTime(date, item.getString("from")),
                        end = toDateTime(date, item.getString("to")),
                        confirmed = item.optInt("status", 1) == 1
                    )
                )
            }
        }
        return Parsed(days, merge(outages))
    }

    /** "24:00" коректно перетворюється на 00:00 наступного дня. */
    private fun toDateTime(date: LocalDate, hhmm: String): LocalDateTime {
        val (h, m) = hhmm.trim().split(":").map { it.toInt() }
        return date.atStartOfDay().plusHours(h.toLong()).plusMinutes(m.toLong())
    }

    private fun merge(list: List<Outage>): List<Outage> {
        val sorted = list.sortedBy { it.start.toEpochSecond(ZoneOffset.UTC) }
        val out = mutableListOf<Outage>()
        for (o in sorted) {
            val last = out.lastOrNull()
            if (last != null && last.confirmed == o.confirmed && !o.start.isAfter(last.end)) {
                out[out.size - 1] = last.copy(end = if (o.end.isAfter(last.end)) o.end else last.end)
            } else {
                out.add(o)
            }
        }
        return out
    }
}

/** Обрізає інтервали межами однієї доби. */
fun clipToDay(outages: List<Outage>, day: LocalDate): List<Outage> {
    val s = day.atStartOfDay()
    val e = day.plusDays(1).atStartOfDay()
    return outages.mapNotNull {
        if (!it.end.isAfter(s) || !it.start.isBefore(e)) null
        else Outage(
            if (it.start.isAfter(s)) it.start else s,
            if (it.end.isBefore(e)) it.end else e,
            it.confirmed
        )
    }
}

// ---------- Сегменти доби (світло є / немає / можливо) ----------

enum class SegType { ON, OFF, MAYBE, UNKNOWN }

data class Segment(val start: LocalDateTime, val end: LocalDateTime, val type: SegType)

/** Повна доба 00:00–24:00 як послідовність сегментів (прогалини між відключеннями — «світло є»). */
fun daySegments(outages: List<Outage>, day: LocalDate): List<Segment> {
    val dayStart = day.atStartOfDay()
    val dayEnd = day.plusDays(1).atStartOfDay()
    val clipped = clipToDay(outages, day).sortedBy { it.start.toEpochSecond(ZoneOffset.UTC) }
    val out = mutableListOf<Segment>()
    var cursor = dayStart
    for (o in clipped) {
        val s = if (o.start.isBefore(cursor)) cursor else o.start
        if (!o.end.isAfter(s)) continue
        if (s.isAfter(cursor)) out.add(Segment(cursor, s, SegType.ON))
        out.add(Segment(s, o.end, if (o.confirmed) SegType.OFF else SegType.MAYBE))
        cursor = o.end
    }
    if (cursor.isBefore(dayEnd)) out.add(Segment(cursor, dayEnd, SegType.ON))
    return out
}

fun mergeSegments(list: List<Segment>): List<Segment> {
    val out = mutableListOf<Segment>()
    for (s in list) {
        val l = out.lastOrNull()
        if (l != null && l.type == s.type && !s.start.isAfter(l.end)) {
            out[out.size - 1] = l.copy(end = s.end)
        } else {
            out.add(s)
        }
    }
    return out
}

/** Поточний і наступні сегменти (сьогодні + завтра, якщо опубліковано). */
fun upcomingSegments(p: Parsed, now: LocalDateTime): List<Segment> {
    val today = now.toLocalDate()
    val all = mutableListOf<Segment>()
    for (d in listOf(today, today.plusDays(1))) {
        if (d in p.days) all.addAll(daySegments(p.outages, d))
    }
    return mergeSegments(all).filter { it.end.isAfter(now) }
}

/** Стан 30-хвилинного слоту для таблиці. null — немає даних. */
fun slotType(outages: List<Outage>?, from: LocalDateTime): SegType {
    if (outages == null) return SegType.UNKNOWN
    val to = from.plusMinutes(30)
    var type = SegType.ON
    for (o in outages) {
        if (o.start.isBefore(to) && o.end.isAfter(from)) {
            if (o.confirmed) return SegType.OFF else type = SegType.MAYBE
        }
    }
    return type
}

// ---------- Форматування ----------

fun fmtTime(t: LocalDateTime, today: LocalDate): String = when (t.toLocalDate()) {
    today -> t.format(HHMM)
    today.plusDays(1) -> "завтра " + t.format(HHMM)
    else -> t.format(DAY_TIME_FMT)
}

/** «о 06:00» / «завтра о 06:00» / «01.12 о 06:00» — для фраз на кшталт «Відключення …». */
fun fmtAt(t: LocalDateTime, today: LocalDate): String = when (t.toLocalDate()) {
    today -> "о " + t.format(HHMM)
    today.plusDays(1) -> "завтра о " + t.format(HHMM)
    else -> t.format(DateTimeFormatter.ofPattern("dd.MM")) + " о " + t.format(HHMM)
}

/** «до 22:00» / «до 06:00 завтра» / «до 01.12 06:00». */
fun fmtUntil(t: LocalDateTime, today: LocalDate): String = when (t.toLocalDate()) {
    today -> "до " + t.format(HHMM)
    today.plusDays(1) -> "до " + t.format(HHMM) + " завтра"
    else -> "до " + t.format(DAY_TIME_FMT)
}

fun hhmmEnd(end: LocalDateTime): String =
    if (end.toLocalTime() == LocalTime.MIDNIGHT) "24:00" else end.format(HHMM)

fun segRange(s: Segment, today: LocalDate): String {
    val prefix = if (s.start.toLocalDate().isAfter(today)) "завтра " else ""
    return prefix + s.start.format(HHMM) + "–" + hhmmEnd(s.end)
}

fun fmtDuration(from: LocalDateTime, to: LocalDateTime): String {
    val m = Duration.between(from, to).toMinutes().coerceAtLeast(0)
    val h = m / 60
    val mm = m % 60
    return if (h > 0) "$h год $mm хв" else "$mm хв"
}

/** "2г", "1г 30хв", "30хв" */
fun durationShort(s: Segment): String {
    val m = Duration.between(s.start, s.end).toMinutes()
    val h = m / 60
    val mm = m % 60
    return when {
        h == 0L -> "${mm}хв"
        mm == 0L -> "${h}г"
        else -> "${h}г ${mm}хв"
    }
}

fun pluralUa(n: Int, one: String, few: String, many: String): String {
    val a = n % 100
    val b = n % 10
    return if (a in 11..14) many else if (b == 1) one else if (b in 2..4) few else many
}

/** "3 години", "2 години 30 хвилин" */
fun humanDuration(totalMin: Long): String {
    val h = (totalMin / 60).toInt()
    val m = (totalMin % 60).toInt()
    val parts = mutableListOf<String>()
    if (h > 0) parts.add("$h " + pluralUa(h, "годину", "години", "годин"))
    if (m > 0) parts.add("$m " + pluralUa(m, "хвилину", "хвилини", "хвилин"))
    return parts.joinToString(" ")
}

fun segLabel(t: SegType): String = when (t) {
    SegType.ON -> "Світло є"
    SegType.OFF -> "Світла немає"
    SegType.MAYBE -> "Можливе відключення"
    SegType.UNKNOWN -> "Немає даних"
}

fun segIcon(t: SegType): String = when (t) {
    SegType.ON -> "💡"
    SegType.OFF -> "🚫"
    SegType.MAYBE -> "❓"
    SegType.UNKNOWN -> "·"
}

enum class Kind { ON, OFF, NO_DATA }

data class WidgetModel(
    val queue: String,
    val kind: Kind,
    val title: String,
    val subtitle: String,
    val intervalsText: String,
    val footer: String,
    val stale: Boolean = false,
    val segments: List<Segment> = emptyList(),
    val shortStatus: String = ""
) {
    companion object {
        fun build(queue: String, cached: Cached?, now: LocalDateTime): WidgetModel {
            if (cached == null) {
                return WidgetModel(
                    queue, Kind.NO_DATA, "Немає даних", "Очікую першого оновлення…", "", "черга $queue",
                    shortStatus = "Немає даних"
                )
            }
            val updated = java.time.Instant.ofEpochMilli(cached.fetchedAt).atZone(KYIV).format(HHMM)
            val stale = System.currentTimeMillis() - cached.fetchedAt > 3 * 3600_000L
            val footer = "черга $queue · оновлено $updated" + if (stale) " ⚠" else ""

            val today = now.toLocalDate()
            val p = cached.parsed
            if (today !in p.days) {
                return WidgetModel(
                    queue, Kind.NO_DATA, "Графіка немає", "На сьогодні ще не опубліковано", "", footer, stale,
                    shortStatus = "Графіка немає"
                )
            }

            val todayText = clipToDay(p.outages, today)
                .joinToString(" · ") { "${it.start.format(HHMM)}–${hhmmEnd(it.end)}" + if (it.confirmed) "" else "?" }
                .ifEmpty { "Відключень сьогодні немає" }
            val segs = upcomingSegments(p, now)

            val confirmed = p.outages.filter { it.confirmed }
            val current = confirmed.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
            if (current != null) {
                return WidgetModel(
                    queue, Kind.OFF, "Світла немає",
                    "Увімкнуть орієнтовно ${fmtAt(current.end, today)} (~${fmtDuration(now, current.end)})",
                    todayText, footer, stale, segs,
                    shortStatus = "Світла немає ${fmtUntil(current.end, today)}"
                )
            }
            val next = confirmed.firstOrNull { it.start.isAfter(now) }
            val sub = if (next != null) {
                "Відключення ${fmtAt(next.start, today)} (~${fmtDuration(now, next.start)})"
            } else {
                "Більше відключень за графіком немає"
            }
            val short = if (next != null) "Світло є ${fmtUntil(next.start, today)}" else "Світло є"
            return WidgetModel(queue, Kind.ON, "Світло є", sub, todayText, footer, stale, segs, shortStatus = short)
        }
    }
}
