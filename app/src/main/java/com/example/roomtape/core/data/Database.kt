package com.example.roomtape.core.data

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

@Entity(tableName = "rt_projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val unitPrefsJson: String?,
    val defaultWallThicknessM: Double
)

@Entity(tableName = "rt_levels")
data class LevelEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val sortOrder: Int,
    val schemaVersion: Int,
    val levelJson: String,
    val updatedAt: Long
)

@Entity(tableName = "rt_quick_saves")
data class QuickSaveEntity(
    @PrimaryKey val id: String,
    val projectId: String?,
    val createdAt: Long,
    val payloadJson: String
)

@Entity(tableName = "rt_accuracy_trials")
data class AccuracyTrialEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val payloadJson: String
)

@Entity(tableName = "rt_capture_drafts")
data class CaptureDraftEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val levelId: String,
    val updatedAt: Long,
    val payloadJson: String
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM rt_projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM rt_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("DELETE FROM rt_projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface LevelDao {
    @Query("SELECT * FROM rt_levels WHERE projectId = :projectId ORDER BY sortOrder ASC")
    fun observeForProject(projectId: String): Flow<List<LevelEntity>>

    @Query("SELECT * FROM rt_levels WHERE projectId = :projectId ORDER BY sortOrder ASC")
    suspend fun getForProject(projectId: String): List<LevelEntity>

    @Query("SELECT * FROM rt_levels WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LevelEntity?

    @Query("SELECT * FROM rt_levels")
    suspend fun getAll(): List<LevelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(level: LevelEntity)

    @Query("DELETE FROM rt_levels WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM rt_levels WHERE projectId = :projectId")
    suspend fun deleteForProject(projectId: String)
}

@Dao
interface QuickSaveDao {
    @Query("SELECT * FROM rt_quick_saves ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<QuickSaveEntity>>

    @Query("SELECT * FROM rt_quick_saves WHERE projectId = :projectId ORDER BY createdAt DESC")
    suspend fun getForProject(projectId: String): List<QuickSaveEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: QuickSaveEntity)

    @Query("DELETE FROM rt_quick_saves WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AccuracyTrialDao {
    @Query("SELECT * FROM rt_accuracy_trials ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<AccuracyTrialEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AccuracyTrialEntity)

    @Query("DELETE FROM rt_accuracy_trials")
    suspend fun clearAll()
}

@Dao
interface CaptureDraftDao {
    @Query("SELECT * FROM rt_capture_drafts ORDER BY updatedAt DESC LIMIT 1")
    fun observeLatest(): Flow<CaptureDraftEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CaptureDraftEntity)

    @Query("DELETE FROM rt_capture_drafts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [
        ProjectEntity::class,
        LevelEntity::class,
        QuickSaveEntity::class,
        AccuracyTrialEntity::class,
        CaptureDraftEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RoomTapeDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun levelDao(): LevelDao
    abstract fun quickSaveDao(): QuickSaveDao
    abstract fun accuracyTrialDao(): AccuracyTrialDao
    abstract fun captureDraftDao(): CaptureDraftDao

    companion object {
        @Volatile
        private var instance: RoomTapeDatabase? = null

        fun getInstance(context: Context): RoomTapeDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    RoomTapeDatabase::class.java,
                    "roomtape_v1.db"
                ).build().also { instance = it }
            }
    }
}
