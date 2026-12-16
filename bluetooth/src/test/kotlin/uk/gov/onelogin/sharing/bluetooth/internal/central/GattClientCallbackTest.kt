package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.os.Build
import io.mockk.mockk
import java.util.UUID
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.gov.logging.api.v3.MemorisedLogger

@RunWith(RobolectricTestRunner::class)
@Suppress("DEPRECATION")
internal class GattClientCallbackTest {
    private val emittedEvents = mutableListOf<GattEvent>()
    private val callback = GattClientCallback({ emittedEvents.add(it) }, MemorisedLogger())
    private val bluetoothGatt = mockk<BluetoothGatt>(relaxed = true)
    private val characteristic = BluetoothGattCharacteristic(
        UUID.randomUUID(),
        BluetoothGattCharacteristic.PROPERTY_NOTIFY,
        BluetoothGattCharacteristic.PERMISSION_READ
    )

    @Config(sdk = [Build.VERSION_CODES.S])
    @Test
    fun `legacy onCharacteristicChanged emits CharacteristicChanged below API 33`() {
        val value = byteArrayOf(0x01, 0x02, 0x03)
        characteristic.value = value

        callback.onCharacteristicChanged(bluetoothGatt, characteristic)

        assertEquals(1, emittedEvents.size)
        val event = emittedEvents.single() as GattEvent.CharacteristicChanged
        assertEquals(bluetoothGatt, event.gatt)
        assertEquals(characteristic, event.characteristic)
        assertContentEquals(value, event.value)
    }

    @Config(sdk = [Build.VERSION_CODES.S])
    @Test
    fun `legacy onCharacteristicChanged copies the characteristic value`() {
        val value = byteArrayOf(0x01, 0x02, 0x03)
        characteristic.value = value

        callback.onCharacteristicChanged(bluetoothGatt, characteristic)

        // The platform reuses the characteristic buffer for subsequent notifications.
        value.fill(0x7F)
        characteristic.value = byteArrayOf(0x09)

        val event = emittedEvents.single() as GattEvent.CharacteristicChanged
        assertContentEquals(byteArrayOf(0x01, 0x02, 0x03), event.value)
    }

    @Config(sdk = [Build.VERSION_CODES.S])
    @Test
    fun `legacy onCharacteristicChanged emits empty value when characteristic value is null`() {
        callback.onCharacteristicChanged(bluetoothGatt, characteristic)

        val event = emittedEvents.single() as GattEvent.CharacteristicChanged
        assertContentEquals(byteArrayOf(), event.value)
    }

    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    @Test
    fun `legacy onCharacteristicChanged is ignored on API 33 and above`() {
        characteristic.value = byteArrayOf(0x01, 0x02, 0x03)

        callback.onCharacteristicChanged(bluetoothGatt, characteristic)

        assertTrue(emittedEvents.isEmpty())
    }

    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    @Test
    fun `onCharacteristicChanged with value emits CharacteristicChanged on API 33 and above`() {
        val value = byteArrayOf(0x01, 0x02, 0x03)

        callback.onCharacteristicChanged(bluetoothGatt, characteristic, value)

        val event = emittedEvents.single() as GattEvent.CharacteristicChanged
        assertContentEquals(value, event.value)
    }
}
