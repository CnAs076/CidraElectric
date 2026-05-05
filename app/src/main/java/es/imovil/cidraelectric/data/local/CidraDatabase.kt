package es.imovil.cidraelectric.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PuntoRecargaEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class CidraDatabase : RoomDatabase() {

    abstract fun puntosDao(): PuntosDao

    companion object {
        fun build(context: Context): CidraDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CidraDatabase::class.java,
                "cidra.db",
            ).fallbackToDestructiveMigration()
                .build()
    }
}
