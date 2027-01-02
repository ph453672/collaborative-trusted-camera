package org.ctc.app.ui.group

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.ctc.app.R

class GroupAdapter(
    private var groups: List<GroupInfo>,
    private val onJoinClick: (GroupInfo) -> Unit,
    private val onCreateClick: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_CREATE = 0
        private const val VIEW_TYPE_GROUP = 1
    }

    fun updateData(newGroups: List<GroupInfo>) {
        this.groups = newGroups
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = groups.size + 1

    override fun getItemViewType(position: Int): Int {
        return if (position == 0) VIEW_TYPE_CREATE else VIEW_TYPE_GROUP
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_CREATE -> {
                val view = inflater.inflate(R.layout.item_create_group, parent, false)
                CreateGroupViewHolder(view)
            }
            else -> {
                val view = inflater.inflate(R.layout.item_group, parent, false)
                GroupViewHolder(view)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is CreateGroupViewHolder) {
            holder.itemView.setOnClickListener { onCreateClick() }
        } else if (holder is GroupViewHolder) {
            val group = groups[position - 1]
            holder.bind(group)
        }
    }

    inner class GroupViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        fun bind(group: GroupInfo) {
            itemView.findViewById<TextView>(R.id.groupName).text = group.name
            itemView.findViewById<TextView>(R.id.groupDescription).text = group.description
            itemView.findViewById<Button>(R.id.connectButton).setOnClickListener {
                onJoinClick(group)
            }
        }
    }

    inner class CreateGroupViewHolder(view: View) : RecyclerView.ViewHolder(view)
}