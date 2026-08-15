package com.resqnet.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.resqnet.database.entities.SOSPacketEntity
import com.resqnet.databinding.ItemSosHistoryBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SOSHistoryAdapter : ListAdapter<SOSPacketEntity, SOSHistoryAdapter.VH>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemSosHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    class VH(private val binding: ItemSosHistoryBinding) : RecyclerView.ViewHolder(binding.root) {
        private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        fun bind(item: SOSPacketEntity) {
            binding.tvHistoryId.text = item.messageId.take(12)
            binding.tvHistoryLocation.text = "${item.latitude}, ${item.longitude}"
            binding.tvHistoryStatus.text = item.transmissionStatus
            binding.tvHistoryTime.text = fmt.format(Date(item.timestamp))
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<SOSPacketEntity>() {
            override fun areItemsTheSame(a: SOSPacketEntity, b: SOSPacketEntity) = a.messageId == b.messageId
            override fun areContentsTheSame(a: SOSPacketEntity, b: SOSPacketEntity) = a == b
        }
    }
}
