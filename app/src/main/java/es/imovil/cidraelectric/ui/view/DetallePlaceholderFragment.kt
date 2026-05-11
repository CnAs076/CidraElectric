package es.imovil.cidraelectric.ui.view

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import es.imovil.cidraelectric.R

/**
 * Pantalla "no hay nada seleccionado" del panel derecho de [ListaPuntosFragment]
 * en modo tablet. Solo pinta un icono y un par de líneas explicativas; toda la
 * interacción ocurre en el panel izquierdo.
 *
 * No tiene lógica: lo que hace es que el `FragmentContainerView` arranque con
 * algo decente cuando se infla el layout de tablet (`layout-sw600dp/fragment_lista_puntos.xml`)
 * y aún no se ha pulsado ningún punto.
 */
class DetallePlaceholderFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.fragment_detalle_placeholder, container, false)
}
