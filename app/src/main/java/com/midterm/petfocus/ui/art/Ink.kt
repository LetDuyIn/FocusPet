package com.midterm.petfocus.ui.art

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import com.midterm.petfocus.R

/**
 * Khối "viền mực": nền màu bất kỳ, viền mực 2dp và bóng cứng lệch xuống phải.
 * Dùng khi màu nền thay đổi lúc chạy (ô đồ vật, tem huy hiệu...); màu cố định thì dùng drawable bg_ink_*.
 */
object Ink {
    fun box(
        ctx: Context,
        @ColorInt fill: Int,
        radiusDp: Float = 12f,
        shadowDp: Float = 3f,
        dashed: Boolean = false,
        @ColorInt stroke: Int = ContextCompat.getColor(ctx, R.color.ink)
    ): Drawable {
        val d = ctx.resources.displayMetrics.density
        val r = radiusDp * d
        val sh = (shadowDp * d).toInt()
        val face = GradientDrawable().apply {
            cornerRadius = r
            setColor(fill)
            if (dashed) setStroke((2 * d).toInt(), stroke, 6 * d, 4 * d) else setStroke((2 * d).toInt(), stroke)
        }
        if (sh == 0) return face
        val shadow = GradientDrawable().apply {
            cornerRadius = r
            setColor(ContextCompat.getColor(ctx, R.color.ink))
        }
        return LayerDrawable(arrayOf(shadow, face)).apply {
            setLayerInset(0, sh, sh, 0, 0)
            setLayerInset(1, 0, 0, sh, sh)
        }
    }

    fun color(ctx: Context, res: Int) = ContextCompat.getColor(ctx, res)
}
