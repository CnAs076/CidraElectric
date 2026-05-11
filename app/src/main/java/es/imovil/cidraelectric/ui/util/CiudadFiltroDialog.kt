package es.imovil.cidraelectric.ui.util

import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import es.imovil.cidraelectric.R

/**
 * Diálogo reutilizable para escoger una ciudad de la lista de localidades
 * disponibles. Sigue el patrón de selección única con una opción adicional
 * "Todas las ciudades" que devuelve `null` para limpiar el filtro.
 */
object CiudadFiltroDialog {

    /**
     * Abre el diálogo. Si [ciudades] está vacío, muestra un aviso en lugar del listado.
     *
     * @param contexto contexto Activity/Fragment.
     * @param ciudades catálogo ya ordenado de ciudades.
     * @param seleccionada ciudad actualmente filtrada (`null` si ninguna).
     * @param onSeleccion devuelve la ciudad escogida o `null` para limpiar el filtro.
     */
    fun mostrar(
        contexto: Context,
        ciudades: List<String>,
        seleccionada: String?,
        onSeleccion: (String?) -> Unit,
    ) {
        if (ciudades.isEmpty()) {
            MaterialAlertDialogBuilder(contexto)
                .setTitle(R.string.dialog_titulo_ciudad)
                .setMessage(R.string.dialog_ciudades_vacio)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }
        val opciones = listOf(contexto.getString(R.string.dialog_opcion_todas_ciudades)) + ciudades
        val indexSeleccionado = if (seleccionada == null) {
            0
        } else {
            ciudades.indexOfFirst { it.equals(seleccionada, ignoreCase = true) }
                .let { if (it >= 0) it + 1 else 0 }
        }

        var eleccion = indexSeleccionado
        MaterialAlertDialogBuilder(contexto)
            .setTitle(R.string.dialog_titulo_ciudad)
            .setSingleChoiceItems(opciones.toTypedArray(), indexSeleccionado) { _, which ->
                eleccion = which
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val nueva = if (eleccion == 0) null else ciudades[eleccion - 1]
                onSeleccion(nueva)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
            .also(AlertDialog::show)
    }
}
