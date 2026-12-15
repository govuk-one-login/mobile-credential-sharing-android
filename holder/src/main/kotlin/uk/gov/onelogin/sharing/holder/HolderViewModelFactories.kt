package uk.gov.onelogin.sharing.holder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenViewModel
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogViewModel
import uk.gov.onelogin.sharing.holder.consent.HolderConsentViewModel
import uk.gov.onelogin.sharing.holder.error.ErrorScreenTemplateViewModel
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorViewModel
import uk.gov.onelogin.sharing.holder.error.unfulfillable.UnfulfillableErrorViewModel
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareViewModel
import uk.gov.onelogin.sharing.holder.loading.LoadingViewModel
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.TurnOnBluetoothViewModel
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.denied.DeviceBleDeniedViewModel
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedViewModel
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedViewModel
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeViewModel
import uk.gov.onelogin.sharing.holder.success.HolderSuccessViewModel
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator

/**
 * Single [ViewModelProvider.Factory] that creates every holder [ViewModel] from the shared
 * holder dependencies.
 */
internal class HolderViewModelFactory(
    private val orchestrator: Orchestrator.Holder,
    private val analyticsLogger: AnalyticsLogger,
    private val resolvePrerequisiteAction: ResolvePrerequisiteAction<HolderSessionState>,
    private val retryPrerequisitesNavigator: RetryPrerequisitesNavigator<HolderSessionState>
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST", "CyclomaticComplexMethod")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        HolderCancellationScreenViewModel::class.java ->
            HolderCancellationScreenViewModel(orchestrator)

        HolderCancellationDialogViewModel::class.java ->
            HolderCancellationDialogViewModel(
                orchestrator = orchestrator,
                analyticsLogger = analyticsLogger
            )

        HolderConsentViewModel::class.java ->
            HolderConsentViewModel(
                orchestrator = orchestrator,
                analyticsLogger = analyticsLogger
            )

        ErrorScreenTemplateViewModel::class.java ->
            ErrorScreenTemplateViewModel(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator
            )

        GenericHolderErrorViewModel::class.java ->
            GenericHolderErrorViewModel(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator
            )

        UnfulfillableErrorViewModel::class.java ->
            UnfulfillableErrorViewModel(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator
            )

        GetReadyToShareViewModel::class.java ->
            GetReadyToShareViewModel(
                navigator = retryPrerequisitesNavigator,
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                resolver = resolvePrerequisiteAction
            )

        LoadingViewModel::class.java ->
            LoadingViewModel(analyticsLogger = analyticsLogger)

        TurnOnBluetoothViewModel::class.java ->
            TurnOnBluetoothViewModel(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                resolver = resolvePrerequisiteAction
            )

        DeviceBleDeniedViewModel::class.java ->
            DeviceBleDeniedViewModel(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                resolver = resolvePrerequisiteAction
            )

        BleRestrictedViewModel::class.java ->
            BleRestrictedViewModel(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator
            )

        BluetoothPermissionDeniedViewModel::class.java ->
            BluetoothPermissionDeniedViewModel(
                analyticsLogger = analyticsLogger,
                orchestrator = orchestrator,
                resolver = resolvePrerequisiteAction
            )

        QrCodeViewModel::class.java ->
            QrCodeViewModel(
                orchestrator = orchestrator,
                analyticsLogger = analyticsLogger
            )

        HolderSuccessViewModel::class.java ->
            HolderSuccessViewModel(orchestrator)

        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    } as T
}
