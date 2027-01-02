package org.ctc.shared.score.strategies

import org.ctc.shared.constants.SystemConstants.SCORER_K_FACTOR
import org.ctc.shared.constants.SystemConstants.SCORER_SYNC_FULL_MS
import org.ctc.shared.constants.SystemConstants.SCORER_SYNC_PARTIAL_MS
import org.ctc.shared.constants.SystemConstants.SCORE_CLASS_A_THRESHOLD
import org.ctc.shared.constants.SystemConstants.SCORE_CLASS_B_THRESHOLD
import org.ctc.shared.constants.SystemConstants.SCORE_CLASS_C_THRESHOLD
import org.ctc.shared.constants.SystemConstants.SCORE_CLASS_D_THRESHOLD
import org.ctc.shared.score.ImageMetadata
import org.ctc.shared.score.SceneScoreClass
import org.ctc.shared.score.SceneScoreData
import org.ctc.shared.score.SceneScoreDetails
import org.ctc.shared.score.SceneScoreStrategy
import kotlin.math.atanh
import kotlin.math.ceil
import kotlin.math.sqrt
import kotlin.math.tanh

class ImageWitnessScoreStrategy() : SceneScoreStrategy {

    override fun calculateScore(context: SceneScoreData): Double {
        if (context.images.isEmpty()) return 0.0

        val sum = context.images.asSequence()
            .map { calculateImageScore(it) }
            .sum()

        return 100 * tanh(SCORER_K_FACTOR * sum)
    }

    override fun getScoreClass(score: Double): SceneScoreClass {
        return when {
            score >= SCORE_CLASS_A_THRESHOLD-> SceneScoreClass.A
            score >= SCORE_CLASS_B_THRESHOLD-> SceneScoreClass.B
            score >= SCORE_CLASS_C_THRESHOLD -> SceneScoreClass.C
            score >= SCORE_CLASS_D_THRESHOLD -> SceneScoreClass.D
            else -> SceneScoreClass.E
        }
    }


    override fun calculateDetails(context: SceneScoreData): SceneScoreDetails {
        val count = context.images.size
        if (count == 0) return SceneScoreDetails(0, 0.0, 0.0, 0.0)

        val rated = context.images.filter { it.maxDeviationMs != null && it.witnessCount != null }
        val imagesForTopClass = ceil(atanh(SCORE_CLASS_A_THRESHOLD / 100) / SCORER_K_FACTOR)
        return SceneScoreDetails(
            images = count,
            imageShare = (count / imagesForTopClass).coerceAtMost(1.0),
            averageSync = rated.sumOf { syncPoints(it.maxDeviationMs!!) } / count,
            averageWitness = rated.sumOf { witnessPoints(it.witnessCount!!) } / count
        )
    }

    private fun calculateImageScore(meta: ImageMetadata?): Double {
        if (meta == null) return 0.0

        val deviationMs = meta.maxDeviationMs ?: return 0.0
        val witnesses = meta.witnessCount ?: return 0.0

        return sqrt(syncPoints(deviationMs) * witnessPoints(witnesses))
    }

    private fun syncPoints(deviationMs: Double): Double = when {
        deviationMs <= SCORER_SYNC_FULL_MS -> 1.0
        deviationMs <= SCORER_SYNC_PARTIAL_MS -> 0.5
        else -> 0.0
    }

    private fun witnessPoints(witnesses: Int): Double = when {
        witnesses >= 2 -> 1.0
        witnesses >= 1 -> 0.5
        else -> 0.0
    }
}
