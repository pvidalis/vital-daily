package com.vitalblue.vitaldaily.ui.journal

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vitalblue.vitaldaily.ui.theme.VitalDailyTheme
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: JournalDatabase

    @Before
    fun openDatabase() {
        db = Room.inMemoryDatabaseBuilder(compose.activity.applicationContext, JournalDatabase::class.java).build()
    }

    @After
    fun closeDatabase() {
        compose.runOnIdle { compose.activity.finish() }
        compose.waitForIdle()
        db.close()
    }

    @Test
    fun createPreparationRecordWithoutAmountAndOpenItsIntakes() {
        compose.setContent {
            VitalDailyTheme(dynamicColor = false) { JournalScreen(db.journal(), null) {} }
        }

        compose.onNodeWithText("Σκευάσματα").performClick()
        compose.onNodeWithText("Νέο σκεύασμα").performClick()
        compose.onNodeWithText("Αποθήκευση").assertIsNotEnabled()
        field("Όνομα").performTextInput("Δοκιμαστικό Α")
        compose.onNodeWithText("Αποθήκευση").assertIsEnabled().performClick()
        waitForText("Δοκιμαστικό Α")

        compose.onNodeWithText("Σήμερα").performClick()
        waitForText("Δεν έχει καταγραφεί")
        compose.onNodeWithText("Το πήρα").performClick()
        compose.onNodeWithText("Καταγραφή").assertIsEnabled().performClick()

        compose.onNodeWithText("Λήψεις").performClick()
        waitForText("Όλες οι λήψεις (1)")
        compose.onNodeWithText("Δοκιμαστικό Α").performClick()
        waitForText("Διόρθωση")
    }

    @Test
    fun usualAmountPrefillsAndSelectedTabSurvivesSavedStateRestore() {
        runBlocking {
            db.journal().insertPreparation(
                Preparation(
                    name = "Δοκιμαστικό Β", form = "σκόνη", composition = "",
                    usualAmount = "3", usualUnit = "g",
                ),
            )
        }
        val state = StateRestorationTester(compose)
        state.setContent {
            VitalDailyTheme(dynamicColor = false) { JournalScreen(db.journal(), null) {} }
        }

        waitForText("Το πήρα")
        compose.onNodeWithText("Το πήρα").performClick()
        field("Ποσότητα").assert(hasText("3"))
        field("Μονάδα").assert(hasText("g"))
        compose.onNodeWithText("Ακύρωση").performClick()

        compose.onNodeWithText("Λήψεις").performClick()
        waitForText("Δεν υπάρχουν καταγραφές.")
        state.emulateSavedInstanceStateRestore()
        waitForText("Δεν υπάρχουν καταγραφές.")
    }

    @Test
    fun archivedIntakesOpenOnlyFromPreparations() {
        val today = LocalDate.now()
        val time = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runBlocking {
            val dao = db.journal()
            val id = dao.insertPreparation(Preparation(0, "Αρχείο", "", "", "", ""))
            dao.recordIntake(id, time, "7", "g")
            dao.setArchived(id, true)
            val active = dao.insertPreparation(Preparation(0, "Ενεργό", "", "", "", ""))
            dao.recordIntake(active, time, "3", "g")
        }
        compose.setContent {
            VitalDailyTheme(dynamicColor = false) { JournalScreen(db.journal(), null) {} }
        }
        waitForText(time.displayDate(ZoneId.systemDefault()) + " · 3 g")
        compose.onNodeWithText(today.heading()).assertExists()
        compose.onNodeWithText("Αρχείο").assertDoesNotExist()
        compose.onNodeWithText("Λήψεις").performClick()
        waitForText("Όλες οι λήψεις (1)")
        compose.onNodeWithText("Αρχείο").assertDoesNotExist()
        compose.onNodeWithText("Σκευάσματα").performClick()
        compose.onNodeWithText("Αρχειοθετημένο").assertExists()
        compose.onNode(hasText("Λήψεις") and hasAnyAncestor(hasScrollAction())).performClick()
        waitForText("Διόρθωση")
        compose.onNodeWithText(time.displayDate(ZoneId.systemDefault(), true) + " · 7 g").assertExists()
        compose.onNodeWithText("Πίσω").performClick()
        waitForText("Αρχειοθετημένο")
    }

    @Test
    fun onlyFourShownUntilOpeningDetailsAndScrollingForOlderRows() {
        val zone = ZoneId.systemDefault()
        runBlocking {
            val dao = db.journal()
            val id = dao.insertPreparation(Preparation(0, "Πολλές", "", "", "", ""))
            repeat(23) { dao.recordIntake(id, it.toLong(), it.toString(), "g") }
        }
        compose.setContent {
            VitalDailyTheme(dynamicColor = false) { JournalScreen(db.journal(), null) {} }
        }
        compose.onNodeWithText("Λήψεις").performClick()
        waitForText("Όλες οι λήψεις (23)")
        waitForText(19L.displayDate(zone) + " · 19 g")
        compose.onNodeWithText(18L.displayDate(zone) + " · 18 g").assertDoesNotExist()
        compose.onNodeWithText("Πολλές").performClick()
        waitForText(22L.displayDate(zone, true) + " · 22 g")
        val list = compose.onNode(hasScrollAction())
        list.performScrollToIndex(19)
        waitForText(2L.displayDate(zone, true) + " · 2 g")
        list.performScrollToIndex(22)
        waitForText(0L.displayDate(zone, true) + " · 0 g")
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

    private fun waitForText(label: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
