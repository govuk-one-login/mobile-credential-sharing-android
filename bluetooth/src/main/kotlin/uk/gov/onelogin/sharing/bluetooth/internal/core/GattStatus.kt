package uk.gov.onelogin.sharing.bluetooth.internal.core

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothProfile
import uk.gov.logging.api.v3.Logger
import uk.gov.onelogin.sharing.core.logger.LoggerException

/**
 * Human readable names for GATT status codes and connection states, so logs are not just
 * raw integers. Codes not exposed as `BluetoothGatt` constants are the ones commonly seen in
 * Android logcat (e.g. `133` is the generic `GATT_ERROR`).
 */
@Suppress("MagicNumber") // Raw GATT/HCI codes that have no BluetoothGatt constant.
internal object GattStatus {
    /** Logs at debug for `GATT_SUCCESS`, otherwise at error so failures stand out in logcat. */
    fun log(logger: Logger, tag: String, status: Int, message: String) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
            logger.debug(tag, message)
        } else {
            logger.error(tag, message, LoggerException(message))
        }
    }

    private val statusNames: Map<Int, String> = mapOf(
        BluetoothGatt.GATT_SUCCESS to "GATT_SUCCESS",
        0x01 to "GATT_INVALID_HANDLE",
        BluetoothGatt.GATT_READ_NOT_PERMITTED to "GATT_READ_NOT_PERMITTED",
        BluetoothGatt.GATT_WRITE_NOT_PERMITTED to "GATT_WRITE_NOT_PERMITTED",
        0x04 to "GATT_INVALID_PDU",
        BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION to "GATT_INSUFFICIENT_AUTHENTICATION",
        BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED to "GATT_REQUEST_NOT_SUPPORTED",
        BluetoothGatt.GATT_INVALID_OFFSET to "GATT_INVALID_OFFSET",
        // 8 is GATT_INSUFFICIENT_AUTHORIZATION for ATT operations but is reported as a
        // connection timeout in onConnectionStateChange.
        BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION to
            "GATT_INSUFFICIENT_AUTHORIZATION / GATT_CONN_TIMEOUT",
        0x0A to "GATT_NOT_FOUND",
        BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH to "GATT_INVALID_ATTRIBUTE_LENGTH",
        BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION to "GATT_INSUFFICIENT_ENCRYPTION",
        BluetoothGatt.GATT_CONNECTION_CONGESTED to "GATT_CONNECTION_CONGESTED",
        19 to "GATT_CONN_TERMINATE_PEER_USER",
        22 to "GATT_CONN_TERMINATE_LOCAL_HOST",
        34 to "GATT_CONN_LMP_TIMEOUT",
        62 to "GATT_CONN_FAIL_ESTABLISH",
        133 to "GATT_ERROR (generic)",
        257 to "GATT_FAILURE"
    )

    fun describe(status: Int): String = "$status (${statusNames[status] ?: "UNKNOWN"})"

    fun describeState(state: Int): String {
        val name = when (state) {
            BluetoothProfile.STATE_DISCONNECTED -> "DISCONNECTED"
            BluetoothProfile.STATE_CONNECTING -> "CONNECTING"
            BluetoothProfile.STATE_CONNECTED -> "CONNECTED"
            BluetoothProfile.STATE_DISCONNECTING -> "DISCONNECTING"
            else -> "UNKNOWN"
        }
        return "$state ($name)"
    }
}
