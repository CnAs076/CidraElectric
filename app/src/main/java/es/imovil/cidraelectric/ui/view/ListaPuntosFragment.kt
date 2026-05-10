package es.imovil.cidraelectric.ui.view

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.snackbar.Snackbar
import es.imovil.cidraelectric.CidraElectricApp
import es.imovil.cidraelectric.R
import es.imovil.cidraelectric.databinding.FragmentListaPuntosBinding
import es.imovil.cidraelectric.model.PuntoRecarga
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

    private var fusedClient: FusedLocationProviderClient? = null
    private var ignorarCambiosChips = false

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            actualizarUbicacionParaOrden()
            viewModel.setOrdenarPorCercania(true)
        } else {
            ignorarCambiosChips = true
            binding.chipListaCercaMi.isChecked = false
            ignorarCambiosChips = false
            viewModel.setOrdenarPorCercania(false)
            Snackbar.make(binding.root, getString(R.string.mapa_permiso_denegado), Snackbar.LENGTH_LONG).show()
        }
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

        fusedClient = LocationServices.getFusedLocationProviderClient(requireContext())

        binding.recyclerPuntos.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerPuntos.adapter = adapter

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.refreshPuntos()
        }
        binding.fabMapa.setOnClickListener {
            findNavController().navigate(R.id.action_listaPuntosFragment_to_mapaPuntosFragment)
        }

        binding.recyclerPuntos.setHasFixedSize(true)

        configurarChipsFiltrosLista()

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is AppUIState.Loading -> binding.swipeRefresh.isRefreshing = true
                is AppUIState.Success -> binding.swipeRefresh.isRefreshing = false
                is AppUIState.Error -> {
                    binding.swipeRefresh.isRefreshing = false
                    submitListaFiltradaConScroll(emptyList())
                    Snackbar.make(binding.root, state.message, Snackbar.LENGTH_LONG).show()
                }
            }
        }

        viewModel.puntosVisibles.observe(viewLifecycleOwner) { visibles ->
            if (viewModel.uiState.value is AppUIState.Success) {
                submitListaFiltradaConScroll(visibles)
            }
        }

        if (viewModel.uiState.value !is AppUIState.Success) {
            viewModel.refreshPuntos()
        } else {
            viewModel.solicitarRecalculoPuntosVisibles()
        }
    }

    override fun onResume() {
        super.onResume()
        sincronizarChipsDesdeViewModel()
    }

    private fun sincronizarChipsDesdeViewModel() {
        ignorarCambiosChips = true
        binding.chipListaCercaMi.isChecked = viewModel.ordenarPorCercaniaActivo()
        binding.chipListaCargaRapida.isChecked = viewModel.filtroCargaRapidaActivo()
        when (viewModel.filtroTipoActual()?.trim()?.lowercase()) {
            "type 2" -> {
                binding.chipListaType2.isChecked = true
                binding.chipListaCcs.isChecked = false
            }
            "ccs" -> {
                binding.chipListaCcs.isChecked = true
                binding.chipListaType2.isChecked = false
            }
            else -> {
                binding.chipListaType2.isChecked = false
                binding.chipListaCcs.isChecked = false
            }
        }
        ignorarCambiosChips = false
    }

    private fun submitListaFiltradaConScroll(items: List<PuntoRecarga>) {
        adapter.submitList(items) {
            binding.recyclerPuntos.post {
                binding.recyclerPuntos.scrollToPosition(0)
            }
        }
    }

    private fun configurarChipsFiltrosLista() {
        binding.chipListaCercaMi.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            if (checked) {
                val granted = ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    actualizarUbicacionParaOrden()
                    viewModel.setOrdenarPorCercania(true)
                } else {
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                }
            } else {
                viewModel.setOrdenarPorCercania(false)
            }
        }
        binding.chipListaCargaRapida.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            viewModel.setFiltroCargaRapida(checked)
        }
        binding.chipListaType2.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            if (checked) {
                binding.chipListaCcs.isChecked = false
                viewModel.setFiltroTipo("Type 2")
            } else if (!binding.chipListaCcs.isChecked) {
                viewModel.setFiltroTipo(null)
            }
        }
        binding.chipListaCcs.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            if (checked) {
                binding.chipListaType2.isChecked = false
                viewModel.setFiltroTipo("CCS")
            } else if (!binding.chipListaType2.isChecked) {
                viewModel.setFiltroTipo(null)
            }
        }
    }

    private fun actualizarUbicacionParaOrden() {
        val client = fusedClient ?: return
        val granted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return

        client.lastLocation
            .addOnSuccessListener { location ->
                if (location != null) {
                    viewModel.actualizarUbicacionUsuario(location)
                } else {
                    solicitarUbicacionActual(client)
                }
            }
            .addOnFailureListener {
                solicitarUbicacionActual(client)
            }
    }

    private fun solicitarUbicacionActual(client: FusedLocationProviderClient) {
        val token = CancellationTokenSource().token
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token)
            .addOnSuccessListener { location ->
                if (location != null) {
                    viewModel.actualizarUbicacionUsuario(location)
                }
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fusedClient = null
        _binding = null
    }
}
