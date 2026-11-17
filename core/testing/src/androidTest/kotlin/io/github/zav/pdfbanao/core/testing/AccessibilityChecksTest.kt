package io.github.zav.pdfbanao.core.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zav.pdfbanao.core.ui.R
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** [checkAccessibilityEveryWay] really finds the problems task 5.2 is about. */
@RunWith(AndroidJUnit4::class)
class AccessibilityChecksTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun anIconButtonWithoutWordsForTalkBackFails() {
        assertThrows(AssertionError::class.java) {
            composeTestRule.checkAccessibilityEveryWay {
                IconButton(onClick = {}) {
                    Icon(painter = painterResource(R.drawable.ic_share), contentDescription = null)
                }
            }
        }
    }

    @Test
    fun aTapTargetSmallerThan48DpFails() {
        assertThrows(AssertionError::class.java) {
            composeTestRule.checkAccessibilityEveryWay {
                Text(text = "Tap", modifier = Modifier.size(24.dp).clickable {})
            }
        }
    }

    @Test
    fun paleTextOnWhiteFails() {
        assertThrows(AssertionError::class.java) {
            composeTestRule.checkAccessibilityEveryWay {
                Box(Modifier.background(Color.White)) {
                    Text(text = "Hard to read", color = Color(0xFFDDDDDD), fontSize = 16.sp)
                }
            }
        }
    }

    @Test
    fun aGoodButtonPasses() {
        composeTestRule.checkAccessibilityEveryWay {
            IconButton(onClick = {}) {
                Icon(painter = painterResource(R.drawable.ic_share), contentDescription = "Share")
            }
        }
    }
}
