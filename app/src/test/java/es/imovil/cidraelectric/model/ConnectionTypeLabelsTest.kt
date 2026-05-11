package es.imovil.cidraelectric.model

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Test del catálogo de etiquetas de conector. Comprobamos que los IDs que
 * realmente trae OpenChargeMap para Asturias están mapeados a un recurso
 * `string`. No miramos el texto en sí (eso lo hacen los tests de UI con
 * Espresso, que sí cargan el `Context` y resuelven el resId al locale del
 * dispositivo); aquí basta con verificar que el mapeo no es null y que IDs
 * desconocidos sí lo son, para que el llamador caiga al fallback "Tipo X".
 */
class ConnectionTypeLabelsTest {

    @Test
    fun `IDs presentes en el dataset de Asturias estan mapeados`() {
        val idsRealesAsturias = listOf(2, 25, 28, 30, 32, 33, 1036)
        idsRealesAsturias.forEach { id ->
            assertNotNull(
                "El ID $id aparece en el dataset y debe tener resId asignado",
                ConnectionTypeLabels.etiquetaResId(id),
            )
        }
    }

    @Test
    fun `un ID nuevo o desconocido devuelve null para que se use el fallback`() {
        // Si OpenChargeMap añade un tipo nuevo sin que lo demos de alta, el
        // adapter se debe limitar a mostrar "Tipo X" en lugar de petar.
        assertNull(ConnectionTypeLabels.etiquetaResId(99_999))
    }

    @Test
    fun `connectionTypeId nulo devuelve null sin lanzar excepcion`() {
        // Las conexiones de la API pueden venir sin tipo declarado.
        assertNull(ConnectionTypeLabels.etiquetaResId(null))
    }
}
