package es.imovil.cidraelectric.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "puntos_recarga")
data class PuntoRecargaEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val latitude: Double,
    val longitude: Double,
    val isFavorite: Boolean = false,
    val thumbnailUrl: String? = null,
    val fullImageUrl: String? = null,
)
