package uk.gov.onelogin.sharing.orchestration.holder.session

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothStateException
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothTransportError
import uk.gov.onelogin.sharing.orchestration.exceptions.BluetoothDisconnectedException
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason

@RunWith(TestParameterInjector::class)
class FailureCategoryMapperTest {

    @Test
    fun `An unexpected disconnection maps to BluetoothConnection`() = assertCategory(
        expected = FailureCategory.BluetoothConnection,
        reason = SessionErrorReason.InvalidBluetoothState(
            BluetoothDisconnectedException("Disconnected", Exception())
        )
    )

    @Test
    fun `Failing to send a message maps to BluetoothConnection`() = assertCategory(
        expected = FailureCategory.BluetoothConnection,
        reason = SessionErrorReason.CannotSendMessage
    )

    @Test
    fun `Transport errors map to the expected category`(
        @TestParameter transportError: PeripheralBluetoothTransportError
    ) {
        val expected = when (transportError) {
            PeripheralBluetoothTransportError.BLUETOOTH_TURNED_OFF ->
                FailureCategory.BluetoothTurnedOff

            PeripheralBluetoothTransportError.BLUETOOTH_PERMISSION_MISSING ->
                FailureCategory.BluetoothPermissionsRevoked

            PeripheralBluetoothTransportError.EXCEEDED_MAX_BUFFER_SIZE -> FailureCategory.Generic

            else -> FailureCategory.BluetoothConnection
        }

        assertCategory(
            expected = expected,
            reason = SessionErrorReason.InvalidBluetoothState(
                PeripheralBluetoothStateException(transportError)
            )
        )
    }

    @Test
    fun `Other errors map to UnexpectedProblem`() = assertCategory(
        expected = FailureCategory.Generic,
        reason = SessionErrorReason.UnrecoverableThrowable(Exception())
    )

    private fun assertCategory(expected: FailureCategory, reason: SessionErrorReason) =
        assertEquals(
            expected = ResolutionPresentation(ResolutionResult.Failed(expected)),
            actual = HolderSessionState.Complete.Failed(
                SessionError("Unit test", reason)
            ).presentation
        )
}
