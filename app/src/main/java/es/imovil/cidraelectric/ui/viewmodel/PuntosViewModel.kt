package es.imovil.cidraelectric.ui.viewmodel

import android.location.Location
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import es.imovil.cidraelectric.data.PuntosRepository
import es.imovil.cidraelectric.model.ConnectionTypeLabels
import es.imovil.cidraelectric.model.PuntoRecarga
import es.imovil.cidraelectric.state.ApiResult
import es.imovil.cidraelectric.state.AppUIState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PuntosViewModel(
    private val repository: PuntosRepository,
) : ViewModel() {

    private val _uiState = MutableLiveData<AppUIState<List<PuntoRecarga>>>()
    val uiState: LiveData<AppUIState<List<PuntoRecarga>>> = _uiState

    private val _searchQuery = MutableLiveData("")
    val busquedaTexto: LiveData<String> = _searchQuery

    private val _ordenarPorCercania = MutableLiveData(false)
    private val _filtroCargaRapida = MutableLiveData(false)
    private val _filtroTipo = MutableLiveData<String?>(null)
    private val _ubicacionUsuario = MutableLiveData<Location?>(null)

    private val _puntosVisibles = MutableLiveData<List<PuntoRecarga>>(emptyList())
    val puntosVisibles: LiveData<List<PuntoRecarga>> = _puntosVisibles

    fun busquedaActual(): String = _searchQuery.value.orEmpty()

    fun ordenarPorCercaniaActivo(): Boolean = _ordenarPorCercania.value == true

    fun filtroCargaRapidaActivo(): Boolean = _filtroCargaRapida.value == true

    fun filtroTipoActual(): String? = _filtroTipo.value

    /** Punto actual en memoria según el último [AppUIState.Success] (p. ej. detalle por ID). */
    fun puntoPorId(id: Int): PuntoRecarga? =
        (_uiState.value as? AppUIState.Success)?.data?.firstOrNull { it.id == id }

    fun refreshPuntos() {
        viewModelScope.launch {
            _uiState.value = AppUIState.Loading
            val result = withContext(Dispatchers.IO) {
                repository.actualizarPuntosDesdeRed(ASTURIAS_BOUNDING_BOX)
            }
            _uiState.value = when (result) {
                is ApiResult.Success -> AppUIState.Success(result.data)
                is ApiResult.Error -> AppUIState.Error(
                    message = result.exception.message ?: "Error al cargar puntos",
                    cause = result.exception,
                )
                is ApiResult.Loading -> AppUIState.Loading
            }
            programarPipelineFiltros()
        }
    }

    fun toggleFavorite(id: Int, currentStatus: Boolean) {
        viewModelScope.launch {
            val nuevo = !currentStatus
            withContext(Dispatchers.IO) {
                repository.toggleFavorite(id, nuevo)
            }
            val actual = _uiState.value
            if (actual is AppUIState.Success) {
                val lista = actual.data.map { p ->
                    if (p.id == id) p.copy(isFavorite = nuevo) else p
                }
                _uiState.value = AppUIState.Success(repository.ordenarParaMostrar(lista))
                programarPipelineFiltros()
            }
        }
    }

    fun actualizarBusqueda(texto: String?) {
        val normalizado = texto?.trim().orEmpty()
        _searchQuery.value = normalizado
        programarPipelineFiltros()
    }

    fun setOrdenarPorCercania(enabled: Boolean) {
        _ordenarPorCercania.value = enabled
        programarPipelineFiltros()
    }

    fun setFiltroCargaRapida(enabled: Boolean) {
        _filtroCargaRapida.value = enabled
        programarPipelineFiltros()
    }

    fun setFiltroTipo(tipo: String?) {
        _filtroTipo.value = tipo?.trim()?.takeIf { it.isNotEmpty() }
        programarPipelineFiltros()
    }

    fun actualizarUbicacionUsuario(location: Location?) {
        _ubicacionUsuario.value = location
        programarPipelineFiltros()
    }

    /**
     * Recalcula [puntosVisibles] cuando la lista ya está en memoria (p. ej. al abrir el mapa
     * después de cargar la lista).
     */
    fun solicitarRecalculoPuntosVisibles() {
        programarPipelineFiltros()
    }

    private fun programarPipelineFiltros() {
        viewModelScope.launch {
            val datos = (_uiState.value as? AppUIState.Success)?.data
            if (datos == null) {
                _puntosVisibles.postValue(emptyList())
                return@launch
            }
            val query = _searchQuery.value.orEmpty().trim()
            val userLocation = _ubicacionUsuario.value
            val sortByProximity = _ordenarPorCercania.value == true
            val tipoFiltro = _filtroTipo.value.orEmpty().trim()
            val cargaRapida = _filtroCargaRapida.value == true
            val resultado = withContext(Dispatchers.Default) {
                aplicarFiltros(
                    listaTotal = datos,
                    query = query,
                    userLocation = userLocation,
                    sortByProximity = sortByProximity,
                    tipoFiltro = tipoFiltro,
                    cargaRapida = cargaRapida,
                )
            }
            _puntosVisibles.postValue(resultado)
        }
    }

    /**
     * Tubería estricta: Asturias → texto → filtros de conectores/potencia → orden por distancia.
     * El trabajo pesado debe invocarse desde [Dispatchers.Default] (p. ej. vía [programarPipelineFiltros]).
     */
    fun aplicarFiltros(
        listaTotal: List<PuntoRecarga>,
        query: String,
        userLocation: Location?,
        sortByProximity: Boolean,
        tipoFiltro: String,
        cargaRapida: Boolean,
    ): List<PuntoRecarga> {
        val baseList = listaTotal.filter(::cumpleFiltroAsturiasSeguro)

        val textList = if (query.isEmpty()) {
            baseList
        } else {
            baseList.filter { punto ->
                val town = punto.addressInfo?.town ?: ""
                val address = punto.addressInfo?.addressLine1 ?: ""
                val title = punto.addressInfo?.title ?: ""
                town.contains(query, ignoreCase = true) ||
                    address.contains(query, ignoreCase = true) ||
                    title.contains(query, ignoreCase = true)
            }
        }

        val conFiltrosTipo = if (tipoFiltro.isEmpty()) {
            textList
        } else {
            textList.filter { p ->
                p.connections.orEmpty().any { c ->
                    val tituloApi = c.connectionType?.title.orEmpty()
                    val etiquetaId = ConnectionTypeLabels.etiqueta(c.connectionTypeId).orEmpty()
                    tituloApi.contains(tipoFiltro, ignoreCase = true) ||
                        etiquetaId.contains(tipoFiltro, ignoreCase = true)
                }
            }
        }

        val conFiltrosPotencia = if (!cargaRapida) {
            conFiltrosTipo
        } else {
            conFiltrosTipo.filter { p ->
                p.connections.orEmpty().any { (it.powerKw ?: 0.0) >= 50.0 }
            }
        }

        return if (sortByProximity && userLocation != null) {
            conFiltrosPotencia.sortedBy { distanciaMetros(userLocation, it) }
        } else {
            conFiltrosPotencia
        }
    }

    private fun distanciaMetros(usuario: Location, punto: PuntoRecarga): Float {
        val info = punto.addressInfo ?: return Float.MAX_VALUE
        val res = FloatArray(1)
        Location.distanceBetween(
            usuario.latitude,
            usuario.longitude,
            info.latitude,
            info.longitude,
            res,
        )
        return res[0]
    }

    private fun cumpleFiltroAsturiasSeguro(punto: PuntoRecarga): Boolean {
        val info = punto.addressInfo ?: return false
        val postcodeLimpio = info.postcode
            ?.toString()
            ?.replace(" ", "")
            ?.trim()
            .orEmpty()
        val town = info.town?.trim().orEmpty()
        val provincia = info.stateOrProvince?.trim().orEmpty()

        if (
            punto.id in blacklistedIds ||
            postcodeLimpio == "24680" ||
            town.contains("Villamanin", ignoreCase = true) ||
            town.contains("Villamanín", ignoreCase = true)
        ) return false

        if (
            provincia.contains("Leon", ignoreCase = true) ||
            provincia.contains("Cantabria", ignoreCase = true)
        ) return false

        if (
            town.contains("Vegadeo", ignoreCase = true) ||
            town.contains("Castropol", ignoreCase = true)
        ) return true

        return postcodeLimpio.startsWith("33") ||
            provincia.contains("astur", ignoreCase = true)
    }

    companion object {
        private const val ASTURIAS_BOUNDING_BOX = "(43.55,-7.05),(42.90,-4.50)"
        private val blacklistedIds = emptySet<Int>()
    }
}

class PuntosViewModelFactory(
    private val repository: PuntosRepository,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PuntosViewModel::class.java)) {
            return PuntosViewModel(repository) as T
        }
        throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
    }
}
