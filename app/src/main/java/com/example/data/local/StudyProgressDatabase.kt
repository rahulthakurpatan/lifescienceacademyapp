package com.example.data.local

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import com.example.data.remote.ChapterStatus

@Entity(tableName = "study_progress")
data class StudyProgress(
    @PrimaryKey val chapterId: String,
    val status: String = ChapterStatus.NOT_STARTED.name,
    val scrollPercent: Int = 0,
    val bookmarked: Boolean = false,
    val lastOpenedMs: Long = 0
) {
    val parsedStatus: ChapterStatus get() = ChapterStatus.fromWire(status)
}

@Entity(tableName = "study_days")
data class StudyDay(@PrimaryKey val day: String, val seconds: Long = 0)

@Dao
abstract class StudyProgressDao {
    @Query("SELECT * FROM study_progress")
    abstract fun observeProgress(): Flow<List<StudyProgress>>
    @Query("SELECT * FROM study_days")
    abstract fun observeDays(): Flow<List<StudyDay>>
    @Query("SELECT * FROM study_progress WHERE chapterId = :id")
    abstract suspend fun find(id: String): StudyProgress?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun save(row: StudyProgress)
    @Query("SELECT * FROM study_days WHERE day = :day")
    abstract suspend fun findDay(day: String): StudyDay?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveDay(row: StudyDay)
    @Query("DELETE FROM study_progress")
    abstract suspend fun clearProgress()
    @Query("DELETE FROM study_days")
    abstract suspend fun clearDays()

    @Transaction
    open suspend fun opened(id: String, now: Long) {
        val old = find(id) ?: StudyProgress(id)
        save(old.copy(status = if (old.parsedStatus == ChapterStatus.NOT_STARTED)
            ChapterStatus.IN_PROGRESS.name else old.status, lastOpenedMs = now))
    }
    @Transaction
    open suspend fun toggleMastered(id: String) {
        val old = find(id) ?: StudyProgress(id)
        save(old.copy(status = if (old.parsedStatus == ChapterStatus.MASTERED)
            ChapterStatus.IN_PROGRESS.name else ChapterStatus.MASTERED.name))
    }
    @Transaction
    open suspend fun toggleBookmark(id: String) {
        val old = find(id) ?: StudyProgress(id)
        save(old.copy(bookmarked = !old.bookmarked))
    }
    @Transaction
    open suspend fun position(id: String, percent: Int) {
        val old = find(id) ?: StudyProgress(id)
        save(old.copy(scrollPercent = percent.coerceIn(0, 100)))
    }
    @Transaction
    open suspend fun addTime(day: String, seconds: Long) {
        val old = findDay(day) ?: StudyDay(day)
        saveDay(old.copy(seconds = old.seconds + seconds.coerceIn(0, 30)))
    }
    @Transaction
    open suspend fun clearAll() { clearProgress(); clearDays() }
}

@Database(entities = [StudyProgress::class, StudyDay::class], version = 1, exportSchema = false)
abstract class StudyProgressDatabase : RoomDatabase() {
    abstract fun progressDao(): StudyProgressDao
    companion object {
        @Volatile private var instance: StudyProgressDatabase? = null
        fun get(context: Context): StudyProgressDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                StudyProgressDatabase::class.java, "lsa_device_learning.db").build().also { instance = it }
        }
    }
}
