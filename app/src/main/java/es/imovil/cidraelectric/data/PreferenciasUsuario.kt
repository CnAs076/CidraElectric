package es.imovil.cidraelectric.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Preferencias persistentes del usuario. Guardamos aquí el estado de búsquedas
 * y filtros para que sobreviva a "process death" (Android matando el proceso
 * por baja memoria), no solo a cambios de configuración.
 *
 * El patrón es DataStore Preferences (la API moderna que sustituye a
 * `SharedPreferences`), accedida a través de un singleton inyectado en el
 * `Application` para no proliferar instancias.
 *
 * Cubrimos dos bloques separados:
 * - **Filtros y búsquedas activas** (ciudad, query, tipos de conector, flags
 *   booleanos). Sirve para "el usuario abre la app y la encuentra como la
 *   dejó".
 * - **Posición de la cámara del mapa** (lat, lng, zoom). Sirve para no perder
 *   el último encuadre tras matar el proceso.
 */
class PreferenciasUsuario(context: Context) {

    private val dataStore = context.applicationContext.preferenciasStore

    // ---- Filtros y búsqueda ----

    suspend fun getQueryBusqueda(): String =
        leer(KEY_QUERY).orEmpty()

    suspend fun setQueryBusqueda(valor: String) {
        escribir(KEY_QUERY, valor)
    }

    suspend fun getCiudad(): String? =
        leer(KEY_CIUDAD)?.takeIf { it.isNotBlank() }

    suspend fun setCiudad(valor: String?) {
        escribir(KEY_CIUDAD, valor.orEmpty())
    }

    suspend fun getOrdenarPorCercania(): Boolean = leer(KEY_ORDEN_CERCANIA) ?: false

    suspend fun setOrdenarPorCercania(valor: Boolean) = escribir(KEY_ORDEN_CERCANIA, valor)

    suspend fun getCargaRapida(): Boolean = leer(KEY_CARGA_RAPIDA) ?: false

    suspend fun setCargaRapida(valor: Boolean) = escribir(KEY_CARGA_RAPIDA, valor)

    suspend fun getSoloOperativos(): Boolean = leer(KEY_SOLO_OPERATIVOS) ?: false

    suspend fun setSoloOperativos(valor: Boolean) = escribir(KEY_SOLO_OPERATIVOS, valor)

    suspend fun getSoloFavoritos(): Boolean = leer(KEY_SOLO_FAVORITOS) ?: false

    suspend fun setSoloFavoritos(valor: Boolean) = escribir(KEY_SOLO_FAVORITOS, valor)

    /** Tipos de conector seleccionados, serializados como conjunto de strings. */
    suspend fun getTiposConector(): Set<Int> {
        val raw = leer(KEY_TIPOS_CONECTOR).orEmpty()
        return raw.mapNotNull { it.toIntOrNull() }.toSet()
    }

    suspend fun setTiposConector(ids: Set<Int>) {
        dataStore.edit { prefs ->
            prefs[KEY_TIPOS_CONECTOR] = ids.map { it.toString() }.toSet()
        }
    }

    // ---- Favoritos ----
    //
    // Conservamos el conjunto de IDs marcados como favorito **fuera de Room**.
    // Decisión deliberada: Room actúa como caché de la API (los puntos vienen
    // y van con cada refresh), mientras que los favoritos son un dato propio
    // del usuario. Si en el futuro subimos la versión de la base de datos y
    // se dispara `fallbackToDestructiveMigration`, el usuario no perderá su
    // selección porque vive aquí en DataStore.

    /**
     * Devuelve los IDs marcados como favoritos por el usuario.
     */
    suspend fun getFavoritos(): Set<Int> {
        val raw = leer(KEY_FAVORITOS).orEmpty()
        return raw.mapNotNull { it.toIntOrNull() }.toSet()
    }

    /**
     * Marca o desmarca un punto como favorito. Idempotente: marcar dos veces
     * deja el conjunto igual.
     */
    suspend fun setFavorito(id: Int, esFavorito: Boolean) {
        dataStore.edit { prefs ->
            val actuales = prefs[KEY_FAVORITOS].orEmpty().toMutableSet()
            if (esFavorito) actuales.add(id.toString()) else actuales.remove(id.toString())
            prefs[KEY_FAVORITOS] = actuales
        }
    }

    // ---- Estado del mapa ----

    /**
     * Devuelve la última posición guardada de la cámara, o `null` si nunca se
     * ha guardado (primera ejecución).
     */
    suspend fun getCamaraMapa(): CamaraGuardada? {
        val data = dataStore.data.first()
        val lat = data[KEY_CAM_LAT]
        val lng = data[KEY_CAM_LNG]
        val zoom = data[KEY_CAM_ZOOM]
        return if (lat != null && lng != null && zoom != null) {
            CamaraGuardada(lat, lng, zoom)
        } else {
            null
        }
    }

    suspend fun setCamaraMapa(lat: Double, lng: Double, zoom: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_CAM_LAT] = lat
            prefs[KEY_CAM_LNG] = lng
            prefs[KEY_CAM_ZOOM] = zoom
        }
    }

    // ---- Tema (modo claro / oscuro) ----

    /**
     * Lectura sincrónica del modo de tema guardado. La usa `Application.onCreate`
     * para aplicar `AppCompatDelegate.setDefaultNightMode` antes de que se
     * infle la primera Activity y así evitar parpadeos al arrancar la app.
     *
     * DataStore es async por diseño, así que la envolvemos en `runBlocking`.
     * El coste real es de unos pocos ms y solo se paga una vez por proceso,
     * que es preferible a montar un `SharedPreferences` paralelo.
     */
    fun getTemaSincrono(): Int = runBlocking {
        leer(KEY_TEMA) ?: AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    suspend fun setTema(modo: Int) {
        escribir(KEY_TEMA, modo)
    }

    // ---- Helpers privados ----

    private suspend fun <T> leer(key: Preferences.Key<T>): T? = dataStore.data.first()[key]

    private suspend fun <T> escribir(key: Preferences.Key<T>, valor: T) {
        dataStore.edit { prefs -> prefs[key] = valor }
    }

    private companion object {
        val KEY_QUERY = stringPreferencesKey("query_busqueda")
        val KEY_CIUDAD = stringPreferencesKey("ciudad_seleccionada")
        val KEY_ORDEN_CERCANIA = booleanPreferencesKey("orden_cercania")
        val KEY_CARGA_RAPIDA = booleanPreferencesKey("filtro_carga_rapida")
        val KEY_SOLO_OPERATIVOS = booleanPreferencesKey("filtro_solo_operativos")
        val KEY_SOLO_FAVORITOS = booleanPreferencesKey("filtro_solo_favoritos")
        val KEY_TIPOS_CONECTOR = stringSetPreferencesKey("filtro_tipos_conector")
        val KEY_FAVORITOS = stringSetPreferencesKey("favoritos_ids")
        val KEY_CAM_LAT = doublePreferencesKey("camara_lat")
        val KEY_CAM_LNG = doublePreferencesKey("camara_lng")
        val KEY_CAM_ZOOM = floatPreferencesKey("camara_zoom")
        val KEY_TEMA = intPreferencesKey("modo_tema")
    }

    /** Tupla con el último encuadre del mapa. */
    data class CamaraGuardada(
        val latitud: Double,
        val longitud: Double,
        val zoom: Float,
    )
}

private val Context.preferenciasStore by preferencesDataStore(name = "cidra_prefs")
