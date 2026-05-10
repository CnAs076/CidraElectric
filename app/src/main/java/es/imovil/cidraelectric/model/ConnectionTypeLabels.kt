package es.imovil.cidraelectric.model

/**
 * Nombres legibles para [Connection.connectionTypeId] según OpenChargeMap.
 * Si el ID no está mapeado, se muestra un texto genérico con el número.
 */
object ConnectionTypeLabels {

    private val porId: Map<Int, String> = mapOf(
        0 to "Desconocido",
        1 to "Type 1 (J1772)",
        2 to "CHAdeMO",
        3 to "BS1363 (UK Tipo G)",
        4 to "Blue Commando (CEE 16A)",
        13 to "Europlug (CEE 7/16)",
        16 to "CEE 3 pines (industrial)",
        17 to "CEE 5 pines (industrial)",
        25 to "Type 2 (Mennekes, enchufe)",
        26 to "SCAME Type 3C",
        27 to "Tesla Supercharger",
        28 to "Schuko (CEE 7/4, Tipo F)",
        30 to "Tesla (Model S/X)",
        32 to "CCS Combo 1 (Type 1)",
        33 to "CCS Combo 2 (Type 2)",
        34 to "IEC 60309 3 pines",
        35 to "IEC 60309 5 pines",
        36 to "SCAME Type 3A (baja potencia)",
        1036 to "Type 2 (cable integrado)",
        1037 to "Tipo J (Suiza, T13)",
        1041 to "Trifásico 5 pines (AS/NZ 3123)",
    )

    fun etiqueta(connectionTypeId: Int?): String? {
        if (connectionTypeId == null) return null
        return porId[connectionTypeId] ?: "Tipo estándar (ID $connectionTypeId)"
    }
}
