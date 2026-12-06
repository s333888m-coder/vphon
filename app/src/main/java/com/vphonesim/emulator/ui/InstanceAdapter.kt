package com.vphonesim.emulator.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.vphonesim.emulator.R
import com.vphonesim.emulator.databinding.ItemVirtualInstanceBinding
import com.vphonesim.emulator.engine.ContainerManager
import com.vphonesim.emulator.engine.VirtualOsEngine
import com.vphonesim.emulator.model.AndroidOsVersion
import com.vphonesim.emulator.model.VirtualInstance

class InstanceAdapter(
    private var items: List<VirtualInstance>,
    private val containerManager: ContainerManager,
    private val onLaunch: (VirtualInstance) -> Unit,
    private val onStop: (VirtualInstance) -> Unit,
    private val onEdit: (VirtualInstance) -> Unit,
    private val onRootToggled: (VirtualInstance, Boolean) -> Unit
) : RecyclerView.Adapter<InstanceAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemVirtualInstanceBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemVirtualInstanceBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context
        val isRunning = VirtualOsEngine.isRunning(item.id)
        val runtimeMode = containerManager.getRuntimeMode(item.id)

        with(holder.binding) {
            tvInstanceName.text = item.name
            tvOsBadge.text = item.osVersion.displayName
            tvSpecs.text = "${item.ramMb / 1024}GB • ${item.resolution}"
            tvRuntimeTag.text = "Engine: $runtimeMode"

            val osColor = when (item.osVersion) {
                AndroidOsVersion.ANDROID_7_NOUGAT -> ContextCompat.getColor(ctx, R.color.os_android7)
                AndroidOsVersion.ANDROID_10_Q -> ContextCompat.getColor(ctx, R.color.os_android10)
                AndroidOsVersion.ANDROID_12_SNOW_CONE -> ContextCompat.getColor(ctx, R.color.os_android12)
            }
            tvOsBadge.setTextColor(osColor)

            if (isRunning) {
                tvStatusBadge.text = "● RUNNING"
                tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_green))
                btnLaunch.text = "Resume OS"
                btnStop.visibility = View.VISIBLE
            } else {
                tvStatusBadge.text = "STOPPED"
                tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                btnLaunch.text = "Boot OS"
                btnStop.visibility = View.GONE
            }

            tvRootBadge.text = if (item.rootEnabled) "ROOT ON" else "ROOT OFF"
            tvRootBadge.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (item.rootEnabled) R.color.accent_green else R.color.text_secondary
                )
            )

            switchRoot.setOnCheckedChangeListener(null)
            switchRoot.isChecked = item.rootEnabled
            switchRoot.setOnCheckedChangeListener { _, isChecked ->
                onRootToggled(item, isChecked)
            }

            btnLaunch.setOnClickListener { onLaunch(item) }
            btnStop.setOnClickListener { onStop(item) }
            btnSettings.setOnClickListener { onEdit(item) }
        }
    }

    fun submitList(newItems: List<VirtualInstance>) {
        items = newItems
        notifyDataSetChanged()
    }
}
