package com.vitalii.svitlo

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.time.LocalDate
import java.time.LocalDateTime

const val DEFAULT_QUEUE = "3.2"

object WidgetKeys {
    val QUEUE = stringPreferencesKey("queue")
}

suspend fun updateAllWidgets(c: Context) {
    SvitloWidget().updateAll(c)
    SvitloBarWidget().updateAll(c)
    SvitloTimeWidget().updateAll(c)
    Tick.schedule(c)
}

/** Кольори стану у віджеті — ті самі ролі, що й у застосунку (див. Theme.kt). */
private class GS(val container: ColorProvider, val content: ColorProvider, val accent: ColorProvider)

@Composable
private fun glanceState(t: SegType): GS {
    val c = GlanceTheme.colors
    return when (t) {
        SegType.ON -> GS(c.primaryContainer, c.onPrimaryContainer, c.primary)
        SegType.OFF -> GS(c.errorContainer, c.onErrorContainer, c.error)
        SegType.MAYBE -> GS(c.tertiaryContainer, c.onTertiaryContainer, c.tertiary)
        SegType.UNKNOWN -> GS(c.surfaceVariant, c.onSurfaceVariant, c.secondary)
    }
}

// ======================================================================
// Віджет 1: список сегментів. Масштабується разом із розміром.
// ======================================================================

class SvitloWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val queue = prefs[WidgetKeys.QUEUE] ?: DEFAULT_QUEUE
        val cached = ScheduleRepository.cached(context, queue)
        val now = LocalDateTime.now(KYIV)
        val base = WidgetModel.build(queue, cached, now)
        val err = ScheduleRepository.lastError(context, queue)
        val model = if (cached == null && err != null) base.copy(subtitle = err) else base
        val mode = Settings.themeMode(context)
        val alpha = Settings.widgetAlpha(context)
        provideContent {
            GlanceTheme(colors = widgetColors(mode)) { ListContent(model, mode, alpha) }
        }
    }
}

/** Чи вміститься «назва + час» в один рядок у рядку шириною widthDp. */
private fun fitsSingle(segs: List<Segment>, today: LocalDate, labelSp: Float, widthDp: Float): Boolean {
    if (segs.isEmpty()) return true
    val chars = segs.maxOf { segLabel(it.type).length + segRange(it, today).length }
    return chars * labelSp * 0.6f + 10f <= widthDp
}

@Composable
private fun SegRow(
    s: Segment, today: LocalDate, scale: Float, labelSp: Float,
    rowH: Float, gap: Float, single: Boolean
) {
    val gs = glanceState(s.type)
    val label = segLabel(s.type)
    val range = segRange(s, today)
    val iconDp = labelSp + 5f
    val boldStyle = TextStyle(color = gs.content, fontSize = labelSp.sp, fontWeight = FontWeight.Bold)
    val plainStyle = TextStyle(color = gs.content, fontSize = labelSp.sp)
    Box(modifier = GlanceModifier.fillMaxWidth().height((rowH + gap).dp).padding(bottom = gap.dp)) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(gs.container)
                .cornerRadius(16.dp)
                .padding(horizontal = (8f * scale.coerceAtMost(1.4f)).dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Image(
                provider = ImageProvider(stateIcon(s.type)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(gs.accent),
                modifier = GlanceModifier.size(iconDp.dp)
            )
            Spacer(GlanceModifier.width(6.dp))
            if (single) {
                Text(label, style = boldStyle, modifier = GlanceModifier.defaultWeight(), maxLines = 1)
                Text(range, style = plainStyle, maxLines = 1)
            } else {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(label, style = boldStyle, maxLines = 1)
                    Text(range, style = plainStyle, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ListContent(m: WidgetModel, mode: ThemeMode, alpha: Float) {
    val c = GlanceTheme.colors
    val bg = widgetBgColor(LocalContext.current, mode, alpha)
    val size = LocalSize.current
    // масштаб за меншою стороною, щоб вузький/високий і низький/широкий віджети виглядали пропорційно
    val scale = minOf(size.width.value / 140f, size.height.value / 120f).coerceIn(0.9f, 1.5f)
    val pad = 10f * scale.coerceAtMost(1.4f)
    val titleSp = (12f * scale).coerceAtMost(19f)
    val labelSp = (11f * scale).coerceAtMost(17f)
    val headerDp = titleSp * 1.4f + 4f
    val avail = (size.height.value - 2f * pad - headerDp).coerceAtLeast(20f)
    val today = LocalDate.now(KYIV)
    val gap = 4f
    val rowH0 = 32f * scale.coerceAtMost(1.4f)
    val n = (avail / (rowH0 + gap)).toInt().coerceIn(1, 6)
    val segs = m.segments.take(n)
    val rowW = size.width.value - 2f * pad - 16f * scale.coerceAtMost(1.4f) - (labelSp + 11f)
    val single = size.width.value >= 200f && fitsSingle(segs, today, labelSp, rowW)
    val rowMin = if (single) rowH0 else rowH0 * 1.25f
    val rowH = if (segs.isEmpty()) rowMin else ((avail / segs.size) - gap).coerceIn(rowMin, rowMin * 1.3f)
    val used = 2f * pad + headerDp + segs.size * (rowH + gap)
    val leftover = size.height.value - used
    val statusColor = when (m.kind) {
        Kind.ON -> c.primary
        Kind.OFF -> c.error
        Kind.NO_DATA -> c.secondary
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(bg))
            .cornerRadius(28.dp)
            .padding(pad.dp)
            .clickable(actionRunCallback<RefreshCallback>())
    ) {
        Text(
            "Черга ${m.queue}" + if (m.stale) " ⚠" else "",
            style = TextStyle(color = c.onSurface, fontSize = titleSp.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Spacer(GlanceModifier.height(4.dp))
        if (segs.isEmpty()) {
            Text(
                m.title,
                style = TextStyle(color = c.onSurface, fontSize = (labelSp + 3f).sp, fontWeight = FontWeight.Bold),
                maxLines = 2
            )
            Text(m.subtitle, style = TextStyle(color = c.onSurfaceVariant, fontSize = labelSp.sp), maxLines = 3)
        } else {
            segs.forEach { s -> SegRow(s, today, scale, labelSp, rowH, gap, single) }
            // вільне місце внизу займає короткий статус, а не порожнеча
            if (leftover >= 34f && m.shortStatus.isNotBlank()) {
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    m.shortStatus,
                    modifier = GlanceModifier.fillMaxWidth(),
                    style = TextStyle(
                        color = statusColor, fontSize = (labelSp + 2f).sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                    ),
                    maxLines = 2
                )
            }
        }
    }
}

// ======================================================================
// Віджет 2: смужка доби (плитки по годинах, блискавка поверх кольору).
// ======================================================================

data class StripInput(val outages: List<Outage>, val now: LocalDateTime)

class SvitloBarWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val queue = prefs[WidgetKeys.QUEUE] ?: DEFAULT_QUEUE
        val cached = ScheduleRepository.cached(context, queue)
        val now = LocalDateTime.now(KYIV)
        val model = WidgetModel.build(queue, cached, now)
        val outs = cached?.takeIf { now.toLocalDate() in it.parsed.days }?.parsed?.outages ?: emptyList()
        val mode = Settings.themeMode(context)
        val alpha = Settings.widgetAlpha(context)
        provideContent {
            GlanceTheme(colors = widgetColors(mode)) { BarContent(model, StripInput(outs, now), mode, alpha) }
        }
    }
}

@Composable
private fun BarContent(m: WidgetModel, input: StripInput, mode: ThemeMode, alpha: Float) {
    val c = GlanceTheme.colors
    val bg = widgetBgColor(LocalContext.current, mode, alpha)
    val size = LocalSize.current
    val d = LocalContext.current.resources.displayMetrics.density
    val padDp = 12f
    val fs = (size.width.value / 22f).coerceIn(11f, 16f)
    val headerDp = fs * 1.5f + 4f
    val wDp = (size.width.value - 2f * padDp).coerceAtLeast(60f)
    val availH = (size.height.value - 2f * padDp - headerDp).coerceAtLeast(34f)
    val gap = 4f
    val rowMin = 28f
    // низький віджет (1×N): смужка займає всю висоту. Високий (2×N): смужка має обмежену висоту,
    // а решту місця займають рядки найближчих подій
    val tall = availH >= 120f
    val stripH = if (!tall) availH else (wDp * 0.2f).coerceIn(64f, availH - (rowMin + gap))
    val n = if (tall) ((availH - stripH - gap) / (rowMin + gap)).toInt().coerceIn(0, 4) else 0
    val today = input.now.toLocalDate()
    val segs = m.segments.take(n)
    val labelSp = (fs - 1f).coerceAtLeast(11f)
    val single = size.width.value >= 200f && fitsSingle(segs, today, labelSp, wDp - 16f - (labelSp + 11f))
    val wPx = (wDp * d).toInt().coerceIn(60, 1800)
    val hPx = (stripH * d).toInt().coerceIn(40, 900)
    val bmp = remember(wPx, hPx, input) { StripRenderer.render(wPx, hPx, d, input.outages, input.now) }

    val statusColor = when (m.kind) {
        Kind.ON -> c.primary
        Kind.OFF -> c.error
        Kind.NO_DATA -> c.secondary
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(bg))
            .cornerRadius(28.dp)
            .padding(padDp.dp)
            .clickable(actionRunCallback<RefreshCallback>())
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Text(
                "Черга ${m.queue}" + if (m.stale) " ⚠" else "",
                style = TextStyle(color = c.onSurface, fontSize = fs.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Text(
                m.shortStatus,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(
                    color = statusColor, fontSize = fs.sp,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.End
                ),
                maxLines = 1
            )
        }
        Spacer(GlanceModifier.height(gap.dp))
        Image(
            provider = ImageProvider(bmp),
            contentDescription = "Графік доби",
            modifier = GlanceModifier.fillMaxWidth().height(stripH.dp),
            contentScale = ContentScale.FillBounds
        )
        if (segs.isNotEmpty()) {
            Spacer(GlanceModifier.height(gap.dp))
            segs.forEach { s -> SegRow(s, today, 1f, labelSp, rowMin, gap, single) }
        }
    }
}

// ======================================================================

class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAllWidgets(context)
        Scheduler.refreshNow(context)
    }
}

class SvitloWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SvitloWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Scheduler.start(context)
    }
}

class SvitloBarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SvitloBarWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Scheduler.start(context)
        Tick.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Tick.schedule(context) // скасує будильник, якщо смужок більше немає
    }
}

// ======================================================================
// Віджет 3: «великий час». Адаптивний: від вузької смужки 2×1 до високої картки з деталями.
//   h < 90      — горизонтально: значок + статус + час
//   h ≥ 90      — вертикально: статус, великий час, черга
//   h ≥ 175     — + текст «коли наступна подія»
//   h ≥ 235     — + смужка доби з годинами
//   h ≥ 300     — + найближчі відрізки списком
// ======================================================================

class SvitloTimeWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val queue = prefs[WidgetKeys.QUEUE] ?: DEFAULT_QUEUE
        val cached = ScheduleRepository.cached(context, queue)
        val now = LocalDateTime.now(KYIV)
        val model = WidgetModel.build(queue, cached, now)
        val outs = cached?.takeIf { now.toLocalDate() in it.parsed.days }?.parsed?.outages ?: emptyList()
        val mode = Settings.themeMode(context)
        val alpha = Settings.widgetAlpha(context)
        provideContent {
            GlanceTheme(colors = widgetColors(mode)) { TimeContent(model, StripInput(outs, now), mode, alpha) }
        }
    }
}

@Composable
private fun GlanceBadge(accent: ColorProvider, icon: Int, sizeDp: Float) {
    Box(
        modifier = GlanceModifier.size(sizeDp.dp).background(accent).cornerRadius((sizeDp / 2f).dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
            modifier = GlanceModifier.size((sizeDp * 0.55f).dp)
        )
    }
}

@Composable
private fun TimeContent(m: WidgetModel, input: StripInput, mode: ThemeMode, alpha: Float) {
    val c = GlanceTheme.colors
    val bg = widgetBgColor(LocalContext.current, mode, alpha)
    val size = LocalSize.current
    val w = size.width.value
    val h = size.height.value
    val d = LocalContext.current.resources.displayMetrics.density
    val time = Regex("""\d{1,2}:\d{2}""").find(m.shortStatus)?.value
    val accent = when (m.kind) {
        Kind.ON -> c.primary
        Kind.OFF -> c.error
        Kind.NO_DATA -> c.secondary
    }
    val icon = when (m.kind) {
        Kind.ON -> R.drawable.ic_flash_on
        Kind.OFF -> R.drawable.ic_flash_off
        Kind.NO_DATA -> R.drawable.ic_warning
    }
    val label = when (m.kind) {
        Kind.ON -> "Світло є"
        Kind.OFF -> "Світла немає"
        Kind.NO_DATA -> "Немає даних"
    }

    if (h < 90f) {
        // ---- компактний горизонтальний варіант (1 рядок) ----
        val pad = 8f
        val b = (h - 2f * pad).coerceIn(24f, 40f)
        val textW = (w - 2f * pad - b - 8f).coerceAtLeast(30f)
        val tFull = textW / 6.2f
        val tShort = textW / 3.0f
        val full = time != null && tFull >= 15f
        val tSp = (if (full) tFull else tShort).coerceAtMost((h - 2f * pad) * 0.5f).coerceIn(12f, 34f)
        val lblSp = (tSp * 0.5f).coerceIn(9f, 12f)
        val lbl = when {
            time == null -> label
            full -> label
            m.kind == Kind.ON -> "Світло до"
            m.kind == Kind.OFF -> "Немає до"
            else -> label
        }
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(bg))
                .cornerRadius(22.dp)
                .padding(pad.dp)
                .clickable(actionRunCallback<RefreshCallback>()),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            GlanceBadge(accent, icon, b)
            Spacer(GlanceModifier.width(8.dp))
            Column {
                Text(
                    lbl,
                    style = TextStyle(color = c.onSurfaceVariant, fontSize = lblSp.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    if (time == null) m.title else if (full) "до $time" else time,
                    style = TextStyle(
                        color = c.onSurface,
                        fontSize = (if (time == null) 13f else tSp).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }
    } else {
        // ---- вертикальний варіант, що росте разом із висотою ----
        val pad = if (h < 130f) 10f else 14f
        val b = if (h < 130f) 26f else 32f
        val small = if (h < 130f) 11f else 13f
        val showUntil = h >= 130f
        val showSub = h >= 175f
        val showStrip = h >= 235f && w >= 140f
        val stripH = 44f
        val segN = if (h >= 300f) (((h - 300f) / 34f).toInt().coerceIn(0, 2) + 1) else 0
        val segs = m.segments.take(segN)
        val fixed = b + 10f + small * 1.4f +
            (if (showUntil) small * 1.4f else 0f) +
            (if (showSub) 32f else 0f) +
            (if (showStrip) stripH + 6f else 0f) +
            segs.size * 32f
        val tH = (h - 2f * pad - fixed) / 1.25f
        val wFit = (w - 2f * pad) / 3.0f
        val timeSp = minOf(tH, wFit, 72f).coerceAtLeast(16f)
        val today = input.now.toLocalDate()
        val wPx = ((w - 2f * pad) * d).toInt().coerceIn(60, 1800)
        val hPx = (stripH * d).toInt().coerceIn(40, 900)
        val bmp = if (showStrip) remember(wPx, hPx, input) { StripRenderer.render(wPx, hPx, d, input.outages, input.now) } else null

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(bg))
                .cornerRadius(28.dp)
                .padding(pad.dp)
                .clickable(actionRunCallback<RefreshCallback>())
        ) {
            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                GlanceBadge(accent, icon, b)
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    label,
                    style = TextStyle(color = c.onSurfaceVariant, fontSize = small.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
            Spacer(GlanceModifier.defaultWeight())
            if (time != null) {
                if (showUntil) {
                    Text(if (m.shortStatus.endsWith("завтра")) "до · завтра" else "до", style = TextStyle(color = c.onSurfaceVariant, fontSize = (small + 1f).sp))
                }
                Text(
                    if (showUntil) time else "до $time",
                    style = TextStyle(
                        color = c.onSurface,
                        fontSize = (if (showUntil) timeSp else minOf(timeSp, (w - 2f * pad) / 4.6f)).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            } else {
                Text(
                    m.title,
                    style = TextStyle(color = c.onSurface, fontSize = (small + 5f).sp, fontWeight = FontWeight.Bold),
                    maxLines = 2
                )
            }
            Text(
                "Черга ${m.queue}" + if (m.stale) " ⚠" else "",
                style = TextStyle(color = c.onSurfaceVariant, fontSize = small.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            if (showSub) {
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    m.subtitle,
                    style = TextStyle(color = c.onSurfaceVariant, fontSize = (small - 1f).sp),
                    maxLines = 2
                )
            }
            if (bmp != null) {
                Spacer(GlanceModifier.height(6.dp))
                Image(
                    provider = ImageProvider(bmp),
                    contentDescription = "Графік доби",
                    modifier = GlanceModifier.fillMaxWidth().height(stripH.dp),
                    contentScale = ContentScale.FillBounds
                )
            }
            if (segs.isNotEmpty()) {
                Spacer(GlanceModifier.height(4.dp))
                segs.forEach { sg -> SegRow(sg, today, 1f, 12f, 28f, 4f, w >= 200f) }
            }
        }
    }
}

class SvitloTimeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SvitloTimeWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Scheduler.start(context)
    }
}
