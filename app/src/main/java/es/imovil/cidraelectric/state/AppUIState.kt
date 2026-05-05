package es.imovil.cidraelectric.state

/**
 * Estado de la UI expuesto por el ViewModel (UDF).
 * [Error] incluye un mensaje apto para mostrar al usuario; [cause] conserva el detalle técnico.
 */
sealed class AppUIState<out T> {

    data object Loading : AppUIState<Nothing>()

    data class Success<T>(val data: T) : AppUIState<T>()

    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : AppUIState<Nothing>()
}
