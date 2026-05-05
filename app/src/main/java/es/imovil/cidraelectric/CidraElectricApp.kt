package es.imovil.cidraelectric

import android.app.Application
import es.imovil.cidraelectric.data.PuntosRepository
import es.imovil.cidraelectric.data.local.CidraDatabase
import es.imovil.cidraelectric.network.RestApi

class CidraElectricApp : Application() {

    lateinit var puntosRepository: PuntosRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val db = CidraDatabase.build(this)
        puntosRepository = PuntosRepository(
            openChargeMapService = RestApi.openChargeMapService,
            puntosDao = db.puntosDao(),
        )
    }
}
