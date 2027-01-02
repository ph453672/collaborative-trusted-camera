package org.ctc.shared.utils

import org.ctc.shared.score.SceneScoreClass
import org.ctc.shared.score.SceneScoreData
import org.ctc.shared.score.SceneScoreDetails
import org.ctc.shared.score.SceneScoreStrategy
import org.ctc.shared.score.strategies.ImageWitnessScoreStrategy

object SceneScoreUtils {
    private val strategy: SceneScoreStrategy = ImageWitnessScoreStrategy()

    fun calculateScore(context: SceneScoreData): Double = strategy.calculateScore(context)

    fun calculateDetails(context: SceneScoreData): SceneScoreDetails = strategy.calculateDetails(context)

    fun getScoreClass(score: Double): SceneScoreClass = strategy.getScoreClass(score)
}
