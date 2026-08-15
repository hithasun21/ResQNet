package com.resqnet.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.resqnet.database.entities.NodeDeviceEntity
import com.resqnet.databinding.ItemNodeBinding

class NodeListAdapter : ListAdapter<NodeDeviceEntity, NodeListAdapter.VH>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemNodeBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    class VH(private val binding: ItemNodeBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(node: NodeDeviceEntity) {
            binding.tvNodeName.text = node.deviceName.ifEmpty { node.deviceId }
            binding.tvNodeMeta.text = "Signal: ${node.signalStrength}% | Reliability: ${"%.2f".format(node.reliabilityScore)}"
            binding.tvGateway.text = if (node.isGateway) "GATEWAY" else "PEER"
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<NodeDeviceEntity>() {
            override fun areItemsTheSame(a: NodeDeviceEntity, b: NodeDeviceEntity) = a.deviceId == b.deviceId
            override fun areContentsTheSame(a: NodeDeviceEntity, b: NodeDeviceEntity) = a == b
        }
    }
}
