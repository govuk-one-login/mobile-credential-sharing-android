package uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.collections.immutable.persistentListOf
import uk.gov.android.ui.componentsv2.button.ButtonIcon
import uk.gov.android.ui.componentsv2.button.ButtonTypeV2
import uk.gov.android.ui.componentsv2.button.ExternalDestination
import uk.gov.android.ui.componentsv2.button.GdsButton
import uk.gov.android.ui.componentsv2.heading.GdsHeading
import uk.gov.android.ui.componentsv2.heading.GdsHeadingAlignment
import uk.gov.android.ui.componentsv2.images.GdsIcon
import uk.gov.android.ui.componentsv2.list.GdsNumberedList
import uk.gov.android.ui.componentsv2.list.ListItem
import uk.gov.android.ui.componentsv2.list.ListTitle
import uk.gov.android.ui.componentsv2.list.TitleType
import uk.gov.android.ui.patterns.errorscreen.v2.ErrorScreen
import uk.gov.android.ui.patterns.errorscreen.v2.ErrorScreenIcon
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.logging.api.analytics.extensions.getEnglishString
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.putScreenState
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.rememberMetricsStateHolder
import uk.gov.onelogin.sharing.core.presentation.preview.PreviewContent
import uk.gov.onelogin.sharing.holder.R
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.contracts.PrerequisiteActionContract

@Composable
internal fun BluetoothPermissionSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: BluetoothPermissionSettingsViewModel = metroViewModel(),
    onCancel: () -> Unit = {},
    launcher: ActivityResultLauncher<PrerequisiteAction> = rememberLauncherForActivityResult(
        PrerequisiteActionContract
    ) { }
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    val screenTitleRes = R.string.holder_bluetooth_permission_settings_title
    val settingsButtonTextRes = R.string.holder_bluetooth_permission_settings_go_to_settings_button
    val cancelButtonTextRes = R.string.holder_bluetooth_permission_settings_cancel_button

    val metrics = rememberMetricsStateHolder()
    LaunchedEffect(Unit) {
        metrics.putScreenState("BluetoothPermissionSettingsScreen")
        viewModel.sendScreenEvent(context.getEnglishString(screenTitleRes))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onScreenPaused()
                Lifecycle.Event.ON_RESUME -> viewModel.onScreenResumed()
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BluetoothPermissionSettingsContent(
        modifier = modifier,
        onGoToSettings = {
            viewModel.sendGoToPhoneSettingsEvent(
                context.getEnglishString(settingsButtonTextRes)
            )
            viewModel.goToSettings(launcher)
        },
        onCancel = {
            viewModel.sendCancelAndGoBackEvent(context.getEnglishString(cancelButtonTextRes))
            onCancel()
        }
    )
}

private val steps = persistentListOf(
    ListItem(spannableText = R.string.holder_bluetooth_permission_settings_step_1),
    ListItem(spannableText = R.string.holder_bluetooth_permission_settings_step_2),
    ListItem(spannableText = R.string.holder_bluetooth_permission_settings_step_3)
)

@Composable
internal fun BluetoothPermissionSettingsContent(
    modifier: Modifier = Modifier,
    onGoToSettings: () -> Unit = {},
    onCancel: () -> Unit = {}
) {
    ErrorScreen(
        modifier = modifier,
        icon = { horizontalPadding -> ErrorIcon(horizontalPadding) },
        title = { horizontalPadding -> Title(horizontalPadding) },
        body = { horizontalPadding ->
            item {
                BluetoothPermissionSettingsBodyText(
                    text = stringResource(R.string.holder_bluetooth_permission_settings_body_1),
                    horizontalPadding = horizontalPadding
                )
            }
            item { Steps(horizontalPadding) }
            item {
                BluetoothPermissionSettingsBodyText(
                    text = stringResource(R.string.holder_bluetooth_permission_settings_body_2),
                    horizontalPadding = horizontalPadding
                )
            }
        },
        supportingText = null,
        primaryButton = { GoToSettingsButton(onGoToSettings) },
        secondaryButton = { CancelAndGoBackButton(onCancel) }
    )
}

@Composable
private fun ErrorIcon(horizontalPadding: Dp) {
    GdsIcon(
        image = ImageVector.vectorResource(ErrorScreenIcon.ErrorIcon.icon),
        contentDescription = stringResource(ErrorScreenIcon.ErrorIcon.description),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        color = MaterialTheme.colorScheme.onBackground
    )
}

@Composable
private fun Title(horizontalPadding: Dp) {
    GdsHeading(
        text = stringResource(R.string.holder_bluetooth_permission_settings_title),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        textAlign = GdsHeadingAlignment.CenterAligned
    )
}

@Composable
private fun Steps(horizontalPadding: Dp) {
    GdsNumberedList(
        numberedListItems = steps,
        title = ListTitle(
            text = stringResource(
                R.string.holder_bluetooth_permission_settings_list_title
            ),
            titleType = TitleType.Text
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
    )
}

@Composable
private fun BluetoothPermissionSettingsBodyText(text: String, horizontalPadding: Dp) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
private fun GoToSettingsButton(onClick: () -> Unit) {
    GdsButton(
        text = stringResource(
            R.string.holder_bluetooth_permission_settings_go_to_settings_button
        ),
        buttonType = ButtonTypeV2.Primary(),
        onClick = onClick,
        icon = ButtonIcon.opensExternalDestination(ExternalDestination.Settings),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CancelAndGoBackButton(onClick: () -> Unit) {
    GdsButton(
        text = stringResource(R.string.holder_bluetooth_permission_settings_cancel_button),
        buttonType = ButtonTypeV2.Secondary(),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
@PreviewContent
internal fun BluetoothPermissionSettingsContentPreview() {
    GdsTheme {
        Surface {
            BluetoothPermissionSettingsContent(modifier = Modifier.fillMaxSize())
        }
    }
}
