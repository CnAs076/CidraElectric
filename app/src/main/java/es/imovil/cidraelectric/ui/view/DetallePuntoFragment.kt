package es.imovil.cidraelectric.ui.view

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import coil.load
import com.google.android.material.color.MaterialColors
import es.imovil.cidraelectric.CidraElectricApp
import es.imovil.cidraelectric.R
import es.imovil.cidraelectric.databinding.FragmentDetallePuntoBinding
import es.imovil.cidraelectric.databinding.ViewFichaConnectorCellBinding
import es.imovil.cidraelectric.model.Connection
import es.imovil.cidraelectric.model.ConnectionTypeLabels
import es.imovil.cidraelectric.model.PuntoRecarga
import es.imovil.cidraelectric.state.AppUIState
import es.imovil.cidraelectric.ui.adapter.PuntosAdapter
import es.imovil.cidraelectric.ui.util.ChargingUi
import es.imovil.cidraelectric.ui.util.OperatorLogos
import es.imovil.cidraelectric.ui.viewmodel.DetallePuntoViewModel
import es.imovil.cidraelectric.ui.viewmodel.DetallePuntoViewModelFactory
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory
import java.util.Locale

class DetallePuntoFragment : Fragment() {

    private var _binding: FragmentDetallePuntoBinding? = null
    private val binding get() = _binding!!

    /**
     * ViewModel compartido con el resto de pantallas. Lo conservamos por dos
     * motivos: dispara un `refreshPuntos()` si todavía no hay datos en caché
     * (caso de "process death" reabriendo directamente el detalle) y nos da
     * acceso al `uiState` global por si queremos mostrar errores de red.
     */
    private val viewModelCompartido: PuntosViewModel by activityViewModels {
        val app = requireActivity().application as CidraElectricApp
        PuntosViewModelFactory(app.puntosRepository, app.preferenciasUsuario, app.networkMonitor)
    }

    /**
     * ViewModel propio del detalle. Aplica el patrón
     * `MutableLiveData<Int> + switchMap` descrito en la práctica de
     * Arquitectura MVVM: cada vez que cambia el id seleccionado se observa
     * un nuevo flujo del repositorio sin reinstalar observadores en la vista.
     */
    private val detalleViewModel: DetallePuntoViewModel by viewModels {
        val app = requireActivity().application as CidraElectricApp
        DetallePuntoViewModelFactory(app.puntosRepository)
    }

    private val puntoId: Int by lazy { requireArguments().getInt(ARG_PUNTO_ID) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDetallePuntoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.buttonMostrarUbicacion.setOnClickListener {
            // En modo móvil el detalle es un destino del nav_graph y podemos
            // usar la acción específica (que aplica `popUpToInclusive` para
            // sacar el detalle del back stack). En modo tablet el detalle se
            // embebe dentro del fragment de lista y el destino actual del
            // NavController sigue siendo `listaPuntosFragment`, así que la
            // acción no existe desde ahí: navegamos al mapa por su id directo.
            val nav = findNavController()
            val args = bundleOf(MapaPuntosFragment.ARG_FOCUS_PUNTO_ID to puntoId)
            val actionId = R.id.action_detallePuntoFragment_to_mapaPuntosFragment
            if (nav.currentDestination?.getAction(actionId) != null) {
                nav.navigate(actionId, args)
            } else {
                nav.navigate(R.id.mapaPuntosFragment, args)
            }
        }

        // Indicamos al `DetallePuntoViewModel` qué punto queremos observar.
        // El propio ViewModel se encarga de transformar ese id en un
        // `LiveData<PuntoRecarga?>` mediante `switchMap`.
        detalleViewModel.seleccionar(puntoId)

        detalleViewModel.puntoSeleccionado.observe(viewLifecycleOwner) { punto ->
            if (punto != null) {
                mostrarPunto(punto)
            } else if (viewModelCompartido.uiState.value is AppUIState.Success) {
                // Sólo afirmamos "no encontrado" si ya tenemos lista cargada;
                // si la caché aún está vacía dejamos la UI en blanco a la
                // espera del primer fetch (mejor que parpadear el error).
                mostrarNoEncontrado()
            }
        }

        // Red de seguridad para "process death": si reabrimos directamente el
        // detalle (deep link, recreación), puede que aún no haya datos en
        // memoria. Disparamos un refresh para que el flujo emita en cuanto
        // el repositorio termine de cargar.
        if (viewModelCompartido.uiState.value !is AppUIState.Success) {
            viewModelCompartido.refreshPuntos()
        }
    }

    private fun mostrarNoEncontrado() {
        binding.textMensajeEstado.isVisible = true
        binding.textMensajeEstado.text = getString(R.string.punto_no_encontrado)
        binding.ivPuntoDetalleFull.isVisible = false
        binding.cardCabecera.isVisible = false
        binding.cardTecnica.isVisible = false
        binding.buttonMostrarUbicacion.isVisible = false
    }

    private fun mostrarContenidoPrincipal() {
        binding.textMensajeEstado.isVisible = false
        binding.cardCabecera.isVisible = true
        binding.cardTecnica.isVisible = true
        binding.buttonMostrarUbicacion.isVisible = true
    }

    private fun mostrarPunto(punto: PuntoRecarga) {
        mostrarContenidoPrincipal()
        val ctx = requireContext()
        val info = punto.addressInfo

        // Prioridad: foto del sitio en alta -> logo operador.
        val urlFotoSitio = punto.fullImageUrl?.takeIf { it.isNotBlank() }
        val logoRes = getOperatorLogo(punto.operatorInfo?.title)
        val operadorClaro = OperatorLogos.necesitaFondoOscuro(punto.operatorInfo?.title)

        binding.ivPuntoDetalleFull.setPadding(0, 0, 0, 0)
        binding.ivPuntoDetalleFull.isVisible = true
        binding.ivPuntoDetalleFull.scaleType = if (urlFotoSitio != null) {
            ImageView.ScaleType.CENTER_CROP
        } else {
            ImageView.ScaleType.FIT_CENTER
        }
        if (urlFotoSitio == null) {
            val pad = (36 * resources.displayMetrics.density).toInt()
            binding.ivPuntoDetalleFull.setPadding(pad, pad, pad, pad)
        }
        // Cabecera: si no hay foto y el logo es claro, fondo oscuro para legibilidad.
        binding.ivPuntoDetalleFull.setBackgroundColor(
            ContextCompat.getColor(
                ctx,
                if (urlFotoSitio == null && operadorClaro) R.color.cabecera_logo_oscuro
                else R.color.white,
            ),
        )
        // Reset inmediato + carga única con fallback al logo operador.
        binding.ivPuntoDetalleFull.setImageResource(R.drawable.img_photo_loading_placeholder)
        binding.ivPuntoDetalleFull.load(urlFotoSitio) {
            placeholder(R.drawable.img_photo_loading_placeholder)
            error(logoRes)
            fallback(logoRes)
            crossfade(300)
        }

        binding.textTitulo.text = info?.title?.takeIf { it.isNotBlank() }
            ?: "${getString(R.string.title_detalle)} ${punto.id}"

        binding.textDireccion.text =
            buildString {
                info?.addressLine1?.takeIf { it.isNotBlank() }?.let { append(it) }
                info?.town?.takeIf { it.isNotBlank() }?.let {
                    if (isNotEmpty()) append(". ")
                    append(it)
                }
            }.ifBlank { getString(R.string.estado_desconocido) }

        if (punto.isFavorite) {
            binding.textBadgeFavorito.isVisible = true
            binding.cardCabecera.strokeWidth =
                resources.getDimensionPixelSize(R.dimen.detalle_stroke_favorito)
            binding.cardCabecera.strokeColor =
                ContextCompat.getColor(ctx, R.color.cabecera_favorito_stroke)
            binding.cardCabecera.setCardBackgroundColor(
                ContextCompat.getColor(ctx, R.color.cabecera_favorito_bg_tint),
            )
        } else {
            binding.textBadgeFavorito.isVisible = false
            binding.cardCabecera.strokeWidth = 0
            binding.cardCabecera.strokeColor = Color.TRANSPARENT
            binding.cardCabecera.setCardBackgroundColor(
                MaterialColors.getColor(
                    binding.cardCabecera,
                    com.google.android.material.R.attr.colorSurface,
                    ContextCompat.getColor(ctx, R.color.white),
                ),
            )
        }

        val estado = ChargingUi.estadoVisual(ctx, punto.statusType?.id)
        binding.chipEstado.text = estado.texto
        binding.chipEstado.chipBackgroundColor = ColorStateList.valueOf(
            ContextCompat.getColor(ctx, estado.colorRes),
        )
        val chipTextColor = when (estado.colorRes) {
            R.color.chip_estado_mantenimiento ->
                ContextCompat.getColor(ctx, R.color.black)
            else -> ContextCompat.getColor(ctx, R.color.white)
        }
        binding.chipEstado.setTextColor(chipTextColor)
        binding.dotEstado.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(ctx, estado.colorRes),
        )

        val rayo = getString(R.string.icono_rayo) + "\u00A0"
        val maxKw = punto.connections?.mapNotNull { it.powerKw }?.maxOrNull()
        binding.textPotenciaInfo.text = maxKw?.let {
            rayo + String.format(Locale.getDefault(), "%.1f kW", it)
        } ?: (rayo + getString(R.string.potencia_no_especificada))
        val boltColor = ContextCompat.getColor(ctx, ChargingUi.powerBoltColorRes(maxKw))
        ImageViewCompat.setImageTintList(
            binding.imageFichaPotencia,
            ColorStateList.valueOf(boltColor),
        )

        val opTitle = punto.operatorInfo?.title?.takeIf { it.isNotBlank() }
        if (opTitle != null) {
            binding.rowOperadorFicha.isVisible = true
            binding.dividerTrasOperador.isVisible = true
            binding.textOperadorNombre.text = opTitle
            binding.imageOperadorLogo.setImageResource(getOperatorLogo(opTitle))
            binding.imageOperadorLogo.imageTintList = null
            binding.imageOperadorLogo.setBackgroundResource(
                if (OperatorLogos.necesitaFondoOscuro(opTitle))
                    R.drawable.bg_logo_operador_oscuro
                else 0,
            )
        } else {
            binding.rowOperadorFicha.isVisible = false
            binding.dividerTrasOperador.isVisible = false
        }

        rellenarGridConectores(punto.connections)

        if (info != null) {
            binding.textUbicacionInfo.text = String.format(
                Locale.getDefault(),
                "%.5f, %.5f",
                info.latitude,
                info.longitude,
            )
        } else {
            binding.textUbicacionInfo.text = getString(R.string.ubicacion_no_disponible)
        }
    }

    private fun rellenarGridConectores(conexiones: List<Connection>?) {
        binding.gridConectores.removeAllViews()
        val tipos = conexiones?.mapNotNull { it.connectionTypeId }?.distinct().orEmpty()
        if (tipos.isEmpty()) {
            binding.textFichaConectoresTitulo.isVisible = false
            binding.textFichaConectoresEsquema.isVisible = false
            binding.gridConectores.isVisible = false
            return
        }
        binding.textFichaConectoresTitulo.isVisible = true
        binding.textFichaConectoresEsquema.isVisible = true
        binding.gridConectores.isVisible = true

        val inflater = layoutInflater
        tipos.forEachIndexed { index, typeId ->
            val cellBinding = ViewFichaConnectorCellBinding.inflate(
                inflater,
                binding.gridConectores,
                false,
            )
            cellBinding.cellConnectorIcon.setImageResource(getConnectorIcon(typeId))
            cellBinding.cellConnectorIcon.imageTintList = null
            val resId = ConnectionTypeLabels.etiquetaResId(typeId)
            cellBinding.cellConnectorCaption.text = if (resId != null) {
                getString(resId)
            } else {
                getString(R.string.connector_type_fallback, typeId)
            }

            val row = index / 2
            val col = index % 2
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(row, 1, 1f),
                GridLayout.spec(col, 1, 1f),
            ).apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
            }
            binding.gridConectores.addView(cellBinding.root, lp)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun getOperatorLogo(operatorName: String?): Int =
        OperatorLogos.getOperatorLogo(operatorName)

    private fun getConnectorIcon(connectionTypeId: Int): Int =
        PuntosAdapter.getConnectorIcon(connectionTypeId)

    companion object {
        const val ARG_PUNTO_ID = "puntoId"
    }
}
