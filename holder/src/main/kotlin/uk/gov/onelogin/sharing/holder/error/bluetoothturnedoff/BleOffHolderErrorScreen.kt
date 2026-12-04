package uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.gov.android.ui.componentsv2.button.ButtonTypeV2
import uk.gov.android.ui.componentsv2.button.GdsButton
import uk.gov.android.ui.patterns.errorscreen.v2.ErrorScreen
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.logging.api.analytics.extensions.getEnglishString
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.putScreenState
import uk.gov.onelogin.sharing.core.performance.JankStatsHelper.rememberMetricsStateHolder
import uk.gov.onelogin.sharing.core.presentation.preview.PreviewContent
import uk.gov.onelogin.sharing.holder.R
import uk.gov.onelogin.sharing.holder.error.HandleNavigationEvent
import uk.gov.onelogin.sharing.holder.error.NavigationEvent
import uk.gov.onelogin.sharing.holder.error.createErrorBodyText
import uk.gov.onelogin.sharing.holder.error.errorIconContent
import uk.gov.onelogin.sharing.holder.error.errorTemplateTitle

@Composable
internal fun BleOffHolderErrorScreen(
    modifier: Modifier = Modifier,
    viewModel: BleOffHolderErrorViewModel = metroViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navigationEvent by viewModel.navigationEvent.collectAsStateWithLifecycle(
        initialValue = null
    )

    val metrics = rememberMetricsStateHolder()
    LaunchedEffect(Unit) {
        metrics.putScreenState("BleOffHolderErrorScreen")
    }

    LaunchedEffect(Unit) {
        scope.launch {
            R.string.holder_device_ble_off_title
                .let(context::getEnglishString)
                .let(viewModel::sendScreenEvent)
        }
    }

    BleOffErrorScreenContent(
        modifier = modifier,
        navigationEvent = navigationEvent,
        onContinueClick = viewModel::onContinue,
        onGoBackToDocumentsClick = viewModel::onGoBackToDocuments,
        onUpdateNavigationEvent = viewModel::sendButtonEvent
    )
}

@Composable
internal fun BleOffErrorScreenContent(
    modifier: Modifier = Modifier,
    navigationEvent: NavigationEvent? = null,
    onContinueClick: () -> Unit = {},
    onGoBackToDocumentsClick: () -> Unit = {},
    onUpdateNavigationEvent: (String) -> Unit = {}
) {

    val context = LocalContext.current
    val mainScope = rememberCoroutineScope { Dispatchers.Main }
    val onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current

    val onExitJourney: () -> Unit = {
        mainScope.launch {
            onBackPressedDispatcherOwner?.onBackPressedDispatcher?.onBackPressed()
        }
    }

    HandleNavigationEvent(
        navigationEvent = navigationEvent,
        context = context,
        onUpdateNavigationEvent = onUpdateNavigationEvent,
        onExitJourney = onExitJourney
    )

    ErrorScreen(
        modifier = modifier,
        icon = errorIconContent,
        title = errorTemplateTitle(stringResource(R.string.holder_device_ble_off_title)),
        body = { padding ->
            listOf(
                R.string.holder_device_ble_off_body_1,
                R.string.holder_device_ble_off_body_2,
                R.string.holder_device_ble_off_body_3
            ).forEach { resourceId ->
                createErrorBodyText(resourceId, padding)
            }
        },
        supportingText = null,
        primaryButton = {
            GdsButton(
                text = stringResource(R.string.continue_one_word),
                buttonType = ButtonTypeV2.Primary(),
                onClick = onContinueClick,
                modifier = Modifier.fillMaxWidth()
            )
        },
        secondaryButton = {
            GdsButton(
                text = stringResource(R.string.cancel_and_go_back_to_documents),
                buttonType = ButtonTypeV2.Secondary(),
                onClick = onGoBackToDocumentsClick,
                modifier = Modifier.fillMaxWidth()
            )
        }
    )
}

@PreviewContent
@Composable
internal fun BleOffHolderErrorScreenPreview() {
    GdsTheme {
        BleOffErrorScreenContent(
            modifier = Modifier.fillMaxSize(),
            navigationEvent = null
        )
    }
}
