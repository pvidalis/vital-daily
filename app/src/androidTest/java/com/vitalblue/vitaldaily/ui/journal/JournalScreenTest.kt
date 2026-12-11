package com.vitalblue.vitaldaily.ui.journal

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vitalblue.vitaldaily.ui.theme.VitalDailyTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

class JournalTestActivity : ComponentActivity()

@RunWith(AndroidJUnit4::class)
class JournalScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<JournalTestActivity>()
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
    fun createPreparationRecordWithoutAmountAndSeeItInHistory() {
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

        compose.onNodeWithText("Ιστορικό").performClick()
        waitForText("Δοκιμαστικό Α")
        compose.onNodeWithText("Διόρθωση").assertExists()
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

        compose.onNodeWithText("Ιστορικό").performClick()
        waitForText("Δεν υπάρχουν καταγραφές.")
        state.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Δεν υπάρχουν καταγραφές.").assertExists()
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

    private fun waitForText(label: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
