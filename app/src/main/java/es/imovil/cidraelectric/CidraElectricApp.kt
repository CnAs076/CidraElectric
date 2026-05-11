package es.imovil.cidraelectric

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import es.imovil.cidraelectric.data.PreferenciasUsuario
import es.imovil.cidraelectric.data.PuntosRepository
import es.imovil.cidraelectric.data.local.CidraDatabase
import es.imovil.cidraelectric.network.RestApi

class CidraElectricApp : Application() {

    lateinit var puntosRepository: PuntosRepository
        private set

    /**
     * Preferencias persistentes del usuario (filtros activos, último encuadre
     * del mapa, tema). Vive en `Application` para garantizar una sola
     * instancia y que el `DataStore` subyacente no se duplique.
     */
    lateinit var preferenciasUsuario: PreferenciasUsuario
        private set

    override fun onCreate() {
        super.onCreate()
        val db = CidraDatabase.build(this)
        puntosRepository = PuntosRepository(
            openChargeMapService = RestApi.openChargeMapService,
            puntosDao = db.puntosDao(),
        )
        preferenciasUsuario = PreferenciasUsuario(this)

        // Aplicamos el modo de tema guardado ANTES de que se infle ninguna
        // Activity para evitar un parpadeo (la app arrancaría en claro y un
        // instante después saltaría a oscuro). `setDefaultNightMode` no se
        // persiste por sí mismo entre procesos, así que somos nosotros los
        // que reaplicamos el valor leído de DataStore en cada arranque.
        AppCompatDelegate.setDefaultNightMode(preferenciasUsuario.getTemaSincrono())
    }
}
