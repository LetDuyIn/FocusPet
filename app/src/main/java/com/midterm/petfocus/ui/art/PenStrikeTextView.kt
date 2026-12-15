package com.midterm.petfocus.ui.art

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import androidx.core.content.ContextCompat
import com.google.android.material.textview.MaterialTextView
import com.midterm.petfocus.R

/** Chữ có thể "gạch bằng bút": nét cam hơi nghiêng đè lên dòng chữ, thay cho gạch ngang của hệ thống. */
class PenStrikeTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : MaterialTextView(context, attrs) {

    var struck = false
        set(value) { field = value; invalidate() }

    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent)
        strokeWidth = 2.5f * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val l = layout ?: return
        if (!struck || l.lineCount == 0) return
        val w = minOf(l.getLineWidth(0), (width - totalPaddingLeft - totalPaddingRight).toFloat())
        val mid = totalPaddingTop + (l.getLineTop(0) + l.getLineBottom(0)) / 2f
        val x0 = totalPaddingLeft.toFloat() - 2f
        val tilt = 2f * resources.displayMetrics.density
        canvas.drawLine(x0, mid + tilt, x0 + w + 4f, mid - tilt / 2, pen)
    }
}
