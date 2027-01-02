package org.ctc.app.ui.gallery

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.view.View
import com.google.android.material.color.MaterialColors
import org.ctc.shared.constants.SystemConstants.SCORER_SYNC_FULL_MS
import org.ctc.shared.constants.SystemConstants.SCORER_SYNC_PARTIAL_MS
import com.google.android.material.R as MaterialR

enum class Credit { FULL, PARTIAL, NONE }

@SuppressLint("ViewConstructor")
class SyncLine(
    context: Context,
    private val deviationMs: Long,
    private val errorMs: Double,
    private val credit: Credit
) : View(context) {
    private val onSurface = MaterialColors.getColor(this, MaterialR.attr.colorOnSurface)
    private val line = fill(MaterialColors.compositeARGBWithAlpha(onSurface, 32))
    private val allowed = fill(MaterialColors.compositeARGBWithAlpha(onSurface, 122))
    private val target = fill(MaterialColors.compositeARGBWithAlpha(onSurface, 170))
    private val photo = fill(
        if (credit == Credit.NONE) MaterialColors.compositeARGBWithAlpha(onSurface, 140)
        else MaterialColors.getColor(this, MaterialR.attr.colorPrimary)
    )
    private val gap = fill(0).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    private fun fill(argb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = HEIGHT_DP * resources.displayMetrics.density
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        canvas.scale(density, density)

        val width = width / density
        val center = width / 2
        val perMs = center / (1.12f * SCORER_SYNC_PARTIAL_MS)

        canvas.drawPill(center, width, 2f, line)
        canvas.drawPill(center, 2 * SCORER_SYNC_FULL_MS * perMs, 2f, allowed)
        canvas.drawPill(center, 1.5f, HEIGHT_DP.toFloat(), target)

        if (width < PHOTO) return
        val photoWidth = (2 * errorMs * perMs).toFloat().coerceIn(PHOTO, width)
        val photoX = (center + deviationMs * perMs).coerceIn(photoWidth / 2, width - photoWidth / 2)
        canvas.drawPill(photoX, photoWidth + 4, PHOTO + 4, gap)
        if (credit == Credit.FULL) {
            canvas.drawPill(photoX, photoWidth, PHOTO, photo)
        } else {
            photo.style = Paint.Style.STROKE
            photo.strokeWidth = OUTLINE
            canvas.drawPill(photoX, photoWidth - OUTLINE, PHOTO - OUTLINE, photo)
        }
    }

    private fun Canvas.drawPill(x: Float, width: Float, height: Float, paint: Paint) {
        val y = HEIGHT_DP / 2f
        val radius = minOf(width, height) / 2
        drawRoundRect(x - width / 2, y - height / 2, x + width / 2, y + height / 2, radius, radius, paint)
    }

    private companion object {
        const val HEIGHT_DP = 18
        const val PHOTO = 8f
        const val OUTLINE = 1.5f
    }
}
