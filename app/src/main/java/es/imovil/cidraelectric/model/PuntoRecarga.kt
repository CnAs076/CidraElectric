package es.imovil.cidraelectric.model

import com.squareup.moshi.Json

/**
 * Modelos alineados con el JSON de OpenChargeMap (v3) para POI / puntos de recarga.
 * Documentación: https://openchargemap.org/site/develop/api
 *
 * La deserialización usa reflexión ([com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory]).
 */
data class PuntoRecarga(
    @Json(name = "ID") val id: Int,
    @Json(name = "AddressInfo") val addressInfo: AddressInfo?,
    @Json(name = "OperatorInfo") val operatorInfo: OperatorInfo? = null,
    @Json(name = "Connections") val connections: List<Connection>?,
    @Json(name = "StatusType") val statusType: StatusType?,
    @Json(name = "MediaItems") val mediaItems: List<MediaItem>? = null,
    @Json(ignore = true) val isFavorite: Boolean = false,
    /** Miniatura ([MediaItem.itemThumbnailURL]); lista y carga rápida. */
    @Json(ignore = true) val thumbnailUrl: String? = null,
    /** Imagen completa ([MediaItem.itemURL]); detalle en alta resolución. */
    @Json(ignore = true) val fullImageUrl: String? = null,
)

data class MediaItem(
    @Json(name = "ItemURL") val itemURL: String?,
    @Json(name = "ItemThumbnailURL") val itemThumbnailURL: String?,
)

data class AddressInfo(
    @Json(name = "Title") val title: String?,
    @Json(name = "AddressLine1") val addressLine1: String?,
    @Json(name = "Town") val town: String?,
    @Json(name = "Postcode") val postcode: String? = null,
    @Json(name = "StateOrProvince") val stateOrProvince: String? = null,
    @Json(name = "Latitude") val latitude: Double,
    @Json(name = "Longitude") val longitude: Double,
)

data class Connection(
    @Json(name = "ConnectionTypeID") val connectionTypeId: Int?,
    @Json(name = "ConnectionType") val connectionType: ConnectionType? = null,
    @Json(name = "LevelID") val levelId: Int?,
    @Json(name = "PowerKW") val powerKw: Double?,
)

data class ConnectionType(
    @Json(name = "Title") val title: String? = null,
)

data class StatusType(
    @Json(name = "ID") val id: Int? = null,
    @Json(name = "IsOperational") val isOperational: Boolean?,
    @Json(name = "Title") val title: String?,
)

data class OperatorInfo(
    @Json(name = "Title") val title: String?,
)
