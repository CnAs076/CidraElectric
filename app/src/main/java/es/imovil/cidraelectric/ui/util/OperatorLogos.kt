package es.imovil.cidraelectric.ui.util

import androidx.annotation.DrawableRes
import es.imovil.cidraelectric.R

/**
 * Logotipos locales por nombre de operador (OpenChargeMap [OperatorInfo.Title]).
 * Sustituye los XML en [res/drawable] por PNG reales cuando los tengas (mismo nombre de recurso).
 */
object OperatorLogos {

    @DrawableRes
    fun getOperatorLogo(operatorName: String?): Int {
        if (operatorName.isNullOrBlank()) return R.drawable.img_charger_placeholder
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
            else -> R.drawable.img_charger_placeholder
        }
    }
}
