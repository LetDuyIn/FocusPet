package com.midterm.petfocus.ui.pet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

/**
 * Căn phòng của mèo, vẽ tay bằng Canvas: tường, cửa sổ, sàn gỗ, đồng hồ treo tường,
 * bát ăn và cuộn len. Cửa sổ đổi theo giờ thật (ngày / hoàng hôn / đêm),
 * bát ăn vơi theo chỉ số No bụng, cuộn len to nhỏ theo Vui vẻ.
 *
 * Mọi toạ độ viết theo khung thiết kế rộng 300 đơn vị, nhân với [u] khi vẽ.
 */
class RoomView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Màu tường; null = màu gỗ mộc mặc định. Đổi bằng phông nền mua ở cửa hàng. */
    var wallColor: Int? = null
        set(value) { field = value; invalidate() }

    var hunger = 100f
        set(value) { field = value; invalidate() }
    var happiness = 100f
        set(value) { field = value; invalidate() }

    private val ink = Color.parseColor("#2E2A3B")
    private val defaultWall = Color.parseColor("#F3DDBE")
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()
    private var u = 1f

    private enum class Sky { DAY, DUSK, NIGHT }

    private fun skyNow(): Sky = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 7..15 -> Sky.DAY
        5, 6, 16, 17, 18 -> Sky.DUSK
        else -> Sky.NIGHT
    }

    override fun onDraw(canvas: Canvas) {
        u = width / 300f
        val floorY = height * 0.7f
        drawWall(canvas, floorY)
        drawClock(canvas)
        drawWindow(canvas)
        drawFloor(canvas, floorY)
        drawRug(canvas, floorY)
        drawYarn(canvas, floorY)
        drawBowl(canvas, floorY)
    }

    private fun stroke(w: Float, c: Int = ink) {
        line.strokeWidth = w * u
        line.color = c
    }

    private fun drawWall(c: Canvas, floorY: Float) {
        val wall = wallColor ?: defaultWall
        fill.color = wall
        c.drawRect(0f, 0f, width.toFloat(), floorY, fill)
        // Sọc giấy dán tường: đậm hơn tường một chút
        stroke(6f, ColorUtils.blendARGB(wall, Color.BLACK, 0.035f))
        var x = 12f * u
        while (x < width) { c.drawLine(x, 0f, x, floorY, line); x += 26f * u }
    }

    /** Đồng hồ treo tường chỉ giờ thật. */
    private fun drawClock(c: Canvas) {
        val cx = 44f * u; val cy = 112f * u; val r = 16f * u
        fill.color = Color.parseColor("#FFFDF8")
        c.drawCircle(cx, cy, r, fill)
        stroke(2.5f); c.drawCircle(cx, cy, r, line)
        val cal = Calendar.getInstance()
        val min = cal.get(Calendar.MINUTE)
        val hour = cal.get(Calendar.HOUR) + min / 60f
        fun hand(angleDeg: Float, len: Float, w: Float) {
            val a = Math.toRadians((angleDeg - 90).toDouble())
            stroke(w)
            c.drawLine(cx, cy, cx + (cos(a) * len * u).toFloat(), cy + (sin(a) * len * u).toFloat(), line)
        }
        hand(hour * 30f, 9f, 2.5f)
        hand(min * 6f, 13f, 1.8f)
        fill.color = ink
        c.drawCircle(cx, cy, 2f * u, fill)
    }

    private fun drawWindow(c: Canvas) {
        val l = 186f * u; val t = 20f * u; val r = 274f * u; val b = 98f * u
        val sky = skyNow()
        c.save()
        rect.set(l, t, r, b)
        c.clipRect(rect)
        when (sky) {
            Sky.DAY -> {
                fill.color = Color.parseColor("#BFE3F7"); c.drawRect(rect, fill)
                fill.color = Color.parseColor("#FFD27A"); c.drawCircle(250f * u, 42f * u, 11f * u, fill)
                fill.color = Color.WHITE
                c.drawCircle(206f * u, 70f * u, 8f * u, fill)
                c.drawCircle(216f * u, 66f * u, 10f * u, fill)
                c.drawCircle(228f * u, 71f * u, 7f * u, fill)
                fill.color = Color.parseColor("#9CCB86")
            }
            Sky.DUSK -> {
                fill.color = Color.parseColor("#F7A66B"); c.drawRect(rect, fill)
                fill.color = Color.parseColor("#F48C6A"); c.drawRect(l, t, r, t + 34f * u, fill)
                fill.color = Color.parseColor("#FFD27A"); c.drawCircle(244f * u, 76f * u, 12f * u, fill)
                fill.color = Color.parseColor("#C46A5A")
            }
            Sky.NIGHT -> {
                fill.color = Color.parseColor("#2F3A6B"); c.drawRect(rect, fill)
                fill.color = Color.parseColor("#FFF3C4")
                c.drawCircle(248f * u, 42f * u, 10f * u, fill)
                fill.color = Color.parseColor("#2F3A6B")
                c.drawCircle(253f * u, 38f * u, 9f * u, fill)
                fill.color = Color.parseColor("#FFF3C4")
                listOf(200f to 34f, 214f to 52f, 226f to 30f, 262f to 64f).forEach { (x, y) ->
                    c.drawCircle(x * u, y * u, 1.6f * u, fill)
                }
                fill.color = Color.parseColor("#232B52")
            }
        }
        // Đồi phía xa
        path.reset()
        path.moveTo(l, 84f * u)
        path.quadTo(208f * u, 74f * u, 230f * u, 84f * u)
        path.quadTo(252f * u, 94f * u, r, 82f * u)
        path.lineTo(r, b); path.lineTo(l, b); path.close()
        c.drawPath(path, fill)
        c.restore()
        // Khung và song cửa
        stroke(2.5f)
        c.drawLine(230f * u, t, 230f * u, b, line)
        c.drawLine(l, 59f * u, r, 59f * u, line)
        rect.set(l, t, r, b)
        c.drawRoundRect(rect, 3f * u, 3f * u, line)
        // Bậu cửa
        fill.color = Color.parseColor("#C98E58")
        rect.set(180f * u, 98f * u, 280f * u, 106f * u)
        c.drawRoundRect(rect, 2f * u, 2f * u, fill)
        stroke(2f); c.drawRoundRect(rect, 2f * u, 2f * u, line)
    }

    private fun drawFloor(c: Canvas, floorY: Float) {
        fill.color = Color.parseColor("#D49A62")
        c.drawRect(0f, floorY, width.toFloat(), height.toFloat(), fill)
        stroke(2f, Color.parseColor("#B57D48"))
        val rows = 3
        val rowH = (height - floorY) / rows
        for (i in 1 until rows) c.drawLine(0f, floorY + rowH * i, width.toFloat(), floorY + rowH * i, line)
        val seams = listOf(listOf(70f, 250f), listOf(30f, 190f), listOf(120f, 280f))
        seams.forEachIndexed { i, xs ->
            xs.forEach { x -> c.drawLine(x * u, floorY + rowH * i, x * u, floorY + rowH * (i + 1), line) }
        }
        stroke(2.5f)
        c.drawLine(0f, floorY, width.toFloat(), floorY, line)
    }

    private fun drawRug(c: Canvas, floorY: Float) {
        val cy = floorY + (height - floorY) * 0.42f
        rect.set(92f * u, cy - 12f * u, 208f * u, cy + 12f * u)
        fill.color = Color.parseColor("#E8B4A0")
        c.drawOval(rect, fill)
        stroke(2f); c.drawOval(rect, line)
        rect.inset(10f * u, 4f * u)
        stroke(1.5f, Color.parseColor("#C98872")); c.drawOval(rect, line)
    }

    /** Cuộn len: càng vui càng to và tròn. */
    private fun drawYarn(c: Canvas, floorY: Float) {
        val r = (10f + happiness.coerceIn(0f, 100f) / 100f * 7f) * u
        val cx = 40f * u
        val cy = floorY + (height - floorY) * 0.55f - r * 0.3f
        stroke(3f, Color.parseColor("#8FB8E8"))
        path.reset()
        path.moveTo(cx + r * 0.8f, cy + r * 0.6f)
        path.quadTo(cx + r * 2f, cy + r * 1.4f, cx + r * 3f, cy + r * 0.8f)
        c.drawPath(path, line)
        fill.color = Color.parseColor("#8FB8E8")
        c.drawCircle(cx, cy, r, fill)
        stroke(1.5f)
        path.reset()
        path.moveTo(cx - r * 0.75f, cy - r * 0.35f); path.quadTo(cx, cy + r * 0.1f, cx + r * 0.75f, cy - r * 0.35f)
        path.moveTo(cx - r * 0.85f, cy + r * 0.25f); path.quadTo(cx, cy + r * 0.7f, cx + r * 0.85f, cy + r * 0.25f)
        path.moveTo(cx, cy - r); path.quadTo(cx - r * 0.45f, cy, cx, cy + r)
        c.drawPath(path, line)
        stroke(2.5f); c.drawCircle(cx, cy, r, line)
    }

    /** Bát ăn: lượng hạt trong bát theo chỉ số No bụng. */
    private fun drawBowl(c: Canvas, floorY: Float) {
        val top = floorY + (height - floorY) * 0.38f
        val l = 222f * u; val r = 270f * u; val h = 20f * u
        val food = hunger.coerceIn(0f, 100f) / 100f
        if (food > 0.03f) {
            fill.color = Color.parseColor("#B9875A")
            rect.set(l + 4f * u, top - 9f * u * food, r - 4f * u, top + 5f * u)
            c.drawOval(rect, fill)
            stroke(1.5f); c.drawOval(rect, line)
        }
        path.reset()
        path.moveTo(l, top)
        path.lineTo(r, top)
        path.quadTo(r, top + h, (l + r) / 2, top + h)
        path.quadTo(l, top + h, l, top)
        path.close()
        fill.color = Color.parseColor("#E86B5A")
        c.drawPath(path, fill)
        stroke(2.5f); c.drawPath(path, line)
        stroke(2f); c.drawLine(l + 3f * u, top + 5f * u, r - 3f * u, top + 5f * u, line)
    }
}
