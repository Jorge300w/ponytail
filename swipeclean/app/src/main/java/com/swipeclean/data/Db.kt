package com.swipeclean.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** Archivo que el usuario decidió conservar: no vuelve a salir hasta reiniciar. */
@Entity(tableName = "kept")
data class KeptEntity(@PrimaryKey val id: Long)

/** Archivo marcado para la papelera, aún sin confirmar por el sistema. */
@Entity(tableName = "pending")
data class PendingEntity(
    @PrimaryKey val id: Long,
    val isVideo: Boolean,
    val size: Long,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val uri get() = contentUri(id, isVideo)
}

@Dao
interface SwipeDao {
    @Query("SELECT id FROM kept")
    suspend fun keptIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun keep(item: KeptEntity)

    @Query("DELETE FROM kept WHERE id = :id")
    suspend fun unkeep(id: Long)

    @Query("DELETE FROM kept")
    suspend fun clearKept()

    @Query("SELECT * FROM pending ORDER BY addedAt")
    fun pendingFlow(): Flow<List<PendingEntity>>

    @Query("SELECT * FROM pending ORDER BY addedAt")
    suspend fun pending(): List<PendingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addPending(item: PendingEntity)

    @Query("DELETE FROM pending WHERE id IN (:ids)")
    suspend fun removePending(ids: List<Long>)
}

@Database(entities = [KeptEntity::class, PendingEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SwipeDao

    companion object {
        fun create(context: Context) =
            Room.databaseBuilder(context, AppDatabase::class.java, "swipeclean.db").build()
    }
}
