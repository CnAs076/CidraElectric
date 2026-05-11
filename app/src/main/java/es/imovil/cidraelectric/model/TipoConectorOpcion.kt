package es.imovil.cidraelectric.model

import androidx.annotation.StringRes

/**
 * Opción seleccionable en el filtro UI de tipos de conector. Encapsula el ID
 * de OpenChargeMap (clave técnica para filtrar) junto con el `@StringRes` de
 * su nombre legible y el número de puntos del dataset que tienen al menos un
 * conector de ese tipo.
 *
 * Llevamos el resId en lugar de la String resuelta para que la UI pueda
 * traducir al idioma del dispositivo en el momento de pintar (sin depender
 * del Locale que tuviera la app cuando se construyó la lista).
 */
data class TipoConectorOpcion(
    val id: Int,
    @StringRes val etiquetaResId: Int?,
    val numPuntos: Int,
)
