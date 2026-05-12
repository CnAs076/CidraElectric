package es.imovil.cidraelectric.ui.view

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.activityViewModels
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import es.imovil.cidraelectric.CidraElectricApp
import es.imovil.cidraelectric.databinding.BottomSheetFiltrosBinding
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory

/**
 * Hoja modal con los filtros de **refinamiento** que actúan sobre el conjunto
 * que ya están mostrando el mapa y la lista. Es el espacio reservado a los
 * criterios de "características" del enunciado, separados visualmente de los
 * chips de búsqueda dirigida (ciudad, proximidad, tipo).
 *
 * Comparte estado con el resto de la pantalla a través del ViewModel ámbito
 * Activity, así que cualquier ajuste aquí se refleja inmediatamente en mapa
 * y lista sin necesidad de sincronización manual.
 */
class FiltrosBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetFiltrosBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PuntosViewModel by activityViewModels {
        val app = requireActivity().application as CidraElectricApp
        PuntosViewModelFactory(app.puntosRepository, app.preferenciasUsuario, app.networkMonitor)
    }

    /**
     * Mientras estamos colocando los switches con el estado guardado del
     * ViewModel, ignoramos los listeners para que no reenvíen el cambio como
     * si fuera una acción del usuario.
     */
    private var ignorarCambios = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = BottomSheetFiltrosBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sincronizarConViewModel()
        configurarListeners()
    }

    private fun sincronizarConViewModel() {
        ignorarCambios = true
        binding.switchCargaRapida.isChecked = viewModel.filtroCargaRapidaActivo()
        binding.switchSoloOperativos.isChecked = viewModel.filtroSoloOperativosActivo()
        binding.switchSoloFavoritos.isChecked = viewModel.filtroSoloFavoritosActivo()
        ignorarCambios = false
    }

    private fun configurarListeners() {
        binding.switchCargaRapida.setOnCheckedChangeListener { _, checked ->
            if (!ignorarCambios) viewModel.setFiltroCargaRapida(checked)
        }
        binding.switchSoloOperativos.setOnCheckedChangeListener { _, checked ->
            if (!ignorarCambios) viewModel.setFiltroSoloOperativos(checked)
        }
        binding.switchSoloFavoritos.setOnCheckedChangeListener { _, checked ->
            if (!ignorarCambios) viewModel.setFiltroSoloFavoritos(checked)
        }
        binding.buttonLimpiarFiltros.setOnClickListener {
            ignorarCambios = true
            binding.switchCargaRapida.isChecked = false
            binding.switchSoloOperativos.isChecked = false
            binding.switchSoloFavoritos.isChecked = false
            ignorarCambios = false
            viewModel.setFiltroCargaRapida(false)
            viewModel.setFiltroSoloOperativos(false)
            viewModel.setFiltroSoloFavoritos(false)
        }
        binding.buttonCerrarFiltros.setOnClickListener { dismiss() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "FiltrosBottomSheet"
    }
}
