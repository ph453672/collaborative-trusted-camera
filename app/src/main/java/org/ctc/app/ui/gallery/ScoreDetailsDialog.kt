package org.ctc.app.ui.gallery

import android.content.Context
import android.view.LayoutInflater
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.ctc.app.R
import org.ctc.app.databinding.DialogScoreDetailsBinding
import org.ctc.app.databinding.ItemScoreDetailBinding
import org.ctc.shared.score.SceneScoreDetails
import org.ctc.shared.utils.SceneScoreUtils.getScoreClass
import kotlin.math.roundToInt

object ScoreDetailsDialog {
    fun show(context: Context, score: Double, details: SceneScoreDetails) {
        val binding = DialogScoreDetailsBinding.inflate(LayoutInflater.from(context))
        binding.scoreClass.text = getScoreClass(score).name
        binding.scorePercent.text = context.percent(score / 100)
        binding.images.bind(
            R.string.score_images,
            context.resources.getQuantityString(R.plurals.score_image_count, details.images, details.images),
            details.imageShare,
            R.string.score_images_hint
        )
        binding.sync.bind(
            R.string.score_sync, context.percent(details.averageSync), details.averageSync, R.string.score_sync_hint
        )
        binding.witnesses.bind(
            R.string.score_witnesses,
            context.percent(details.averageWitness),
            details.averageWitness,
            R.string.score_witnesses_hint
        )
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.score_details_title)
            .setView(binding.root)
            .setPositiveButton(R.string.close, null)
            .show()
    }

    private fun Context.percent(share: Double) = getString(R.string.score_percent, (share * 100).roundToInt())

    private fun ItemScoreDetailBinding.bind(label: Int, value: String, share: Double, hint: Int) {
        detailLabel.setText(label)
        detailValue.text = value
        detailBar.progress = (share * 100).roundToInt()
        detailHint.setText(hint)
    }
}
