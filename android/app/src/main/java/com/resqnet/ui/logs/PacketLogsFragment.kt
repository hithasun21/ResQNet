package com.resqnet.ui.logs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.resqnet.databinding.FragmentPacketLogsBinding
import com.resqnet.ui.adapters.PacketLogAdapter
import com.resqnet.viewmodel.PacketLogViewModel
import kotlinx.coroutines.launch

class PacketLogsFragment : Fragment() {
    private var _binding: FragmentPacketLogsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: PacketLogViewModel by viewModels()
    private val adapter = PacketLogAdapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPacketLogsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.rvLogs.layoutManager = LinearLayoutManager(requireContext())
        binding.rvLogs.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.logs.collect { adapter.submitList(it) } }
                launch { viewModel.dropCount.collect { binding.tvDropCount.text = "Dropped: $it" } }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
