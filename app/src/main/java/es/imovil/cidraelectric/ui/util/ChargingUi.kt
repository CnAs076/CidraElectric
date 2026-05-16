package es.imovil.cidraelectric.ui.util

import android.content.Context
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import es.imovil.cidraelectric.R

/**
 * Iconos de conector, estados OCM y colores de potencia para vistas.
 */
object ChargingUi {

    /**
     * Devuelve el icono del conector según el ID de OpenChargeMap.
     * IDs verificados contra openchargemap/ocm-data/reference.json.
     * Distingue entre socket only (sin cable, ID 25) y tethered (con cable, ID 1036).
     * CCS y CHAdeMO son siempre tethered por norma (DC con refrigeración líquida).
     */
    @DrawableRes
    fun getConnectorIcon(connectionTypeId: Int): Int = when (connectionTypeId) {
        25 -> R.drawable.connector_type2
        1036 -> R.drawable.connector_type2_tethered
        32, 33 -> R.drawable.connector_ccs2
        2 -> R.drawable.connector_chademo
        13, 28 -> R.drawable.connector_schuko
        27, 30 -> R.drawable.connector_tesla
        29 -> R.drawable.connector_tesla_roadster
        16, 34 -> R.drawable.connector_cee3
        17, 35 -> R.drawable.connector_cee5
        else -> R.drawable.ic_ev_station
    }

    /**
     * Indica si el conector lleva cable fijo en el poste (no necesitas el tuyo).
     * Útil para mostrar un badge "Cable incluido" en la UI.
     */
    fun esTethered(connectionTypeId: Int?): Boolean = when (connectionTypeId) {
        2, 27, 30, 32, 33, 1036 -> true
        else -> false
    }

    @DrawableRes
    fun getConnectorIcon(connectionTypeId: Int?): Int =
        if (connectionTypeId == null) R.drawable.ic_ev_station else getConnectorIcon(connectionTypeId)

    /** &lt;22 kW gris, 22–50 kW azul, &gt;50 kW naranja/rojo. */
    @ColorRes
    fun powerBoltColorRes(maxKw: Double?): Int = when {
        maxKw == null -> R.color.power_tier_unknown
        maxKw < 22.0 -> R.color.power_tier_slow
        maxKw <= 50.0 -> R.color.power_tier_fast
        else -> R.color.power_tier_ultra
    }

    /**
     * Formatea la potencia máxima con el icono de rayo y unidad kW.
     * Usa el string resource potencia_no_especificada si la potencia es null.
     */
    fun formatPower(context: Context, maxKw: Double?): String {
        val rayo = context.getString(R.string.icono_rayo) + " "
        return maxKw?.let {
            rayo + String.format(java.util.Locale.getDefault(), "%.1f kW", it)
        } ?: (rayo + context.getString(R.string.potencia_no_especificada))
    }

    data class EstadoCargaVisual(val texto: String, @ColorRes val colorRes: Int)

    /**
     * StatusTypeID: 50 operativo (verde), 75 en uso (azul), resto mantenimiento/desconocido (gris).
     */
    fun estadoVisual(
        context: Context,
        statusTypeId: Int?,
    ): EstadoCargaVisual {
        when (statusTypeId) {
            50 -> return EstadoCargaVisual(
                context.getString(R.string.estado_operativo),
                R.color.chip_estado_operativo_id50,
            )
            75 -> return EstadoCargaVisual(
                context.getString(R.string.estado_en_uso),
                R.color.chip_estado_en_uso_id75,
            )
        }
        return EstadoCargaVisual(
            context.getString(R.string.estado_mantenimiento_desconocido),
            R.color.chip_estado_mantenimiento,
        )
    }
}
