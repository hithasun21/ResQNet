package com.resqnet.ui.mesh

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
import com.resqnet.databinding.FragmentMeshMonitorBinding
import com.resqnet.ui.adapters.NodeListAdapter
import com.resqnet.viewmodel.MeshMonitorViewModel
import kotlinx.coroutines.launch

class MeshMonitorFragment : Fragment() {
    private var _binding: FragmentMeshMonitorBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MeshMonitorViewModel by viewModels()
    private val adapter = NodeListAdapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentMeshMonitorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.rvNodes.layoutManager = LinearLayoutManager(requireContext())
        binding.rvNodes.adapter = adapter
        binding.btnRefresh.setOnClickListener { viewModel.refreshDiscovery() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.nodes.collect { adapter.submitList(it) }
                }
                launch {
                    viewModel.connectionState.collect { state ->
                        binding.tvMeshStatus.text = buildString {
                            append("Peers: ${state.meshPeerCount}\n")
                            append("Mesh Active: ${state.isMeshActive}\n")
                            append("Gateway: ${state.isGatewayNode}")
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
