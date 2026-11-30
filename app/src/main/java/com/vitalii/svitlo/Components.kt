package com.vitalii.svitlo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalDateTime

/** «Крапля» — трохи нерівна округла форма для значків станів та іконок. */
val BlobShape = RoundedCornerShape(
    topStartPercent = 42, topEndPercent = 58, bottomEndPercent = 55, bottomStartPercent = 45
)

private val BOLT = floatArrayOf(
    0.60f, 0.00f, 0.20f, 0.56f, 0.47f, 0.56f, 0.38f, 1.00f, 0.80f, 0.40f, 0.53f, 0.40f, 0.68f, 0.00f
)

/**
 * Смужка доби з 24 плиток-годин. Кожна година ділиться навпіл (по 30 хв): якщо відключення
 * зачіпає лише половину — закрашується тільки вона. На відключених годинах лишається блискавка.
 */
@Composable
fun HourStrip(
    outs: List<Outage>?,
    day: LocalDate,
    now: LocalDateTime?,
    height: Dp,
    radius: Dp,
    bolt: Boolean = true,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val onC = cs.primaryContainer
    val offC = cs.error
    val maybeC = cs.tertiary
    val unkC = cs.surfaceVariant
    val ink = cs.onSurface
    val types = remember(outs, day) { List(48) { slotType(outs, day.atTime(it / 2, (it % 2) * 30)) } }
    Canvas(modifier.fillMaxWidth().height(height)) {
        val gap = 2.dp.toPx()
        val w = (size.width - gap * 23) / 24f
        val r = radius.toPx()
        for (h in 0 until 24) {
            val x = h * (w + gap)
            val path = Path().apply {
                addRoundRect(RoundRect(x, 0f, x + w, size.height, CornerRadius(r, r)))
            }
            var bad = false
            clipPath(path) {
                drawRect(onC, Offset(x, 0f), Size(w, size.height))
                for (half in 0..1) {
                    val col = when (types[h * 2 + half]) {
                        SegType.OFF -> { bad = true; offC }
                        SegType.MAYBE -> { bad = true; maybeC }
                        SegType.UNKNOWN -> unkC
                        else -> null
                    }
                    if (col != null) drawRect(col, Offset(x + half * w / 2f, 0f), Size(w / 2f, size.height))
                }
            }
            if (bolt && bad) {
                val s = minOf(w * 0.75f, size.height * 0.62f)
                val cx = x + w / 2f
                val cy = size.height / 2f
                val bp = Path()
                for (i in 0 until 7) {
                    val px = cx + (BOLT[i * 2] - 0.5f) * s
                    val py = cy + (BOLT[i * 2 + 1] - 0.5f) * s
                    if (i == 0) bp.moveTo(px, py) else bp.lineTo(px, py)
                }
                bp.close()
                drawPath(bp, Color.White.copy(alpha = 0.95f))
            }
        }
        if (now != null) {
            val x = size.width * (now.hour * 60 + now.minute) / 1440f
            drawLine(
                ink, Offset(x, -4.dp.toPx()), Offset(x, size.height + 4.dp.toPx()),
                strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round
            )
        }
    }
}

/** Плаваюча нижня панель-«пігулка»: активна вкладка розгортається з підписом. */
@Composable
fun FloatingNav(selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val bg = if (dark) Color(0xFF3A3C40) else Color(0xFF2B2926)
    val activeBg = if (dark) Color(0xFFF3F2EF) else Color(0xFFF2EFEA)
    val activeInk = if (dark) Color(0xFF1A1B1D) else Color(0xFF25231F)
    val idle = if (dark) Color(0xFFB8B6B0) else Color(0xFFB9B5AD)
    val items = listOf(
        "Сьогодні" to R.drawable.ic_flash_on,
        "Адреси" to R.drawable.ic_place,
        "Графік" to R.drawable.ic_grid,
        "Налаштування" to R.drawable.ic_tune
    )
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = bg,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                items.forEachIndexed { i, (label, icon) ->
                    val sel = selected == i
                    val wgt by animateFloatAsState(if (sel) 2.3f else 1f, label = "navWeight")
                    Row(
                        Modifier
                            .weight(wgt)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(if (sel) activeBg else Color.Transparent)
                            .clickable { onSelect(i) },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painterResource(icon), contentDescription = label,
                            tint = if (sel) activeInk else idle, modifier = Modifier.size(24.dp)
                        )
                        if (sel) {
                            Spacer(Modifier.width(8.dp))
                            Text(label, color = activeInk, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Сучасний перемикач: широка «пігулка», круглий повзунок із галочкою. */
@Composable
fun SvitloSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val track by animateColorAsState(if (checked) cs.primary else cs.surfaceVariant, label = "swTrack")
    val x by animateDpAsState(if (checked) 26.dp else 4.dp, label = "swKnob")
    Box(
        Modifier
            .size(width = 54.dp, height = 32.dp)
            .clip(CircleShape)
            .background(track)
            .clickable { onChange(!checked) }
    ) {
        Box(
            Modifier
                .offset(x = x, y = 4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                val tick = cs.primary
                Canvas(Modifier.size(12.dp)) {
                    val sw = 2.2.dp.toPx()
                    drawLine(tick, Offset(size.width * 0.12f, size.height * 0.55f), Offset(size.width * 0.40f, size.height * 0.82f), sw, StrokeCap.Round)
                    drawLine(tick, Offset(size.width * 0.40f, size.height * 0.82f), Offset(size.width * 0.90f, size.height * 0.20f), sw, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(subtitle, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        SvitloSwitch(checked, onChange)
    }
}

/** «Пігулка»-вибір (замість FilterChip). */
@Composable
fun RowScope.PillChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .weight(1f)
            .height(38.dp)
            .clip(CircleShape)
            .background(if (selected) cs.onSurface else cs.surfaceVariant)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, maxLines = 1, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
            color = if (selected) cs.surface else cs.onSurface, textAlign = TextAlign.Center
        )
    }
}

/** Сегментований перемикач (тема тощо). */
@Composable
fun Segmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(cs.surfaceVariant).padding(4.dp)
    ) {
        labels.forEachIndexed { i, l ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(if (sel) cs.onSurface else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    l, maxLines = 1, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                    color = if (sel) cs.surface else cs.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SvitloSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onFinished: () -> Unit,
    range: ClosedFloatingPointRange<Float>,
    steps: Int
) {
    val cs = MaterialTheme.colorScheme
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onFinished,
        valueRange = range,
        steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = cs.onSurface,
            activeTrackColor = cs.onSurface,
            inactiveTrackColor = cs.surfaceVariant,
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent
        ),
        thumb = {
            Box(Modifier.size(width = 8.dp, height = 30.dp).clip(RoundedCornerShape(4.dp)).background(cs.onSurface))
        }
    )
}
