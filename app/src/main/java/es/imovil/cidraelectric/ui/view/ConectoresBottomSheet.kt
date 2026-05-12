package es.imovil.cidraelectric.ui.view

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import es.imovil.cidraelectric.CidraElectricApp
import es.imovil.cidraelectric.databinding.BottomSheetConectoresBinding
import es.imovil.cidraelectric.ui.adapter.TiposConectorAdapter
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory

/**
 * Hoja modal para elegir los tipos de conector que se quieren ver. Sustituye a
 * los chips fijos de "Type 2" / "CCS" por un selector con icono oficial de
 * cada conector y un contador de puntos disponibles.
 *
 * Aplica los cambios de forma incremental: cada toque sobre un item ajusta el
 * filtro en el ViewModel y mapas y lista se reorganizan al instante.
 */
class ConectoresBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetConectoresBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PuntosViewModel by activityViewModels {
        val app = requireActivity().application as CidraElectricApp
        PuntosViewModelFactory(app.puntosRepository, app.preferenciasUsuario, app.networkMonitor)
    }

    private lateinit var adapter: TiposConectorAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = BottomSheetConectoresBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = TiposConectorAdapter(
            seleccionInicial = viewModel.filtroTiposConectorActual(),
            onCambioSeleccion = { ids -> viewModel.setFiltroTiposConector(ids) },
        )
        binding.recyclerConectores.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerConectores.adapter = adapter

        // Si abrimos antes de que la primera carga rellenara el catálogo, lo
        // pedimos en este momento para que la hoja no aparezca vacía.
        viewModel.actualizarCatalogoConectores()

        viewModel.tiposConectorDisponibles.observe(viewLifecycleOwner) { opciones ->
            adapter.submitList(opciones)
            binding.textConectoresVacio.visibility = if (opciones.isEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }

        binding.buttonLimpiarConectores.setOnClickListener {
            adapter.reemplazarSeleccion(emptySet())
        }
        binding.buttonCerrarConectores.setOnClickListener { dismiss() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "ConectoresBottomSheet"
    }
}
