package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SyllabusDao {
    @Query("SELECT * FROM units ORDER BY unitId ASC")
    fun observeUnits(): Flow<List<UnitEntity>>

    @Query("SELECT * FROM subunits ORDER BY unitId ASC, orderIndex ASC")
    fun observeSubunits(): Flow<List<SubunitEntity>>

    @Query("SELECT * FROM chapters ORDER BY unitId ASC, orderIndex ASC")
    fun observeAllChapters(): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE chapterId = :chapterId LIMIT 1")
    fun observeChapterById(chapterId: String): Flow<ChapterEntity?>

    @Query("SELECT * FROM chapters WHERE chapterId = :chapterId LIMIT 1")
    suspend fun getChapterById(chapterId: String): ChapterEntity?

    @Query("SELECT * FROM chapters ORDER BY unitId ASC, orderIndex ASC")
    suspend fun getAllChaptersSnapshot(): List<ChapterEntity>

    @Query(
        """
        SELECT * FROM chapters
        WHERE title LIKE '%' || :query || '%'
           OR summary LIKE '%' || :query || '%'
           OR subunitTitle LIKE '%' || :query || '%'
           OR unitCode LIKE '%' || :query || '%'
           OR subunitCode LIKE '%' || :query || '%'
           OR searchablePlainText LIKE '%' || :query || '%'
        ORDER BY unitId ASC, orderIndex ASC
        """
    )
    fun searchChapters(query: String): Flow<List<ChapterEntity>>

    @Query("DELETE FROM units")
    suspend fun clearCatalog()

    @Transaction
    suspend fun replaceCatalog(units: List<UnitEntity>, subunits: List<SubunitEntity>, chapters: List<ChapterEntity>) {
        clearCatalog()
        insertUnits(units)
        insertSubunits(subunits)
        insertChapters(chapters)
    }

    @Query("SELECT COUNT(*) FROM units")
    suspend fun getUnitCount(): Int

    @Query("SELECT COUNT(*) FROM subunits")
    suspend fun getSubunitCount(): Int
    @Query("SELECT COUNT(*) FROM chapters")
    suspend fun getChapterCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUnits(units: List<UnitEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubunits(subunits: List<SubunitEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapters(chapters: List<ChapterEntity>)

    @Query(
        """
        UPDATE chapters
        SET htmlContent = :htmlContent,
            searchablePlainText = :plainText,
            syncedFromRemote = :syncedFromRemote,
            lastUpdatedEpochMs = :updatedAt
        WHERE chapterId = :chapterId
        """
    )
    suspend fun updateChapterContent(
        chapterId: String,
        htmlContent: String,
        plainText: String,
        syncedFromRemote: Boolean,
        updatedAt: Long
    )
}
