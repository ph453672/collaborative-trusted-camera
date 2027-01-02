package org.ctc.shared.score

interface SceneScoreStrategy {
    fun calculateScore(context: SceneScoreData): Double
    fun calculateDetails(context: SceneScoreData): SceneScoreDetails
    fun getScoreClass(score: Double): SceneScoreClass
}