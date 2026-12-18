package uk.gov.onelogin.sharing.bluetooth.internal.core

import android.bluetooth.BluetoothProfile
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import uk.gov.logging.api.v3.MemorisedLogger

class GattStatusTest {
    private val logger = MemorisedLogger()

    @Test
    fun `describe returns name for known status codes`() {
        assertEquals("0 (GATT_SUCCESS)", GattStatus.describe(0))
        assertEquals("1 (GATT_INVALID_HANDLE)", GattStatus.describe(1))
        assertEquals("10 (GATT_NOT_FOUND)", GattStatus.describe(10))
        assertEquals("19 (GATT_CONN_TERMINATE_PEER_USER)", GattStatus.describe(19))
        assertEquals("133 (GATT_ERROR (generic))", GattStatus.describe(133))
        assertEquals("257 (GATT_FAILURE)", GattStatus.describe(257))
    }

    @Test
    fun `describe returns combined name for code 8`() {
        assertEquals(
            "8 (GATT_INSUFFICIENT_AUTHORIZATION / GATT_CONN_TIMEOUT)",
            GattStatus.describe(8)
        )
    }

    @Test
    fun `describe returns UNKNOWN for unmapped status codes`() {
        assertEquals("999 (UNKNOWN)", GattStatus.describe(999))
        assertEquals("-1 (UNKNOWN)", GattStatus.describe(-1))
    }

    @Test
    fun `describeState returns name for known connection states`() {
        assertEquals(
            "${BluetoothProfile.STATE_DISCONNECTED} (DISCONNECTED)",
            GattStatus.describeState(BluetoothProfile.STATE_DISCONNECTED)
        )
        assertEquals(
            "${BluetoothProfile.STATE_CONNECTING} (CONNECTING)",
            GattStatus.describeState(BluetoothProfile.STATE_CONNECTING)
        )
        assertEquals(
            "${BluetoothProfile.STATE_CONNECTED} (CONNECTED)",
            GattStatus.describeState(BluetoothProfile.STATE_CONNECTED)
        )
        assertEquals(
            "${BluetoothProfile.STATE_DISCONNECTING} (DISCONNECTING)",
            GattStatus.describeState(BluetoothProfile.STATE_DISCONNECTING)
        )
    }

    @Test
    fun `describeState returns UNKNOWN for unmapped states`() {
        assertEquals("42 (UNKNOWN)", GattStatus.describeState(42))
    }

    @Test
    fun `log writes message for success status`() {
        GattStatus.log(logger, "tag", 0, "success message")

        assertEquals(1, logger.size)
        assertTrue(logger.contains("success message"))
    }

    @Test
    fun `log writes message for failure status`() {
        GattStatus.log(logger, "tag", 133, "failure message")

        assertEquals(1, logger.size)
        assertTrue(logger.contains("failure message"))
    }
}
