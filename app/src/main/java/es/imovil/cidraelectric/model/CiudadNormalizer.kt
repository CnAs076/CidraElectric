package es.imovil.cidraelectric.model

import java.text.Normalizer
import java.util.Locale

/**
 * Normalización de nombres de municipio de la API de OpenChargeMap.
 *
 * El dataset de Asturias mezcla varias grafías para el mismo concejo:
 * `Gijon`, `Gijón`, `Gijón/Xixón`. Si las dejamos pasar tal cual, el
 * desplegable de "Ciudad" se llena de duplicados y los filtros fallan
 * cuando un POI usa una grafía distinta a la seleccionada.
 *
 * Esta utilidad ofrece:
 * - [clave]: identidad estable de un municipio (sin tildes, en minúsculas
 *   y considerando solo el primer término antes de `/`). Se usa para
 *   agrupar variantes y para comparar al aplicar el filtro.
 * - [mejorVariante]: dada una colección de grafías, escoge la "más rica"
 *   (con tildes y forma bilingüe oficial) para mostrar al usuario.
 */
object CiudadNormalizer {

    /**
     * Devuelve una clave canónica comparable entre variantes. Si el texto
     * incluye una grafía bilingüe (`Gijón/Xixón`) se queda con el primer
     * tramo, que en el dataset es siempre la versión en castellano.
     *
     * Devuelve cadena vacía cuando el valor no representa una localidad
     * real: abreviaturas de dirección (`s/n`, `n/a`...), cadenas de menos
     * de tres caracteres o textos sin letras (un código postal suelto).
     * Quien consume esta clave usa el resultado vacío para filtrar la
     * entrada, así que con la limpieza aquí basta para el catálogo y el
     * filtro a la vez.
     */
    fun clave(texto: String?): String {
        val raw = texto?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val primaria = raw.substringBefore('/').trim()
        if (primaria.length < 3) return ""
        if (primaria.lowercase(Locale.ROOT) in VALORES_INVALIDOS) return ""
        val sinTildes = Normalizer.normalize(primaria, Normalizer.Form.NFD)
            .replace(REGEX_DIACRITICOS, "")
        val clave = sinTildes.lowercase(Locale.ROOT)
        return if (clave.any { it.isLetter() }) clave else ""
    }

    /**
     * De entre [variantes] del mismo municipio, escoge la que mostrar en la
     * UI. Damos prioridad a las que tienen forma bilingüe (`/`), después a
     * las que usan tildes y, en empate, a la más larga.
     */
    fun mejorVariante(variantes: Collection<String>): String? =
        variantes.maxByOrNull { variante ->
            val slash = if ('/' in variante) 1 else 0
            val tildes = variante.count { it in CARACTERES_CON_TILDE }
            slash * 1000 + tildes * 10 + variante.length
        }

    private val REGEX_DIACRITICOS = "\\p{InCombiningDiacriticalMarks}+".toRegex()
    private const val CARACTERES_CON_TILDE = "áéíóúÁÉÍÓÚñÑüÜ"

    /**
     * Cadenas que aparecen en el campo `town` pero NO son localidades:
     * abreviaturas que se usan en el callejero o marcadores genéricos.
     */
    private val VALORES_INVALIDOS = setOf(
        "s/n", "sn",
        "n/a", "na", "n.a", "n.a.",
        "null", "none",
        "---", "--", "-",
    )
}
