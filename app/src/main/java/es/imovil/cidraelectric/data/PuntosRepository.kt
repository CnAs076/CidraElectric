package es.imovil.cidraelectric.data

import es.imovil.cidraelectric.BuildConfig
import es.imovil.cidraelectric.data.local.PuntoRecargaEntity
import es.imovil.cidraelectric.data.local.PuntosDao
import es.imovil.cidraelectric.model.PuntoRecarga
import es.imovil.cidraelectric.network.OpenChargeMapService
import es.imovil.cidraelectric.state.ApiResult
import java.util.Locale

class PuntosRepository(
    private val openChargeMapService: OpenChargeMapService,
    private val puntosDao: PuntosDao,
) {

    suspend fun actualizarPuntosDesdeRed(boundingBox: String?): ApiResult<List<PuntoRecarga>> {
        val key = BuildConfig.OPEN_CHARGE_MAP_API_KEY
        if (key.isBlank()) {
            return ApiResult.Error(
                IllegalStateException("Define API_KEY en local.properties (no se sube a Git)."),
            )
        }
        return try {
            val puntos = openChargeMapService.getPuntosRecarga(
                key = key,
                bbox = boundingBox,
                maxResults = 1000,
            )
            val puntosFiltradosAsturias = puntos.filter { punto ->
                val info = punto.addressInfo
                val postcodeLimpio = info?.postcode
                    ?.toString()
                    ?.replace(" ", "")
                    ?.trim()
                    .orEmpty()
                val town = info?.town?.trim().orEmpty()
                val provincia = info?.stateOrProvince?.trim().orEmpty()

                // PASO 1: Exclusiones críticas
                if (
                    punto.id in blacklistedIds ||
                    postcodeLimpio == "24680" ||
                    town.contains("Villamanin", ignoreCase = true) ||
                    town.contains("Villamanín", ignoreCase = true)
                ) return@filter false

                // PASO 2: Exclusiones geográficas
                if (
                    provincia.contains("Leon", ignoreCase = true) ||
                    provincia.contains("Cantabria", ignoreCase = true)
                ) return@filter false

                // PASO 3: Inclusión explícita de zona fronteriza
                if (
                    town.contains("Vegadeo", ignoreCase = true) ||
                    town.contains("Castropol", ignoreCase = true)
                ) return@filter true

                // PASO 4: Regla general
                val postcodeEmpieza33 = postcodeLimpio.startsWith("33")
                val esAsturiasPorProvincia = provincia.contains("astur", ignoreCase = true)
                postcodeEmpieza33 || esAsturiasPorProvincia
            }
            val idsFavoritos = puntosDao.getFavoriteIds().toSet()
            val entidades =
                puntosFiltradosAsturias.mapNotNull { it.toEntityOrNull(idsFavoritos.contains(it.id)) }
            puntosDao.replaceAll(entidades)
            val conFlags = puntosFiltradosAsturias.map { p ->
                val urls = p.urlsDesdePrimerMediaItem()
                p.copy(
                    isFavorite = idsFavoritos.contains(p.id),
                    thumbnailUrl = urls.thumbnail,
                    fullImageUrl = urls.full,
                )
            }
            val ordenIds = puntosDao.getPuntos().map { it.id }
            val byId = conFlags.associateBy { it.id }
            val ordenPrincipal = ordenIds.mapNotNull { byId[it] }
            val idsEnOrden = ordenIds.toSet()
            val resto = conFlags.filter { it.id !in idsEnOrden }.sortedWith(comparadorUi())
            ApiResult.Success(ordenPrincipal + resto)
        } catch (e: Exception) {
            ApiResult.Error(e)
        }
    }

    suspend fun toggleFavorite(id: Int, isFavorite: Boolean) {
        puntosDao.updateFavorite(id, isFavorite)
    }

    /** Mismo criterio que [PuntosDao.getPuntos] para reordenar tras un favorito en memoria. */
    fun ordenarParaMostrar(puntos: List<PuntoRecarga>): List<PuntoRecarga> =
        puntos.sortedWith(comparadorUi())

    private fun comparadorUi() =
        compareByDescending<PuntoRecarga> { it.isFavorite }
            .thenBy { it.addressInfo?.title?.lowercase(Locale.getDefault()).orEmpty() }
            .thenBy { it.id }

    private fun PuntoRecarga.toEntityOrNull(isFavorite: Boolean): PuntoRecargaEntity? {
        val info = addressInfo ?: return null
        val urls = urlsDesdePrimerMediaItem()
        return PuntoRecargaEntity(
            id = id,
            title = info.title.orEmpty(),
            latitude = info.latitude,
            longitude = info.longitude,
            isFavorite = isFavorite,
            thumbnailUrl = urls.thumbnail,
            fullImageUrl = urls.full,
        )
    }

    private data class MediaUrls(val thumbnail: String?, val full: String?)
    private val blacklistedIds = emptySet<Int>()

    private fun PuntoRecarga.urlsDesdePrimerMediaItem(): MediaUrls {
        val item = mediaItems?.firstOrNull() ?: return MediaUrls(null, null)
        val thumbRaw = item.itemThumbnailURL?.takeIf { it.isNotBlank() }
        val fullRaw = item.itemURL?.takeIf { it.isNotBlank() }
        return MediaUrls(
            thumbnail = thumbRaw ?: fullRaw,
            full = fullRaw ?: thumbRaw,
        )
    }
}
