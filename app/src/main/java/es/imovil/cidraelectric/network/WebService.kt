package es.imovil.cidraelectric.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import es.imovil.cidraelectric.model.PuntoRecarga
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Contrato Retrofit para la API v3 de OpenChargeMap.
 * La respuesta del endpoint **poi** es un array JSON `[...]` de puntos (no un objeto envoltorio).
 *
 * Referencia: https://api.openchargemap.io/v3/
 */
interface OpenChargeMapService {

    @GET("poi")
    suspend fun getPuntosRecarga(
        @Query("key") key: String,
        @Query("boundingbox") bbox: String?,
        @Query("maxresults") maxResults: Int,
        @Query("countrycode") countryCode: String = "ES",
    ): List<PuntoRecarga>
}

/**
 * Punto de acceso singleton a Moshi y Retrofit configurados para OpenChargeMap.
 */
object RestApi {

    private const val BASE_URL = "https://api.openchargemap.io/v3/"

    /** Moshi con adaptadores Kotlin (propiedades, nullabilidad). */
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    /** Servicio listo para inyectar o usar desde el futuro repositorio. */
    val openChargeMapService: OpenChargeMapService by lazy {
        retrofit.create(OpenChargeMapService::class.java)
    }
}
