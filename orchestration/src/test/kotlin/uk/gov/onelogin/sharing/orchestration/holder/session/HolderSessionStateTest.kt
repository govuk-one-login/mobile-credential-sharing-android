package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Complete.Failed
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState.Preflight
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.api.state.CameraState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites

class HolderSessionStateTest {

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
        assertTrue { failed.isUnrecoverableBluetoothPrerequisite() }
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
        assertTrue { failed.isUnrecoverableBluetoothPrerequisite() }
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
        assertFalse { failed.isUnrecoverableBluetoothPrerequisite() }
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
        assertFalse { failed.isUnrecoverableBluetoothPrerequisite() }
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
        assertFalse { failed.isUnrecoverableBluetoothPrerequisite() }
    }
}
