package es.imovil.cidraelectric.ui.view

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.commit
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.slidingpanelayout.widget.SlidingPaneLayout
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
import es.imovil.cidraelectric.ui.util.CiudadFiltroDialog
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory

class ListaPuntosFragment : Fragment() {

    private var _binding: FragmentListaPuntosBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PuntosViewModel by activityViewModels {
        val app = requireActivity().application as CidraElectricApp
        PuntosViewModelFactory(app.puntosRepository, app.preferenciasUsuario, app.networkMonitor)
    }

    private var fusedClient: FusedLocationProviderClient? = null
    private var ignorarCambiosChips = false

    /**
     * Referencia al `SlidingPaneLayout` cuando estamos en modo tablet (existe
     * solo en `layout-sw600dp/fragment_lista_puntos.xml`). En móvil es `null`
     * y la navegación al detalle sigue siendo la clásica con `NavController`.
     */
    private var slidingPane: SlidingPaneLayout? = null

    /**
     * Callback del botón Atrás cuando el detalle está abierto encima de la
     * lista en modo tablet vertical (single-pane). Cierra el panel en vez de
     * salir de la app. Solo está habilitado cuando hay panel abierto.
     */
    private val cerrarPanelDetalleCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            slidingPane?.closePane()
        }
    }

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
            onPuntoSelected = { punto -> abrirDetallePunto(punto) },
            onFavoriteToggled = { punto ->
                viewModel.toggleFavorite(punto.id, punto.isFavorite)
            },
        )
    }

    /**
     * Estrategia de apertura del detalle:
     * - Si estamos en modo tablet ([slidingPane] != null), reemplazamos el
     *   fragment del panel derecho y abrimos el panel. Así no perdemos la
     *   lista de la izquierda en pantallas anchas y en pantallas estrechas
     *   el detalle se desliza encima cubriendo la lista.
     * - Si estamos en móvil, navegamos al detalle con `NavController` como
     *   siempre. Cambia toda la pantalla.
     */
    private fun abrirDetallePunto(punto: PuntoRecarga) {
        val pane = slidingPane
        if (pane != null) {
            childFragmentManager.commit {
                setReorderingAllowed(true)
                replace(
                    R.id.detalleContainer,
                    DetallePuntoFragment::class.java,
                    bundleOf(DetallePuntoFragment.ARG_PUNTO_ID to punto.id),
                )
            }
            pane.openPane()
        } else {
            findNavController().navigate(
                R.id.action_listaPuntosFragment_to_detallePuntoFragment,
                bundleOf(DetallePuntoFragment.ARG_PUNTO_ID to punto.id),
            )
        }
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

        configurarSlidingPaneSiProcede(view)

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
                    val mensaje = when (state.motivo) {
                        AppUIState.Error.Motivo.SIN_CONEXION ->
                            getString(R.string.error_sin_conexion)
                        AppUIState.Error.Motivo.GENERICO ->
                            state.message.ifBlank { getString(R.string.error_carga_puntos) }
                    }
                    Snackbar.make(binding.root, mensaje, Snackbar.LENGTH_LONG).show()
                }
            }
        }

        viewModel.puntosVisibles.observe(viewLifecycleOwner) { visibles ->
            if (viewModel.uiState.value is AppUIState.Success) {
                submitListaFiltradaConScroll(visibles)
            }
            actualizarContadorFiltros()
            actualizarContadorConectores()
        }

        viewModel.filtroCiudad.observe(viewLifecycleOwner) { ciudad ->
            actualizarChipCiudad(ciudad)
        }

        // Sincronización en directo de los chips de "Conectores" y "Filtros"
        // cuando el usuario cambia la selección desde sus bottom sheets:
        // observamos directamente los LiveData del ViewModel para no depender
        // de la pipeline de `puntosVisibles`.
        viewModel.filtroTiposConector.observe(viewLifecycleOwner) {
            actualizarContadorConectores()
        }
        viewModel.filtroCargaRapida.observe(viewLifecycleOwner) { actualizarContadorFiltros() }
        viewModel.filtroSoloOperativos.observe(viewLifecycleOwner) { actualizarContadorFiltros() }
        viewModel.filtroSoloFavoritos.observe(viewLifecycleOwner) { actualizarContadorFiltros() }

        // Cuando el VM termine de restaurar prefs (asíncrono), reflejamos el
        // estado del chip sin volver a disparar el listener (que volvería a
        // pedir el permiso de ubicación, etc.).
        viewModel.ordenarPorCercania.observe(viewLifecycleOwner) { activo ->
            if (binding.chipListaCercaMi.isChecked == activo) return@observe
            ignorarCambiosChips = true
            binding.chipListaCercaMi.isChecked = activo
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
        binding.chipListaCercaMi.isChecked = viewModel.ordenarPorCercaniaActivo()
        ignorarCambiosChips = false
        actualizarContadorFiltros()
        actualizarContadorConectores()
    }

    private fun submitListaFiltradaConScroll(items: List<PuntoRecarga>) {
        adapter.submitList(items) {
            binding.recyclerPuntos.post {
                binding.recyclerPuntos.scrollToPosition(0)
            }
        }
    }

    private fun configurarChipsFiltrosLista() {
        binding.chipListaCiudad.setOnClickListener {
            CiudadFiltroDialog.mostrar(
                contexto = requireContext(),
                ciudades = viewModel.ciudadesDisponibles.value.orEmpty(),
                seleccionada = viewModel.filtroCiudadActual(),
                onSeleccion = { ciudad -> viewModel.setFiltroCiudad(ciudad) },
            )
        }
        binding.chipListaCiudad.setOnCloseIconClickListener {
            viewModel.setFiltroCiudad(null)
        }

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
        binding.chipListaConectores.setOnClickListener {
            ConectoresBottomSheet().show(parentFragmentManager, ConectoresBottomSheet.TAG)
        }
        binding.chipListaFiltros.setOnClickListener {
            FiltrosBottomSheet().show(parentFragmentManager, FiltrosBottomSheet.TAG)
        }
    }

    /** Refresca el texto del chip "Filtros" con el contador de filtros activos. */
    private fun actualizarContadorFiltros() {
        val activos = viewModel.filtrosRefinamientoActivos()
        binding.chipListaFiltros.text = if (activos == 0) {
            getString(R.string.chip_filtros_neutro)
        } else {
            getString(R.string.chip_filtros_con_contador, activos)
        }
    }

    /** Refresca el texto del chip "Conectores" con el número de tipos seleccionados. */
    private fun actualizarContadorConectores() {
        val seleccionados = viewModel.filtroTiposConectorActual().size
        binding.chipListaConectores.text = if (seleccionados == 0) {
            getString(R.string.chip_conectores_neutro)
        } else {
            getString(R.string.chip_conectores_con_contador, seleccionados)
        }
    }

    /**
     * Refresca el aspecto del chip "Ciudad" según el filtro vigente. Misma lógica
     * que en el mapa: aspa visible cuando hay filtro activo para que el usuario
     * pueda limpiarlo de un toque.
     */
    private fun actualizarChipCiudad(ciudad: String?) {
        val chip = binding.chipListaCiudad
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

    /**
     * Localiza el `SlidingPaneLayout` solo si estamos en el layout de tablet.
     * La raíz del layout de tablet es un `SlidingPaneLayout`, mientras que la
     * del layout móvil es un `ConstraintLayout`; basta con comprobar el tipo.
     *
     * Nota: no le ponemos id explícito a la raíz porque ViewBinding exige que
     * el id de la raíz coincida entre todas las variantes del layout, y el
     * móvil no tiene `SlidingPaneLayout`.
     *
     * En modo tablet:
     *  - Habilita el callback del botón Atrás para que cierre el panel del
     *    detalle en lugar de salir de la app.
     *  - Sincroniza el estado `enabled` del callback con la apertura del
     *    panel a través de un `PanelSlideListener`.
     */
    private fun configurarSlidingPaneSiProcede(root: View) {
        val pane = root as? SlidingPaneLayout ?: return
        slidingPane = pane

        // `lockMode` UNLOCKED por defecto; en pantallas grandes donde caben
        // los dos paneles SlidingPaneLayout lo bloquea solo (no se puede
        // arrastrar). En estrechas el usuario podrá deslizar con el dedo.
        pane.addPanelSlideListener(object : SlidingPaneLayout.PanelSlideListener {
            override fun onPanelSlide(panel: View, slideOffset: Float) = Unit

            override fun onPanelOpened(panel: View) {
                // Si la configuración es "slideable" (single-pane) y el panel
                // del detalle está abierto encima de la lista, el botón Atrás
                // debe cerrarlo. En two-pane el panel está siempre "abierto"
                // pero `isSlideable` es false, así que el callback no actúa.
                cerrarPanelDetalleCallback.isEnabled = pane.isSlideable && pane.isOpen
            }

            override fun onPanelClosed(panel: View) {
                cerrarPanelDetalleCallback.isEnabled = false
            }
        })

        // Estado inicial del callback (lo recalculamos en el primer layout
        // por si la actividad se recrea con el panel ya abierto).
        pane.post {
            cerrarPanelDetalleCallback.isEnabled = pane.isSlideable && pane.isOpen
        }

        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            cerrarPanelDetalleCallback,
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        slidingPane = null
        fusedClient = null
        _binding = null
    }
}
