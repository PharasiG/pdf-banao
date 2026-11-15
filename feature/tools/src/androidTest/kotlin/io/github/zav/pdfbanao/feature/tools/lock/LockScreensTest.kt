package io.github.zav.pdfbanao.feature.tools.lock

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Lock with password and Remove password screens (PRD F15). */
@RunWith(AndroidJUnit4::class)
class LockScreensTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val lockEvents = mutableListOf<LockEvent>()
    private val unlockEvents = mutableListOf<UnlockEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // Not a real PDF, so the first page shows the PDF icon.
    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Bills.pdf",
        sizeBytes = 420_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-11-15T10:30:00Z"),
        isLocked = false,
    )
    private val statement = bills.copy(
        id = 2,
        name = "Statement.pdf",
        pageCount = 0,
        isLocked = true,
    )

    private fun showLock(
        state: LockUiState,
        job: ToolJobState = ToolJobState(),
    ) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                LockScreen(
                    state = state,
                    job = job,
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { lockEvents += it },
                )
            }
        }
    }

    private fun showUnlock(
        state: UnlockUiState,
        job: ToolJobState = ToolJobState(),
    ) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                UnlockScreen(
                    state = state,
                    job = job,
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { unlockEvents += it },
                )
            }
        }
    }

    private fun bigButton(label: Int) =
        composeTestRule.onNode(hasText(text(label)) and hasClickAction())

    /** Scrolls the page to [label] (small screens, big fonts) and gives its node. */
    private fun scrolledTo(label: String) = composeTestRule.run {
        onNode(hasScrollAction()).performScrollToNode(hasText(label))
        onNodeWithText(label)
    }

    /** What the box shows: the letters, or dots while they are hidden. */
    private fun shows(text: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text))

    private fun box(label: Int) =
        composeTestRule.onNode(hasText(text(label)) and hasSetTextAction())

    // Lock with password

    @Test
    fun lockShowsThePdfTheTwoBoxesAndTheWarning() {
        showLock(LockUiState(document = bills))

        composeTestRule.onNodeWithText("Bills.pdf").assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.lock_hint)).assertIsDisplayed()
        box(R.string.lock_new_password).assertIsDisplayed()
        box(R.string.lock_password_again).assertIsDisplayed()
        scrolledTo(text(R.string.lock_warning)).assertIsDisplayed()
        scrolledTo(text(R.string.lock_warning_tip)).assertIsDisplayed()
        bigButton(R.string.tool_lock).assertIsNotEnabled()
    }

    @Test
    fun typingInTheBoxesIsPassedOn() {
        // Like the ViewModel: the screen shows what was typed.
        var state by mutableStateOf(LockUiState(document = bills))
        composeTestRule.setContent {
            PdfBanaoTheme {
                LockScreen(
                    state = state,
                    job = ToolJobState(),
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { event ->
                        lockEvents += event
                        state = when (event) {
                            is LockEvent.PasswordChange -> state.copy(password = event.text)

                            is LockEvent.PasswordAgainChange -> state.copy(
                                passwordAgain = event.text,
                            )

                            else -> state
                        }
                    },
                )
            }
        }

        box(R.string.lock_new_password).performTextInput("test123")
        box(R.string.lock_password_again).performTextInput("test12")

        assertEquals("test123", state.password)
        assertEquals("test12", state.passwordAgain)
        bigButton(R.string.tool_lock).assertIsEnabled()
    }

    @Test
    fun theKeyboardsNextKeyGoesToTheSecondBox() {
        showLock(LockUiState(document = bills, password = "test123"))

        box(R.string.lock_new_password).performClick().performImeAction()

        box(R.string.lock_password_again).assertIsFocused()
    }

    @Test
    fun withBothPasswordsTheBigButtonLocks() {
        showLock(LockUiState(document = bills, password = "test123", passwordAgain = "test123"))

        bigButton(R.string.tool_lock).assertIsEnabled().performClick()

        assertEquals(listOf(LockEvent.StartClick), lockEvents)
    }

    @Test
    fun thePasswordIsHiddenUntilShowIsTapped() {
        showLock(LockUiState(document = bills, password = "test123", passwordAgain = ""))

        box(R.string.lock_new_password).assert(shows("•••••••"))
        composeTestRule.onAllNodesWithText(text(R.string.password_show)).onFirst().performClick()

        box(R.string.lock_new_password).assert(shows("test123"))
        composeTestRule.onAllNodesWithText(text(R.string.password_hide)).assertCountEquals(1)
    }

    @Test
    fun differentPasswordsSaySoUnderTheSecondBox() {
        showLock(
            LockUiState(
                document = bills,
                password = "test123",
                passwordAgain = "test12",
                showPasswordsDiffer = true,
            ),
        )

        scrolledTo(text(R.string.lock_passwords_differ)).assertIsDisplayed()
    }

    @Test
    fun aPasswordAPdfCanNotHaveSaysSoUnderTheFirstBox() {
        showLock(
            LockUiState(document = bills, password = "a", passwordAgain = "a"),
            job = ToolJobState(fieldError = AppError.PasswordNotUsable),
        )

        scrolledTo(text(R.string.error_password_not_usable)).assertIsDisplayed()
    }

    @Test
    fun whileItWorksTheProgressScreenShows() {
        showLock(LockUiState(document = bills), job = ToolJobState(isWorking = true))

        composeTestRule.onNodeWithText(text(R.string.lock_working)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.cancel)).performClick()

        assertTrue(lockEvents.single() is LockEvent.Job)
    }

    // Remove password

    @Test
    fun unlockShowsTheLockedPdfAndWaitsForItsPassword() {
        showUnlock(UnlockUiState(document = statement))

        composeTestRule.onNodeWithText("Statement.pdf").assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.unlock_hint)).assertIsDisplayed()
        bigButton(R.string.tool_unlock).assertIsNotEnabled()
        box(R.string.password).performTextInput("test123")

        assertEquals(listOf(UnlockEvent.PasswordChange("test123")), unlockEvents)
    }

    @Test
    fun withAPasswordTheBigButtonRemovesIt() {
        showUnlock(UnlockUiState(document = statement, password = "test123"))

        bigButton(R.string.tool_unlock).assertIsEnabled().performClick()

        assertEquals(listOf(UnlockEvent.StartClick), unlockEvents)
    }

    @Test
    fun aWrongPasswordSaysSoUnderTheBox() {
        showUnlock(
            UnlockUiState(document = statement, password = "test12"),
            job = ToolJobState(fieldError = AppError.WrongPassword),
        )

        composeTestRule.onNodeWithText(text(R.string.error_wrong_password)).assertIsDisplayed()
        bigButton(R.string.tool_unlock).assertIsEnabled()
    }

    @Test
    fun theKeyboardsDoneKeyStartsWhenAPasswordIsTyped() {
        var password by mutableStateOf("")
        composeTestRule.setContent {
            PdfBanaoTheme {
                UnlockScreen(
                    state = UnlockUiState(document = statement, password = password),
                    job = ToolJobState(),
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { event ->
                        unlockEvents += event
                        if (event is UnlockEvent.PasswordChange) password = event.text
                    },
                )
            }
        }

        box(R.string.password).performTextInput("test123")
        box(R.string.password).performImeAction()

        assertEquals(UnlockEvent.StartClick, unlockEvents.last())
    }
}
