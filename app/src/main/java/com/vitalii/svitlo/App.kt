package com.vitalii.svitlo

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

private val WEEKDAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд")
private val MONTHS = listOf(
    "січня", "лютого", "березня", "квітня", "травня", "червня",
    "липня", "серпня", "вересня", "жовтня", "листопада", "грудня"
)

fun dateTitle(d: LocalDate): String =
    "${WEEKDAYS[d.dayOfWeek.value - 1]}, ${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"

// ================================================================ корінь

@Composable
fun AppRoot() {
    val c = LocalContext.current
    var mode by remember { mutableStateOf(Settings.themeMode(c)) }
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    // кольори іконок статус-бару й панелі навігації слідують за обраною темою
    DisposableEffect(dark) {
        (c as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
        )
        onDispose { }
    }
    SvitloTheme(mode) { AppContent(onThemeChange = { mode = it }) }
}

@Composable
private fun AppContent(onThemeChange: (ThemeMode) -> Unit) {
    val c = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var tick by remember { mutableIntStateOf(0) }
        var refreshing by remember { mutableStateOf(false) }
        var now by remember { mutableStateOf(LocalDateTime.now(KYIV)) }
        val scope = rememberCoroutineScope()
        val updater = remember { UpdateController(c.applicationContext, scope) }

        val doRefresh: () -> Unit = {
            if (!refreshing) {
                scope.launch {
                    refreshing = true
                    ScheduleRepository.refreshAll(c)
                    Notify.reschedule(c)
                    updateAllWidgets(c)
                    tick++
                    refreshing = false
                }
            }
        }

        val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            Notify.reschedule(c)
        }

        LaunchedEffect(Unit) {
            Notify.ensureChannel(c)
            Tick.schedule(c)
            val sp = c.getSharedPreferences("app", Context.MODE_PRIVATE)
            if (!hasNotifPermission(c) && !sp.getBoolean("asked_notif", false)) {
                sp.edit().putBoolean("asked_notif", true).apply()
                permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            doRefresh()
            updater.check(manual = false)
            var n = 0
            while (true) {
                delay(30_000)
                now = LocalDateTime.now(KYIV)
                n++
                if (n % 10 == 0) doRefresh()
            }
        }

        val data = remember(tick) { ALL_QUEUES.associateWith { ScheduleRepository.cached(c, it) } }
        val home = remember(tick) { Settings.homeQueue(c) }

        // єдине джерело істини — pagerState; tab лише запам'ятовує вкладку (в одну сторону, без зворотного керування)
        val pagerState = rememberPagerState(initialPage = tab) { 4 }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collect { tab = it }
        }
        val goTo: (Int) -> Unit = { i -> scope.launch { pagerState.animateScrollToPage(i) } }

        Scaffold(
            bottomBar = { FloatingNav(pagerState.currentPage) { goTo(it) } }
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                val upd = updater.available
                if (upd != null && pagerState.currentPage != 3) {
                    UpdateBanner(upd) { goTo(3) }
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = 2
                ) { page ->
                    when (page) {
                        0 -> TodayScreen(data[home], home, now, refreshing, doRefresh)
                        1 -> AddressesScreen(data, now, home, tick, onChanged = { tick++; doRefresh() })
                        2 -> GraphScreen(data, now, home)
                        else -> SettingsScreen(
                            onSettingsChanged = { tick++; doRefresh() },
                            updater = updater,
                            onThemeChange = onThemeChange,
                            version = tick
                        )
                    }
                }
            }
        }
    }
}

// ================================================================ Сьогодні

@Composable
fun TodayScreen(cached: Cached?, queue: String, now: LocalDateTime, refreshing: Boolean, onRefresh: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var tomorrow by rememberSaveable { mutableStateOf(false) }
    val today = now.toLocalDate()
    val day = if (tomorrow) today.plusDays(1) else today
    val hasDay = cached != null && day in cached.parsed.days
    val segs = if (cached != null && hasDay) daySegments(cached.parsed.outages, day) else emptyList()
    val cur = if (hasDay && !tomorrow) segs.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) } else null

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Черга $queue · ${dateTitle(day)}", Modifier.weight(1f),
                color = cs.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(cs.surface).clickable(enabled = !refreshing) { onRefresh() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(R.drawable.ic_refresh), contentDescription = "Оновити",
                    modifier = Modifier.size(20.dp), tint = cs.onSurface.copy(alpha = if (refreshing) 0.4f else 1f)
                )
            }
        }

        Column(Modifier.fillMaxWidth().height(204.dp).padding(start = 24.dp, end = 24.dp, top = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (cur != null) {
                    StateBadge(cur.type, 64.dp)
                } else {
                    Box(
                        Modifier.size(64.dp).clip(BlobShape).background(cs.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_calendar), contentDescription = null,
                            tint = cs.onSurface, modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    if (cur != null) segLabel(cur.type) else if (tomorrow) "Завтра" else "Сьогодні",
                    fontSize = 28.sp, fontWeight = FontWeight.ExtraBold
                )
            }
            if (cur != null) {
                val nextBad = segs.firstOrNull { it.start.isAfter(now) && (it.type == SegType.OFF || it.type == SegType.MAYBE) }
                // світло без відключень до кінця доби: показуємо реальне наступне відключення (може бути завтра)
                val nextAny = if (cur.type == SegType.ON && nextBad == null)
                    cached?.parsed?.outages?.filter { it.confirmed }?.firstOrNull { it.start.isAfter(now) }
                else null
                val allDay = cur.type == SegType.ON && nextBad == null && nextAny == null
                if (allDay) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Світло буде весь день", fontSize = 44.sp, lineHeight = 48.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp, maxLines = 2
                    )
                } else {
                    val until = if (nextAny != null) nextAny.start else cur.end
                    val untilText = if (nextAny != null) nextAny.start.format(HHMM) else hhmmEnd(cur.end)
                    val untilTag = when {
                        nextAny == null -> ""
                        until.toLocalDate() == today.plusDays(1) -> "завтра"
                        until.toLocalDate().isAfter(today) -> until.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM"))
                        else -> ""
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "до", fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 14.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            untilText, fontSize = if (untilTag.isNotEmpty()) 78.sp else 92.sp,
                            lineHeight = if (untilTag.isNotEmpty()) 82.sp else 96.sp,
                            fontWeight = FontWeight.ExtraBold, letterSpacing = (-4).sp,
                            maxLines = 1, softWrap = false
                        )
                        if (untilTag.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                untilTag, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                                color = cs.onSurfaceVariant, maxLines = 1, softWrap = false,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }
                    }
                }
                val sub = when (cur.type) {
                    SegType.OFF -> "Увімкнуть через ${fmtDuration(now, cur.end)}"
                    SegType.MAYBE -> "Можливе відключення ще ${fmtDuration(now, cur.end)}"
                    else -> when {
                        nextBad != null -> "Відключення через ${fmtDuration(now, nextBad.start)}"
                        nextAny != null -> "Відключення ${fmtAt(nextAny.start, today)} · через ${fmtDuration(now, nextAny.start)}"
                        else -> "Відключень за графіком більше немає"
                    }
                }
                Text(sub, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant)
            } else if (hasDay) {
                val offMin = segs.filter { it.type == SegType.OFF }.sumOf { Duration.between(it.start, it.end).toMinutes() }
                val txt = if (offMin == 0L) "Відключень немає"
                else "Без світла " + (offMin / 60) + " год" + (if (offMin % 60 != 0L) " ${offMin % 60} хв" else "")
                Spacer(Modifier.height(8.dp))
                Text(txt, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        Surface(
            color = cs.surface,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
            modifier = Modifier.padding(top = 18.dp, start = 12.dp, end = 12.dp).fillMaxWidth().weight(1f)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 16.dp)
            ) {
                DayPill(tomorrow) { tomorrow = it }
                Spacer(Modifier.height(14.dp))

                if (cached == null) {
                    Hint("Немає даних. Перевірте інтернет і натисніть оновлення.")
                } else if (!hasDay) {
                    Hint(if (tomorrow) "Графік на завтра ще не опубліковано." else "Графік на сьогодні ще не опубліковано.")
                } else {
                    Box(Modifier.padding(vertical = 5.dp)) {
                        HourStrip(cached.parsed.outages, day, if (!tomorrow) now else null, 40.dp, 7.dp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth()) {
                        for (h in 0 until 24 step 2) {
                            Box(Modifier.weight(2f)) {
                                Text(
                                    "%02d".format(h), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                    color = cs.onSurfaceVariant, maxLines = 1, softWrap = false
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))

                    val list = if (cur != null) segs.filter { it.start.isAfter(cur.start) } else segs
                    if (list.isNotEmpty()) {
                        Text(
                            if (cur != null) "Далі" else "Графік на день",
                            fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        list.forEach {
                            SegmentRow(it)
                            Spacer(Modifier.height(8.dp))
                        }
                    } else {
                        Text("Більше змін сьогодні немає.", color = cs.onSurfaceVariant)
                    }

                    Spacer(Modifier.height(8.dp))
                    val upd = java.time.Instant.ofEpochMilli(cached.fetchedAt).atZone(KYIV).format(HHMM)
                    val stale = System.currentTimeMillis() - cached.fetchedAt > 3 * 3600_000L
                    Text(
                        "Оновлено о $upd" + if (stale) " · дані застарілі" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (stale) cs.error else cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun SegmentRow(s: Segment) {
    val cs = MaterialTheme.colorScheme
    val sc = stateColorsOf(cs, s.type)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cs.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(sc.accent))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${s.start.format(HHMM)}–${hhmmEnd(s.end)}", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Text(segLabel(s.type), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant)
        }
        Text(durationShort(s), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurfaceVariant)
    }
}

@Composable
fun DayPill(tomorrow: Boolean, onChange: (Boolean) -> Unit) {
    Segmented(listOf("Сьогодні", "Завтра"), if (tomorrow) 1 else 0) { onChange(it == 1) }
}

@Composable
fun Hint(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
fun StateBadge(t: SegType, size: Dp) {
    val sc = stateColors(t)
    Box(
        Modifier.size(size).clip(BlobShape).background(sc.accent),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(stateIcon(t)),
            contentDescription = null,
            tint = if (t == SegType.MAYBE) Color(0xFF3B2A00) else Color.White,
            modifier = Modifier.size(size * 0.55f)
        )
    }
}

/** Велика картка поточного стану з прогресом інтервалу. */
@Composable
fun HeroCard(s: Segment, now: LocalDateTime) {
    val sc = stateColors(s.type)
    val total = Duration.between(s.start, s.end).toMillis().coerceAtLeast(1L)
    val elapsed = Duration.between(s.start, now).toMillis().coerceIn(0L, total)
    val frac = elapsed.toFloat() / total.toFloat()

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = sc.container,
        contentColor = sc.content,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StateBadge(s.type, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(segLabel(s.type), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("до ${hhmmEnd(s.end)} · ще ${fmtDuration(now, s.end)}", fontSize = 15.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(sc.accent.copy(alpha = 0.22f))
            ) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(sc.accent))
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(s.start.format(HHMM), fontSize = 12.sp)
                Text(hhmmEnd(s.end), fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun CompactCard(s: Segment) {
    val sc = stateColors(s.type)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = sc.container,
        contentColor = sc.content,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StateBadge(s.type, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${s.start.format(HHMM)} – ${hhmmEnd(s.end)}",
                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold
                )
                Text(segLabel(s.type), fontSize = 13.sp)
            }
            Text(
                durationShort(s),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(sc.accent.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

/** Смужка доби 00–24 з кольорами станів і маркером «зараз». */
@Composable
fun DayBar(segs: List<Segment>, now: LocalDateTime?) {
    val cs = MaterialTheme.colorScheme
    val colors = SegType.values().associateWith { stateColorsOf(cs, it).accent }
    val markOuter = cs.surface
    val markInner = cs.onSurface
    Column {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(16.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            val dayStart = segs.firstOrNull()?.start
            if (dayStart != null) {
                val w = size.width
                for (s in segs) {
                    val x0 = Duration.between(dayStart, s.start).toMinutes() / 1440f * w
                    val x1 = Duration.between(dayStart, s.end).toMinutes() / 1440f * w
                    drawRect(
                        color = colors.getValue(s.type),
                        topLeft = Offset(x0, 0f),
                        size = Size(x1 - x0, size.height)
                    )
                }
                if (now != null) {
                    val mx = Duration.between(dayStart, now).toMinutes() / 1440f * w
                    drawRect(markOuter, Offset(mx - 3.dp.toPx(), 0f), Size(6.dp.toPx(), size.height))
                    drawRect(markInner, Offset(mx - 1.25.dp.toPx(), 0f), Size(2.5.dp.toPx(), size.height))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00", "06", "12", "18", "24").forEach {
                Text(it, fontSize = 11.sp, color = cs.onSurfaceVariant)
            }
        }
    }
}

// ================================================================ Графік

@Composable
fun GraphScreen(data: Map<String, Cached?>, now: LocalDateTime, home: String) {
    val cs = MaterialTheme.colorScheme
    val days = data.values.filterNotNull().flatMap { it.parsed.days }.distinct().sortedBy { it.toEpochDay() }
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    var sel by rememberSaveable { mutableStateOf<String?>(null) }
    val today = now.toLocalDate()
    val day: LocalDate? = picked?.takeIf { it in days } ?: days.firstOrNull { it == today } ?: days.lastOrNull()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            "Графік", Modifier.padding(start = 8.dp, top = 14.dp),
            fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp
        )
        if (day == null) {
            Hint("Немає даних. Відкрийте вкладку «Сьогодні» і натисніть оновлення.")
            return@Column
        }
        val i = days.indexOf(day)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (i > 0) picked = days[i - 1] }, enabled = i > 0) {
                Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = "Раніше")
            }
            Text(
                dateTitle(day) + if (day == today) " · сьогодні" else "",
                Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.ExtraBold
            )
            IconButton(onClick = { if (i < days.size - 1) picked = days[i + 1] }, enabled = i < days.size - 1) {
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = "Пізніше")
            }
        }

        val list = ALL_QUEUES
        val selQ = sel?.takeIf { it in list } ?: home
        val outagesByQueue = ALL_QUEUES.associateWith { q ->
            data[q]?.takeIf { day in it.parsed.days }?.parsed?.outages
        }

        // підсумок вибраної черги
        val selOuts = outagesByQueue[selQ]
        fun runsOf(t: SegType): List<Pair<Int, Int>> {
            val out = mutableListOf<Pair<Int, Int>>()
            var s = -1
            for (k in 0..48) {
                val hit = k < 48 && slotType(selOuts, day.atTime(k / 2, (k % 2) * 30)) == t
                if (hit && s < 0) s = k
                if (!hit && s >= 0) {
                    out.add(s to k)
                    s = -1
                }
            }
            return out
        }
        fun hm(k: Int): String = "%02d:%02d".format(k / 2, (k % 2) * 30)
        fun fmtRuns(r: List<Pair<Int, Int>>): String = r.joinToString(", ") { hm(it.first) + "–" + hm(it.second) }
        val offRuns = if (selOuts == null) emptyList() else runsOf(SegType.OFF)
        val maybeRuns = if (selOuts == null) emptyList() else runsOf(SegType.MAYBE)
        val offHours = offRuns.sumOf { it.second - it.first } / 2.0
        val sumTitle = if (selOuts == null) "Черга $selQ · немає даних на цю добу"
        else "Черга $selQ · без світла " +
            (if (offHours % 1.0 == 0.0) "${offHours.toInt()} год" else "%.1f год".format(offHours))
        val sumDetail = if (selOuts == null) "Оновіть дані на вкладці «Сьогодні»."
        else (if (offRuns.isEmpty()) "Відключень немає" else fmtRuns(offRuns)) +
            (if (maybeRuns.isNotEmpty()) " · можливо: " + fmtRuns(maybeRuns) else "")

        val labelW = 34.dp
        val padH = 6.dp
        val gapW = 8.dp
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = cs.surface,
            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp)
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 14.dp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(cs.surfaceContainerHigh)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(sumTitle, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text(sumDetail, fontSize = 12.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().padding(start = padH + labelW + gapW, end = padH)) {
                    for (h in 0 until 24 step 2) {
                        Box(Modifier.weight(2f)) {
                            Text(
                                "%02d".format(h), fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                color = cs.onSurfaceVariant, maxLines = 1, softWrap = false
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))

                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val rowH = (maxHeight / list.size - 4.dp).coerceIn(20.dp, 34.dp)
                    val frac = (now.hour * 60 + now.minute) / 1440f
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .drawWithContent {
                                drawContent()
                                if (day == today) {
                                    val x0 = (padH + labelW + gapW).toPx()
                                    val x = x0 + (size.width - x0 - padH.toPx()) * frac
                                    drawLine(
                                        cs.onSurface, Offset(x, 0f), Offset(x, size.height),
                                        strokeWidth = 2.5.dp.toPx()
                                    )
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        list.forEach { q ->
                            val isHome = q == home
                            val isSel = q == selQ
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(rowH)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isHome || isSel) cs.surfaceVariant else Color.Transparent)
                                    .then(if (isHome) Modifier.border(1.5.dp, cs.onSurface, RoundedCornerShape(14.dp)) else Modifier)
                                    .clickable { sel = q }
                                    .padding(horizontal = padH),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    q, Modifier.width(labelW), fontSize = 12.sp, maxLines = 1,
                                    fontWeight = if (isHome || isSel) FontWeight.ExtraBold else FontWeight.Bold,
                                    color = if (isHome || isSel) cs.onSurface else cs.onSurfaceVariant
                                )
                                Spacer(Modifier.width(gapW))
                                HourStrip(outagesByQueue[q], day, null, rowH - 8.dp, 4.dp, bolt = false)
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendItem(cs.primaryContainer, "Світло є")
                    LegendItem(cs.error, "Немає")
                    LegendItem(cs.tertiary, "Можливе")
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun GridCell(a: Color, b: Color, w: Dp) {
    Box(
        Modifier
            .width(w)
            .height(26.dp)
            .padding(1.dp)
            .clip(RoundedCornerShape(4.dp))
    ) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().background(a))
            Box(Modifier.weight(1f).fillMaxHeight().background(b))
        }
    }
}

// ================================================================ Налаштування

// ================================================================ Налаштування

@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                title.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun SettingsScreen(onSettingsChanged: () -> Unit, updater: UpdateController, onThemeChange: (ThemeMode) -> Unit, version: Int = 0) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    // домашня черга може змінитися на вкладці «Адреси» — перечитуємо при зміні version
    var home by remember(version) { mutableStateOf(Settings.homeQueue(c)) }
    var notify by remember { mutableStateOf(Settings.notifyEnabled(c)) }
    var minutes by remember { mutableStateOf(Settings.offMinutes(c)) }
    var notifyOn by remember { mutableStateOf(Settings.notifyOn(c)) }
    var notifyTomorrow by remember { mutableStateOf(Settings.notifyTomorrow(c)) }
    var notifyChanges by remember { mutableStateOf(Settings.notifyChanges(c)) }
    var themeMode by remember { mutableStateOf(Settings.themeMode(c)) }
    var alpha by remember { mutableStateOf(Settings.widgetAlpha(c)) }
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(hasNotifPermission(c)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        onSettingsChanged()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
    ) {
        Text(
            "Налаштування", Modifier.padding(start = 8.dp),
            fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp
        )
        Spacer(Modifier.height(14.dp))

        SectionCard("Домашня черга") {
            Text(
                "Її показує вкладка «Сьогодні», для неї приходять сповіщення.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            ALL_QUEUES.chunked(6).forEach { rowItems ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowItems.forEach { q ->
                        PillChip(q, q == home) {
                            home = q
                            Settings.setHomeQueue(c, q)
                            onSettingsChanged()
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionCard("Сповіщення") {
            if (!granted) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.tertiaryContainer,
                    contentColor = cs.onTertiaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Сповіщення вимкнені в системі.", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }, shape = CircleShape) {
                            Text("Дозволити сповіщення")
                        }
                    }
                }
            }
            SwitchRow("Нагадувати про відключення", "Перед початком відключення", notify) {
                notify = it
                Settings.setNotifyEnabled(c, it)
                onSettingsChanged()
            }
            if (notify) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "У момент", 5 to "За 5 хв", 15 to "За 15 хв", 30 to "За 30 хв").forEach { (m, label) ->
                        PillChip(label, m in minutes) {
                            val n = if (m in minutes) minutes - m else minutes + m
                            minutes = n
                            Settings.setOffMinutes(c, n)
                            onSettingsChanged()
                        }
                    }
                }
                HorizontalDivider(color = cs.outlineVariant)
                SwitchRow("Коли з'явилося світло", "Одразу після увімкнення", notifyOn) {
                    notifyOn = it
                    Settings.setNotifyOn(c, it)
                    onSettingsChanged()
                }
                HorizontalDivider(color = cs.outlineVariant)
                SwitchRow("Графік на завтра", "Коли він з'явиться", notifyTomorrow) {
                    notifyTomorrow = it
                    Settings.setNotifyTomorrow(c, it)
                }
                HorizontalDivider(color = cs.outlineVariant)
                SwitchRow("Зміни в графіку на сьогодні", "Якщо графік оновили", notifyChanges) {
                    notifyChanges = it
                    Settings.setNotifyChanges(c, it)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionCard("Вигляд") {
            Segmented(ThemeMode.entries.map { it.label }, ThemeMode.entries.indexOf(themeMode)) { idx ->
                val m = ThemeMode.entries[idx]
                themeMode = m
                Settings.setThemeMode(c, m)
                onThemeChange(m)
                scope.launch { updateAllWidgets(c) }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Непрозорість фону віджетів", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text(
                    "${(alpha * 100).toInt()}%",
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(cs.surfaceVariant).padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold
                )
            }
            SvitloSlider(
                value = alpha,
                onValueChange = { alpha = it },
                onFinished = {
                    Settings.setWidgetAlpha(c, alpha)
                    scope.launch { updateAllWidgets(c) }
                },
                range = 0.3f..1f,
                steps = 13
            )
            Text(
                "Менше значення — прозоріший фон. Текст і кольорові рядки лишаються чіткими.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))
        SectionCard("Оновлення") { UpdateCard(updater) }

        Spacer(Modifier.height(12.dp))
        SectionCard("Інструкції та відповіді") {
            Faq(
                "Як додати віджет на екран?",
                "Довгий дотик на порожньому місці головного екрана → «Віджети» → «Світло IF». Є два типи: " +
                    "список і смужка доби. Чергу обираєте під час додавання, можна поставити кілька віджетів " +
                    "з різними чергами. Дотик до віджета оновлює його. Розмір можна змінювати, потягнувши за краї."
            )
            Faq(
                "Для чого вкладка «Адреси»?",
                "Перша картка — ваша домашня адреса, її черга збігається з «Домашньою чергою» в налаштуваннях. " +
                    "Її можна перейменувати, змінити іконку й чергу, але не видалити. Щоб додати інші місця (роботу, " +
                    "дім батьків), натисніть «Додати адресу», введіть назву, виберіть іконку й чергу. Картка показує, " +
                    "чи є зараз світло, коли воно зміниться, і смужку доби з позначкою поточного часу. " +
                    "Натисніть на картку, щоб змінити чи видалити адресу. Віджети й сповіщення працюють з домашньою чергою."
            )
            Faq(
                "Що означають кольори?",
                "Зелений — світло є, червоний — відключення за графіком, жовтий — можливе відключення."
            )
            Faq(
                "Звідки дані?",
                "З сайту Прикарпаттяобленерго (svitlo.oe.if.ua). Застосунок неофіційний і не пов'язаний з обленерго."
            )
            Faq(
                "Чому графік не оновлюється?",
                "Перевірте інтернет і натисніть оновлення на вкладці «Сьогодні». Якщо біля часу оновлення " +
                    "написано, що дані застарілі, показується останній збережений графік."
            )
            Faq(
                "Чому сповіщення запізнюються або не приходять?",
                "Надайте застосунку дозвіл на сповіщення і вимкніть для нього обмеження батареї " +
                    "(Налаштування → Застосунки → Світло IF → Батарея → Без обмежень)."
            )
            Faq(
                "Чи збігається графік з реальністю?",
                "Графік може змінюватись упродовж доби (аварійні відключення, зміни від обленерго). " +
                    "Застосунок підтягує оновлення приблизно кожні 15 хвилин."
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun Faq(q: String, a: String) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(q, Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text(if (open) "−" else "+", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        }
        if (open) {
            Spacer(Modifier.height(6.dp))
            Text(a, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}


// ================================================================ Оновлення

@Composable
fun UpdateBanner(info: UpdateInfo, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.primaryContainer,
        contentColor = cs.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Доступна нова версія ${info.name}", Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text("Оновити", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun UpdateCard(u: UpdateController) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    Text(
        "Версія ${Updater.currentName(c)}",
        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    val s = u.ui
    when (s) {
        is UpdateUi.Available -> {
            Text("Доступна версія ${s.info.name}", fontWeight = FontWeight.Bold)
            if (s.info.notes.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(s.info.notes.take(400), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            if (s.info.size > 0) {
                Text(
                    "Розмір: " + "%.1f".format(s.info.size / 1048576.0) + " МБ",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { u.install() }, shape = CircleShape) { Text("Завантажити оновлення") }
            Spacer(Modifier.height(4.dp))
            Text(
                "Завантаження відкриється в браузері. Відкрийте завантажений файл і натисніть «Встановити».",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
            )
        }
        else -> {
            if (s is UpdateUi.UpToDate) Text("У вас остання версія")
            if (s is UpdateUi.Checking) Text("Перевірка…")
            if (s is UpdateUi.Error) Text(s.msg, color = cs.error)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { u.check(manual = true) }, enabled = s !is UpdateUi.Checking, shape = CircleShape) {
                Text("Перевірити оновлення")
            }
        }
    }
}
