package es.imovil.cidraelectric.ui.view

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import es.imovil.cidraelectric.BuildConfig
import es.imovil.cidraelectric.R
import es.imovil.cidraelectric.databinding.FragmentAcercaDeBinding

/**
 * Pantalla "Acerca de". Muestra metadatos de la app (nombre y versión),
 * créditos de datos (OpenChargeMap), un resumen de las librerías usadas
 * apuntando a `docs/LIBRERIAS.md`, y la nota legal sobre licencias y logos
 * comerciales.
 *
 * Es una pantalla puramente informativa: no observa LiveData ni dispara
 * navegaciones, así que el fragment es mínimo y solo rellena el `TextView`
 * de versión a partir de `BuildConfig`.
 *
 * Inicialización del ViewBinding: usamos la **variante B** del material de
 * Informática Móvil (constructor `Fragment(R.layout.xxx)` + `bind(view)` en
 * `onViewCreated`). El `Fragment` se encarga de inflar el layout a partir
 * del recurso pasado en el constructor, así que no necesitamos sobrescribir
 * `onCreateView`; solo enlazar el binding ya creado.
 */
class AcercaDeFragment : Fragment(R.layout.fragment_acerca_de) {

    private var _binding: FragmentAcercaDeBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAcercaDeBinding.bind(view)
        binding.textAppVersion.text = getString(R.string.acerca_version, BuildConfig.VERSION_NAME)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
