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

    private enum class Code(val code: Int, val label: String) {
        SUCCESS(BluetoothGatt.GATT_SUCCESS, "GATT_SUCCESS"),
        INVALID_HANDLE(0x01, "GATT_INVALID_HANDLE"),
        READ_NOT_PERMITTED(BluetoothGatt.GATT_READ_NOT_PERMITTED, "GATT_READ_NOT_PERMITTED"),
        WRITE_NOT_PERMITTED(BluetoothGatt.GATT_WRITE_NOT_PERMITTED, "GATT_WRITE_NOT_PERMITTED"),
        INVALID_PDU(0x04, "GATT_INVALID_PDU"),
        INSUFFICIENT_AUTHENTICATION(
            BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION,
            "GATT_INSUFFICIENT_AUTHENTICATION"
        ),
        REQUEST_NOT_SUPPORTED(
            BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED,
            "GATT_REQUEST_NOT_SUPPORTED"
        ),
        INVALID_OFFSET(BluetoothGatt.GATT_INVALID_OFFSET, "GATT_INVALID_OFFSET"),

        // 8 is GATT_INSUFFICIENT_AUTHORIZATION for ATT operations but is reported as a
        // connection timeout in onConnectionStateChange.
        INSUFFICIENT_AUTHORIZATION(
            BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION,
            "GATT_INSUFFICIENT_AUTHORIZATION / GATT_CONN_TIMEOUT"
        ),
        NOT_FOUND(0x0A, "GATT_NOT_FOUND"),
        INVALID_ATTRIBUTE_LENGTH(
            BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH,
            "GATT_INVALID_ATTRIBUTE_LENGTH"
        ),
        INSUFFICIENT_ENCRYPTION(
            BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION,
            "GATT_INSUFFICIENT_ENCRYPTION"
        ),
        CONNECTION_CONGESTED(
            BluetoothGatt.GATT_CONNECTION_CONGESTED,
            "GATT_CONNECTION_CONGESTED"
        ),
        CONN_TERMINATE_PEER_USER(19, "GATT_CONN_TERMINATE_PEER_USER"),
        CONN_TERMINATE_LOCAL_HOST(22, "GATT_CONN_TERMINATE_LOCAL_HOST"),
        CONN_LMP_TIMEOUT(34, "GATT_CONN_LMP_TIMEOUT"),
        CONN_FAIL_ESTABLISH(62, "GATT_CONN_FAIL_ESTABLISH"),
        ERROR(133, "GATT_ERROR (generic)"),
        FAILURE(257, "GATT_FAILURE");

        companion object {
            private val byCode = entries.associateBy(Code::code)

            fun fromCode(code: Int): Code? = byCode[code]
        }
    }

    fun describe(status: Int): String = "$status (${Code.fromCode(status)?.label ?: "UNKNOWN"})"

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
