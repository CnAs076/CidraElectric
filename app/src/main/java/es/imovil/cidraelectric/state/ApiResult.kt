package es.imovil.cidraelectric.state

/**
 * Resultado de operaciones asíncronas en la capa de datos / repositorio.
 * Flujo unidireccional: el repositorio emite [Loading] → [Success] o [Error].
 */
sealed class ApiResult<out T> {

    data class Success<T>(val data: T) : ApiResult<T>()

    data class Error(val exception: Throwable) : ApiResult<Nothing>()

    data object Loading : ApiResult<Nothing>()
}
