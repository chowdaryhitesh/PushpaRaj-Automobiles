package com.example.data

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
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Entity(tableName = "workshop_snapshots")
data class WorkshopSnapshotEntity(
    @PrimaryKey val id: Int = 1,
    val payloadJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface WorkshopSnapshotDao {
    @Query("SELECT * FROM workshop_snapshots WHERE id = 1")
    fun observeSnapshot(): Flow<WorkshopSnapshotEntity?>

    @Query("SELECT * FROM workshop_snapshots WHERE id = 1")
    suspend fun getSnapshot(): WorkshopSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSnapshot(entity: WorkshopSnapshotEntity)
}

@Database(
    entities = [WorkshopSnapshotEntity::class],
    version = 2,
    exportSchema = false
)
abstract class WorkshopDatabase : RoomDatabase() {
    abstract fun snapshotDao(): WorkshopSnapshotDao

    companion object {
        @Volatile
        private var INSTANCE: WorkshopDatabase? = null

        fun getInstance(context: Context): WorkshopDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WorkshopDatabase::class.java,
                    "autocare_workshop.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class WorkshopRepository(
    private val dao: WorkshopSnapshotDao
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(WorkshopState::class.java)

    val stateFlow: Flow<WorkshopState?> = dao.observeSnapshot().map { entity ->
        entity?.let { decode(it.payloadJson) }
    }

    suspend fun loadOrSeed(): WorkshopState = withContext(Dispatchers.IO) {
        val existing = dao.getSnapshot()
        val parsed = existing?.let { decode(it.payloadJson) }
        if (parsed != null) {
            if (parsed.settings.workshopName == "Apex AutoCare Workshop") {
                val upgraded = parsed.copy(settings = parsed.settings.copy(workshopName = "PushpaRaj Automobiles"))
                save(upgraded)
                upgraded
            } else {
                parsed
            }
        } else {
            val seed = WorkshopSeedData.createInitialState()
            save(seed)
            seed
        }
    }

    suspend fun save(state: WorkshopState) = withContext(Dispatchers.IO) {
        val json = adapter.toJson(state)
        dao.saveSnapshot(WorkshopSnapshotEntity(id = 1, payloadJson = json, updatedAt = System.currentTimeMillis()))
    }

    suspend fun resetToDemoData(): WorkshopState = withContext(Dispatchers.IO) {
        val seed = WorkshopSeedData.createInitialState()
        save(seed)
        seed
    }

    private fun decode(json: String): WorkshopState? {
        return try {
            adapter.fromJson(json)
        } catch (_: Exception) {
            null
        }
    }
}
