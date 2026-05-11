package es.imovil.cidraelectric.data

import android.location.Location
import es.imovil.cidraelectric.BuildConfig
import es.imovil.cidraelectric.data.local.PuntoRecargaEntity
import es.imovil.cidraelectric.data.local.PuntosDao
import es.imovil.cidraelectric.model.CiudadNormalizer
import es.imovil.cidraelectric.model.ConnectionTypeLabels
import es.imovil.cidraelectric.model.PuntoRecarga
import es.imovil.cidraelectric.model.TipoConectorOpcion
import es.imovil.cidraelectric.network.OpenChargeMapService
import es.imovil.cidraelectric.state.ApiResult
import java.util.Locale

/**
 * Capa de datos. Encapsula el acceso a la API de OpenChargeMap, el cacheado en
 * Room y la búsqueda persistente.
 *
 * Convención del proyecto:
 * - **Búsqueda** (esta capa): cambia el conjunto de datos a mostrar. La realiza
 *   [buscarPuntos] cruzando un patrón de texto contra Room (`title`, `addressLine1`,
 *   `town`).
 * - **Filtrado** (capa de UI): aplica criterios sobre el conjunto devuelto por la
 *   búsqueda sin alterarlo. Se implementa en `PuntosViewModel`.
 */
class PuntosRepository(
    private val openChargeMapService: OpenChargeMapService,
    private val puntosDao: PuntosDao,
) {

    /**
     * Caché en memoria de la última lista enriquecida (con conexiones, operador,
     * fotos, etc.). Room solo guarda metadatos para búsqueda offline; los detalles
     * que pinta la UI viven aquí mientras dura el proceso.
     */
    private var cacheCompleta: List<PuntoRecarga> = emptyList()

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
            val puntosFiltradosAsturias = puntos.filter(::cumpleAsturiasSeguro)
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
            val resultado = ordenarParaMostrar(conFlags)
            cacheCompleta = resultado
            ApiResult.Success(resultado)
        } catch (e: Exception) {
            ApiResult.Error(e)
        }
    }

    /**
     * Búsqueda. Capa de datos: el resultado se considera el "nuevo conjunto de datos"
     * según la convención de la asignatura (búsquedas en repositorio modifican el
     * dataset; los filtros de UI lo refinan después).
     *
     * Tres dimensiones de búsqueda combinables:
     *
     * - [query]: texto libre del SearchView. Se cruza contra `title`,
     *   `addressLine1` y `town` con un `LIKE` en Room.
     * - [ciudad]: localidad seleccionada por el usuario en el chip "Ciudad".
     *   Se compara por clave canónica para que las grafías equivalentes
     *   (`Gijon`, `Gijón`, `Gijón/Xixón`) se traten como la misma.
     * - [ubicacionUsuario] + [ordenarPorCercania]: si están presentes, ordena
     *   el resultado por distancia ascendente al usuario.
     *
     * Si todos los criterios están vacíos, devuelve la caché completa de
     * Asturias en su orden por defecto (favoritos primero, después alfabético).
     */
    suspend fun buscarPuntos(
        query: String,
        ciudad: String? = null,
        ubicacionUsuario: Location? = null,
        ordenarPorCercania: Boolean = false,
    ): List<PuntoRecarga> {
        val q = query.trim()
        val porId = cacheCompleta.associateBy { it.id }

        val porTexto: List<PuntoRecarga> = if (q.isEmpty()) {
            cacheCompleta
        } else {
            val pattern = "%${q.replace("%", "")}%"
            val ids = puntosDao.buscarIdsLibre(pattern).toSet()
            ids.mapNotNull { porId[it] }
        }

        val porCiudad = if (ciudad.isNullOrBlank()) {
            porTexto
        } else {
            val claveCiudad = CiudadNormalizer.clave(ciudad)
            porTexto.filter { p ->
                CiudadNormalizer.clave(p.addressInfo?.town) == claveCiudad
            }
        }

        return if (ordenarPorCercania && ubicacionUsuario != null) {
            // Con proximidad activa, dentro del bloque "favoritos" y dentro del
            // bloque "no favoritos" ordenamos por distancia. Mantenemos los
            // favoritos primero porque el usuario los marca explícitamente y
            // espera verlos antes que el resto, también en este modo.
            porCiudad.sortedWith(
                compareByDescending<PuntoRecarga> { it.isFavorite }
                    .thenBy { distanciaMetros(ubicacionUsuario, it) },
            )
        } else {
            // Reaplicamos el orden de UI (favoritos primero, después alfabético)
            // porque las búsquedas por texto en Room llegan ordenadas por PK y
            // las de ciudad solo filtran sin reordenar.
            ordenarParaMostrar(porCiudad)
        }
    }

    private fun distanciaMetros(usuario: Location, punto: PuntoRecarga): Float {
        val info = punto.addressInfo ?: return Float.MAX_VALUE
        val res = FloatArray(1)
        Location.distanceBetween(
            usuario.latitude,
            usuario.longitude,
            info.latitude,
            info.longitude,
            res,
        )
        return res[0]
    }

    /**
     * Catálogo de tipos de conector presentes en la caché. Útil para construir
     * el filtro UI con iconos: agrupa por `connectionTypeId`, cuenta los puntos
     * que ofrecen ese tipo y ordena de más frecuente a menos para que las
     * opciones más relevantes queden arriba.
     */
    fun tiposConectorDisponibles(): List<TipoConectorOpcion> {
        // Para cada punto contamos cada ID una sola vez aunque aparezca en
        // varias conexiones del mismo POI: el conteo refleja "puntos con ese
        // conector", no "número total de bocas con ese conector".
        val puntosPorTipo = HashMap<Int, Int>()
        cacheCompleta.forEach { punto ->
            val ids = punto.connections.orEmpty()
                .map { it.connectionTypeId ?: 0 }
                .toSet()
            ids.forEach { id ->
                puntosPorTipo[id] = (puntosPorTipo[id] ?: 0) + 1
            }
        }
        return puntosPorTipo
            .map { (id, count) ->
                TipoConectorOpcion(
                    id = id,
                    etiquetaResId = ConnectionTypeLabels.etiquetaResId(id),
                    numPuntos = count,
                )
            }
            .sortedWith(
                compareByDescending<TipoConectorOpcion> { it.numPuntos }
                    .thenBy { it.id },
            )
    }

    /**
     * Lista de localidades para el desplegable de filtro. Agrupa las grafías
     * equivalentes (`Gijon`, `Gijón`, `Gijón/Xixón`) bajo una sola entrada y
     * elige la más completa para mostrar.
     */
    fun ciudadesDisponibles(): List<String> {
        val variantes = cacheCompleta
            .mapNotNull { it.addressInfo?.town?.trim()?.takeIf { t -> t.isNotEmpty() } }
        return variantes
            .groupBy(CiudadNormalizer::clave)
            .filterKeys { it.isNotEmpty() }
            .mapNotNull { (_, agrupadas) -> CiudadNormalizer.mejorVariante(agrupadas) }
            .sortedBy { it.lowercase(Locale.getDefault()) }
    }

    suspend fun toggleFavorite(id: Int, isFavorite: Boolean) {
        puntosDao.updateFavorite(id, isFavorite)
        // Reordenamos la caché en el sitio para que cualquier consumidor que
        // la lea (puntoPorId, búsquedas con cercanía activa, snapshots) vea
        // ya el favorito en su nueva posición sin depender de que más tarde
        // se aplique `ordenarParaMostrar`.
        cacheCompleta = ordenarParaMostrar(
            cacheCompleta.map { p ->
                if (p.id == id) p.copy(isFavorite = isFavorite) else p
            },
        )
    }

    /** Mismo criterio que [PuntosDao.getPuntos] para reordenar tras un favorito en memoria. */
    fun ordenarParaMostrar(puntos: List<PuntoRecarga>): List<PuntoRecarga> =
        puntos.sortedWith(comparadorUi())

    private fun comparadorUi() =
        compareByDescending<PuntoRecarga> { it.isFavorite }
            .thenBy { it.addressInfo?.title?.lowercase(Locale.getDefault()).orEmpty() }
            .thenBy { it.id }

    /**
     * Filtro geográfico estricto que descarta puntos fuera de Asturias aunque la API
     * los devuelva por proximidad al bounding box. Aplica una decisión por pasos:
     * exclusiones críticas → exclusiones provinciales → inclusión fronteriza → regla CP/provincia.
     */
    private fun cumpleAsturiasSeguro(punto: PuntoRecarga): Boolean {
        val info = punto.addressInfo ?: return false
        val postcode = info.postcode?.toString()?.replace(" ", "")?.trim().orEmpty()
        val town = info.town?.trim().orEmpty()
        val provincia = info.stateOrProvince?.trim().orEmpty()

        if (
            punto.id in blacklistedIds ||
            postcode == "24680" ||
            town.contains("Villamanin", ignoreCase = true) ||
            town.contains("Villamanín", ignoreCase = true)
        ) return false

        if (
            provincia.contains("Leon", ignoreCase = true) ||
            provincia.contains("Cantabria", ignoreCase = true)
        ) return false

        if (
            town.contains("Vegadeo", ignoreCase = true) ||
            town.contains("Castropol", ignoreCase = true)
        ) return true

        return postcode.startsWith("33") || provincia.contains("astur", ignoreCase = true)
    }

    private fun PuntoRecarga.toEntityOrNull(isFavorite: Boolean): PuntoRecargaEntity? {
        val info = addressInfo ?: return null
        val urls = urlsDesdePrimerMediaItem()
        return PuntoRecargaEntity(
            id = id,
            title = info.title.orEmpty(),
            addressLine1 = info.addressLine1,
            town = info.town,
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
