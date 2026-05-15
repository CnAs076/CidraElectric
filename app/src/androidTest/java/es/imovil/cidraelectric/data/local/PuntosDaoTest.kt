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

@RunWith(AndroidJUnit4::class)
class PuntosDaoTest {

    private lateinit var db: CidraDatabase
    private lateinit var dao: PuntosDao

    @Before
    fun crearBaseEnMemoria() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, CidraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.puntosDao()
    }

    @After
    fun cerrarBase() {
        db.close()
    }

    @Test
    fun testReplaceAllSobrescribeContenido() = runBlocking {
        dao.insertAll(listOf(entidad(1, "Old"), entidad(2, "Stale")))
        assertEquals(2, dao.count())

        dao.replaceAll(listOf(entidad(10, "Nuevo")))

        assertEquals(1, dao.count())
        val tras = dao.getPuntos()
        assertEquals(10, tras.first().id)
    }

    @Test
    fun testBuscarIdsLibreCoincidencias() = runBlocking {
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

        assertTrue(ids.containsAll(listOf(1, 3)))
        assertFalse(ids.contains(2))
    }

    @Test
    fun testBuscarIdsLibreInsensibleMayusculas() = runBlocking {
        dao.insertAll(listOf(entidad(1, "GIJÓN Norte", town = "GIJÓN")))

        val ids = dao.buscarIdsLibre("%gijón%")

        assertEquals(listOf(1), ids)
    }

    @Test
    fun testBuscarIdsLibreDevuelveVacio() = runBlocking {
        dao.insertAll(listOf(entidad(1, "Iberdrola Oviedo", town = "Oviedo")))

        val ids = dao.buscarIdsLibre("%nada%")

        assertTrue(ids.isEmpty())
    }

    @Test
    fun testGetPuntosOrdenaAlfabeticamente() = runBlocking {
        dao.insertAll(
            listOf(
                entidad(1, "Zaragoza"),
                entidad(2, "Avilés"),
                entidad(3, "Oviedo"),
            ),
        )

        val puntos = dao.getPuntos()

        assertEquals(listOf("Avilés", "Oviedo", "Zaragoza"), puntos.map { it.title })
    }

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
