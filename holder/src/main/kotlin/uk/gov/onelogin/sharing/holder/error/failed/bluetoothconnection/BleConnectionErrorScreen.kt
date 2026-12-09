package uk.gov.onelogin.sharing.holder.error.failed.bluetoothconnection

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import dev.zacsweers.metrox.viewmodel.metroViewModel
import uk.gov.android.ui.componentsv2.button.ButtonTypeV2
import uk.gov.android.ui.componentsv2.button.GdsButton
import uk.gov.android.ui.componentsv2.heading.GdsHeading
import uk.gov.android.ui.componentsv2.heading.GdsHeadingAlignment
import uk.gov.android.ui.componentsv2.images.GdsIcon
import uk.gov.android.ui.patterns.errorscreen.v2.ErrorScreen
import uk.gov.android.ui.patterns.errorscreen.v2.ErrorScreenIcon
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.logging.api.analytics.extensions.getEnglishString
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.putScreenState
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.rememberMetricsStateHolder
import uk.gov.onelogin.sharing.core.presentation.preview.PreviewContent
import uk.gov.onelogin.sharing.holder.R
import uk.gov.onelogin.sharing.holder.error.createErrorBodyText

@Composable
internal fun BleConnectionErrorScreen(
    modifier: Modifier = Modifier,
    viewModel: BleConnectionErrorViewModel = metroViewModel(),
    onExitJourney: () -> Unit = {}
) {
    val context = LocalContext.current
    val latestOnExitJourney by rememberUpdatedState(onExitJourney)
    var isExiting by remember { mutableStateOf(false) }

    val screenNameRes = R.string.holder_bluetooth_connection_error_title
    val tryAgainButtonRes = R.string.holder_bluetooth_connection_error_primary_button
    val cancelButtonRes = R.string.holder_bluetooth_connection_error_secondary_button

    val metrics = rememberMetricsStateHolder()
    LaunchedEffect(Unit) {
        metrics.putScreenState("BleConnectionErrorScreen")
        viewModel.sendScreenEvent(context.getEnglishString(screenNameRes))
    }

    // Disabled while exiting so that the back press from onExitJourney reaches the host app.
    BackHandler(enabled = !isExiting) { isExiting = true }

    LaunchedEffect(isExiting) {
        if (isExiting) {
            viewModel.onCancel()
            latestOnExitJourney()
        }
    }

    BleConnectionErrorContent(
        modifier = modifier,
        onTryAgain = {
            viewModel.sendTryAgainButtonEvent(
                context.getEnglishString(tryAgainButtonRes)
            )
            viewModel.onTryAgain()
        },
        onCancel = {
            viewModel.sendCancelButtonEvent(
                context.getEnglishString(cancelButtonRes)
            )
            isExiting = true
        }
    )
}

@Composable
internal fun BleConnectionErrorContent(
    modifier: Modifier = Modifier,
    onTryAgain: () -> Unit = {},
    onCancel: () -> Unit = {}
) {
    ErrorScreen(
        modifier = modifier,
        icon = { padding -> BleConnectionErrorIcon(padding) },
        title = { padding -> BleConnectionErrorTitle(padding) },
        body = { padding ->
            listOf(
                R.string.holder_bluetooth_connection_error_body_1,
                R.string.holder_bluetooth_connection_error_body_2,
                R.string.holder_bluetooth_connection_error_body_3
            ).forEach { createErrorBodyText(it, padding) }
        },
        supportingText = null,
        primaryButton = { TryAgainPrimaryButton(onTryAgain) },
        secondaryButton = { CancelAndGoBackSecondaryButton(onCancel) }
    )
}

@Composable
private fun BleConnectionErrorIcon(horizontalPadding: Dp, modifier: Modifier = Modifier) {
    GdsIcon(
        image = ImageVector.vectorResource(ErrorScreenIcon.ErrorIcon.icon),
        contentDescription = stringResource(ErrorScreenIcon.ErrorIcon.description),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        color = MaterialTheme.colorScheme.onBackground
    )
}

@Composable
private fun BleConnectionErrorTitle(horizontalPadding: Dp) {
    GdsHeading(
        text = stringResource(R.string.holder_bluetooth_connection_error_title),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPadding),
        textAlign = GdsHeadingAlignment.CenterAligned
    )
}

@Composable
private fun TryAgainPrimaryButton(onClick: () -> Unit) {
    GdsButton(
        text = stringResource(R.string.holder_bluetooth_connection_error_primary_button),
        buttonType = ButtonTypeV2.Primary(),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CancelAndGoBackSecondaryButton(onClick: () -> Unit) {
    GdsButton(
        text = stringResource(R.string.holder_bluetooth_connection_error_secondary_button),
        buttonType = ButtonTypeV2.Secondary(),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    )
}

@PreviewContent
@Composable
internal fun BleConnectionErrorPreview() {
    GdsTheme {
        BleConnectionErrorContent(modifier = Modifier.fillMaxSize())
    }
}
