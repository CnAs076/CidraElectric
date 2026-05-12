package es.imovil.cidraelectric.ui.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.asLiveData
import androidx.lifecycle.switchMap
import es.imovil.cidraelectric.data.PuntosRepository
import es.imovil.cidraelectric.model.PuntoRecarga

/**
 * ViewModel asociado a `DetallePuntoFragment`.
 *
 * Implementa el patrón que la práctica de Arquitectura MVVM describe en la
 * sección 14: un [MutableLiveData] interno que guarda el id del punto que el
 * usuario acaba de seleccionar y una transformación con [switchMap] que pide
 * al repositorio el flujo correspondiente a ese id y lo expone como
 * [LiveData] inmutable. Cada vez que el id cambia se reemplaza el flujo
 * observado por uno nuevo y la vista vuelve a recibir los datos sin que el
 * fragment tenga que reinstalar observadores.
 *
 * Nota sobre el modelo: en la práctica el id es el nombre de la asignatura;
 * aquí es el `Int` que identifica un punto de recarga en OpenChargeMap.
 */
class DetallePuntoViewModel(private val repository: PuntosRepository) : ViewModel() {

    /**
     * Identificador del punto cuyo detalle queremos mostrar. Es mutable porque
     * el fragment lo puede actualizar al recrearse o al recibir un nuevo
     * argumento.
     */
    private val _puntoIdSeleccionado = MutableLiveData<Int>()

    /**
     * Punto observable. Se reconstruye automáticamente cada vez que cambia
     * [_puntoIdSeleccionado], y se actualiza en caliente cuando el
     * repositorio modifica la caché (por ejemplo, tras marcar el punto como
     * favorito desde otra pantalla).
     *
     * Emite `null` mientras el id solicitado no exista en la caché del
     * repositorio (normalmente porque aún no se ha hecho el primer fetch).
     */
    val puntoSeleccionado: LiveData<PuntoRecarga?> =
        _puntoIdSeleccionado.switchMap { id ->
            repository.observarPuntoPorId(id).asLiveData()
        }

    /**
     * Indica al ViewModel qué punto queremos observar. Idempotente: si el id
     * ya es el seleccionado no reescribimos para no provocar una emisión
     * extra del `switchMap`.
     */
    fun seleccionar(id: Int) {
        if (_puntoIdSeleccionado.value == id) return
        _puntoIdSeleccionado.value = id
    }
}

/**
 * Factoría asociada a [DetallePuntoViewModel]. Sigue el mismo patrón que
 * [PuntosViewModelFactory], como en la práctica de Arquitectura MVVM.
 */
class DetallePuntoViewModelFactory(
    private val repository: PuntosRepository,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DetallePuntoViewModel::class.java)) {
            return DetallePuntoViewModel(repository) as T
        }
        throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
    }
}
