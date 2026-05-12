package es.imovil.cidraelectric.ui.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import es.imovil.cidraelectric.data.PreferenciasUsuario
import es.imovil.cidraelectric.data.PuntosRepository
import es.imovil.cidraelectric.model.AddressInfo
import es.imovil.cidraelectric.model.Connection
import es.imovil.cidraelectric.model.PuntoRecarga
import es.imovil.cidraelectric.model.StatusType
import es.imovil.cidraelectric.network.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Pruebas unitarias del [PuntosViewModel] centradas en [PuntosViewModel.aplicarFiltrosUi],
 * que es la función que implementa la "capa de filtrado" del enunciado.
 *
 * Mockeamos [PuntosRepository] y [PreferenciasUsuario] con Mockito-Kotlin
 * porque ambas son clases finales y necesitamos respuestas suspend
 * deterministas. Usamos [InstantTaskExecutorRule] para que las
 * `LiveData.setValue` que dispara el `init` del VM se procesen sin tener que
 * lanzar el `MainLooper` de Android.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PuntosViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var repository: PuntosRepository
    private lateinit var preferencias: PreferenciasUsuario
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var viewModel: PuntosViewModel

    @Before
    fun setUp() = runTest {
        // viewModelScope.launch usa Dispatchers.Main por defecto. En un test
        // local no hay Looper de Android, así que lo sustituimos por un
        // dispatcher de prueba `Unconfined` que ejecuta las corrutinas de
        // forma inmediata, simplificando las aserciones.
        Dispatchers.setMain(UnconfinedTestDispatcher())

        repository = mock()
        preferencias = mock()
        networkMonitor = mock()
        // El bloque init del ViewModel restaura todas las preferencias; le
        // damos respuestas por defecto coherentes (todo desactivado, sin
        // ciudad ni query) para no contaminar las pruebas con estado guardado.
        whenever(preferencias.getQueryBusqueda()).thenReturn("")
        whenever(preferencias.getCiudad()).thenReturn(null)
        whenever(preferencias.getOrdenarPorCercania()).thenReturn(false)
        whenever(preferencias.getCargaRapida()).thenReturn(false)
        whenever(preferencias.getSoloOperativos()).thenReturn(false)
        whenever(preferencias.getSoloFavoritos()).thenReturn(false)
        whenever(preferencias.getTiposConector()).thenReturn(emptySet())
        // Por defecto asumimos que hay conexión; los tests que prueben el
        // camino offline pueden sobrescribirlo con
        // `whenever(networkMonitor.hayConexion()).thenReturn(false)`.
        whenever(networkMonitor.hayConexion()).thenReturn(true)

        viewModel = PuntosViewModel(repository, preferencias, networkMonitor)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ------------------------------------------------------------------
    // aplicarFiltrosUi: filtros UI sobre un conjunto ya buscado.
    // ------------------------------------------------------------------

    @Test
    fun `sin filtros activos devuelve el conjunto sin tocar`() {
        val puntos = listOf(puntoOperativo(id = 1), puntoOperativo(id = 2))

        val resultado = viewModel.aplicarFiltrosUi(
            conjuntoBusqueda = puntos,
            tiposSeleccionados = emptySet(),
            cargaRapida = false,
            soloOperativos = false,
            soloFavoritos = false,
        )

        assertEquals(puntos, resultado)
    }

    @Test
    fun `tiposSeleccionados deja solo puntos con al menos un conector valido`() {
        val type2 = puntoOperativo(id = 1, tiposConector = listOf(25))
        val ccs = puntoOperativo(id = 2, tiposConector = listOf(33))
        val schuko = puntoOperativo(id = 3, tiposConector = listOf(28))

        val resultado = viewModel.aplicarFiltrosUi(
            conjuntoBusqueda = listOf(type2, ccs, schuko),
            tiposSeleccionados = setOf(25, 33),
            cargaRapida = false,
            soloOperativos = false,
            soloFavoritos = false,
        )

        // Esperamos los puntos con Type 2 (25) y CCS (33), no el Schuko (28).
        assertEquals(listOf(type2, ccs), resultado)
    }

    @Test
    fun `cargaRapida exige al menos un conector con potencia mayor o igual a 50 kW`() {
        val lento = puntoOperativo(id = 1, potenciasKw = listOf(7.4, 22.0))
        val rapido = puntoOperativo(id = 2, potenciasKw = listOf(50.0))
        val ultraRapido = puntoOperativo(id = 3, potenciasKw = listOf(150.0))

        val resultado = viewModel.aplicarFiltrosUi(
            conjuntoBusqueda = listOf(lento, rapido, ultraRapido),
            tiposSeleccionados = emptySet(),
            cargaRapida = true,
            soloOperativos = false,
            soloFavoritos = false,
        )

        assertEquals(listOf(rapido, ultraRapido), resultado)
        assertFalse(resultado.contains(lento))
    }

    @Test
    fun `soloOperativos descarta puntos en mantenimiento o estado desconocido`() {
        val operativo = puntoOperativo(id = 1)
        val enMantenimiento = puntoConEstado(id = 2, isOperational = false, statusId = 100)
        val desconocido = puntoConEstado(id = 3, isOperational = null, statusId = 0)

        val resultado = viewModel.aplicarFiltrosUi(
            conjuntoBusqueda = listOf(operativo, enMantenimiento, desconocido),
            tiposSeleccionados = emptySet(),
            cargaRapida = false,
            soloOperativos = true,
            soloFavoritos = false,
        )

        assertEquals(listOf(operativo), resultado)
    }

    @Test
    fun `soloOperativos acepta el id 75 en uso aunque isOperational sea null`() {
        // OpenChargeMap a veces marca id=75 ("In Use") sin rellenar el booleano.
        // El VM debe tratarlo como "vivo" para no perder POIs por metadatos pobres.
        val enUso = puntoConEstado(id = 1, isOperational = null, statusId = 75)

        val resultado = viewModel.aplicarFiltrosUi(
            conjuntoBusqueda = listOf(enUso),
            tiposSeleccionados = emptySet(),
            cargaRapida = false,
            soloOperativos = true,
            soloFavoritos = false,
        )

        assertEquals(listOf(enUso), resultado)
    }

    @Test
    fun `soloFavoritos deja solo los puntos marcados con estrella`() {
        val favorito = puntoOperativo(id = 1).copy(isFavorite = true)
        val noFavorito = puntoOperativo(id = 2).copy(isFavorite = false)

        val resultado = viewModel.aplicarFiltrosUi(
            conjuntoBusqueda = listOf(favorito, noFavorito),
            tiposSeleccionados = emptySet(),
            cargaRapida = false,
            soloOperativos = false,
            soloFavoritos = true,
        )

        assertEquals(listOf(favorito), resultado)
        assertTrue(resultado.all { it.isFavorite })
    }

    @Test
    fun `los filtros se combinan en pipeline (tipo carga estado favoritos)`() {
        // Un favorito Type 2 a 22 kW operativo: cae por carga rápida.
        val favoritoLento = puntoOperativo(
            id = 1,
            tiposConector = listOf(25),
            potenciasKw = listOf(22.0),
        ).copy(isFavorite = true)

        // Un favorito CCS a 150 kW operativo: pasa todos los filtros.
        val favoritoRapido = puntoOperativo(
            id = 2,
            tiposConector = listOf(33),
            potenciasKw = listOf(150.0),
        ).copy(isFavorite = true)

        // Un CCS a 150 kW operativo pero NO favorito: cae por favoritos.
        val rapidoNoFavorito = puntoOperativo(
            id = 3,
            tiposConector = listOf(33),
            potenciasKw = listOf(150.0),
        )

        val resultado = viewModel.aplicarFiltrosUi(
            conjuntoBusqueda = listOf(favoritoLento, favoritoRapido, rapidoNoFavorito),
            tiposSeleccionados = setOf(25, 33),
            cargaRapida = true,
            soloOperativos = true,
            soloFavoritos = true,
        )

        assertEquals(listOf(favoritoRapido), resultado)
    }

    // ------------------------------------------------------------------
    // Helpers de construcción de POIs para los tests.
    // ------------------------------------------------------------------

    private fun puntoOperativo(
        id: Int,
        tiposConector: List<Int> = listOf(25),
        potenciasKw: List<Double> = listOf(22.0),
    ): PuntoRecarga = PuntoRecarga(
        id = id,
        addressInfo = AddressInfo(
            title = "POI $id",
            addressLine1 = "Calle $id",
            town = "Oviedo",
            postcode = "33001",
            stateOrProvince = "Asturias",
            latitude = 43.36 + id * 0.001,
            longitude = -5.85 - id * 0.001,
        ),
        operatorInfo = null,
        connections = tiposConector.zip(potenciasKw).map { (tipo, kw) ->
            Connection(
                connectionTypeId = tipo,
                connectionType = null,
                levelId = null,
                powerKw = kw,
            )
        },
        statusType = StatusType(id = 50, isOperational = true, title = "Operational"),
    )

    private fun puntoConEstado(
        id: Int,
        isOperational: Boolean?,
        statusId: Int?,
    ): PuntoRecarga = puntoOperativo(id).copy(
        statusType = StatusType(id = statusId, isOperational = isOperational, title = ""),
    )
}
