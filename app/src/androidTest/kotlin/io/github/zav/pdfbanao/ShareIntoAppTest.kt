package io.github.zav.pdfbanao

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.ui.R
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** "Share → PDF Banao" from another app opens the shared photos on Arrange pages (PRD F7). */
@RunWith(AndroidJUnit4::class)
class ShareIntoAppTest {
    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val photos = mutableListOf<Uri>()

    /** A small photo in the phone's gallery, as another app would share it. */
    private fun galleryPhoto(name: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values),
        )
        photos += uri
        val bitmap = Bitmap.createBitmap(PHOTO_WIDTH, PHOTO_HEIGHT, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(200, 180, 120))
        checkNotNull(resolver.openOutputStream(uri)).use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)
        }
        bitmap.recycle()
        return uri
    }

    @After
    fun deletePhotos() {
        photos.forEach { context.contentResolver.delete(it, null, null) }
    }

    private fun share(vararg photos: Uri) = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setClass(context, MainActivity::class.java)
        .setType("image/jpeg")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(photos.toList()))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private fun pagesTitle(count: Int) =
        context.resources.getQuantityString(R.plurals.arrange_pages_title, count, count)

    /** Back, then "Leave" in "Leave without making the PDF?". */
    private fun ActivityScenario<MainActivity>.leave() {
        onActivity { activity -> activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.onNodeWithText(context.getString(R.string.leave_leave)).performClick()
    }

    @Test
    fun sharedPhotosOpenOnArrangePagesAndBackGoesHome() {
        ActivityScenario.launch<MainActivity>(share(galleryPhoto("a"), galleryPhoto("b"))).use {
            composeTestRule.onNodeWithText(pagesTitle(2)).assertIsDisplayed()

            it.leave()

            composeTestRule.onNodeWithText(context.getString(R.string.home_photos_to_pdf))
                .assertIsDisplayed()
        }
    }

    @Test
    fun turningThePhoneDoesNotOpenThePhotosTwice() {
        ActivityScenario.launch<MainActivity>(share(galleryPhoto("c"))).use {
            composeTestRule.onNodeWithText(pagesTitle(1)).assertIsDisplayed()

            it.recreate()
            composeTestRule.onNodeWithText(pagesTitle(1)).assertIsDisplayed()
            it.leave()

            composeTestRule.onNodeWithText(context.getString(R.string.home_photos_to_pdf))
                .assertIsDisplayed()
        }
    }

    private companion object {
        const val PHOTO_WIDTH = 300
        const val PHOTO_HEIGHT = 400
        const val JPEG_QUALITY = 80
    }
}
