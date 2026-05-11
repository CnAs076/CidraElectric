package es.imovil.cidraelectric.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas de [PuntosDao]. Necesitan emulador o dispositivo
 * porque Room genera código que depende del runtime de Android (SQLite).
 *
 * Usamos una base de datos `inMemoryDatabaseBuilder` para que los tests sean
 * deterministas, rápidos y no ensucien el almacenamiento del dispositivo.
 * Cada test arranca con la base vacía gracias a [Before]/[After].
 */
@RunWith(AndroidJUnit4::class)
class PuntosDaoTest {

    private lateinit var db: CidraDatabase
    private lateinit var dao: PuntosDao

    @Before
    fun crearBaseEnMemoria() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, CidraDatabase::class.java)
            // Permitimos consultas en el hilo principal solo en tests para no
            // tener que envolver cada llamada en `runBlocking`. En producción
            // jamás haríamos esto.
            .allowMainThreadQueries()
            .build()
        dao = db.puntosDao()
    }

    @After
    fun cerrarBase() {
        db.close()
    }

    // ------------------------------------------------------------------
    // Inserción y conteo.
    // ------------------------------------------------------------------

    @Test
    fun replaceAll_sobrescribe_el_contenido_completo() = runBlocking {
        dao.insertAll(listOf(entidad(1, "Old"), entidad(2, "Stale")))
        assertEquals(2, dao.count())

        dao.replaceAll(listOf(entidad(10, "Nuevo")))

        assertEquals(1, dao.count())
        val tras = dao.getPuntos()
        assertEquals(10, tras.first().id)
    }

    // ------------------------------------------------------------------
    // Búsqueda libre con LIKE COLLATE NOCASE.
    // ------------------------------------------------------------------

    @Test
    fun buscarIdsLibre_devuelve_coincidencias_en_titulo_direccion_o_pueblo() = runBlocking {
        dao.insertAll(
            listOf(
                entidad(1, "Iberdrola Avilés Centro", town = "Avilés"),
                entidad(2, "Repsol Oviedo", town = "Oviedo"),
                entidad(
                    id = 3,
                    title = "Wenea Llanera",
                    addressLine1 = "Carretera Avilés-Riaño, km 5",
                    town = "Llanera",
                ),
            ),
        )

        val ids = dao.buscarIdsLibre("%aviles%")

        // Esperamos que aparezca el POI con town="Avilés" (id 1) y el de
        // Llanera (id 3) cuya `addressLine1` también contiene "Avilés".
        assertTrue(ids.containsAll(listOf(1, 3)))
        assertFalse(ids.contains(2))
    }

    @Test
    fun buscarIdsLibre_es_insensible_a_mayusculas_gracias_a_COLLATE_NOCASE() = runBlocking {
        dao.insertAll(listOf(entidad(1, "GIJÓN Norte", town = "GIJÓN")))

        val ids = dao.buscarIdsLibre("%gijón%")

        assertEquals(listOf(1), ids)
    }

    @Test
    fun buscarIdsLibre_devuelve_lista_vacia_cuando_no_hay_coincidencias() = runBlocking {
        dao.insertAll(listOf(entidad(1, "Iberdrola Oviedo", town = "Oviedo")))

        val ids = dao.buscarIdsLibre("%nada%")

        assertTrue(ids.isEmpty())
    }

    // ------------------------------------------------------------------
    // Favoritos.
    // ------------------------------------------------------------------

    @Test
    fun updateFavorite_marca_y_desmarca_el_punto() = runBlocking {
        dao.insertAll(listOf(entidad(1, "POI"), entidad(2, "Otro")))
        assertTrue(dao.getFavoriteIds().isEmpty())

        dao.updateFavorite(1, true)
        assertEquals(listOf(1), dao.getFavoriteIds())

        dao.updateFavorite(1, false)
        assertTrue(dao.getFavoriteIds().isEmpty())
    }

    @Test
    fun getPuntos_ordena_favoritos_primero_y_luego_alfabeticamente() = runBlocking {
        dao.insertAll(
            listOf(
                entidad(1, "Zaragoza"),
                entidad(2, "Avilés"),
                entidad(3, "Oviedo"),
            ),
        )
        dao.updateFavorite(3, true)

        val puntos = dao.getPuntos()

        // Esperamos: el favorito (Oviedo) primero, después los no-favoritos
        // ordenados alfabéticamente (Avilés, Zaragoza).
        assertEquals(listOf("Oviedo", "Avilés", "Zaragoza"), puntos.map { it.title })
    }

    // ------------------------------------------------------------------
    // Helper de construcción.
    // ------------------------------------------------------------------

    private fun entidad(
        id: Int,
        title: String,
        addressLine1: String? = null,
        town: String? = null,
    ): PuntoRecargaEntity = PuntoRecargaEntity(
        id = id,
        title = title,
        addressLine1 = addressLine1,
        town = town,
        latitude = 43.36,
        longitude = -5.85,
    ).also { assertNotNull(it) }
}
