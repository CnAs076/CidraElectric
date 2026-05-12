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
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.launch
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
import es.imovil.cidraelectric.ui.util.CiudadFiltroDialog
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory

class MapaPuntosFragment : Fragment(), OnMapReadyCallback {

    private var _binding: FragmentMapaPuntosBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PuntosViewModel by activityViewModels {
        val app = requireActivity().application as CidraElectricApp
        PuntosViewModelFactory(app.puntosRepository, app.preferenciasUsuario, app.networkMonitor)
    }

    private var fusedClient: FusedLocationProviderClient? = null
    private var googleMap: GoogleMap? = null
    private var latestPuntos: List<PuntoRecarga> = emptyList()
    private var initialCameraHandled = false
    private var cameraState: CameraPosition? = null
    private var ignorarCambiosChips = false

    /**
     * Markers actualmente pintados sobre el mapa. Los gestionamos a mano para
     * poder retirarlos uno a uno antes de cada repintado: confiar solo en
     * `googleMap.clear()` ha demostrado dejar artefactos visuales si el
     * InfoWindow estaba abierto cuando el conjunto cambia.
     */
    private val markersActuales = mutableListOf<Marker>()

    /** ID opcional pasado desde el detalle para centrar el mapa en un punto concreto. */
    private val focusPuntoId: Int by lazy {
        arguments?.getInt(ARG_FOCUS_PUNTO_ID, NO_FOCUS) ?: NO_FOCUS
    }
    private var focusHandled = false

    /**
     * Se pone a false cuando el chip "Cerca de mí" se activa, para forzar un re-encuadre
     * automático en cuanto llegue la ubicación. Una vez encuadrado, se queda en true y
     * el usuario puede mover la cámara libremente sin que la app le snap-back.
     */
    private var cercaCentradoYa = false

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
        // Si Android mató el proceso, savedInstanceState está vacío. En ese
        // caso recurrimos a la cámara persistida en DataStore para no perder
        // el último encuadre del usuario tras volver días después.
        if (cameraState == null) {
            lifecycleScope.launch {
                val guardada = viewModel.camaraMapaGuardada() ?: return@launch
                if (cameraState == null && !initialCameraHandled) {
                    cameraState = CameraPosition.Builder()
                        .target(LatLng(guardada.latitud, guardada.longitud))
                        .zoom(guardada.zoom)
                        .build()
                    // Si el mapa ya estaba listo y aún no se encuadró, lo
                    // movemos ahora con la cámara recién recuperada.
                    googleMap?.let { mapa ->
                        if (!initialCameraHandled) {
                            mapa.moveCamera(CameraUpdateFactory.newCameraPosition(cameraState!!))
                            initialCameraHandled = true
                        }
                    }
                }
            }
        }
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
                    binding.textMapaEstado.text = state.message.ifBlank {
                        getString(R.string.error_carga_puntos)
                    }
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
            actualizarContadorFiltros()
            actualizarContadorConectores()
        }

        viewModel.filtroCiudad.observe(viewLifecycleOwner) { ciudad ->
            actualizarChipCiudad(ciudad)
        }

        // Observamos directamente las LiveData de los filtros para que los
        // contadores de los chips se sincronicen al instante con los cambios
        // que el usuario hace desde los bottom sheets, sin esperar a que la
        // pipeline de búsqueda+filtrado vuelva a emitir `puntosVisibles`.
        viewModel.filtroTiposConector.observe(viewLifecycleOwner) {
            actualizarContadorConectores()
        }
        viewModel.filtroCargaRapida.observe(viewLifecycleOwner) { actualizarContadorFiltros() }
        viewModel.filtroSoloOperativos.observe(viewLifecycleOwner) { actualizarContadorFiltros() }
        viewModel.filtroSoloFavoritos.observe(viewLifecycleOwner) { actualizarContadorFiltros() }

        // Restauración asíncrona desde DataStore: cuando la coroutine del VM
        // termine de leer las preferencias, el chip "Cerca de mí" debe
        // reflejar el valor guardado sin disparar la lógica del listener.
        viewModel.ordenarPorCercania.observe(viewLifecycleOwner) { activo ->
            if (binding.chipCercaMi.isChecked == activo) return@observe
            ignorarCambiosChips = true
            binding.chipCercaMi.isChecked = activo
            ignorarCambiosChips = false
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
        ignorarCambiosChips = false
        actualizarContadorFiltros()
        actualizarContadorConectores()
    }

    private fun configurarChipsFiltros() {
        binding.chipCiudad.setOnClickListener {
            CiudadFiltroDialog.mostrar(
                contexto = requireContext(),
                ciudades = viewModel.ciudadesDisponibles.value.orEmpty(),
                seleccionada = viewModel.filtroCiudadActual(),
                onSeleccion = { ciudad -> viewModel.setFiltroCiudad(ciudad) },
            )
        }
        binding.chipCiudad.setOnCloseIconClickListener {
            viewModel.setFiltroCiudad(null)
        }

        binding.chipCercaMi.setOnCheckedChangeListener { _, checked ->
            if (ignorarCambiosChips) return@setOnCheckedChangeListener
            if (checked) {
                cercaCentradoYa = false
                actualizarUbicacionUsuario()
            }
            viewModel.setOrdenarPorCercania(checked)
        }
        binding.chipConectores.setOnClickListener {
            ConectoresBottomSheet().show(parentFragmentManager, ConectoresBottomSheet.TAG)
        }
        binding.chipFiltros.setOnClickListener {
            FiltrosBottomSheet().show(parentFragmentManager, FiltrosBottomSheet.TAG)
        }
    }

    /**
     * Refresca el texto del chip "Filtros" con el número de criterios de
     * refinamiento activos para que el usuario vea de un vistazo si hay algo
     * aplicado sin tener que abrir la hoja modal.
     */
    private fun actualizarContadorFiltros() {
        val activos = viewModel.filtrosRefinamientoActivos()
        binding.chipFiltros.text = if (activos == 0) {
            getString(R.string.chip_filtros_neutro)
        } else {
            getString(R.string.chip_filtros_con_contador, activos)
        }
    }

    /** Refresca el texto del chip "Conectores" con el número de tipos seleccionados. */
    private fun actualizarContadorConectores() {
        val seleccionados = viewModel.filtroTiposConectorActual().size
        binding.chipConectores.text = if (seleccionados == 0) {
            getString(R.string.chip_conectores_neutro)
        } else {
            getString(R.string.chip_conectores_con_contador, seleccionados)
        }
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        map.uiSettings.isMapToolbarEnabled = false
        map.uiSettings.isZoomControlsEnabled = true
        map.uiSettings.isCompassEnabled = true

        // Doble tap UX: primer click sobre marker = preview (centra + InfoWindow);
        // segundo click sobre el mismo marker = abre detalle. Así evitamos depender
        // del clic exacto sobre el InfoWindow (que podía quedar tapado por el
        // contenedor de chips superior y dar la sensación de "no responde").
        map.setOnMarkerClickListener { marker ->
            val puntoId = marker.tag as? Int
            if (marker.isInfoWindowShown && puntoId != null) {
                findNavController().navigate(
                    R.id.action_mapaPuntosFragment_to_detallePuntoFragment,
                    bundleOf(DetallePuntoFragment.ARG_PUNTO_ID to puntoId),
                )
            } else {
                map.animateCamera(CameraUpdateFactory.newLatLng(marker.position))
                marker.showInfoWindow()
            }
            true
        }
        // Como red de seguridad, un click sobre el InfoWindow también navega.
        map.setOnInfoWindowClickListener { marker ->
            val puntoId = marker.tag as? Int ?: return@setOnInfoWindowClickListener
            findNavController().navigate(
                R.id.action_mapaPuntosFragment_to_detallePuntoFragment,
                bundleOf(DetallePuntoFragment.ARG_PUNTO_ID to puntoId),
            )
        }

        // Persistimos la cámara cuando el usuario termina un gesto. Solo si la
        // cámara inicial ya se aplicó: si guardamos durante la animación de
        // encuadre automático sobreescribiríamos la última posición real del
        // usuario con la default.
        map.setOnCameraIdleListener {
            if (!initialCameraHandled) return@setOnCameraIdleListener
            val pos = map.cameraPosition
            viewModel.guardarCamaraMapa(
                latitud = pos.target.latitude,
                longitud = pos.target.longitude,
                zoom = pos.zoom,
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
        // Cerramos InfoWindows explícitamente antes de retirar los markers, si no
        // alguna build de Maps deja el bocadillo en pantalla anclado a un marker
        // que ya no existe.
        markersActuales.forEach {
            it.hideInfoWindow()
            it.remove()
        }
        markersActuales.clear()
        map.clear()

        val cercaActivo = viewModel.ordenarPorCercaniaActivo()
        val ubicacion = viewModel.ubicacionUsuario()
        val baseConCoord = latestPuntos.filter { it.addressInfo != null }

        // Cerca de mí + ubicación: nos quedamos solo con los N más cercanos para que el
        // usuario vea claramente cuáles tiene a mano. Sin ubicación todavía pintamos todos
        // (se re-pintará con el limite cuando llegue Fused).
        val conCoord = if (cercaActivo && ubicacion != null) {
            baseConCoord.take(LIMITE_MAPA_CERCA)
        } else {
            baseConCoord
        }

        // Si llegamos desde el detalle con un focusPuntoId que NO está en la lista
        // filtrada, lo añadimos aparte SOLO la primera vez (mientras `focusHandled`
        // sea false). Una vez animada la cámara al foco, dejamos que el conjunto de
        // búsqueda mande para no arrastrar markers que el usuario ya filtró fuera.
        val puntoFoco =
            if (focusPuntoId != NO_FOCUS && !focusHandled) viewModel.puntoPorId(focusPuntoId)
            else null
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
            // Si la API devuelve el campo vacío (no null), `?:` no cae al fallback;
            // por eso usamos takeIf { isNotBlank } para asegurar título visible.
            // Si todo el InfoWindow quedase vacío, Maps no lo mostraría al pulsar.
            val titulo = info.title?.takeIf { it.isNotBlank() }
                ?: "Punto ${punto.id}"
            val direccionResumen = listOfNotNull(
                info.addressLine1?.takeIf { it.isNotBlank() },
                info.town?.takeIf { it.isNotBlank() },
            ).joinToString(", ")
            val marker = map.addMarker(
                MarkerOptions()
                    .position(pos)
                    .title(titulo)
                    .snippet(direccionResumen)
                    .icon(
                        BitmapDescriptorFactory.defaultMarker(
                            if (esFoco) BitmapDescriptorFactory.HUE_RED
                            else BitmapDescriptorFactory.HUE_AZURE,
                        ),
                    ),
            )
            if (marker != null) {
                marker.tag = punto.id
                markersActuales.add(marker)
                if (esFoco) markerFoco = marker
            }
            bounds.include(pos)
        }

        val foco = markerFoco
        val debeEncuadrarCerca = cercaActivo && ubicacion != null && !cercaCentradoYa
        when {
            foco != null && !focusHandled -> {
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(foco.position, ZOOM_FOCO))
                foco.showInfoWindow()
                focusHandled = true
                initialCameraHandled = true
            }
            debeEncuadrarCerca -> {
                bounds.include(LatLng(ubicacion!!.latitude, ubicacion.longitude))
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), PADDING_CERCA))
                cercaCentradoYa = true
                initialCameraHandled = true
            }
            !initialCameraHandled -> {
                initialCameraHandled = true
                if (cameraState != null) {
                    map.moveCamera(CameraUpdateFactory.newCameraPosition(cameraState!!))
                } else {
                    map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), 96))
                }
            }
        }
    }

    /**
     * Refresca el aspecto del chip "Ciudad" según el filtro vigente:
     * - Sin filtro: texto neutro y sin icono de cerrar.
     * - Con filtro: muestra "Ciudad: <nombre>" y un aspa para limpiarlo.
     */
    private fun actualizarChipCiudad(ciudad: String?) {
        val chip = binding.chipCiudad
        if (ciudad.isNullOrBlank()) {
            chip.text = getString(R.string.mapa_chip_ciudad)
            chip.isCloseIconVisible = false
            chip.isChipIconVisible = true
        } else {
            chip.text = getString(R.string.mapa_chip_ciudad_seleccionada, ciudad)
            chip.isCloseIconVisible = true
            chip.isChipIconVisible = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        googleMap?.cameraPosition?.let { outState.putParcelable(KEY_CAMERA_STATE, it) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        markersActuales.clear()
        fusedClient = null
        googleMap = null
        _binding = null
    }

    companion object {
        const val ARG_FOCUS_PUNTO_ID = "focusPuntoId"
        private const val KEY_CAMERA_STATE = "map_camera_state"
        private const val NO_FOCUS = -1
        private const val ZOOM_FOCO = 16f
        private const val LIMITE_MAPA_CERCA = 20
        private const val PADDING_CERCA = 140
    }
}
