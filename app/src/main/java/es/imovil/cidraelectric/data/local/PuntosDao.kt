package es.imovil.cidraelectric.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface PuntosDao {

    @Query("DELETE FROM puntos_recarga")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<PuntoRecargaEntity>)

    @Transaction
    suspend fun replaceAll(entities: List<PuntoRecargaEntity>) {
        deleteAll()
        insertAll(entities)
    }

    @Query("SELECT COUNT(*) FROM puntos_recarga")
    suspend fun count(): Int

    @Query("SELECT id FROM puntos_recarga WHERE isFavorite = 1")
    suspend fun getFavoriteIds(): List<Int>

    @Query("SELECT * FROM puntos_recarga ORDER BY isFavorite DESC, title ASC")
    suspend fun getPuntos(): List<PuntoRecargaEntity>

    @Query("UPDATE puntos_recarga SET isFavorite = :isFav WHERE id = :puntoId")
    suspend fun updateFavorite(puntoId: Int, isFav: Boolean)
}
