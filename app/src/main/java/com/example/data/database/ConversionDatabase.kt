package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversion_jobs")
data class ConversionJob(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val videoUrl: String,
    val title: String,
    val duration: String,
    val thumbnailUrl: String,
    val localVideoPath: String?,
    val timestamp: Long = System.currentTimeMillis(),
    val speedFactor: Float,
    val mirror: Boolean,
    val filterName: String
)

@Dao
interface ConversionDao {
    @Query("SELECT * FROM conversion_jobs ORDER BY timestamp DESC")
    fun getAllJobs(): Flow<List<ConversionJob>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJob(job: ConversionJob): Long

    @Delete
    suspend fun deleteJob(job: ConversionJob)

    @Query("DELETE FROM conversion_jobs WHERE id = :id")
    suspend fun deleteJobById(id: Int)

    @Query("DELETE FROM conversion_jobs")
    suspend fun clearAll()
}

@Database(entities = [ConversionJob::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun conversionDao(): ConversionDao
}
