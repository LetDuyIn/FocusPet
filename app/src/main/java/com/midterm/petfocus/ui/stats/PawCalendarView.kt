package com.midterm.petfocus.ui.stats

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.midterm.petfocus.R
import com.midterm.petfocus.logic.GameRules
import java.util.Calendar

/**
 * Lịch tháng hiện tại: ngày nào có làm việc hoặc tập trung thì đóng dấu chân mèo,
 * hôm nay có viền mực. Tuần bắt đầu từ thứ Hai.
 */
class PawCalendarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var activeDays: Set<Long> = emptySet()
        set(value) { field = value; invalidate() }

    private val d = resources.displayMetrics.density
    private val headerH = 22 * d
    private val cellGap = 4 * d
    private val paw: Drawable? = ContextCompat.getDrawable(context, R.drawable.art_paw)
    private val itim = ResourcesCompat.getFont(context, R.font.itim)

    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = itim }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * d
        color = ContextCompat.getColor(context, R.color.ink)
    }
    private val rect = RectF()
    private val weekdays = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

    private fun cellSize(w: Int) = (w - cellGap * 6) / 7f

    /** Số hàng tuần của tháng này (4–6). */
    private fun weeks(): Int {
        val cal = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
        val lead = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return (lead + days + 6) / 7
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val cell = cellSize(w) * 0.78f
        val h = headerH + weeks() * (cell + cellGap)
        setMeasuredDimension(w, h.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val cw = cellSize(width)
        val ch = cw * 0.78f
        val muted = ContextCompat.getColor(context, R.color.text_secondary)
        text.color = muted
        text.textSize = 12 * d
        weekdays.forEachIndexed { i, label ->
            canvas.drawText(label, i * (cw + cellGap) + cw / 2, headerH - 8 * d, text)
        }

        val cal = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
        val lead = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = GameRules.startOfDay(System.currentTimeMillis())
        val first = GameRules.startOfDay(cal.timeInMillis)
        val faint = ContextCompat.getColor(context, R.color.locked_gray)
        fill.color = ContextCompat.getColor(context, R.color.paw_today)

        for (day in 1..days) {
            val idx = lead + day - 1
            val col = idx % 7
            val row = idx / 7
            val l = col * (cw + cellGap)
            val t = headerH + row * (ch + cellGap)
            rect.set(l, t, l + cw, t + ch)
            val dayStart = GameRules.addDays(first, day - 1)
            if (dayStart in activeDays) {
                canvas.drawRoundRect(rect, 6 * d, 6 * d, fill)
                val s = (ch * 0.62f).toInt()
                val cx = rect.centerX().toInt(); val cy = rect.centerY().toInt()
                paw?.setBounds(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2)
                canvas.save()
                canvas.rotate(((day * 37) % 31 - 15).toFloat(), rect.centerX(), rect.centerY())
                paw?.draw(canvas)
                canvas.restore()
            } else {
                text.color = if (dayStart > today) faint else muted
                text.textSize = 13 * d
                canvas.drawText("$day", rect.centerX(), rect.centerY() + 4.5f * d, text)
            }
            if (dayStart == today) {
                rect.inset(1 * d, 1 * d)
                canvas.drawRoundRect(rect, 6 * d, 6 * d, outline)
            }
        }
    }
}
