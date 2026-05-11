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

    /**
     * Búsqueda libre. Devuelve los IDs cuya `title`, `addressLine1` o `town`
     * contienen el patrón (p. ej. "%aviles%"). Es voluntariamente amplia: el
     * usuario que quiere afinar por municipio dispone del filtro independiente
     * de Ciudad en la UI, así que aquí prima encontrar coincidencias.
     */
    @Query(
        """
        SELECT id FROM puntos_recarga
        WHERE title LIKE :pattern COLLATE NOCASE
           OR addressLine1 LIKE :pattern COLLATE NOCASE
           OR town LIKE :pattern COLLATE NOCASE
        """,
    )
    suspend fun buscarIdsLibre(pattern: String): List<Int>

    @Query("UPDATE puntos_recarga SET isFavorite = :isFav WHERE id = :puntoId")
    suspend fun updateFavorite(puntoId: Int, isFav: Boolean)
}
