package uk.gov.onelogin.sharing.orchestration.holder.session

import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothStateException
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc.PeripheralBluetoothTransportError
import uk.gov.onelogin.sharing.orchestration.session.SessionError
import uk.gov.onelogin.sharing.orchestration.session.SessionErrorReason

/**
 * Maps an internal [SessionError] to the [FailureCategory] shown to the user.
 *
 * Errors without a dedicated mapping are [FailureCategory.Generic].
 */
internal fun SessionError.toFailureCategory(): FailureCategory = when (val reason = reason) {
    is SessionErrorReason.InvalidBluetoothState -> reason.toFailureCategory()
    SessionErrorReason.CannotSendMessage -> FailureCategory.BluetoothConnection
    else -> FailureCategory.Generic
}

private fun SessionErrorReason.InvalidBluetoothState.toFailureCategory(): FailureCategory =
    when ((cause as? PeripheralBluetoothStateException)?.error) {
        PeripheralBluetoothTransportError.BLUETOOTH_TURNED_OFF ->
            FailureCategory.BluetoothTurnedOff

        PeripheralBluetoothTransportError.BLUETOOTH_PERMISSION_MISSING ->
            FailureCategory.BluetoothPermissionsRevoked

        PeripheralBluetoothTransportError.EXCEEDED_MAX_BUFFER_SIZE -> FailureCategory.Generic

        else -> FailureCategory.BluetoothConnection
    }
