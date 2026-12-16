package uk.gov.onelogin.sharing.orchestration.holder.session

import com.google.testing.junit.testparameterinjector.KotlinTestParameters.testValues
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothStateException
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothTransportError
import uk.gov.onelogin.sharing.orchestration.exceptions.BluetoothDisconnectedException
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.AwaitingUserConsent
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.AwaitingVerifierResolution
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Cancelled
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed.FailureReason.BLUETOOTH_CONNECTION_ERROR
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed.FailureReason.BLUETOOTH_RESTRICTED
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed.FailureReason.BLUETOOTH_TURNED_OFF
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed.FailureReason.GENERIC
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Success
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.NotStarted
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Preflight
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.ProcessingEstablishment
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.ProcessingResponse
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.ReadyToPresent
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.api.state.CameraState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites

@RunWith(TestParameterInjector::class)
class HolderSessionStateTest {

    @Test
    fun `Certain states are cancellable by the User`(
        @TestParameter state: HolderSessionState = testValues(
            AwaitingUserConsent(mockk(relaxed = true), mockk(relaxed = true)),
            ProcessingEstablishment(),
            Preflight(listOf()),
            HolderSessionStateStubs.presentingEngagementStub
        )
    ) {
        assertTrue {
            state.userCanCancel()
        }
    }

    @Test
    fun `Certain states cannot be cancelled by the User`(
        @TestParameter state: HolderSessionState = testValues(
            Cancelled,
            Failed(mockk(relaxed = true)),
            NotStarted,
            ReadyToPresent,
            Success(),
            ProcessingResponse(),
            AwaitingVerifierResolution(),
            HolderSessionState.SendingTermination
        )
    ) {
        assertFalse {
            state.userCanCancel()
        }
    }

    @Test
    fun `AwaitingUserConsent requires cancellation confirmation`() {
        assertTrue {
            AwaitingUserConsent(mockk(relaxed = true), mockk(relaxed = true))
                .shouldConfirmCancellation()
        }
    }

    @Test
    fun `Cancellable states other than AwaitingUserConsent do not hide the close button`(
        @TestParameter state: HolderSessionState = testValues(
            ProcessingEstablishment(),
            Preflight(listOf()),
            HolderSessionStateStubs.presentingEngagementStub
        )
    ) {
        assertFalse {
            state.hideCloseButton()
        }
    }

    @Test
    fun `AwaitingUserConsent is cancellable but hides the close button`() {
        val state = AwaitingUserConsent(mockk(relaxed = true), mockk(relaxed = true))

        assertTrue { state.userCanCancel() }
        assertTrue { state.hideCloseButton() }
    }

    @Test
    fun `Preflight after denying Bluetooth is cancellable but hides the close button`() {
        val state = Preflight(
            missingPrerequisites = listOf(
                MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
            ),
            enableBluetoothDenied = true
        )

        assertTrue { state.userCanCancel() }
        assertTrue { state.hideCloseButton() }
    }

    @Test
    fun `Preflight after permanent permission denied is cancellable but hides the close button`() {
        val state = HolderSessionStateStubs.preflightBluetoothPermissionPermanentlyDenied

        assertTrue { state.userCanCancel() }
        assertFalse { state.shouldConfirmCancellation() }
        assertTrue { state.hideCloseButton() }
    }

    @Test
    fun `Preflight shows the close button before Bluetooth has been denied`() {
        val state = Preflight(
            missingPrerequisites = listOf(
                MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
            )
        )

        assertFalse { state.hideCloseButton() }
    }

    @Test
    fun `Sharing details states have no cancel behaviour and hide the close button`(
        @TestParameter state: HolderSessionState = testValues(
            ProcessingResponse(),
            AwaitingVerifierResolution()
        )
    ) {
        assertFalse { state.userCanCancel() }
        assertTrue { state.hideCloseButton() }
        assertTrue { state.blocksSystemBack() }
    }

    @Test
    fun `Cancellable and non-loading states do not block system back`(
        @TestParameter state: HolderSessionState = testValues(
            ProcessingEstablishment(),
            Preflight(listOf()),
            HolderSessionStateStubs.presentingEngagementStub,
            AwaitingUserConsent(mockk(relaxed = true), mockk(relaxed = true)),
            NotStarted,
            Success()
        )
    ) {
        assertFalse { state.blocksSystemBack() }
    }

    @Test
    fun `blocksSystemBack is driven by the ProgressPresentation`() {
        val cancellable = ProgressPresentation(
            phase = ProgressPresentation.Phase.SharingDetails,
            isCancellable = true,
            showCloseButton = false
        )
        val notCancellable = cancellable.copy(isCancellable = false)

        assertFalse { ProcessingResponse(cancellable).blocksSystemBack() }
        assertTrue { ProcessingResponse(notCancellable).blocksSystemBack() }
    }

    @Test
    fun `Loading-screen cancellability is driven by the ProgressPresentation`() {
        val cancellable = ProgressPresentation(
            phase = ProgressPresentation.Phase.SharingDetails,
            isCancellable = true,
            showCloseButton = false
        )
        val notCancellable = cancellable.copy(isCancellable = false)

        assertTrue { ProcessingResponse(cancellable).userCanCancel() }
        assertTrue { AwaitingVerifierResolution(cancellable).userCanCancel() }
        assertFalse { ProcessingResponse(notCancellable).userCanCancel() }
        assertFalse { AwaitingVerifierResolution(notCancellable).userCanCancel() }
    }

    @Test
    fun `Loading-screen close-button visibility is driven by the ProgressPresentation`() {
        val closeShown = ProgressPresentation(
            phase = ProgressPresentation.Phase.GettingDetails,
            isCancellable = true,
            showCloseButton = true
        )
        val closeHidden = closeShown.copy(showCloseButton = false)

        assertFalse { ProcessingEstablishment(closeShown).hideCloseButton() }
        assertTrue { ProcessingEstablishment(closeHidden).hideCloseButton() }
    }

    @Test
    fun `Preflight does not require cancellation confirmation`() {
        assertFalse {
            Preflight(listOf()).shouldConfirmCancellation()
        }
    }

    @Test
    fun `Preflight requires Bluetooth enabling when Bluetooth is powered off`() {
        assertTrue {
            HolderSessionStateStubs.preflightWithoutBluetooth.requiresBluetoothEnabled()
        }
    }

    @Test
    fun `Preflight does not require Bluetooth enabling for missing prerequisites`() {
        assertFalse { Preflight(listOf()).requiresBluetoothEnabled() }
    }

    @Test
    fun `Preflight does not require Bluetooth enabling when permission denied`() {
        assertFalse {
            HolderSessionStateStubs.preflightWithBluetooth(BluetoothState.PermissionNotGranted)
                .requiresBluetoothEnabled()
        }
    }

    @Test
    fun `Preflight does not require Bluetooth enabling when permission denied permanently`() {
        assertFalse {
            HolderSessionStateStubs.preflightWithBluetooth(
                BluetoothState.PermissionDeniedPermanently
            )
                .requiresBluetoothEnabled()
        }
    }

    @Test
    fun `Failed is an unrecoverable Bluetooth prerequisite when Bluetooth is restricted`() {
        val failed = Failed(
            SessionError(
                "Device cannot perform journey",
                SessionErrorReason.UnrecoverablePrerequisite(
                    MissingPrerequisites.Bluetooth(BluetoothState.Restricted)
                )
            )
        )
        assertEquals(BLUETOOTH_RESTRICTED, failed.analyseFailureReason())
    }

    @Test
    fun `Failed is an unrecoverable Bluetooth prerequisite when Bluetooth is unsupported`() {
        val failed = Failed(
            SessionError(
                "Device cannot perform journey",
                SessionErrorReason.UnrecoverablePrerequisite(
                    MissingPrerequisites.Bluetooth(BluetoothState.Unsupported)
                )
            )
        )
        assertEquals(BLUETOOTH_RESTRICTED, failed.analyseFailureReason())
    }

    @Test
    fun `Failed is not an unrecoverable Bluetooth prerequisite when Bluetooth is recoverable`() {
        val failed = Failed(
            SessionError(
                "Device cannot perform journey",
                SessionErrorReason.UnrecoverablePrerequisite(
                    MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
                )
            )
        )
        assertIs<SessionErrorReason.UnrecoverablePrerequisite>(failed.sessionReason)
        assertEquals(GENERIC, failed.analyseFailureReason())
    }

    @Test
    fun `Failed returns bluetooth disconnected state when Bluetooth error is disconnected`() {
        val failed = Failed(
            SessionError(
                "Device cannot perform journey",
                SessionErrorReason.UnrecoverableThrowable(
                    BluetoothDisconnectedException("", Throwable())
                )
            )
        )
        assertIs<SessionErrorReason.UnrecoverableThrowable>(failed.sessionReason)
        assertEquals(BLUETOOTH_CONNECTION_ERROR, failed.analyseFailureReason())
    }

    @Test
    fun `Failed returns bluetooth turned off state when Bluetooth is turned off error state`() {
        val failed = Failed(
            SessionError(
                "Device cannot perform journey",
                SessionErrorReason.InvalidBluetoothState(
                    PeripheralBluetoothStateException(
                        PeripheralBluetoothTransportError.BLUETOOTH_TURNED_OFF
                    )
                )
            )
        )
        assertIs<SessionErrorReason.InvalidBluetoothState>(failed.sessionReason)
        assertEquals(BLUETOOTH_TURNED_OFF, failed.analyseFailureReason())
    }

    @Test
    fun `A Camera prerequisite failure emits Failed`() {
        val failed = Failed(
            SessionError(
                "Device cannot perform journey",
                SessionErrorReason.UnrecoverablePrerequisite(
                    MissingPrerequisites.Camera(CameraState.Restricted)
                )
            )
        )
        assertIs<SessionErrorReason.UnrecoverablePrerequisite>(failed.sessionReason)
        assertEquals(GENERIC, failed.analyseFailureReason())
    }

    @Test
    fun `A generic throwable failure emits Failed`() {
        val failed = Failed(
            SessionError(
                "Something went wrong",
                SessionErrorReason.UnrecoverableThrowable(Exception())
            )
        )
        assertIs<SessionErrorReason.UnrecoverableThrowable>(failed.sessionReason)
        assertEquals(GENERIC, failed.analyseFailureReason())
    }

    @Test
    fun `Preflight requires Bluetooth permission when permission not granted`() {
        assertTrue {
            HolderSessionStateStubs.preflightBluetoothPermissionDenied.requiresBluetoothPermission()
        }
    }

    @Test
    fun `Preflight requires Bluetooth enabling after denial when Bluetooth is still powered off`() {
        assertTrue {
            HolderSessionStateStubs.preflightBluetoothEnableDenied
                .requiresBluetoothEnabledAfterDenial()
        }
    }

    @Test
    fun `Preflight requires Bluetooth permission from settings when permanently denied`() {
        assertTrue {
            HolderSessionStateStubs.preflightBluetoothPermissionPermanentlyDenied
                .requiresBluetoothPermissionFromSettings()
        }
    }

    @Test
    fun `Preflight does not require Bluetooth permission from settings otherwise`(
        @TestParameter state: Preflight = testValues(
            HolderSessionStateStubs.preflightWithoutBluetooth,
            HolderSessionStateStubs.preflightBluetoothPermissionDenied,
            HolderSessionStateStubs.preflightBluetoothEnableDenied,
            HolderSessionStateStubs.preflightWithBluetooth(BluetoothState.PermissionUndetermined)
        )
    ) {
        assertFalse { state.requiresBluetoothPermissionFromSettings() }
    }

    @Test
    fun `Preflight does not require Bluetooth permission for missing prerequisites`() {
        assertFalse { Preflight(listOf()).requiresBluetoothPermission() }
    }

    @Test
    fun `Preflight does not require Bluetooth permission when Bluetooth is powered off`() {
        assertFalse {
            HolderSessionStateStubs.preflightWithoutBluetooth.requiresBluetoothPermission()
        }
    }

    @Test
    fun `Preflight does not require Bluetooth enabling after denial by default`() {
        assertFalse {
            HolderSessionStateStubs.preflightWithoutBluetooth.requiresBluetoothEnabledAfterDenial()
        }
    }

    @Test
    fun `Preflight does not require Bluetooth permission when permission denied permanently`() {
        assertFalse {
            HolderSessionStateStubs.preflightWithBluetooth(
                BluetoothState.PermissionDeniedPermanently
            )
                .requiresBluetoothPermission()
        }
    }

    @Test
    fun `Preflight does not require Bluetooth enabling after denial without powered off Bluetooth`(
        @TestParameter state: BluetoothState = testValues(
            BluetoothState.PermissionNotGranted,
            BluetoothState.PermissionUndetermined,
            BluetoothState.PermissionDeniedPermanently
        )
    ) {
        assertFalse {
            HolderSessionStateStubs.preflightWithBluetooth(state)
                .copy(enableBluetoothDenied = true)
                .requiresBluetoothEnabledAfterDenial()
        }
    }
}
