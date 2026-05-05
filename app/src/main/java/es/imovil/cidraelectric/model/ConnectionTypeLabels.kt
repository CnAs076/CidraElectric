package es.imovil.cidraelectric.model

/**
 * Nombres legibles para [Connection.connectionTypeId] según OpenChargeMap.
 * Si el ID no está mapeado, se muestra un texto genérico con el número.
 */
object ConnectionTypeLabels {

    private val porId: Map<Int, String> = mapOf(
        1 to "General / Tipo 1 genérico",
        2 to "CHAdeMO",
        25 to "Type 2 (Mennekes, enchufe)",
        27 to "Europlug (Schuko)",
        32 to "Type 2 (cable integrado)",
        33 to "CCS (Combo 2 / Type 2)",
        36 to "CCS (Combo 1 / Type 1)",
        1036 to "Type 2 (enchufe Schuko)",
    )

    fun etiqueta(connectionTypeId: Int?): String? {
        if (connectionTypeId == null) return null
        return porId[connectionTypeId] ?: "Tipo estándar (ID $connectionTypeId)"
    }
}
