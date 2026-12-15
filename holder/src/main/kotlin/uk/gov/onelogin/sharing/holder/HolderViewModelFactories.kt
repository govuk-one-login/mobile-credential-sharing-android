package uk.gov.onelogin.sharing.holder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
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

/**
 * Single [ViewModelProvider.Factory] that creates every holder [ViewModel] from the shared
 * holder dependencies.
 */
internal class HolderViewModelFactory(private val sharingViewModel: SharingViewModel) :
    ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST", "CyclomaticComplexMethod")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        HolderCancellationScreenViewModel::class.java ->
            HolderCancellationScreenViewModel(sharingViewModel)

        HolderCancellationDialogViewModel::class.java ->
            HolderCancellationDialogViewModel(sharingViewModel)

        HolderConsentViewModel::class.java ->
            HolderConsentViewModel(sharingViewModel)

        ErrorScreenTemplateViewModel::class.java ->
            ErrorScreenTemplateViewModel(sharingViewModel)

        GenericHolderErrorViewModel::class.java ->
            GenericHolderErrorViewModel(sharingViewModel)

        UnfulfillableErrorViewModel::class.java ->
            UnfulfillableErrorViewModel(sharingViewModel)

        GetReadyToShareViewModel::class.java ->
            GetReadyToShareViewModel(sharingViewModel)

        LoadingViewModel::class.java ->
            LoadingViewModel(sharingViewModel)

        TurnOnBluetoothViewModel::class.java ->
            TurnOnBluetoothViewModel(sharingViewModel)

        DeviceBleDeniedViewModel::class.java ->
            DeviceBleDeniedViewModel(sharingViewModel)

        BleRestrictedViewModel::class.java ->
            BleRestrictedViewModel(sharingViewModel)

        BluetoothPermissionDeniedViewModel::class.java ->
            BluetoothPermissionDeniedViewModel(sharingViewModel)

        QrCodeViewModel::class.java ->
            QrCodeViewModel(sharingViewModel)

        HolderSuccessViewModel::class.java ->
            HolderSuccessViewModel(sharingViewModel)

        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    } as T
}
