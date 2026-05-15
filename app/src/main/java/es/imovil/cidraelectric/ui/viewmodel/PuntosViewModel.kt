package es.imovil.cidraelectric.ui.viewmodel

import android.location.Location
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import es.imovil.cidraelectric.data.PreferenciasUsuario
import es.imovil.cidraelectric.data.PuntosRepository
import es.imovil.cidraelectric.model.CiudadNormalizer
import es.imovil.cidraelectric.model.PuntoRecarga
import es.imovil.cidraelectric.model.TipoConectorOpcion
import es.imovil.cidraelectric.network.NetworkMonitor
import es.imovil.cidraelectric.state.ApiResult
import es.imovil.cidraelectric.state.AppUIState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel de puntos de recarga. Gestiona búsqueda (texto/ciudad/cercanía)
 * y filtrado (conectores, carga rápida, operativos, favoritos).
 */
class PuntosViewModel(
    private val repository: PuntosRepository,
    private val preferencias: PreferenciasUsuario,
    private val networkMonitor: NetworkMonitor,
) : ViewModel() {

    private val _uiState = MutableLiveData<AppUIState<List<PuntoRecarga>>>()
    val uiState: LiveData<AppUIState<List<PuntoRecarga>>> = _uiState

    private val _searchQuery = MutableLiveData("")
    val busquedaTexto: LiveData<String> = _searchQuery

    private val _ordenarPorCercania = MutableLiveData(false)
    private val _filtroCargaRapida = MutableLiveData(false)
    private val _filtroSoloOperativos = MutableLiveData(false)
    private val _filtroSoloFavoritos = MutableLiveData(false)
    private val _filtroTiposConector = MutableLiveData<Set<Int>>(emptySet())
    private val _filtroCiudad = MutableLiveData<String?>(null)
    private val _ubicacionUsuario = MutableLiveData<Location?>(null)

    private var restaurando = false
    private val _conjuntoBusqueda = MutableLiveData<List<PuntoRecarga>>(emptyList())
    private val _puntosVisibles = MutableLiveData<List<PuntoRecarga>>(emptyList())
    val puntosVisibles: LiveData<List<PuntoRecarga>> = _puntosVisibles

    private val _ciudadesDisponibles = MutableLiveData<List<String>>(emptyList())
    val ciudadesDisponibles: LiveData<List<String>> = _ciudadesDisponibles
    val filtroCiudad: LiveData<String?> = _filtroCiudad
    val filtroTiposConector: LiveData<Set<Int>> = _filtroTiposConector

    private val _tiposConectorDisponibles = MutableLiveData<List<TipoConectorOpcion>>(emptyList())
    val tiposConectorDisponibles: LiveData<List<TipoConectorOpcion>> = _tiposConectorDisponibles

    val filtroCargaRapida: LiveData<Boolean> = _filtroCargaRapida
    val filtroSoloOperativos: LiveData<Boolean> = _filtroSoloOperativos
    val filtroSoloFavoritos: LiveData<Boolean> = _filtroSoloFavoritos
    val ordenarPorCercania: LiveData<Boolean> = _ordenarPorCercania

    private var jobBusqueda: Job? = null
    private var jobRecalculo: Job? = null

    init {
        viewModelScope.launch {
            restaurando = true
            _searchQuery.value = preferencias.getQueryBusqueda()
            _filtroCiudad.value = preferencias.getCiudad()
            _ordenarPorCercania.value = preferencias.getOrdenarPorCercania()
            _filtroCargaRapida.value = preferencias.getCargaRapida()
            _filtroSoloOperativos.value = preferencias.getSoloOperativos()
            _filtroSoloFavoritos.value = preferencias.getSoloFavoritos()
            _filtroTiposConector.value = preferencias.getTiposConector()
            restaurando = false
        }
    }

    fun busquedaActual(): String = _searchQuery.value.orEmpty()

    fun ordenarPorCercaniaActivo(): Boolean = _ordenarPorCercania.value == true

    fun filtroCargaRapidaActivo(): Boolean = _filtroCargaRapida.value == true

    fun filtroSoloOperativosActivo(): Boolean = _filtroSoloOperativos.value == true

    fun filtroSoloFavoritosActivo(): Boolean = _filtroSoloFavoritos.value == true

    fun filtroTiposConectorActual(): Set<Int> = _filtroTiposConector.value.orEmpty()

    fun filtroCiudadActual(): String? = _filtroCiudad.value

    fun filtrosRefinamientoActivos(): Int =
        listOf(
            filtroCargaRapidaActivo(),
            filtroSoloOperativosActivo(),
            filtroSoloFavoritosActivo(),
        ).count { it }

    /** Ubicación actual del usuario, o null si aún no se ha resuelto. */
    fun ubicacionUsuario(): Location? = _ubicacionUsuario.value

    /** Punto actual en memoria por ID (lo usa el detalle). */
    fun puntoPorId(id: Int): PuntoRecarga? =
        (_uiState.value as? AppUIState.Success)?.data?.firstOrNull { it.id == id }

    fun refreshPuntos() {
        viewModelScope.launch {
            if (!networkMonitor.hayConexion()) {
                _uiState.value = AppUIState.Error(
                    message = "no_internet",
                    cause = null,
                    motivo = AppUIState.Error.Motivo.SIN_CONEXION,
                )
                return@launch
            }
            _uiState.value = AppUIState.Loading
            val result = withContext(Dispatchers.IO) {
                repository.actualizarPuntosDesdeRed(ASTURIAS_BOUNDING_BOX)
            }
            _uiState.value = when (result) {
                is ApiResult.Success -> AppUIState.Success(result.data)
                is ApiResult.Error -> AppUIState.Error(
                    message = result.exception.message.orEmpty(),
                    cause = result.exception,
                    motivo = AppUIState.Error.Motivo.GENERICO,
                )
                is ApiResult.Loading -> AppUIState.Loading
            }
            actualizarCatalogoCiudades()
            actualizarCatalogoConectores()
            // Tras refrescar, relanzamos la búsqueda con el query vigente para que
            // el conjunto base quede coherente con los datos recién traídos.
            relanzarBusqueda()
        }
    }

    /**
     * Sincroniza el catálogo de tipos de conector con el dataset cargado. Si
     * algún tipo seleccionado ya no aparece, lo retiramos del filtro.
     *
     * Es pública para poder invocarla como red de seguridad desde el bottom
     * sheet de "Conectores": si el usuario lo abre antes de que terminemos
     * la primera carga (o tras una rotación que recreó el ViewModel), forzamos
     * un recálculo para que la lista no aparezca vacía.
     */
    fun actualizarCatalogoConectores() {
        val opciones = repository.tiposConectorDisponibles()
        _tiposConectorDisponibles.value = opciones
        val seleccionados = _filtroTiposConector.value.orEmpty()
        if (seleccionados.isNotEmpty()) {
            val idsValidos = opciones.map { it.id }.toSet()
            val depurado = seleccionados.intersect(idsValidos)
            if (depurado != seleccionados) _filtroTiposConector.value = depurado
        }
    }

    /**
     * Sincroniza el catálogo de ciudades con la caché del repositorio. Si la
     * ciudad seleccionada ya no existe (porque el dataset cambió), la limpiamos
     * para no dejar la UI con un filtro huérfano.
     */
    private fun actualizarCatalogoCiudades() {
        val ciudades = repository.ciudadesDisponibles()
        _ciudadesDisponibles.value = ciudades
        val seleccionada = _filtroCiudad.value ?: return
        val claveSeleccionada = CiudadNormalizer.clave(seleccionada)
        val coincidencia = ciudades.firstOrNull { CiudadNormalizer.clave(it) == claveSeleccionada }
        if (coincidencia == null) {
            _filtroCiudad.value = null
        } else if (coincidencia != seleccionada) {
            // Si la grafía oficial cambió tras un refresh, alineamos el chip
            // con la nueva (p. ej. ahora aparece `Gijón/Xixón` y antes solo `Gijón`).
            _filtroCiudad.value = coincidencia
        }
    }

    fun toggleFavorite(id: Int, currentStatus: Boolean) {
        viewModelScope.launch {
            val nuevo = !currentStatus
            withContext(Dispatchers.IO) {
                repository.toggleFavorite(id, nuevo)
            }
            // El repositorio deja la caché reordenada con favoritos arriba.
            // Mantenemos la "data del estado UI" sincronizada con esa caché
            // para que `puntoPorId` (que usa el detalle) refleje la estrella.
            val actual = _uiState.value
            if (actual is AppUIState.Success) {
                val lista = actual.data.map { p ->
                    if (p.id == id) p.copy(isFavorite = nuevo) else p
                }
                _uiState.value = AppUIState.Success(repository.ordenarParaMostrar(lista))
            }
            relanzarBusqueda()
        }
    }

    fun actualizarBusqueda(texto: String?) {
        val normalizado = texto?.trim().orEmpty()
        if (_searchQuery.value == normalizado) return
        _searchQuery.value = normalizado
        persistir { preferencias.setQueryBusqueda(normalizado) }
        relanzarBusqueda()
    }

    fun setOrdenarPorCercania(enabled: Boolean) {
        if (_ordenarPorCercania.value == enabled) return
        _ordenarPorCercania.value = enabled
        persistir { preferencias.setOrdenarPorCercania(enabled) }
        relanzarBusqueda()
    }

    fun setFiltroCargaRapida(enabled: Boolean) {
        _filtroCargaRapida.value = enabled
        persistir { preferencias.setCargaRapida(enabled) }
        recalcularPuntosVisibles()
    }

    fun setFiltroSoloOperativos(enabled: Boolean) {
        _filtroSoloOperativos.value = enabled
        persistir { preferencias.setSoloOperativos(enabled) }
        recalcularPuntosVisibles()
    }

    fun setFiltroSoloFavoritos(enabled: Boolean) {
        _filtroSoloFavoritos.value = enabled
        persistir { preferencias.setSoloFavoritos(enabled) }
        recalcularPuntosVisibles()
    }

    fun setFiltroTiposConector(ids: Set<Int>) {
        if (_filtroTiposConector.value == ids) return
        _filtroTiposConector.value = ids
        persistir { preferencias.setTiposConector(ids) }
        recalcularPuntosVisibles()
    }

    fun setFiltroCiudad(ciudad: String?) {
        val normalizada = ciudad?.trim()?.takeIf { it.isNotEmpty() }
        if (_filtroCiudad.value == normalizada) return
        _filtroCiudad.value = normalizada
        persistir { preferencias.setCiudad(normalizada) }
        relanzarBusqueda()
    }

    private fun persistir(bloque: suspend () -> Unit) {
        if (restaurando) return
        viewModelScope.launch { bloque() }
    }

    fun guardarCamaraMapa(latitud: Double, longitud: Double, zoom: Float) {
        viewModelScope.launch {
            preferencias.setCamaraMapa(latitud, longitud, zoom)
        }
    }

    suspend fun camaraMapaGuardada(): PreferenciasUsuario.CamaraGuardada? =
        preferencias.getCamaraMapa()

    fun actualizarUbicacionUsuario(location: Location?) {
        _ubicacionUsuario.value = location
        if (_ordenarPorCercania.value == true) {
            relanzarBusqueda()
        } else {
            recalcularPuntosVisibles()
        }
    }

    /**
     * Fuerza un recálculo desde el conjunto actual sin lanzar nueva búsqueda.
     * Útil al volver al mapa cuando ya hay datos cargados pero los filtros han
     * cambiado en otra pantalla.
     */
    fun solicitarRecalculoPuntosVisibles() {
        recalcularPuntosVisibles()
    }

    private fun relanzarBusqueda() {
        jobBusqueda?.cancel()
        jobBusqueda = viewModelScope.launch {
            val query = _searchQuery.value.orEmpty()
            val ciudad = _filtroCiudad.value
            val ubicacion = _ubicacionUsuario.value
            val ordenarCercania = _ordenarPorCercania.value == true
            val resultado = withContext(Dispatchers.IO) {
                repository.buscarPuntos(
                    query = query,
                    ciudad = ciudad,
                    ubicacionUsuario = ubicacion,
                    ordenarPorCercania = ordenarCercania,
                )
            }
            _conjuntoBusqueda.value = resultado
            if (_tiposConectorDisponibles.value.isNullOrEmpty() && resultado.isNotEmpty()) {
                actualizarCatalogoConectores()
            }
            recalcularPuntosVisibles()
        }
    }

    private fun recalcularPuntosVisibles() {
        jobRecalculo?.cancel()
        jobRecalculo = viewModelScope.launch {
            val base = _conjuntoBusqueda.value.orEmpty()
            val tiposSeleccionados = _filtroTiposConector.value.orEmpty()
            val cargaRapida = _filtroCargaRapida.value == true
            val soloOperativos = _filtroSoloOperativos.value == true
            val soloFavoritos = _filtroSoloFavoritos.value == true
            val resultado = withContext(Dispatchers.Default) {
                aplicarFiltrosUi(
                    conjuntoBusqueda = base,
                    tiposSeleccionados = tiposSeleccionados,
                    cargaRapida = cargaRapida,
                    soloOperativos = soloOperativos,
                    soloFavoritos = soloFavoritos,
                )
            }
            _puntosVisibles.value = resultado
        }
    }

    fun aplicarFiltrosUi(
        conjuntoBusqueda: List<PuntoRecarga>,
        tiposSeleccionados: Set<Int>,
        cargaRapida: Boolean,
        soloOperativos: Boolean,
        soloFavoritos: Boolean,
    ): List<PuntoRecarga> {
        val conTipo = if (tiposSeleccionados.isEmpty()) {
            conjuntoBusqueda
        } else {
            conjuntoBusqueda.filter { p ->
                p.connections.orEmpty().any { it.connectionTypeId in tiposSeleccionados }
            }
        }

        val conPotencia = if (!cargaRapida) {
            conTipo
        } else {
            conTipo.filter { p ->
                p.connections.orEmpty().any { (it.powerKw ?: 0.0) >= 50.0 }
            }
        }

        val conEstado = if (!soloOperativos) {
            conPotencia
        } else {
            conPotencia.filter { p ->
                val st = p.statusType
                st?.isOperational == true || st?.id == 50 || st?.id == 75
            }
        }

        return if (!soloFavoritos) conEstado else conEstado.filter { it.isFavorite }
    }

    companion object {
        private const val ASTURIAS_BOUNDING_BOX = "(43.55,-7.05),(42.90,-4.50)"
    }
}

class PuntosViewModelFactory(
    private val repository: PuntosRepository,
    private val preferencias: PreferenciasUsuario,
    private val networkMonitor: NetworkMonitor,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PuntosViewModel::class.java)) {
            return PuntosViewModel(repository, preferencias, networkMonitor) as T
        }
        throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
    }
}
