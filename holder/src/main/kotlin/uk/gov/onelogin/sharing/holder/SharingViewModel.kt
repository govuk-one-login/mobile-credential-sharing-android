package uk.gov.onelogin.sharing.holder

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.core.HolderUiScope
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BluetoothSessionError
import uk.gov.onelogin.sharing.core.presentation.bluetooth.errorTitle
import uk.gov.onelogin.sharing.holder.HolderNavigationExtensions.navigateToBluetoothConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.SharingViewModelState.AWAITING_RESOLUTION
import uk.gov.onelogin.sharing.holder.SharingViewModelState.BLE_CONNECTION_ERROR
import uk.gov.onelogin.sharing.holder.SharingViewModelState.BLE_DENIED
import uk.gov.onelogin.sharing.holder.SharingViewModelState.BLE_PERMISSION_DENIED
import uk.gov.onelogin.sharing.holder.SharingViewModelState.BLE_RESTRICTED
import uk.gov.onelogin.sharing.holder.SharingViewModelState.GENERIC_HOLDER_ERROR
import uk.gov.onelogin.sharing.holder.SharingViewModelState.GET_READY_TO_SHARE
import uk.gov.onelogin.sharing.holder.SharingViewModelState.HOLDER_CONSENT
import uk.gov.onelogin.sharing.holder.SharingViewModelState.HOLDER_PREREQUISITES
import uk.gov.onelogin.sharing.holder.SharingViewModelState.HOLDER_SUCCESS
import uk.gov.onelogin.sharing.holder.SharingViewModelState.LOADING_SCREEN
import uk.gov.onelogin.sharing.holder.SharingViewModelState.QR_CODE_SCREEN
import uk.gov.onelogin.sharing.holder.SharingViewModelState.TURN_ON_BLE
import uk.gov.onelogin.sharing.holder.SharingViewModelState.UNFILLABLE_ERROR
import uk.gov.onelogin.sharing.holder.SharingViewModelState.USER_CANCELLATION
import uk.gov.onelogin.sharing.holder.navigation.SharingNavigation
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.orchestration.exceptions.BluetoothDisconnectedException
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.SuccessReason
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason
import uk.gov.onelogin.sharing.prerequisites.api.usecases.ResolvePrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.usecases.RetryPrerequisitesNavigator

/**
 * Shared [ViewModel] for the whole share credential journey.
 *
 * Owns the holder session dependencies; every screen level ViewModel reaches them through
 * this class rather than being given them directly.
 *
 * @param orchestrator Drives the holder session.
 * @param resolvePrerequisiteAction Resolves missing prerequisites, for example by launching
 * permission requests.
 * @param retryPrerequisitesNavigator Emits navigation events after prerequisites are rechecked.
 * @param sharingNavigation Navigates the journey as the holder session state changes. Provided
 * by the Compose tree because it needs a `NavController`.
 */
@Inject
@SingleIn(HolderUiScope::class)
class SharingViewModel(
    val orchestrator: Orchestrator.Holder, // PUBLIC FOR REFACTOR CONVENIENCE - INTENDED TO BE PRIVATE
    val resolvePrerequisiteAction: ResolvePrerequisiteAction<HolderSessionState>,// PUBLIC FOR REFACTOR CONVENIENCE - INTENDED TO BE PRIVATE
    val retryPrerequisitesNavigator: RetryPrerequisitesNavigator<HolderSessionState>,// PUBLIC FOR REFACTOR CONVENIENCE - INTENDED TO BE PRIVATE
    private val sharingNavigation: SharingNavigation
) : ViewModel() {
    val sharingState: MutableStateFlow<SharingViewModelState> =
        MutableStateFlow(LOADING_SCREEN)

    fun onLoad() {
        viewModelScope.launch {
            orchestrator.holderSessionState.collect {
                val sharingStateTemp = when (it) {
                    HolderSessionState.NotStarted -> {
                        HOLDER_PREREQUISITES
                    }

                    is HolderSessionState.AwaitingUserConsent -> {
                        HOLDER_CONSENT
                    }

                    is HolderSessionState.AwaitingVerifierResolution -> LOADING_SCREEN
                    is HolderSessionState.Preflight -> {
                        when {
                            it.requiresBluetoothEnabledAfterDenial() -> {
                                BLE_DENIED
                            }

                            it.requiresBluetoothEnabled() -> {
                                TURN_ON_BLE
                            }

                            it.requiresBluetoothPermission() -> {
                                BLE_PERMISSION_DENIED
                            }

                            else -> {
                                GET_READY_TO_SHARE
                            }
                        }
                    }

                    is HolderSessionState.PresentingEngagement -> {
                        QR_CODE_SCREEN
                    }

                    is HolderSessionState.ProcessingEstablishment -> {
                        LOADING_SCREEN
                    }

                    is HolderSessionState.ProcessingResponse -> {
                        LOADING_SCREEN
                    }

                    is HolderSessionState.Complete.Success -> {
                        when (it.successReason) {
                            SuccessReason.UnfulfillableRequest -> {
                                UNFILLABLE_ERROR
                            }

                            SuccessReason.Denied -> {
                                HOLDER_SUCCESS
                            }

                            SuccessReason.Approved -> {
                                AWAITING_RESOLUTION
                            }
                        }
                    }
                    HolderSessionState.Complete.Cancelled -> {
                        USER_CANCELLATION
                    }
                    is HolderSessionState.Complete.Failed -> {
                        if ((it.sessionReason as? SessionErrorReason.UnrecoverableThrowable)
                                ?.exception is BluetoothDisconnectedException
                        ) {
                            BLE_CONNECTION_ERROR
                        } else if (it.isUnrecoverableBluetoothPrerequisite()) {
                            BLE_RESTRICTED
                        } else {
                            GENERIC_HOLDER_ERROR
                        }
                    }
                    HolderSessionState.ReadyToPresent,
                    HolderSessionState.SendingTermination,
                    HolderSessionState.Complete.Expired -> null
                }

                sharingStateTemp?.let { newState ->
                    sharingState.update { newState }
                    navigateTo(newState)
                }
            }
        }

        if (orchestrator.holderSessionState.value is HolderSessionState.NotStarted) {
            orchestrator.start()
        }
    }

    private fun navigateTo(state: SharingViewModelState) = with(sharingNavigation) {
        when (state) {
            LOADING_SCREEN -> navigateToLoading()
            HOLDER_PREREQUISITES -> navigateToPrerequisites()
            HOLDER_CONSENT -> navigateToConsent()
            BLE_DENIED -> navigateToBleDenied()
            TURN_ON_BLE -> navigateToTurnOnBluetooth()
            BLE_PERMISSION_DENIED -> navigateToBluetoothPermissionDenied()
            BLE_CONNECTION_ERROR -> navigateToBluetoothConnectionError()
            BLE_RESTRICTED -> navigateToBleRestricted()
            GENERIC_HOLDER_ERROR -> navigateToGenericError()
            USER_CANCELLATION -> navigateToUserCancellation()
            UNFILLABLE_ERROR -> navigateToUnfulfillableError()
            HOLDER_SUCCESS -> navigateToSuccess()
            AWAITING_RESOLUTION -> navigateToAwaitingResolution()
            QR_CODE_SCREEN -> navigateToQrCode()
            GET_READY_TO_SHARE -> navigateToGetReadyToShare()
        }
    }
}
