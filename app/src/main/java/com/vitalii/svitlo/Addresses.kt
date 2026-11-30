package com.vitalii.svitlo

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.util.UUID

// ================================================================ Дані

data class Address(val id: String, val name: String, val icon: String, val queue: String)

object AddressStore {
    private fun prefs(c: Context) = c.getSharedPreferences("addresses", Context.MODE_PRIVATE)

    fun load(c: Context): List<Address> {
        val raw = prefs(c).getString("list", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Address(o.getString("id"), o.getString("name"), o.optString("icon", "home"), o.getString("queue"))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(c: Context, list: List<Address>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("queue", it.queue))
        }
        prefs(c).edit().putString("list", arr.toString()).apply()
    }

    fun queues(c: Context): Set<String> = load(c).map { it.queue }.toSet()
}

class IconDef(val id: String, val label: String, val path: String)

object AddressIcons {
    val all = listOf(
        IconDef("home", "Дім", "M4 11l8-7 8 7v9a1 1 0 0 1-1 1h-4v-6h-6v6H5a1 1 0 0 1-1-1z"),
        IconDef("work", "Робота", "M4 8h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1zM9 8V6a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M3 13h18"),
        IconDef("building", "Будівля", "M5 21V4a1 1 0 0 1 1-1h8a1 1 0 0 1 1 1v17M15 9h3a1 1 0 0 1 1 1v11M3 21h18M9 7h2M9 11h2M9 15h2"),
        IconDef("family", "Сім'я", "M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM3 20a6 6 0 0 1 12 0M16 5.5a3 3 0 0 1 0 5.5M18 14a6 6 0 0 1 3 6"),
        IconDef("shop", "Магазин", "M3 4h2l2.4 10.2a1 1 0 0 0 1 .8h8.8a1 1 0 0 0 1-.8L20 8H6M9 19.5h.01M17 19.5h.01"),
        IconDef("car", "Гараж", "M5 16v-4l2-5h10l2 5v4M3 16h18M7 16v2M17 16v2M7 12h10"),
        IconDef("cafe", "Кафе", "M5 8h11v6a4 4 0 0 1-4 4H9a4 4 0 0 1-4-4zM16 9h2a2 2 0 0 1 0 4h-2M8 3v2M12 3v2"),
        IconDef("star", "Улюблене", "M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z"),
        IconDef("heart", "Серце", "M12 20s-7-4.5-8.5-9A4.5 4.5 0 0 1 12 7a4.5 4.5 0 0 1 8.5 4C19 15.5 12 20 12 20z"),
        IconDef("school", "Школа", "M3 10l9-5 9 5-9 5zM7 12.5V17c0 1.5 2.2 3 5 3s5-1.5 5-3v-4.5")
    )

    fun pathOf(id: String): String = (all.firstOrNull { it.id == id } ?: all[0]).path
}

@Composable
fun AddressIcon(id: String, tint: Color, boxSize: Dp = 26.dp) {
    val path = remember(id) { PathParser().parsePathString(AddressIcons.pathOf(id)).toPath() }
    Canvas(Modifier.size(boxSize)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// ================================================================ Стан адреси

class AddrState(
    val type: SegType,
    val title: String,
    val whenText: String,
    val nextText: String,
    val cells: List<SegType>
)

fun addressState(cached: Cached?, now: LocalDateTime): AddrState {
    val today = now.toLocalDate()
    if (cached == null || today !in cached.parsed.days) {
        return AddrState(
            SegType.UNKNOWN, "Немає даних", "",
            if (cached == null) "Оновіть дані на вкладці «Сьогодні»" else "Графік на сьогодні ще не опубліковано",
            List(24) { SegType.UNKNOWN }
        )
    }
    val outs = cached.parsed.outages
    val segs = daySegments(outs, today)
    val cur = segs.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
    val nextSeg = segs.firstOrNull { it.start.isAfter(now) && it.type != SegType.ON && it.type != SegType.UNKNOWN }
    val cells = (0 until 24).map { h ->
        val a = slotType(outs, today.atTime(h, 0))
        val b = slotType(outs, today.atTime(h, 30))
        when {
            a == SegType.OFF || b == SegType.OFF -> SegType.OFF
            a == SegType.MAYBE || b == SegType.MAYBE -> SegType.MAYBE
            else -> a
        }
    }
    return when (cur?.type) {
        SegType.OFF -> AddrState(
            SegType.OFF, "Світла немає", "до ${hhmmEnd(cur!!.end)}",
            "Увімкнуть через ${fmtDuration(now, cur!!.end)}", cells
        )
        SegType.MAYBE -> AddrState(
            SegType.MAYBE, "Можливе відключення", "до ${hhmmEnd(cur!!.end)}",
            "Закінчується через ${fmtDuration(now, cur!!.end)}", cells
        )
        SegType.ON -> if (nextSeg != null) {
            AddrState(
                SegType.ON, "Світло є", fmtUntil(nextSeg.start, today),
                (if (nextSeg.type == SegType.OFF) "Відключення" else "Можливе відключення") +
                    " через ${fmtDuration(now, nextSeg.start)}",
                cells
            )
        } else {
            AddrState(SegType.ON, "Світло є", "", "Більше відключень сьогодні немає", cells)
        }
        else -> AddrState(SegType.UNKNOWN, "Немає даних", "", "Графік на цей час невідомий", cells)
    }
}

// ================================================================ Екран

@Composable
fun AddressesScreen(data: Map<String, Cached?>, now: LocalDateTime, home: String, version: Int, onChanged: () -> Unit) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var list by remember { mutableStateOf(AddressStore.load(c)) }
    // домашня адреса: завжди перша, її черга — це «Домашня черга» з налаштувань
    val homeAddr = remember(version, home) { Address("home", Settings.homeName(c), Settings.homeIcon(c), home) }
    var editing by remember { mutableStateOf<Address?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun persist(n: List<Address>) {
        list = n
        AddressStore.save(c, n)
        onChanged()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)
    ) {
        Text(
            "Адреси", Modifier.padding(start = 8.dp),
            fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp
        )
        Text(
            "${list.size + 1} " + pluralUa(list.size + 1, "адреса", "адреси", "адрес"),
            Modifier.padding(start = 8.dp),
            color = cs.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(14.dp))

        AddressCard(homeAddr, addressState(data[homeAddr.queue], now), now, isHome = true, outs = todayOuts(data[homeAddr.queue], now)) { editing = homeAddr }
        Spacer(Modifier.height(10.dp))
        if (list.isEmpty()) {
            Text(
                "Додайте інші місця: роботу, дім батьків — і одразу бачите, де є світло.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Spacer(Modifier.height(10.dp))
        }
        list.forEach { a ->
            AddressCard(a, addressState(data[a.queue], now), now, isHome = false, outs = todayOuts(data[a.queue], now)) { editing = a }
            Spacer(Modifier.height(10.dp))
        }

        Button(
            onClick = { creating = true },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = cs.surfaceVariant, contentColor = cs.onSurface),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("+  Додати адресу", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
    }

    if (creating) {
        AddressSheet(
            initial = null,
            onSave = { persist(list + it); creating = false },
            onDelete = null,
            onDismiss = { creating = false }
        )
    }
    editing?.let { cur ->
        if (cur.id == "home") {
            AddressSheet(
                initial = cur,
                isHome = true,
                onSave = { upd ->
                    Settings.setHomeProfile(c, upd.name, upd.icon)
                    Settings.setHomeQueue(c, upd.queue)
                    editing = null
                    onChanged()
                },
                onDelete = null,
                onDismiss = { editing = null }
            )
        } else {
            AddressSheet(
                initial = cur,
                onSave = { upd -> persist(list.map { if (it.id == cur.id) upd else it }); editing = null },
                onDelete = { persist(list.filter { it.id != cur.id }); editing = null },
                onDismiss = { editing = null }
            )
        }
    }
}

private fun todayOuts(cached: Cached?, now: LocalDateTime): List<Outage>? =
    cached?.takeIf { now.toLocalDate() in it.parsed.days }?.parsed?.outages

@Composable
private fun AddressCard(
    a: Address, st: AddrState, now: LocalDateTime, isHome: Boolean,
    outs: List<Outage>?, onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sc = stateColorsOf(cs, st.type)
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = cs.surface,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).clickable { onClick() }
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(BlobShape).background(cs.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    AddressIcon(a.icon, cs.onSurface)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    Text(
                        "Черга ${a.queue}" + if (isHome) " · домашня" else "",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant
                    )
                }
                Text(
                    st.title, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                    color = sc.content, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(sc.container).padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            if (st.whenText.isNotEmpty()) {
                val parts = st.whenText.split(" ", limit = 2)
                val tail = parts.getOrNull(1)?.substringAfter(" ", "") ?: ""
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Bottom) {
                    if (parts.size == 2) {
                        Text(
                            parts[0], fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (parts.size == 2) parts[1].substringBefore(" ") else st.whenText,
                        fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1.4).sp, maxLines = 1
                    )
                    if (tail.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tail, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
            }
            Text(
                st.nextText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
            Box(Modifier.padding(top = 14.dp, bottom = 3.dp)) {
                HourStrip(outs, now.toLocalDate(), now, 10.dp, 4.dp, bolt = false)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddressSheet(
    initial: Address?,
    isHome: Boolean = false,
    onSave: (Address) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var icon by remember { mutableStateOf(initial?.icon ?: "home") }
    var queue by remember { mutableStateOf(initial?.queue ?: Settings.homeQueue(c)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                if (isHome) "Домашня адреса" else if (initial == null) "Нова адреса" else "Редагувати адресу",
                fontSize = 20.sp, fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 30) name = it },
                label = { Text("Назва") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Іконка", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant)
            AddressIcons.all.chunked(5).forEach { rowIcons ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowIcons.forEach { d ->
                        val sel = d.id == icon
                        Box(
                            Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (sel) cs.primaryContainer else cs.surfaceVariant)
                                .then(if (sel) Modifier.border(1.5.dp, cs.primary, RoundedCornerShape(14.dp)) else Modifier)
                                .clickable { icon = d.id },
                            contentAlignment = Alignment.Center
                        ) {
                            AddressIcon(d.id, if (sel) cs.primary else cs.onSurfaceVariant)
                        }
                    }
                }
            }
            Text("Черга", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant)
            ALL_QUEUES.chunked(6).forEach { rowQ ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowQ.forEach { q ->
                        val sel = q == queue
                        Box(
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) cs.primaryContainer else cs.surfaceVariant)
                                .then(if (sel) Modifier.border(1.5.dp, cs.primary, RoundedCornerShape(12.dp)) else Modifier)
                                .clickable { queue = q },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                q, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = if (sel) cs.primary else cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Text(
                (if (isHome) "Це ваша домашня черга: вона використовується у вкладці «Сьогодні», віджетах і сповіщеннях. " else "") +
                    "Номер черги можна подивитися в договорі, на рахунку за світло або на сайті обленерго.",
                fontSize = 12.sp, color = cs.onSurfaceVariant
            )
            Button(
                onClick = {
                    onSave(Address(initial?.id ?: UUID.randomUUID().toString(), name.trim(), icon, queue))
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Text("Зберегти", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = cs.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Видалити адресу")
                }
            }
        }
    }
}
