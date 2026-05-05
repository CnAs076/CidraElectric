package es.imovil.cidraelectric.ui.viewmodel

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import es.imovil.cidraelectric.data.PuntosRepository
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
                is ApiResult.Success -> {
                    Log.d(TAG, "Puntos cargados: ${result.data.size}")
                    AppUIState.Success(result.data)
                }
                is ApiResult.Error -> AppUIState.Error(
                    message = result.exception.message ?: "Error al cargar puntos",
                    cause = result.exception,
                )
                is ApiResult.Loading -> AppUIState.Loading
            }
        }
    }

    fun toggleFavorite(id: Int, currentStatus: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val nuevo = !currentStatus
            repository.toggleFavorite(id, nuevo)
            val actual = _uiState.value
            if (actual is AppUIState.Success) {
                val lista = actual.data.map { p ->
                    if (p.id == id) p.copy(isFavorite = nuevo) else p
                }
                _uiState.postValue(AppUIState.Success(repository.ordenarParaMostrar(lista)))
            }
        }
    }

    companion object {
        private const val TAG = "CidraElectric"

        /** Rectángulo aproximado de Asturias (nor-oeste, sur-este). */
        private const val ASTURIAS_BOUNDING_BOX = "(43.55,-7.05),(42.90,-4.50)"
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
