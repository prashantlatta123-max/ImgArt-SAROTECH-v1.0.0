package com.sarotech.imgart.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.sarotech.imgart.R

class ToolDockAdapter(
    private val items: List<ImgArtTool> = ImgArtTool.entries,
    private val onSelect: (ImgArtTool) -> Unit
) : RecyclerView.Adapter<ToolDockAdapter.ToolVH>() {

    private var selectedIndex = 0

    inner class ToolVH(view: View) : RecyclerView.ViewHolder(view) {
        val label: TextView = view.findViewById(R.id.tvToolName)
        val dot: View = view.findViewById(R.id.vActiveDot)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ToolVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_tool_dock, parent, false)
        return ToolVH(v)
    }

    override fun onBindViewHolder(holder: ToolVH, position: Int) {
        val tool = items[position]
        val active = position == selectedIndex
        holder.label.text = tool.title
        holder.label.setTextColor(if (active) 0xFFF5A623.toInt() else 0xFFD0D0D6.toInt())
        holder.dot.visibility = if (active) View.VISIBLE else View.INVISIBLE
        holder.itemView.setOnClickListener {
            val prev = selectedIndex
            selectedIndex = holder.bindingAdapterPosition
            if (selectedIndex == RecyclerView.NO_POSITION) return@setOnClickListener
            notifyItemChanged(prev)
            notifyItemChanged(selectedIndex)
            onSelect(tool)
        }
    }

    override fun getItemCount(): Int = items.size
}
