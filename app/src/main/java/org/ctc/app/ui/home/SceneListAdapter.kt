package org.ctc.app.ui.home

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import org.ctc.app.R
import org.ctc.app.scene.SceneEntry
import org.ctc.app.scene.SceneState
import org.ctc.app.ui.TimeFormat
import java.util.Locale

data class SceneItem(val entry: SceneEntry, val downloading: Boolean)

class SceneListAdapter(
    private val onClick: (SceneEntry) -> Unit
) : RecyclerView.Adapter<SceneListAdapter.SceneViewHolder>() {
    private var items: List<SceneItem> = emptyList()

    class SceneViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val groupNameText: TextView = view.findViewById(R.id.groupNameText)
        val groupDescriptionText: TextView = view.findViewById(R.id.groupDescriptionText)
        val sceneLocationText: TextView = view.findViewById(R.id.sceneLocationText)
        val timestampText: TextView = view.findViewById(R.id.sceneTimestampText)
        val progress: View = view.findViewById(R.id.sceneProgress)
        val button: Button = view.findViewById(R.id.openSceneButton)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        SceneViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.scene_list_item, parent, false))

    override fun onBindViewHolder(holder: SceneViewHolder, position: Int) {
        val (entry, downloading) = items[position]
        val context = holder.itemView.context
        val scene = entry.scene
        holder.groupNameText.text = scene?.name ?: context.getString(title(entry.state))
        holder.groupDescriptionText.text = scene?.description ?: context.getString(explanation(entry.state))
        holder.timestampText.isVisible = entry.time != null
        holder.timestampText.text = entry.time?.let(TimeFormat::short)
        holder.sceneLocationText.isVisible = scene != null
        holder.sceneLocationText.text = scene?.let { "Lat: %.4f, Lon: %.4f".format(Locale.ENGLISH, it.lat, it.lon) }

        val waiting = scene == null && entry.state != SceneState.NOT_FOUND
        holder.progress.isVisible = waiting || downloading
        holder.button.isVisible = !waiting
        holder.button.isEnabled = !downloading
        holder.button.setText(action(entry.state, downloading))
        holder.button.setOnClickListener { onClick(entry) }
    }

    @StringRes
    private fun title(state: SceneState) = when (state) {
        SceneState.UNREACHABLE -> R.string.scene_unreachable
        SceneState.NOT_FOUND -> R.string.scene_not_found
        else -> R.string.scene_waiting
    }

    @StringRes
    private fun explanation(state: SceneState) = when (state) {
        SceneState.PUBLISHING -> R.string.scene_publishing
        SceneState.DELAYED -> R.string.scene_delayed
        SceneState.UNREACHABLE -> R.string.scene_unreachable_info
        else -> R.string.scene_not_found_info
    }

    @StringRes
    private fun action(state: SceneState, downloading: Boolean) = when {
        downloading -> R.string.scene_downloading
        state == SceneState.PUBLISHED -> R.string.scene_download
        state == SceneState.NOT_FOUND -> R.string.scene_remove
        else -> R.string.scene_open
    }

    override fun getItemCount(): Int = items.size

    @SuppressLint("NotifyDataSetChanged")
    fun update(newItems: List<SceneItem>) {
        if (newItems == items) return
        items = newItems
        notifyDataSetChanged()
    }
}
