package es.imovil.cidraelectric.state

/**
 * Estado de la UI expuesto por el ViewModel (UDF).
 *
 * [Error] incluye un mensaje técnico apto para depuración ([message]) y un
 * [motivo] semántico que la vista usa para localizar el mensaje mostrado al
 * usuario (p. ej. cambiar entre "sin conexión" y "error al cargar datos").
 */
sealed class AppUIState<out T> {

    data object Loading : AppUIState<Nothing>()

    data class Success<T>(val data: T) : AppUIState<T>()

    data class Error(
        val message: String,
        val cause: Throwable? = null,
        val motivo: Motivo = Motivo.GENERICO,
    ) : AppUIState<Nothing>() {

        /**
         * Clasificación semántica del error para que la vista pueda decidir
         * qué texto localizado mostrar sin parsear cadenas. Se mantiene
         * deliberadamente pequeña: solo distinguimos lo que cambia el
         * mensaje visible.
         */
        enum class Motivo {
            /** Cualquier fallo de servicio o de procesamiento; mensaje genérico. */
            GENERICO,

            /** El dispositivo no tenía red al solicitar los datos. */
            SIN_CONEXION,
        }
    }
}
