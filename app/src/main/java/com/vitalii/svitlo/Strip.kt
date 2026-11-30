package com.vitalii.svitlo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.time.LocalDateTime

/**
 * Смужка доби: 24 плитки-години (кожна поділена навпіл по 30 хв), блискавка поверх кольору.
 * Колір «світло є» — напівпрозорий нейтральний, тому однаково добре виглядає на світлому й темному фоні.
 * Червона плитка + перекреслена біла блискавка — немає світла; половинка плитки + жовта/біла блискавка —
 * відключення лише на 30 хв; синя риска з трикутником — «зараз». Підписи горизонтальні, крок за шириною.
 */
object StripRenderer {
    private val ON_TILE = 0x2E8A8F98
    private val OFF = 0xFFE5484D.toInt()
    private val MAYBE = 0xFFF0A100.toInt()
    private val WHITE = 0xFFFFFFFF.toInt()
    private val OUTLINE = 0xFF8A1C16.toInt()
    private val LABEL = 0xFF7A7F87.toInt()
    private val MARK = 0xFF2979FF.toInt()

    // Контур блискавки в одиничному квадраті.
    private val BOLT = floatArrayOf(
        0.60f, 0.00f, 0.20f, 0.56f, 0.47f, 0.56f, 0.38f, 1.00f, 0.80f, 0.40f, 0.53f, 0.40f, 0.68f, 0.00f
    )

    fun render(wPx: Int, hPx: Int, d: Float, outs: List<Outage>, now: LocalDateTime): Bitmap {
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        val left = d
        val right = wPx - d
        val cellW = (right - left) / 24f
        val cellDp = cellW / d
        val textDp = (cellDp * 0.62f).coerceIn(8f, 11f)
        val labelH = textDp * 1.5f * d
        val top = labelH
        val bottom = hPx - d
        val cellH = bottom - top
        val gap = maxOf(1f, 0.8f * d)
        val radius = minOf(minOf(cellW, cellH) * 0.32f, 5f * d)
        val day = now.toLocalDate()

        for (h in 0 until 24) {
            val x0 = left + h * cellW + gap / 2f
            val x1 = left + (h + 1) * cellW - gap / 2f
            val mid = (x0 + x1) / 2f
            val rect = RectF(x0, top, x1, bottom)

            p.style = Paint.Style.FILL
            p.color = ON_TILE
            c.drawRoundRect(rect, radius, radius, p)

            val a = slotType(outs, day.atTime(h, 0))
            val b = slotType(outs, day.atTime(h, 30))
            val offA = a == SegType.OFF || a == SegType.MAYBE
            val offB = b == SegType.OFF || b == SegType.MAYBE

            if (offA || offB) {
                c.save()
                c.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
                if (offA) {
                    p.color = if (a == SegType.OFF) OFF else MAYBE
                    c.drawRect(x0, top, mid, bottom, p)
                }
                if (offB) {
                    p.color = if (b == SegType.OFF) OFF else MAYBE
                    c.drawRect(mid, top, x1, bottom, p)
                }
                c.restore()

                if (cellW >= 7f * d) {
                    val size = minOf(x1 - x0, cellH) * 0.62f
                    drawIcon(c, p, (x0 + x1) / 2f, top + cellH / 2f, size, partial = !(offA && offB))
                }
            }
        }

        // підписи годин (горизонтальні, крок за шириною)
        val minGapDp = textDp * 1.9f
        val step = listOf(1, 2, 3, 4, 6).firstOrNull { cellDp * it >= minGapDp } ?: 6
        val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        tp.textSize = textDp * d
        tp.color = LABEL
        val baseline = labelH - 0.45f * textDp * d
        var hh = 0
        while (hh <= 24) {
            val x = left + hh * cellW
            tp.textAlign = when (hh) {
                0 -> Paint.Align.LEFT
                24 -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            c.drawText("%02d".format(hh), x, baseline, tp)
            hh += step
        }

        // поточний момент
        val mins = now.hour * 60 + now.minute
        val mx = left + mins / 1440f * (right - left)
        p.style = Paint.Style.FILL
        p.color = MARK
        c.drawRoundRect(RectF(mx - 1.2f * d, top - 2f * d, mx + 1.2f * d, bottom + 1f * d), d, d, p)
        c.drawPath(
            Path().apply {
                moveTo(mx - 5f * d, top - 2f * d)
                lineTo(mx + 5f * d, top - 2f * d)
                lineTo(mx, top + 5f * d)
                close()
            },
            p
        )
        return bmp
    }

    private fun drawIcon(c: Canvas, p: Paint, cx: Float, cy: Float, size: Float, partial: Boolean) {
        val x0 = cx - size / 2f
        val y0 = cy - size / 2f
        val path = Path()
        for (i in 0 until 7) {
            val px = x0 + BOLT[2 * i] * size
            val py = y0 + BOLT[2 * i + 1] * size
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()

        p.style = Paint.Style.FILL
        p.color = WHITE
        c.drawPath(path, p)
        if (partial) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = size * 0.07f
            p.color = OUTLINE
            c.drawPath(path, p)
            return
        }

        // перекреслення: «розріз» кольором плитки + біла лінія
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        val sx0 = x0 + 0.05f * size
        val sy0 = y0 + 0.05f * size
        val sx1 = x0 + 0.95f * size
        val sy1 = y0 + 0.95f * size
        p.strokeWidth = size * 0.24f
        p.color = OFF
        c.drawLine(sx0, sy0, sx1, sy1, p)
        p.strokeWidth = size * 0.10f
        p.color = WHITE
        c.drawLine(sx0, sy0, sx1, sy1, p)
        p.strokeCap = Paint.Cap.BUTT
    }
}
