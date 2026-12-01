package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.local.StudyProgressDatabase
import com.example.data.remote.ChapterStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyProgressDatabaseTest {
    @Test fun localStudyActionsAreIndependentAndDurable() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StudyProgressDatabase::class.java).build()
        try {
            val dao = db.progressDao()
            dao.opened("1_A_01", 123L)
            dao.toggleBookmark("1_A_01")
            dao.position("1_A_01", 44)
            dao.toggleMastered("1_A_01")
            val row = requireNotNull(dao.find("1_A_01"))
            assertEquals(ChapterStatus.MASTERED, row.parsedStatus)
            assertEquals(44, row.scrollPercent)
            assertTrue(row.bookmarked)
            assertEquals(123L, row.lastOpenedMs)
            dao.addTime("2026-12-01", 15L)
            assertEquals(15L, dao.findDay("2026-12-01")?.seconds)
            dao.clearAll()
            assertNull(dao.find("1_A_01"))
            assertNull(dao.findDay("2026-12-01"))
        } finally { db.close() }
    }
}
