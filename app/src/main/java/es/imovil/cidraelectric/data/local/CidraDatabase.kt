package es.imovil.cidraelectric.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Base de datos local de la app.
 *
 * Versión 6: se elimina la columna `isFavorite` de [PuntoRecargaEntity]
 * (los favoritos pasan a vivir en `PreferenciasUsuario`/DataStore para
 * sobrevivir a futuras migraciones destructivas).
 *
 * Estrategia de migración: como esta base de datos es **caché de la API**
 * (los puntos se recuperan en cada arranque), usamos
 * `fallbackToDestructiveMigration`. Al haber movido los favoritos fuera de
 * Room, esta caída es **segura**: el usuario no pierde ningún dato propio.
 * Aun así dejamos `exportSchema = true` y la carpeta `app/schemas/` para
 * que Room valide el esquema en compilación y podamos detectar cambios
 * involuntarios. Esto sigue la recomendación de la práctica de persistencia.
 */
@Database(
    entities = [PuntoRecargaEntity::class],
    version = 6,
    exportSchema = true,
)
abstract class CidraDatabase : RoomDatabase() {

    abstract fun puntosDao(): PuntosDao

    companion object {
        /**
         * Construye la instancia de la base de datos.
         *
         * La unicidad de la instancia (patrón "singleton" de la práctica) se
         * garantiza desde `CidraElectricApp.onCreate`, que se ejecuta una
         * sola vez por proceso y guarda la referencia en una propiedad del
         * `Application`. Por eso no envolvemos aquí en `synchronized`: la
         * construcción jamás se invoca dos veces.
         */
        fun build(context: Context): CidraDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CidraDatabase::class.java,
                "cidra.db",
            ).fallbackToDestructiveMigration()
                .build()
    }
}
