package es.imovil.cidraelectric.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CiudadNormalizerTest {

    @Test
    fun testClaveColapsaVariantesEquivalentes() {
        val gijon = CiudadNormalizer.clave("Gijon")
        val gijonTilde = CiudadNormalizer.clave("Gijón")
        val gijonBilingue = CiudadNormalizer.clave("Gijón/Xixón")
        assertEquals(gijon, gijonTilde)
        assertEquals(gijon, gijonBilingue)
    }

    @Test
    fun testClaveInsensibleMayusculasEspacios() {
        assertEquals(
            CiudadNormalizer.clave("OVIEDO"),
            CiudadNormalizer.clave("  oviedo  "),
        )
    }

    @Test
    fun testClaveDevuelveCadenaVacia() {
        assertEquals("", CiudadNormalizer.clave(null))
        assertEquals("", CiudadNormalizer.clave(""))
        assertEquals("", CiudadNormalizer.clave("   "))
    }

    @Test
    fun testClaveDescartaAbreviaturas() {
        assertEquals("", CiudadNormalizer.clave("s/n"))
        assertEquals("", CiudadNormalizer.clave("S/N"))
        assertEquals("", CiudadNormalizer.clave("n/a"))
        assertEquals("", CiudadNormalizer.clave("---"))
    }

    @Test
    fun testClaveDescartaTextosCortosOSinLetras() {
        assertEquals("", CiudadNormalizer.clave("ab"))
        assertEquals("", CiudadNormalizer.clave("33"))
        assertEquals("", CiudadNormalizer.clave("12345"))
    }

    @Test
    fun testClaveUsaSoloTerminoAntesBarra() {
        assertEquals(
            CiudadNormalizer.clave("Gijón"),
            CiudadNormalizer.clave("Gijón/Xixón"),
        )
    }

    @Test
    fun testMejorVariantePrefiereBilingue() {
        val elegida = CiudadNormalizer.mejorVariante(
            listOf("Gijon", "Gijón", "Gijón/Xixón"),
        )
        assertEquals("Gijón/Xixón", elegida)
    }

    @Test
    fun testMejorVariantePrefiereTildes() {
        val elegida = CiudadNormalizer.mejorVariante(listOf("Aviles", "Avilés"))
        assertEquals("Avilés", elegida)
    }

    @Test
    fun testMejorVarianteSeleccionaMasLarga() {
        val elegida = CiudadNormalizer.mejorVariante(listOf("Sotrondio", "Sotrondio "))
        assertNotNull(elegida)
        assertEquals("Sotrondio ", elegida)
    }

    @Test
    fun testMejorVarianteDevuelveNull() {
        assertNull(CiudadNormalizer.mejorVariante(emptyList()))
    }
}
