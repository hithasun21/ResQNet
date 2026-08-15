package com.resqnet.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.resqnet.database.entities.PacketLogEntity
import com.resqnet.databinding.ItemPacketLogBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PacketLogAdapter : ListAdapter<PacketLogEntity, PacketLogAdapter.VH>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPacketLogBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    class VH(private val binding: ItemPacketLogBinding) : RecyclerView.ViewHolder(binding.root) {
        private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        fun bind(log: PacketLogEntity) {
            binding.tvEventType.text = log.eventType
            binding.tvLogDetail.text = "${log.messageId.take(8)} | ${log.reason} | hop=${log.hopCount}"
            binding.tvTimestamp.text = fmt.format(Date(log.timestamp))
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<PacketLogEntity>() {
            override fun areItemsTheSame(a: PacketLogEntity, b: PacketLogEntity) = a.id == b.id
            override fun areContentsTheSame(a: PacketLogEntity, b: PacketLogEntity) = a == b
        }
    }
}
