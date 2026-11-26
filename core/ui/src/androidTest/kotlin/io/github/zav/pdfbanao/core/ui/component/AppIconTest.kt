package io.github.zav.pdfbanao.core.ui.component

import android.content.Context
import androidx.compose.ui.graphics.toPixelMap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Another app's icon is read from the phone, and a missing app gives no icon (decision 033). */
@RunWith(AndroidJUnit4::class)
class AppIconTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun anInstalledAppsIconIsDrawnAtTheAskedSize() {
        // The test app itself is always on the phone.
        val icon = loadAppIcon(context, context.packageName, sizePx = 84)

        assertNotNull(icon)
        assertEquals(84, icon!!.width)
        assertEquals(84, icon.height)
        val pixels = icon.toPixelMap()
        assertTrue("the icon has some colour", pixels[42, 42].alpha > 0f)
    }

    @Test
    fun anAppThatIsNotOnThePhoneHasNoIcon() {
        assertNull(loadAppIcon(context, "io.github.zav.not.installed", sizePx = 84))
    }
}
