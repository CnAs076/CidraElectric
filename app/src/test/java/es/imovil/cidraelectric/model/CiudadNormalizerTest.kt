package es.imovil.cidraelectric.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pruebas unitarias locales (JVM, sin dependencias de Android) para
 * [CiudadNormalizer].
 *
 * Esta utilidad es lógica de negocio pura, así que es el candidato natural
 * para un test JUnit puro: no requiere ni instrumentación ni mocks.
 */
class CiudadNormalizerTest {

    // ------------------------------------------------------------------
    // clave(): identidad canónica de un municipio.
    // ------------------------------------------------------------------

    @Test
    fun `clave colapsa variantes equivalentes a la misma cadena`() {
        // "Gijon", "Gijón" y "Gijón/Xixón" son la misma ciudad. Si la clave
        // es la misma podemos agrupar duplicados al construir el catálogo.
        val gijon = CiudadNormalizer.clave("Gijon")
        val gijonTilde = CiudadNormalizer.clave("Gijón")
        val gijonBilingue = CiudadNormalizer.clave("Gijón/Xixón")
        assertEquals(gijon, gijonTilde)
        assertEquals(gijon, gijonBilingue)
    }

    @Test
    fun `clave es insensible a mayusculas y a espacios`() {
        assertEquals(
            CiudadNormalizer.clave("OVIEDO"),
            CiudadNormalizer.clave("  oviedo  "),
        )
    }

    @Test
    fun `clave devuelve cadena vacia para entradas nulas o en blanco`() {
        assertEquals("", CiudadNormalizer.clave(null))
        assertEquals("", CiudadNormalizer.clave(""))
        assertEquals("", CiudadNormalizer.clave("   "))
    }

    @Test
    fun `clave descarta abreviaturas de direccion como s n`() {
        // "s/n" y compañía no son localidades reales: no deben aparecer en
        // el desplegable de ciudades.
        assertEquals("", CiudadNormalizer.clave("s/n"))
        assertEquals("", CiudadNormalizer.clave("S/N"))
        assertEquals("", CiudadNormalizer.clave("n/a"))
        assertEquals("", CiudadNormalizer.clave("---"))
    }

    @Test
    fun `clave descarta textos demasiado cortos o sin letras`() {
        assertEquals("", CiudadNormalizer.clave("ab"))
        assertEquals("", CiudadNormalizer.clave("33"))
        assertEquals("", CiudadNormalizer.clave("12345"))
    }

    @Test
    fun `clave usa solo el termino antes de la barra`() {
        // "Gijón/Xixón" debe colapsarse al primer término ("Gijón") porque en
        // el dataset el formato bilingüe siempre lleva el castellano antes de
        // la barra y queremos comparar contra esa parte.
        assertEquals(
            CiudadNormalizer.clave("Gijón"),
            CiudadNormalizer.clave("Gijón/Xixón"),
        )
    }

    // ------------------------------------------------------------------
    // mejorVariante(): selección de la grafía más rica para la UI.
    // ------------------------------------------------------------------

    @Test
    fun `mejorVariante prefiere la forma bilingue oficial`() {
        val elegida = CiudadNormalizer.mejorVariante(
            listOf("Gijon", "Gijón", "Gijón/Xixón"),
        )
        assertEquals("Gijón/Xixón", elegida)
    }

    @Test
    fun `mejorVariante prefiere la version con tildes cuando no hay bilingue`() {
        val elegida = CiudadNormalizer.mejorVariante(listOf("Aviles", "Avilés"))
        assertEquals("Avilés", elegida)
    }

    @Test
    fun `mejorVariante en empate selecciona la mas larga`() {
        val elegida = CiudadNormalizer.mejorVariante(listOf("Sotrondio", "Sotrondio "))
        assertNotNull(elegida)
        assertEquals("Sotrondio ", elegida)
    }

    @Test
    fun `mejorVariante devuelve null para coleccion vacia`() {
        assertNull(CiudadNormalizer.mejorVariante(emptyList()))
    }
}
