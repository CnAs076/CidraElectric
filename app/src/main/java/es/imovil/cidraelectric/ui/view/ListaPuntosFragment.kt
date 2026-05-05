package es.imovil.cidraelectric.ui.view

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import es.imovil.cidraelectric.CidraElectricApp
import es.imovil.cidraelectric.R
import es.imovil.cidraelectric.databinding.FragmentListaPuntosBinding
import es.imovil.cidraelectric.state.AppUIState
import es.imovil.cidraelectric.ui.adapter.PuntosAdapter
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory

class ListaPuntosFragment : Fragment() {

    private var _binding: FragmentListaPuntosBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PuntosViewModel by activityViewModels {
        PuntosViewModelFactory((requireActivity().application as CidraElectricApp).puntosRepository)
    }

    private val adapter: PuntosAdapter by lazy {
        PuntosAdapter(
            onPuntoClick = { punto ->
                findNavController().navigate(
                    R.id.action_listaPuntosFragment_to_detallePuntoFragment,
                    bundleOf(DetallePuntoFragment.ARG_PUNTO_ID to punto.id),
                )
            },
            onFavoriteClick = { punto ->
                viewModel.toggleFavorite(punto.id, punto.isFavorite)
            },
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentListaPuntosBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.recyclerPuntos.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerPuntos.adapter = adapter

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.refreshPuntos()
        }

        binding.recyclerPuntos.setHasFixedSize(true)

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is AppUIState.Loading -> binding.swipeRefresh.isRefreshing = true
                is AppUIState.Success -> {
                    binding.swipeRefresh.isRefreshing = false
                    adapter.submitList(state.data)
                }
                is AppUIState.Error -> {
                    binding.swipeRefresh.isRefreshing = false
                    Snackbar.make(binding.root, state.message, Snackbar.LENGTH_LONG).show()
                }
            }
        }

        // Solo carga inicial si aún no hay lista (al volver del detalle no se recarga ni se pierde el scroll).
        if (viewModel.uiState.value !is AppUIState.Success) {
            viewModel.refreshPuntos()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
