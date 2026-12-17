package uk.gov.onelogin.sharing.verifier.finish

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import uk.gov.onelogin.sharing.verifier.R

/**
 * Renders portrait image bytes. Falls back to the text form of the attribute when the bytes
 * cannot be decoded.
 */
@Composable
internal fun PortraitImage(
    elementIdentifier: String,
    image: DisplayedValue.Image,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(image) { image.bytes.decodeToImageBitmap() }
    if (bitmap == null) {
        Text("$elementIdentifier: <${image.bytes.size} bytes>", modifier = modifier)
    } else {
        Image(
            bitmap = bitmap,
            contentDescription = stringResource(R.string.verifier_portrait_content_description),
            contentScale = ContentScale.Fit,
            modifier = modifier.size(PORTRAIT_SIZE.dp)
        )
    }
}

private fun ByteArray.decodeToImageBitmap(): ImageBitmap? =
    runCatching { BitmapFactory.decodeByteArray(this, 0, size)?.asImageBitmap() }.getOrNull()

private const val PORTRAIT_SIZE = 200
