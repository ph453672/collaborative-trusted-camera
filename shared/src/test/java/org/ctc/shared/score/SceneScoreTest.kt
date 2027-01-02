package org.ctc.shared.score

import org.ctc.shared.utils.SceneScoreUtils.calculateDetails
import org.ctc.shared.utils.SceneScoreUtils.calculateScore
import org.ctc.shared.utils.SceneScoreUtils.getScoreClass
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SceneScoreTest {
    private fun score(vararg images: Pair<Long?, Int?>) =
        calculateScore(SceneScoreData(images.map { (delta, witnesses) -> ImageMetadata(delta, witnesses, 0.0) }))

    private fun perfectImages(count: Int) = score(*Array(count) { 0L to 2 })

    @Test
    fun `empty scene scores zero`() = assertEquals(0.0, score())

    @Test
    fun `image without witness or beyond half a second scores zero`() {
        assertEquals(0.0, score(0L to 0))
        assertEquals(0.0, score(501L to 2))
        assertEquals(score(250L to 2), score(0L to 2))
        assertEquals(score(251L to 2), score(500L to 2))
        assertEquals(0.0, score(null to 2))
    }

    @Test
    fun `early capture counts like late capture`() {
        assertEquals(score(375L to 2), score(-375L to 2))
        assertEquals(0.0, score(-5000L to 2))
    }

    private fun score(delta: Long, rtt: Double?) =
        calculateScore(SceneScoreData(listOf(ImageMetadata(delta, 2, rtt))))

    @Test
    fun `half of the round trip time adds to the deviation`() {
        assertEquals(70.0, ImageMetadata(40, 2, 60.0).maxDeviationMs)
        assertEquals(70.0, ImageMetadata(-40, 2, 60.0).maxDeviationMs)

        val full = score(0, 0.0)
        val partial = score(375, 0.0)
        assertEquals(full, score(0, 500.0))
        assertEquals(partial, score(0, 501.0))
        assertEquals(partial, score(0, 1000.0))
        assertEquals(0.0, score(0, 1001.0))

        assertEquals(full, score(150, 200.0))
        assertEquals(partial, score(151, 200.0))
        assertEquals(0.0, score(-450, 101.0))
    }

    @Test
    fun `round trip time never improves the score`() {
        assertEquals(score(300, 0.0), score(300, -400.0))
        assertNull(ImageMetadata(0, 2, null).maxDeviationMs)
        assertEquals(0.0, score(0, null))
    }

    @Test
    fun `scene score follows the tanh formula`() {
        assertEquals(19.74, perfectImages(1), 0.01)
        assertEquals(76.16, perfectImages(5), 0.01)
        assertEquals(14.05, score(375L to 2), 0.01)
    }

    @Test
    fun `classes match the paper`() {
        val classes = (1..6).map { getScoreClass(perfectImages(it)).name }
        assertEquals(listOf("E", "D", "C", "B", "B", "A"), classes)
        assertEquals(SceneScoreClass.B, getScoreClass(79.99))
    }

    @Test
    fun `details match the website`() {
        val details = calculateDetails(
            SceneScoreData(listOf(ImageMetadata(120, 1, 60.0), ImageMetadata(-350, 2, 100.0), ImageMetadata(null, 2, 60.0)))
        )
        assertEquals(3, details.images)
        assertEquals(0.5, details.imageShare, 1e-9)
        assertEquals(0.5, details.averageSync, 1e-9)
        assertEquals(0.5, details.averageWitness, 1e-9)
    }
}
