package com.vphonesim.emulator.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.vphonesim.emulator.databinding.ItemVirtualAppBinding
import com.vphonesim.emulator.model.VirtualApp

class VirtualAppAdapter(
    private var apps: List<VirtualApp>,
    private val onAppClick: (VirtualApp) -> Unit
) : RecyclerView.Adapter<VirtualAppAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemVirtualAppBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemVirtualAppBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun getItemCount(): Int = apps.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val app = apps[position]
        holder.binding.tvAppIcon.text = app.iconText
        holder.binding.tvAppName.text = app.name
        holder.binding.root.setOnClickListener { onAppClick(app) }
    }

    fun updateApps(newApps: List<VirtualApp>) {
        apps = newApps
        notifyDataSetChanged()
    }
}
