package org.ctc.app.ui.gallery

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.View.MeasureSpec
import org.ctc.app.R
import org.ctc.app.context
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncLineTest {
    @Test
    fun `draws every photo at every width`() {
        val themed = ContextThemeWrapper(context, R.style.Theme_MyApplication)
        for (width in listOf(0, 1, 5, 20, 1_000)) for (deviation in listOf(-90_000L, -300L, 0L, 499L, 90_000L)) {
            for (error in listOf(0.0, 12.5, 1_000.0, 1e9)) for (credit in Credit.entries) {
                val line = SyncLine(themed, deviation, error, credit)
                line.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
                line.layout(0, 0, width, line.measuredHeight)
                line.draw(Canvas(Bitmap.createBitmap(maxOf(width, 1), 50, Bitmap.Config.ARGB_8888)))
            }
        }
    }
}
