package io.github.zav.pdfbanao.core.testing

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityHierarchyCheck
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityHierarchyCheckResult
import com.google.android.apps.common.testing.accessibility.framework.Parameters
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid
import com.google.android.apps.common.testing.accessibility.framework.utils.contrast.BitmapImage
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.util.Locale

/**
 * Shows [content] in the app's theme in every [ScreenWay] and checks all of it each time (task 5.2,
 * docs/decisions/029): with Google's Accessibility Test Framework, that every button and tappable
 * thing has words TalkBack can read and every touch target is at least 48 dp; and that text stands
 * out enough from its background, measured on a screenshot ([lowContrastText]). Dialogs and sheets
 * that [content] opens are checked too. Fails the test with what was found, and in which way.
 *
 * The framework reads the screen the way TalkBack does (Android's accessibility tree): read through
 * the app's views it skips Compose content ("Composable content is not evaluated in this
 * environment", found in task 5.2), which is why Compose's own `enableAccessibilityChecks` isn't
 * used.
 *
 * Call it once per test, in place of `setContent`. The screen must be on and unlocked.
 *
 * @param afterShowing done each time before the checks, like scrolling to the end of a list.
 */
fun ComposeContentTestRule.checkAccessibilityEveryWay(
    afterShowing: ComposeContentTestRule.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    var way by mutableStateOf(ScreenWay.Light)
    setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale = way.fontScale),
        ) {
            PdfBanaoTheme(darkTheme = way.isDark, content = content)
        }
    }
    val problems = ScreenWay.entries.flatMap { next ->
        way = next
        waitForIdle()
        afterShowing()
        waitForIdle()
        accessibilityProblems().map { "$next: $it" }
    }
    if (problems.isNotEmpty()) {
        throw AssertionError(
            "${problems.size} accessibility problems:\n" + problems.joinToString("\n"),
        )
    }
}

/** What the framework finds on the app's windows now, in simple lines; empty if nothing. */
private fun ComposeContentTestRule.accessibilityProblems(): List<String> {
    // Compose builds its accessibility tree only while a real accessibility service (like TalkBack)
    // is on; the test's own connection doesn't count.
    onAllNodes(isRoot()).fetchSemanticsNodes().forEach {
        it.root?.forceAccessibilityForTesting(true)
    }
    waitForIdle()
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val automation = instrumentation.uiAutomation
    automation.serviceInfo = automation.serviceInfo.apply {
        flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
    }
    automation.waitForIdle(IDLE_MS, IDLE_TIMEOUT_MS)
    val context = instrumentation.targetContext
    val screen = stillScreenshot()
    try {
        val parameters = Parameters().apply { putScreenCapture(BitmapImage(screen)) }
        val keyboard = keyboardAreas()
        return appWindows(context.packageName).flatMap { root ->
            val hierarchy = AccessibilityHierarchyAndroid.newBuilder(root, context).build()
            val found = CHECKS.flatMap { check ->
                check.runCheckOnHierarchy(hierarchy, null, parameters)
            }
            // Warnings (like the same words twice for TalkBack) only go to the log, to look at.
            found.filter { it.type == AccessibilityCheckResultType.WARNING }
                .forEach { Log.i(LOG_TAG, describe(it)) }
            found.filter { it.type == AccessibilityCheckResultType.ERROR }.map(::describe) +
                lowContrastText(hierarchy, screen, covered = keyboard)
        }
    } finally {
        screen.recycle()
    }
}

/** Where the keyboard covers the screen: the text under it can't be measured. */
private fun keyboardAreas(): List<Rect> =
    InstrumentationRegistry.getInstrumentation().uiAutomation.windows
        .filter { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        .map { window -> Rect().also(window::getBoundsInScreen) }

/**
 * A screenshot once the screen stands still: a dialog fades in after the app is idle, and colours
 * worked out from a half-faded dialog are wrong (found in task 5.2).
 */
private fun stillScreenshot(): Bitmap {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    var last = checkNotNull(automation.takeScreenshot()) { "Could not take a screenshot" }
    repeat(STILL_TRIES) {
        SystemClock.sleep(STILL_STEP_MS)
        val next = checkNotNull(automation.takeScreenshot()) { "Could not take a screenshot" }
        val isStill = next.sameAs(last)
        last.recycle()
        last = next
        if (isStill) return last
    }
    return last
}

/** The root of each window that shows the app: the screen, and any dialog or sheet on it. */
private fun appWindows(packageName: String): List<AccessibilityNodeInfo> {
    val windows = InstrumentationRegistry.getInstrumentation().uiAutomation.windows
    val roots = windows.mapNotNull { it.root }
        .filter { it.packageName?.toString() == packageName }
    check(roots.isNotEmpty()) { "No window of $packageName: is the screen on and unlocked?" }
    return roots
}

/** "TouchTargetSizeCheck: android.widget.Button "Share" at [0,0][96,96]: …". */
private fun describe(result: AccessibilityHierarchyCheckResult): String {
    val element = result.element
    val what = if (element == null) {
        "(screen)"
    } else {
        val words = element.text ?: element.contentDescription
        "${element.className} ${words?.let {
            "\"$it\""
        } ?: "(no words)"} at ${element.boundsInScreen}"
    }
    return "${result.sourceCheckClass.simpleName}: $what: ${result.getMessage(Locale.ENGLISH)}"
}

/** The framework's newest set of checks. */
private val CHECKS: Set<AccessibilityHierarchyCheck> =
    AccessibilityCheckPreset.getAccessibilityHierarchyChecksForPreset(
        AccessibilityCheckPreset.LATEST,
    )

private const val LOG_TAG = "AccessibilityChecks"

private const val STILL_STEP_MS = 250L
private const val STILL_TRIES = 12

private const val IDLE_MS = 300L
private const val IDLE_TIMEOUT_MS = 5_000L
