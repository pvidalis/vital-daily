package com.vitalblue.vitaldaily.ui.journal

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalDatabaseTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: JournalDatabase
    private val example = Preparation(
        name = "Δοκιμαστικό σκεύασμα",
        form = "σκόνη",
        composition = "",
        usualAmount = "3",
        usualUnit = "g",
    )

    @Before
    fun openDatabase() {
        db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
    }

    @After
    fun closeDatabase() = db.close()

    @Test
    fun latestIntakeFollowsActualTimeAfterBackdateEditAndDelete() = runBlocking {
        withTimeout(10_000L) {
            val dao = db.journal()
            val id = dao.insertPreparation(example)
            dao.recordIntake(id, 200, "3", "g")
            dao.recordIntake(id, 100, "", "")
            assertEquals(LatestIntake(id, 200, 2), dao.observeLatest().first().single())

            val mostRecent = dao.observeHistory(id, 20).first().first()
            dao.updateIntake(mostRecent.id, 50, "2", "g")
            assertEquals(LatestIntake(id, 100, 2), dao.observeLatest().first().single())
            assertEquals(listOf(100L, 50L), dao.observeHistory(id, 20).first().map { it.takenAt })

            val withoutAmount = dao.observeHistory(id, 20).first().first()
            assertTrue(withoutAmount.amount.isEmpty() && withoutAmount.unit.isEmpty())
            dao.deleteIntake(withoutAmount.id)
            assertEquals(LatestIntake(id, 50, 1), dao.observeLatest().first().single())
            assertEquals("2", dao.observeHistory(id, 20).first().single().amount)
            dao.deleteIntake(mostRecent.id)
            assertNull(dao.observeLatest().first().singleOrNull())
        }
    }

    @Test
    fun editingAndArchivingPreparationKeepsHistory() = runBlocking {
        withTimeout(10_000L) {
            val dao = db.journal()
            val id = dao.insertPreparation(example)
            dao.recordIntake(id, 100, "3", "g")
            dao.updatePreparation(example.copy(id = id, usualAmount = "4"))
            assertEquals("4", dao.observePreparations().first().single().usualAmount)
            assertEquals("3", dao.observeHistory(id, 20).first().single().amount)

            dao.setArchived(id, true)
            assertTrue(dao.observePreparations().first().single().archived)
            dao.recordIntake(id, 200, "4", "g")
            assertEquals(listOf(100L), dao.observeHistory(id, 20).first().map { it.takenAt })

            dao.setArchived(id, false)
            assertFalse(dao.observePreparations().first().single().archived)
            dao.recordIntake(id, 300, "4", "g")
            assertEquals(listOf("4", "3"), dao.observeHistory(id, 20).first().map { it.amount })
        }
    }

    @Test
    fun previewsAndPagesStaySeparateForDuplicateNamesAndArchivedIntakes() = runBlocking {
        withTimeout(10_000L) {
            val dao = db.journal()
            val id = dao.insertPreparation(example)
            val archived = dao.insertPreparation(example)
            repeat(25) { dao.recordIntake(id, 100 + it.toLong(), it.toString(), "g") }
            dao.recordIntake(id, 124, "25", "g")
            dao.recordIntake(archived, 123, "99", "g")
            dao.setArchived(archived, true)

            assertEquals(listOf("25", "24", "23", "22"), dao.observeHistory(id, 4).first().map { it.amount })
            assertEquals(20, dao.observeHistory(id, 20).first().size)
            assertEquals((5 downTo 0).map { it.toString() }, dao.observeHistory(id, 20, 20).first().map { it.amount })
            assertEquals(listOf("23", "22"), dao.observeDay(122, 124).first().map { it.amount })
            assertEquals(LatestIntake(id, 124, 26), dao.observeLatest().first().single())
            assertEquals("99", dao.observeHistory(archived, 20).first().single().amount)
        }
    }

    @Test
    fun savedJournalSurvivesClosingAndReopeningRoom() = runBlocking {
        withTimeout(10_000L) {
            val name = "test-journal-${UUID.randomUUID()}.db"
            try {
                withFileDatabase(name) { database ->
                    val id = database.journal().insertPreparation(example)
                    database.journal().recordIntake(id, 123, "3", "g")
                }
                withFileDatabase(name) { database ->
                    val preparation = database.journal().observePreparations().first().single()
                    assertEquals(example.name, preparation.name)
                    val entry = database.journal().observeHistory(preparation.id, 20).first().single()
                    assertEquals(123L, entry.takenAt)
                    assertEquals("3", entry.amount)
                    assertEquals("g", entry.unit)
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
        Unit
    }
    private suspend fun withFileDatabase(
        name: String,
        action: suspend (JournalDatabase) -> Unit,
    ) {
        val database = openJournalDatabase(context, name)
        try {
            action(database)
        } finally {
            database.close()
        }
    }

}
