package es.imovil.cidraelectric.ui.util

import android.content.Context
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import es.imovil.cidraelectric.R

/**
 * Iconos de conector, estados OCM y colores de potencia para vistas.
 */
object ChargingUi {

    @DrawableRes
    fun getConnectorIcon(connectionTypeId: Int): Int = when (connectionTypeId) {
        25 -> R.drawable.ic_connector_type2
        33 -> R.drawable.ic_connector_ccs2
        2 -> R.drawable.ic_connector_chademo
        else -> R.drawable.ic_ev_station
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
