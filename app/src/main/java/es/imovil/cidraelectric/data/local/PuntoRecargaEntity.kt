package es.imovil.cidraelectric.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entidad persistida en Room. Guardamos los campos por los que se realizan búsquedas
 * (title, addressLine1, town) para que la búsqueda funcione también sin red.
 */
@Entity(tableName = "puntos_recarga")
data class PuntoRecargaEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val addressLine1: String? = null,
    val town: String? = null,
    val latitude: Double,
    val longitude: Double,
    val isFavorite: Boolean = false,
    val thumbnailUrl: String? = null,
    val fullImageUrl: String? = null,
)
