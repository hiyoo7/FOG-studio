package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface FogJobDao {
    @Query("SELECT * FROM fog_jobs ORDER BY createdAtMs DESC")
    fun observeAllJobs(): Flow<List<FogJobEntity>>

    @Query("SELECT * FROM fog_jobs WHERE id = :id LIMIT 1")
    suspend fun getJobById(id: String): FogJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: FogJobEntity)

    @Query("DELETE FROM fog_jobs WHERE id = :id")
    suspend fun deleteJobById(id: String)

    @Query("DELETE FROM fog_jobs WHERE stage IN ('READY', 'ERROR')")
    suspend fun clearCompletedJobs()
}

@Database(entities = [FogJobEntity::class], version = 1, exportSchema = false)
abstract class FogDatabase : RoomDatabase() {
    abstract fun fogJobDao(): FogJobDao

    companion object {
        @Volatile
        private var INSTANCE: FogDatabase? = null

        fun getInstance(context: Context): FogDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FogDatabase::class.java,
                    "fog_studio.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
