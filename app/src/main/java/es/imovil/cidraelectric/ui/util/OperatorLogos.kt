package es.imovil.cidraelectric.ui.util

import androidx.annotation.DrawableRes
import es.imovil.cidraelectric.R

/**
 * Logotipos locales por nombre de operador (OpenChargeMap [OperatorInfo.Title]).
 * El cribado es por substring en minúsculas para tolerar variantes ("Endesa", "Endesa X",
 * "Iberdrola Recarga Pública", etc.). Si el nombre no encaja, se cae al placeholder genérico.
 */
object OperatorLogos {

    @DrawableRes
    fun getOperatorLogo(operatorName: String?): Int {
        if (operatorName.isNullOrBlank()) return R.drawable.logo_generico
        return when {
            operatorName.contains("iberdrola", ignoreCase = true) -> R.drawable.logo_iberdrola
            operatorName.contains("tesla", ignoreCase = true) -> R.drawable.logo_tesla
            operatorName.contains("edp", ignoreCase = true) ||
                operatorName.contains("totalenergies", ignoreCase = true) -> R.drawable.logo_edp
            operatorName.contains("acciona", ignoreCase = true) -> R.drawable.logo_acciona
            operatorName.contains("repsol", ignoreCase = true) ||
                operatorName.contains("ibil", ignoreCase = true) -> R.drawable.logo_repsol
            operatorName.contains("zunder", ignoreCase = true) -> R.drawable.logo_zunder
            operatorName.contains("wenea", ignoreCase = true) -> R.drawable.logo_wenea
            operatorName.contains("endesa", ignoreCase = true) -> R.drawable.logo_endesa
            operatorName.contains("mercadona", ignoreCase = true) -> R.drawable.logo_mercadona
            operatorName.contains("ionity", ignoreCase = true) -> R.drawable.logo_ionity
            operatorName.contains("powerdot", ignoreCase = true) ||
                operatorName.contains("power dot", ignoreCase = true) ||
                operatorName.contains("power-dot", ignoreCase = true) -> R.drawable.logo_powerdot
            operatorName.contains("galp", ignoreCase = true) -> R.drawable.logo_galp
            operatorName.contains("shell", ignoreCase = true) ||
                operatorName.contains("newmotion", ignoreCase = true) -> R.drawable.logo_shell
            operatorName.contains("bp pulse", ignoreCase = true) ||
                operatorName.contains("bp recargas", ignoreCase = true) ||
                operatorName.contains("bp chargemaster", ignoreCase = true) ||
                operatorName.contains("aral", ignoreCase = true) -> R.drawable.logo_bp_pulse
            operatorName.contains("fastned", ignoreCase = true) -> R.drawable.logo_fastned
            operatorName.contains("e.on", ignoreCase = true) ||
                operatorName.contains("e-on", ignoreCase = true) ||
                operatorName.contains("eon drive", ignoreCase = true) -> R.drawable.logo_eon
            operatorName.contains("allego", ignoreCase = true) -> R.drawable.logo_allego
            operatorName.contains("atlante", ignoreCase = true) -> R.drawable.logo_atlante
            operatorName.contains("chargepoint", ignoreCase = true) ||
                operatorName.contains("charge point", ignoreCase = true) -> R.drawable.logo_chargepoint
            operatorName.contains("moeve", ignoreCase = true) ||
                operatorName.contains("cepsa", ignoreCase = true) -> R.drawable.logo_moeve
            operatorName.contains("naturgy", ignoreCase = true) -> R.drawable.logo_naturgy
            operatorName.contains("holaluz", ignoreCase = true) ||
                operatorName.contains("hola luz", ignoreCase = true) -> R.drawable.logo_holaluz
            else -> R.drawable.logo_generico
        }
    }

    /**
     * Indica si el logo del operador es claro/blanco y necesita un fondo oscuro
     * para verse bien en miniaturas (donde el fondo por defecto es blanco).
     */
    fun necesitaFondoOscuro(operatorName: String?): Boolean {
        if (operatorName.isNullOrBlank()) return false
        return operatorName.contains("powerdot", ignoreCase = true) ||
            operatorName.contains("power dot", ignoreCase = true) ||
            operatorName.contains("power-dot", ignoreCase = true)
    }
}
