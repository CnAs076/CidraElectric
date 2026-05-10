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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.snackbar.Snackbar
import es.imovil.cidraelectric.CidraElectricApp
import es.imovil.cidraelectric.R
import es.imovil.cidraelectric.databinding.FragmentMapaPuntosBinding
import es.imovil.cidraelectric.model.PuntoRecarga
import es.imovil.cidraelectric.state.AppUIState
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory

class MapaPuntosFragment : Fragment(), OnMapReadyCallback {

    private var _binding: FragmentMapaPuntosBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PuntosViewModel by activityViewModels {
        PuntosViewModelFactory((requireActivity().application as CidraElectricApp).puntosRepository)
    }

    private var fusedClient: FusedLocationProviderClient? = null
    private var googleMap: GoogleMap? = null
    private var latestPuntos: List<PuntoRecarga> = emptyList()
    private var initialCameraHandled = false
    private var cameraState: CameraPosition? = null
    private var ignorarCambiosChips = false

    /** ID opcional pasado desde el detalle para centrar el mapa en un punto concreto. */
    private val focusPuntoId: Int by lazy {
        arguments?.getInt(ARG_FOCUS_PUNTO_ID, NO_FOCUS) ?: NO_FOCUS
    }
    private var focusHandled = false

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            aplicarCapaUbicacion()
        } else {
            Snackbar.make(binding.root, getString(R.string.mapa_permiso_denegado), Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraState = savedInstanceState?.getParcelable(KEY_CAMERA_STATE)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMapaPuntosBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val mapFragment = childFragmentManager.findFragmentById(R.id.mapHost)
            as com.google.android.gms.maps.SupportMapFragment
        mapFragment.getMapAsync(this)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.containerFiltrosMapa.setPadding(
                binding.containerFiltrosMapa.paddingLeft,
                bars.top + 8,
                binding.containerFiltrosMapa.paddingRight,
                binding.containerFiltrosMapa.paddingBottom,
            )
            binding.containerFiltrosMapa.post {
                googleMap?.setPadding(0, bars.top + binding.containerFiltrosMapa.height + 16, 0, bars.bottom)
            }
            insets
        }
        fusedClient = LocationServices.getFusedLocationProviderClient(requireContext())
        configurarChipsFiltros()

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is AppUIState.Success -> {
                    binding.textMapaEstado.visibility = View.GONE
                }
                is AppUIState.Loading -> {
                    binding.textMapaEstado.visibility = View.VISIBLE
                    binding.textMapaEstado.text = getString(R.string.mapa_cargando)
                }
                is AppUIState.Error -> {
                    binding.textMapaEstado.visibility = View.VISIBLE
                    binding.textMapaEstado.text = state.message
                }
            }
        }
        viewModel.puntosVisibles.observe(viewLifecycleOwner) { visibles ->
            latestPuntos = visibles
            if (visibles.isEmpty() && viewModel.uiState.value is AppUIState.Success) {
                binding.textMapaEstado.visibility = View.VISIBLE
                binding.textMapaEstado.text = getString(R.string.mapa_error_sin_datos)
            } else if (viewModel.uiState.value is AppUIState.Success) {
                binding.textMapaEstado.visibility = View.GONE
            }
            pintarMarcadoresSiListo()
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
        binding.chipCercaMi.isChecked = viewModel.ordenarPorCercaniaActivo()
        binding.chipCargaRapida.isChecked = viewModel.filtroCargaRapidaActivo()
        when (viewModel.filtroTipoActual()?.trim()?.lowercase()) {
            "type 2" -> {
                binding.chipType2.isChecked = true
                binding.chipCcs.isChecked = false
            }
            "ccs" -> {
                binding.chipCcs.isChecked = true
                binding.chipType2.isChecked = false
            }
            else -> {
                binding.chipType2.isChecked = false
                binding.chipCcs.isChecked = false
            }
        }
        ignorarCambiosChips = false
    }

    private fun configurarChipsFiltros() {
        binding.chipCercaMi.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            if (checked) {
                actualizarUbicacionUsuario()
            }
            viewModel.setOrdenarPorCercania(checked)
        }
        binding.chipCargaRapida.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            viewModel.setFiltroCargaRapida(checked)
        }
        binding.chipType2.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            if (checked) {
                binding.chipCcs.isChecked = false
                viewModel.setFiltroTipo("Type 2")
            } else if (!binding.chipCcs.isChecked) {
                viewModel.setFiltroTipo(null)
            }
        }
        binding.chipCcs.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            if (checked) {
                binding.chipType2.isChecked = false
                viewModel.setFiltroTipo("CCS")
            } else if (!binding.chipType2.isChecked) {
                viewModel.setFiltroTipo(null)
            }
        }
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        map.uiSettings.isMapToolbarEnabled = true
        map.uiSettings.isZoomControlsEnabled = true
        map.uiSettings.isCompassEnabled = true

        map.setOnMarkerClickListener { marker ->
            marker.showInfoWindow()
            false
        }
        map.setOnInfoWindowClickListener { marker ->
            val puntoId = marker.tag as? Int ?: return@setOnInfoWindowClickListener
            findNavController().navigate(
                R.id.action_mapaPuntosFragment_to_detallePuntoFragment,
                bundleOf(DetallePuntoFragment.ARG_PUNTO_ID to puntoId),
            )
        }

        aplicarCapaUbicacion()
        pintarMarcadoresSiListo()
    }

    private fun aplicarCapaUbicacion() {
        val map = googleMap ?: return
        val granted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            map.isMyLocationEnabled = true
            actualizarUbicacionUsuario()
        } else {
            map.isMyLocationEnabled = false
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun actualizarUbicacionUsuario() {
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

    private fun pintarMarcadoresSiListo() {
        val map = googleMap ?: return
        map.clear()

        val conCoord = latestPuntos.filter { it.addressInfo != null }

        // Si llegamos desde el detalle con un focusPuntoId que NO está en la lista
        // filtrada, lo añadimos aparte para que el usuario lo vea siempre.
        val puntoFoco = if (focusPuntoId != NO_FOCUS) viewModel.puntoPorId(focusPuntoId) else null
        val listaFinal = if (puntoFoco != null && conCoord.none { it.id == puntoFoco.id }) {
            conCoord + puntoFoco
        } else {
            conCoord
        }

        if (listaFinal.isEmpty()) {
            binding.textMapaEstado.visibility = View.VISIBLE
            binding.textMapaEstado.text = getString(R.string.mapa_error_sin_datos)
            return
        }
        binding.textMapaEstado.visibility = View.GONE

        val bounds = LatLngBounds.builder()
        var markerFoco: Marker? = null
        listaFinal.forEach { punto ->
            val info = punto.addressInfo ?: return@forEach
            val pos = LatLng(info.latitude, info.longitude)
            val esFoco = punto.id == focusPuntoId
            val marker = map.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(info.title ?: "Punto ${punto.id}")
                    .snippet(info.addressLine1 ?: info.town.orEmpty())
                    .icon(
                        BitmapDescriptorFactory.defaultMarker(
                            if (esFoco) BitmapDescriptorFactory.HUE_RED
                            else BitmapDescriptorFactory.HUE_AZURE,
                        ),
                    ),
            )
            marker?.tag = punto.id
            if (esFoco) markerFoco = marker
            bounds.include(pos)
        }

        val foco = markerFoco
        if (foco != null && !focusHandled) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(foco.position, ZOOM_FOCO))
            foco.showInfoWindow()
            focusHandled = true
            initialCameraHandled = true
        } else if (!initialCameraHandled) {
            initialCameraHandled = true
            if (cameraState != null) {
                map.moveCamera(CameraUpdateFactory.newCameraPosition(cameraState!!))
            } else {
                map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), 96))
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        googleMap?.cameraPosition?.let { outState.putParcelable(KEY_CAMERA_STATE, it) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fusedClient = null
        googleMap = null
        _binding = null
    }

    companion object {
        const val ARG_FOCUS_PUNTO_ID = "focusPuntoId"
        private const val KEY_CAMERA_STATE = "map_camera_state"
        private const val NO_FOCUS = -1
        private const val ZOOM_FOCO = 16f
    }
}
