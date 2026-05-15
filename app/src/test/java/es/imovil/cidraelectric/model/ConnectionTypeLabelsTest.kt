package es.imovil.cidraelectric.model

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectionTypeLabelsTest {

    @Test
    fun testIdsAsturiasEstanMapeados() {
        val idsRealesAsturias = listOf(2, 25, 28, 30, 32, 33, 1036)
        idsRealesAsturias.forEach { id ->
            assertNotNull(
                "El ID $id aparece en el dataset y debe tener resId asignado",
                ConnectionTypeLabels.etiquetaResId(id),
            )
        }
    }

    @Test
    fun testIdDesconocidoDevuelveNull() {
        assertNull(ConnectionTypeLabels.etiquetaResId(99_999))
    }

    @Test
    fun testIdNuloDevuelveNull() {
        assertNull(ConnectionTypeLabels.etiquetaResId(null))
    }
}
