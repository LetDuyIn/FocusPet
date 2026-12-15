package com.midterm.petfocus.ui.tasks

import android.graphics.Canvas
import android.graphics.Paint
import androidx.recyclerview.widget.RecyclerView

/**
 * Vẽ giấy kẻ dòng phía sau danh sách: mỗi dòng kẻ trùng mép dưới một việc,
 * kẻ tiếp xuống tới cuối màn hình, kèm đường lề đỏ bên trái. Dòng kẻ cuộn theo danh sách.
 */
class NotebookLines(
    private val lineHeight: Int,
    private val marginX: Float,
    lineColor: Int,
    marginColor: Int,
    density: Float
) : RecyclerView.ItemDecoration() {

    private val line = Paint().apply { color = lineColor; strokeWidth = density }
    private val margin = Paint().apply { color = marginColor; strokeWidth = 1.5f * density }

    override fun onDraw(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val first = parent.getChildAt(0)
        val top = if (first != null) {
            parent.layoutManager?.getDecoratedTop(first) ?: first.top
        } else parent.paddingTop
        var y = Math.floorMod(top, lineHeight).toFloat()
        if (y == 0f) y = lineHeight.toFloat()
        while (y <= parent.height) {
            c.drawLine(0f, y, parent.width.toFloat(), y, line)
            y += lineHeight
        }
        c.drawLine(marginX, 0f, marginX, parent.height.toFloat(), margin)
    }
}
