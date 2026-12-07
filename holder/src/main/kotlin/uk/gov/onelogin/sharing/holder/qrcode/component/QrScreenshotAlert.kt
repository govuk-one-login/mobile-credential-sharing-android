package uk.gov.onelogin.sharing.holder.qrcode.component

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.persistentListOf
import uk.gov.android.ui.componentsv2.button.ButtonTypeV2
import uk.gov.android.ui.componentsv2.dialogue.DialogueButtonParameters
import uk.gov.android.ui.componentsv2.dialogue.GdsDialogue
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.onelogin.sharing.core.presentation.preview.PreviewContent
import uk.gov.onelogin.sharing.holder.R

/**
 * The "You cannot use a screenshot" alert, shown above the QR code screen when the User takes a
 * screenshot.
 *
 * @param onOk Called when the User taps "OK".
 * @param onDismissRequest Called when the alert is dismissed.
 * Maps to the same outcome as [onOk]: closing the alert and returning to the QR code.
 */
@Composable
internal fun QrScreenshotAlert(
    onOk: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    GdsDialogue(
        headingText = stringResource(R.string.qr_screenshot_alert_title),
        contentText = stringResource(R.string.qr_screenshot_alert_body),
        buttonParameters = persistentListOf(
            DialogueButtonParameters(
                text = stringResource(R.string.qr_screenshot_alert_ok_button),
                buttonType = ButtonTypeV2.Primary(),
                onClick = onOk
            )
        ),
        modifier = modifier,
        onDismissRequest = onDismissRequest
    )
}

@PreviewContent
@Composable
internal fun QrScreenshotAlertPreview() {
    GdsTheme {
        Surface {
            QrScreenshotAlert(
                onOk = {},
                onDismissRequest = {}
            )
        }
    }
}
