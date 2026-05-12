package es.imovil.cidraelectric.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService

/**
 * Utilidad mínima para consultar si el dispositivo tiene una red **utilizable**
 * para tráfico HTTP.
 *
 * Cubre la sección 3 de la práctica de "Acceso a red": antes de lanzar una
 * petición a Retrofit conviene saber si tenemos conexión y, si no, informar
 * al usuario inmediatamente en lugar de esperar al timeout de red.
 *
 * Decisiones de implementación:
 *
 * - Usamos la API moderna de `NetworkCapabilities` introducida en API 23 (la
 *   app tiene `minSdk = 26`, así que es siempre válida). La alternativa
 *   `activeNetworkInfo` está deprecada desde API 29.
 * - Pedimos las dos capacidades importantes: `INTERNET` (la red ofrece acceso
 *   a Internet) y `VALIDATED` (Android ha verificado que realmente sale a
 *   Internet, no es un "captive portal" o una wifi sin conectividad real).
 *   Si solo comprobáramos `INTERNET` daríamos por buena una wifi de hotel
 *   antes de loguearnos y la llamada igualmente fallaría.
 * - Aceptamos cualquier transporte (wifi, móvil, ethernet); no filtramos por
 *   tipo. La práctica solo pide "¿hay red?" y limitarlo por transporte
 *   penalizaría a usuarios de datos móviles sin motivo.
 */
class NetworkMonitor(private val context: Context) {

    /**
     * `true` si el sistema reporta una red activa con capacidad de Internet
     * validada. `false` si no hay red, si la red no anuncia conectividad a
     * Internet o si Android todavía no la ha validado (típico de un captive
     * portal o de los primeros instantes tras conectarse).
     */
    fun hayConexion(): Boolean {
        val cm = context.applicationContext.getSystemService<ConnectivityManager>()
            ?: return false
        val red = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(red) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
