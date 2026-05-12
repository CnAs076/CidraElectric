package es.imovil.cidraelectric.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entidad persistida en Room.
 *
 * Guardamos los campos por los que se realizan búsquedas (title, addressLine1,
 * town) para que la búsqueda funcione también sin red, y las URLs de imagen
 * que la UI pinta sin red.
 *
 * **No** guardamos aquí el flag `isFavorite`: los favoritos son una preferencia
 * del usuario que vive en `PreferenciasUsuario` (DataStore), de modo que un
 * cambio de esquema en esta entidad no implica perder la selección del usuario.
 * El repositorio cruza el conjunto de IDs favoritos con la caché en runtime.
 */
@Entity(tableName = "puntos_recarga")
data class PuntoRecargaEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val addressLine1: String? = null,
    val town: String? = null,
    val latitude: Double,
    val longitude: Double,
    val thumbnailUrl: String? = null,
    val fullImageUrl: String? = null,
)
