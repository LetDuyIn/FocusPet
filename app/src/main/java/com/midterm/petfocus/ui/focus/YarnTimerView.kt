package com.midterm.petfocus.ui.focus

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Đồng hồ cuộn len: vòng len tháo dần theo thời gian còn lại, đầu sợi len thả lơ lửng.
 * Mèo cuộn tròn trên đỉnh vòng: đang tập trung thì ngủ (mắt nhắm, có "z"),
 * lúc chờ thì mở mắt, giờ nghỉ thì vươn vai (tai dựng, miệng cười).
 */
class YarnTimerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class CatPose { AWAKE, SLEEPING, STRETCHING }

    /** Phần len còn lại, từ 0 tới 1. */
    var progress = 1f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }

    var yarnColor = Color.parseColor("#F2894B")
        set(value) { field = value; invalidate() }

    var pose = CatPose.AWAKE
        set(value) { field = value; invalidate() }

    private val d = resources.displayMetrics.density
    private val track = Color.parseColor("#4A4360")
    private val ink = Color.parseColor("#1E1A2A")
    private val catColor = Color.parseColor("#F5A04E")
    private val textColor = Color.parseColor("#BDB6CC")

    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val oval = RectF()
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f + size * 0.06f
        val stroke = size * 0.07f
        val r = size * 0.36f
        oval.set(cx - r, cy - r, cx + r, cy + r)

        arc.strokeWidth = stroke
        arc.color = track
        canvas.drawCircle(cx, cy, r, arc)

        if (progress > 0f) {
            val loose = progress < 0.995f
            arc.color = yarnColor
            val sweep = 360f * progress
            canvas.drawArc(oval, -90f, sweep, false, arc)
            // Sợi len tháo ra từ đầu cuộn
            val a = Math.toRadians((-90f + sweep).toDouble())
            val ex = cx + (cos(a) * r).toFloat()
            val ey = cy + (sin(a) * r).toFloat()
            line.color = yarnColor
            line.strokeWidth = 3.5f * d
            path.reset()
            path.moveTo(ex, ey)
            val ox = (cos(a) * r * 0.35f).toFloat()
            val oy = (sin(a) * r * 0.35f).toFloat()
            path.cubicTo(ex + ox - oy, ey + oy + ox, ex + ox * 1.6f + oy * 0.6f, ey + oy * 1.6f - ox * 0.6f, ex + ox * 2f, ey + oy * 2f)
            if (loose) canvas.drawPath(path, line)
        }
        drawCat(canvas, cx, cy - r, size)
    }

    /** Mèo nằm cuộn tròn trên đỉnh vòng len. */
    private fun drawCat(c: Canvas, x: Float, y: Float, size: Float) {
        val w = size * 0.3f
        val h = w * 0.55f
        val top = y - h * 0.95f
        line.color = ink
        line.strokeWidth = 2.5f * d
        fill.color = catColor

        val earLift = if (pose == CatPose.STRETCHING) h * 0.25f else 0f
        // Tai
        path.reset()
        path.moveTo(x - w * 0.36f, top + h * 0.3f)
        path.lineTo(x - w * 0.3f, top - h * 0.28f - earLift)
        path.lineTo(x - w * 0.1f, top + h * 0.08f)
        path.moveTo(x + w * 0.36f, top + h * 0.3f)
        path.lineTo(x + w * 0.3f, top - h * 0.28f - earLift)
        path.lineTo(x + w * 0.1f, top + h * 0.08f)
        c.drawPath(path, fill); c.drawPath(path, line)
        // Thân cuộn tròn
        oval.set(x - w / 2, top, x + w / 2, top + h * 1.4f)
        c.save()
        c.clipRect(x - w, top - h, x + w, y + 1f * d)
        c.drawOval(oval, fill)
        c.drawOval(oval, line)
        c.restore()
        c.drawLine(x - w / 2 + 2f * d, y, x + w / 2 - 2f * d, y, line)

        // Mũi và ria
        val ny = top + h * 0.72f
        fill.color = ink
        path.reset()
        path.moveTo(x - 2.5f * d, ny); path.lineTo(x + 2.5f * d, ny); path.lineTo(x, ny + 2.5f * d); path.close()
        c.drawPath(path, fill)
        line.strokeWidth = 1.5f * d
        c.drawLine(x - w * 0.42f, ny - 1f * d, x - w * 0.62f, ny - 4f * d, line)
        c.drawLine(x - w * 0.42f, ny + 2f * d, x - w * 0.62f, ny + 3f * d, line)
        c.drawLine(x + w * 0.42f, ny - 1f * d, x + w * 0.62f, ny - 4f * d, line)
        c.drawLine(x + w * 0.42f, ny + 2f * d, x + w * 0.62f, ny + 3f * d, line)

        // Mắt
        val ey = top + h * 0.5f
        line.strokeWidth = 2f * d
        when (pose) {
            CatPose.SLEEPING -> {
                path.reset()
                path.moveTo(x - w * 0.2f, ey); path.quadTo(x - w * 0.14f, ey + h * 0.1f, x - w * 0.08f, ey)
                path.moveTo(x + w * 0.08f, ey); path.quadTo(x + w * 0.14f, ey + h * 0.1f, x + w * 0.2f, ey)
                c.drawPath(path, line)
                text.color = textColor
                text.textSize = size * 0.06f
                c.drawText("z", x + w * 0.62f, top + h * 0.05f, text)
                text.textSize = size * 0.045f
                c.drawText("z", x + w * 0.8f, top - h * 0.3f, text)
            }
            CatPose.AWAKE -> {
                fill.color = ink
                c.drawCircle(x - w * 0.14f, ey, 2.4f * d, fill)
                c.drawCircle(x + w * 0.14f, ey, 2.4f * d, fill)
            }
            CatPose.STRETCHING -> {
                path.reset()
                path.moveTo(x - w * 0.2f, ey + h * 0.04f); path.quadTo(x - w * 0.14f, ey - h * 0.12f, x - w * 0.08f, ey + h * 0.04f)
                path.moveTo(x + w * 0.08f, ey + h * 0.04f); path.quadTo(x + w * 0.14f, ey - h * 0.12f, x + w * 0.2f, ey + h * 0.04f)
                c.drawPath(path, line)
            }
        }
    }
}
