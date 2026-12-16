package uk.gov.onelogin.sharing.holder

import androidx.navigation.testing.TestNavHostController
import androidx.navigation.toRoute
import com.google.testing.junit.testparameterinjector.TestParameters
import com.google.testing.junit.testparameterinjector.TestParametersValuesProvider
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.instanceOf
import uk.gov.onelogin.sharing.core.presentation.bluetooth.BtConnectionErrorRoute
import uk.gov.onelogin.sharing.holder.awaitingresolution.AwaitingVerifierResolutionRoute
import uk.gov.onelogin.sharing.holder.cancellation.HolderCancellationScreenRoute
import uk.gov.onelogin.sharing.holder.consent.HolderConsentRoute
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorNavigationExt
import uk.gov.onelogin.sharing.holder.error.bluetoothturnedoff.BleOffHolderErrorRoute
import uk.gov.onelogin.sharing.holder.error.generic.GenericHolderErrorRoute
import uk.gov.onelogin.sharing.holder.error.unfulfillable.UnfulfillableErrorRoute
import uk.gov.onelogin.sharing.holder.getreadytoshare.GetReadyToShareRoute
import uk.gov.onelogin.sharing.holder.loading.LoadingRoute
import uk.gov.onelogin.sharing.holder.loading.LoadingScreenType
import uk.gov.onelogin.sharing.holder.prerequisites.HolderPrerequisitesRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.TurnOnBluetoothRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.denied.DeviceBleDeniedRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.errors.BleRestrictedRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.permission.BluetoothPermissionDeniedRoute
import uk.gov.onelogin.sharing.holder.prerequisites.bluetooth.settings.BluetoothPermissionSettingsRoute
import uk.gov.onelogin.sharing.holder.qrcode.QrCodeRoute
import uk.gov.onelogin.sharing.holder.success.HolderSuccessRoute
import uk.gov.onelogin.sharing.orchestration.exceptions.BluetoothDisconnectedException
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs
import uk.gov.onelogin.sharing.orchestration.session.SessionError

private typealias InputParameters = Triple<
    String,
    HolderSessionState,
    TestNavHostController.() -> Boolean
    >

/**
 * Parameterised test inputs for verifying navigation endpoints based on [HolderSessionState].
 *
 * Due to the routes being internal to the module, verification occurs in the proceeding way:
 *
 * ```kotlin
 * // Returns a `String?`
 * controller.currentBackStackEntry?.destination?.route
 * ```
 */
class HolderStateToNavigationRoute : TestParametersValuesProvider() {
    private val inputs =
        listOf<InputParameters>(
            Triple(
                "'NotStarted' -> HolderPrerequisitesRoute",
                HolderSessionState.NotStarted
            ) {
                instanceOf<HolderPrerequisitesRoute>(
                    HolderPrerequisitesRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<HolderPrerequisitesRoute>()
                )
            },
            Triple(
                "'Preflight (Bluetooth on)' -> GetReadyToShareRoute",
                HolderSessionStateStubs.preflightEmptyPermissions
            ) {
                instanceOf<GetReadyToShareRoute>(
                    GetReadyToShareRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<GetReadyToShareRoute>()
                )
            },
            Triple(
                "'Preflight (Bluetooth off)' -> TurnOnBluetoothRoute",
                HolderSessionStateStubs.preflightWithoutBluetooth
            ) {
                instanceOf<TurnOnBluetoothRoute>(
                    TurnOnBluetoothRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<TurnOnBluetoothRoute>()
                )
            },
            Triple(
                "'Preflight (Bluetooth permission denied)' -> BluetoothPermissionDeniedRoute",
                HolderSessionStateStubs.preflightBluetoothPermissionDenied
            ) {
                instanceOf<BluetoothPermissionDeniedRoute>(
                    BluetoothPermissionDeniedRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<BluetoothPermissionDeniedRoute>()
                )
            },
            Triple(
                "'Preflight (Bluetooth permission permanently denied)' -> BluetoothPermissionSettingsRoute",
                HolderSessionStateStubs.preflightBluetoothPermissionPermanentlyDenied
            ) {
                instanceOf<BluetoothPermissionSettingsRoute>(
                    BluetoothPermissionSettingsRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<BluetoothPermissionSettingsRoute>()
                )
            },
            Triple(
                "'Preflight (Bluetooth enable denied)' -> DeviceBleDeniedRoute",
                HolderSessionStateStubs.preflightBluetoothEnableDenied
            ) {
                instanceOf<DeviceBleDeniedRoute>(
                    DeviceBleDeniedRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<DeviceBleDeniedRoute>()
                )
            },
            Triple(
                "'AwaitingUserConsent' -> AwaitingUserConsent",
                HolderSessionStateStubs.awaitingUserConsentStub
            ) {
                instanceOf<HolderConsentRoute>(
                    HolderConsentRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<HolderConsentRoute>()
                )
            },
            Triple(
                "'PresentingEngagement' -> QrCodeRoute",
                HolderSessionStateStubs.presentingEngagementStub
            ) {
                instanceOf<QrCodeRoute>(
                    QrCodeRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<QrCodeRoute>()
                )
            },
            Triple(
                "'AwaitingVerifierResolution' -> LoadingRoute(SharingDetails)",
                HolderSessionState.AwaitingVerifierResolution()
            ) {
                equalTo(
                    LoadingRoute(LoadingScreenType.SharingDetails)
                ).matches(
                    currentBackStackEntry?.toRoute<LoadingRoute>()
                )
            },
            Triple(
                "'ProcessingResponse' -> LoadingRoute(SharingDetails)",
                HolderSessionState.ProcessingResponse()
            ) {
                equalTo(
                    LoadingRoute(LoadingScreenType.SharingDetails)
                ).matches(
                    currentBackStackEntry?.toRoute<LoadingRoute>()
                )
            },
            Triple(
                "'ProcessingEstablishment' -> LoadingRoute(GettingDetails)",
                HolderSessionState.ProcessingEstablishment()
            ) {
                equalTo(
                    LoadingRoute(LoadingScreenType.GettingDetails)
                ).matches(
                    currentBackStackEntry?.toRoute<LoadingRoute>()
                )
            },
            Triple(
                "Failure: Bluetooth connection error -> BtConnectionErrorRoute",
                HolderSessionState.Complete.Failed(
                    SessionError(
                        "This is a unit test",
                        BluetoothDisconnectedException(
                            "This is a bluetooth exception",
                            Exception()
                        )
                    )
                )
            ) {
                instanceOf<BtConnectionErrorRoute>(
                    BtConnectionErrorRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<BtConnectionErrorRoute>()
                )
            },
            Triple(
                "Failure: Unrecoverable Bluetooth prerequisite",
                HolderSessionStateStubs.restrictedBluetoothFailure
            ) {
                instanceOf<BleRestrictedRoute>(
                    BleRestrictedRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<BleRestrictedRoute>()
                )
            },
            Triple(
                "Failure: Bluetooth turned off",
                HolderSessionStateStubs.bluetoothOffFailure
            ) {
                instanceOf<BleOffHolderErrorRoute>(
                    BleOffHolderErrorRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<BleOffHolderErrorRoute>()
                )
            },
            Triple(
                "Failure: Generic -> Unrecoverable error",
                HolderSessionState.Complete.Failed(
                    SessionError(
                        "",
                        Exception()
                    )
                )
            ) {
                instanceOf<GenericHolderErrorRoute>(
                    GenericHolderErrorRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<GenericHolderErrorRoute>()
                )
            },
            Triple(
                "'Complete.Success(UnfulfillableRequest)' -> HolderSuccessRoute",
                HolderSessionState.Complete.Success(
                    HolderSessionState.Complete.SuccessReason.UnfulfillableRequest
                )
            ) {
                instanceOf<UnfulfillableErrorRoute>(
                    UnfulfillableErrorRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<UnfulfillableErrorRoute>()
                )
            },
            Triple(
                "'Complete.Success(Denied)' -> HolderSuccessRoute(immediatelyReset = true)",
                HolderSessionState.Complete.Success(
                    HolderSessionState.Complete.SuccessReason.Denied
                )
            ) {
                equalTo(HolderSuccessRoute(immediatelyReset = true)).matches(
                    currentBackStackEntry?.toRoute<HolderSuccessRoute>()
                )
            },
            Triple(
                "'Complete.Cancelled' -> HolderCancellationScreenRoute",
                HolderSessionState.Complete.Cancelled
            ) {
                instanceOf<HolderCancellationScreenRoute>(
                    HolderCancellationScreenRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<HolderCancellationScreenRoute>()
                )
            },
            Triple(
                "'Complete.Success(Approved)' -> AwaitingVerifierResolutionRoute",
                HolderSessionState.Complete.Success(
                    HolderSessionState.Complete.SuccessReason.Approved
                )
            ) {
                instanceOf<AwaitingVerifierResolutionRoute>(
                    AwaitingVerifierResolutionRoute::class.java
                ).matches(
                    currentBackStackEntry?.toRoute<AwaitingVerifierResolutionRoute>()
                )
            }
        )

    override fun provideValues(context: Context?): List<TestParameters.TestParametersValues?> =
        inputs.map { (name, state, assertion) ->
            TestParameters.TestParametersValues.builder()
                .name(name)
                .addParameter("state", state)
                .addParameter("assertion", assertion)
                .build()
        }
}
