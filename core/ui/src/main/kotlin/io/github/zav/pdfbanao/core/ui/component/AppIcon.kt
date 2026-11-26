package io.github.zav.pdfbanao.core.ui.component

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Another app's own icon, exactly as the phone shows it, for a button that sends something to that
 * app ("Share on WhatsApp", decision 033). It is drawn as it is, never tinted or changed, because
 * WhatsApp's brand rules allow only its real logo in its own colours.
 *
 * If the icon can't be read (the app was removed a moment ago), [fallback] is drawn instead, tinted
 * like the button's other icons. Nothing shows for the moment the icon takes to load, in the same
 * space, so the button doesn't jump. It is decoration: the button's label says what it does.
 */
@Composable
fun AppIcon(
    packageName: String,
    @DrawableRes fallback: Int,
    modifier: Modifier = Modifier,
    size: Dp = AppIconSize,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<LoadedIcon>(LoadedIcon.Loading, packageName, sizePx) {
        value = withContext(Dispatchers.Default) {
            loadAppIcon(context, packageName, sizePx)?.let(LoadedIcon::Found) ?: LoadedIcon.Missing
        }
    }
    when (val shown = icon) {
        LoadedIcon.Loading -> Spacer(modifier.size(size))

        is LoadedIcon.Found -> Image(
            bitmap = shown.bitmap,
            contentDescription = null,
            modifier = modifier.size(size),
        )

        LoadedIcon.Missing -> Icon(
            painter = painterResource(fallback),
            contentDescription = null,
            modifier = modifier.size(size),
        )
    }
}

/** A little bigger than a usual 24 dp icon, so the app's logo is easy to recognise. */
val AppIconSize: Dp = 28.dp

private sealed interface LoadedIcon {
    data object Loading : LoadedIcon

    data class Found(
        val bitmap: ImageBitmap,
    ) : LoadedIcon

    data object Missing : LoadedIcon
}

/**
 * Draws the icon of the app [packageName] into a [sizePx] square, in the shape the phone's own
 * launcher uses. Null if the app isn't on the phone (or this app may not see it: the apps it may
 * see are listed in `<queries>` in `:core:data`'s manifest).
 */
internal fun loadAppIcon(
    context: Context,
    packageName: String,
    sizePx: Int,
): ImageBitmap? {
    val drawable = try {
        context.packageManager.getApplicationIcon(packageName)
    } catch (_: PackageManager.NameNotFoundException) {
        return null
    }
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(Canvas(bitmap))
    return bitmap.asImageBitmap()
}
