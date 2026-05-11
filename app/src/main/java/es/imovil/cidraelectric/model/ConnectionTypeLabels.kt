package es.imovil.cidraelectric.model

import androidx.annotation.StringRes
import es.imovil.cidraelectric.R

/**
 * Mapeo de [Connection.connectionTypeId] (OpenChargeMap) a recursos `string` de
 * la app. Devolvemos un `@StringRes` en vez de un `String` literal para que el
 * texto se internacionalice automáticamente al cambiar el idioma del
 * dispositivo (inglés/castellano).
 */
object ConnectionTypeLabels {

    private val porId: Map<Int, Int> = mapOf(
        0 to R.string.connector_type_0,
        1 to R.string.connector_type_1,
        2 to R.string.connector_type_2,
        3 to R.string.connector_type_3,
        4 to R.string.connector_type_4,
        13 to R.string.connector_type_13,
        16 to R.string.connector_type_16,
        17 to R.string.connector_type_17,
        25 to R.string.connector_type_25,
        26 to R.string.connector_type_26,
        27 to R.string.connector_type_27,
        28 to R.string.connector_type_28,
        29 to R.string.connector_type_29,
        30 to R.string.connector_type_30,
        32 to R.string.connector_type_32,
        33 to R.string.connector_type_33,
        34 to R.string.connector_type_34,
        35 to R.string.connector_type_35,
        36 to R.string.connector_type_36,
        1036 to R.string.connector_type_1036,
        1037 to R.string.connector_type_1037,
        1041 to R.string.connector_type_1041,
    )

    /**
     * Devuelve el resId del nombre legible del conector. Si el ID no está
     * mapeado, devuelve `null` y el llamador elige cómo formatearlo (con el
     * fallback "Tipo X" o "Tipo estándar (ID X)").
     */
    @StringRes
    fun etiquetaResId(connectionTypeId: Int?): Int? {
        if (connectionTypeId == null) return null
        return porId[connectionTypeId]
    }
}
