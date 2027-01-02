package org.ctc.app.ui.gallery

import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.ctc.app.R
import org.ctc.shared.score.ImageMetadata
import org.ctc.shared.score.SceneScoreData
import org.ctc.shared.utils.SceneScoreUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class ScoreDetailsDialogTest {
    private fun show(images: List<ImageMetadata>): (Int) -> String {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).also { it.get().setTheme(R.style.Theme_MyApplication) }.setup().get()
        val data = SceneScoreData(images)
        ScoreDetailsDialog.show(activity, SceneScoreUtils.calculateScore(data), SceneScoreUtils.calculateDetails(data))
        return { id -> ShadowDialog.getLatestDialog().findViewById<TextView>(id).text.toString() }
    }

    @Test
    fun `shows grade and percentage of a good scene`() {
        val text = show(List(6) { ImageMetadata(imageDeltaTime = 5, witnessCount = 5, syncRttMs = 20.0) })
        assertEquals("A", text(R.id.scoreClass))
        assertEquals("83 %", text(R.id.scorePercent))
        assertTrue(text(R.id.detailValue).contains("6 photos"))
    }

    @Test
    fun `a scene without any photo is no error`() {
        val text = show(emptyList())
        assertEquals("E", text(R.id.scoreClass))
        assertEquals("0 %", text(R.id.scorePercent))
    }
}
