package uk.gov.onelogin.sharing.bluetooth.internal.central

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothStatusCodes
import android.os.Build
import android.os.DeadObjectException
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.gov.onelogin.sharing.bluetooth.internal.core.AndroidGattWriter

@RunWith(RobolectricTestRunner::class)
class AndroidGattWriterTest {
    private val writer = AndroidGattWriter()

    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    @Test
    fun `writeCharacteristic and returns true on SUCCESS - modern API`() {
        val gatt = mockk<BluetoothGatt>()
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val value = byteArrayOf(0x01)

        every {
            gatt.writeCharacteristic(
                characteristic,
                value,
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            )
        } returns BluetoothStatusCodes.SUCCESS

        val result = writer.writeCharacteristic(gatt, characteristic, value)

        assertTrue(result)
    }

    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    @Test
    fun `writeCharacteristic returns false on non-SUCCESS - modern API`() {
        val gatt = mockk<BluetoothGatt>()
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val value = byteArrayOf(0x01)

        every {
            gatt.writeCharacteristic(
                characteristic,
                value,
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            )
        } returns BluetoothStatusCodes.ERROR_UNKNOWN

        val result = writer.writeCharacteristic(gatt, characteristic, value)

        assertFalse(result)
    }

    @Suppress("DEPRECATION")
    @Config(sdk = [Build.VERSION_CODES.S])
    @Test
    fun `writeCharacteristic returns true on successful write - deprecated API`() {
        val gatt = mockk<BluetoothGatt>()
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val value = byteArrayOf(0x01)

        every { gatt.writeCharacteristic(characteristic) } returns true

        val result = writer.writeCharacteristic(gatt, characteristic, value)

        assertTrue(result)
    }

    @Suppress("DEPRECATION")
    @Config(sdk = [Build.VERSION_CODES.S])
    @Test
    fun `writeCharacteristic returns false on failed write - deprecated API`() {
        val gatt = mockk<BluetoothGatt>()
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val value = byteArrayOf(0x01)

        every { gatt.writeCharacteristic(characteristic) } returns false

        val result = writer.writeCharacteristic(gatt, characteristic, value)

        assertFalse(result)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `notifyClientCharacteristic returns true on successful write`() {
        val result = configureNotifyClientCharacteristic(BluetoothStatusCodes.SUCCESS)
        assertTrue(result)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `notifyClientCharacteristic returns false on unsuccessful write`() {
        val result =
            configureNotifyClientCharacteristic(BluetoothStatusCodes.ERROR_GATT_WRITE_NOT_ALLOWED)
        assertFalse(result)
    }

    @Suppress("DEPRECATION")
    @Test
    @Config(sdk = [Build.VERSION_CODES.S])
    fun `notifyClientCharacteristic returns true on successful write - deprecated api`() {
        val result =
            configureNotifyClientCharacteristic(BluetoothStatusCodes.SUCCESS)
        assertTrue(result)
    }

    @Suppress("DEPRECATION")
    @Test
    @Config(sdk = [Build.VERSION_CODES.S])
    fun `notifyClientCharacteristic returns false on unsuccessful write - deprecated api`() {
        val result =
            configureNotifyClientCharacteristic(BluetoothStatusCodes.ERROR_GATT_WRITE_NOT_ALLOWED)
        assertFalse(result)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `notifyClientCharacteristic returns false on DeadObjectException`() {
        assertFalse(notifyThrowing(DeadObjectException()))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `notifyClientCharacteristic returns false on RuntimeException caused by DeadObject`() {
        assertFalse(notifyThrowing(RuntimeException(DeadObjectException())))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S])
    fun `notifyClientCharacteristic returns false on DeadObjectException - deprecated api`() {
        assertFalse(notifyThrowing(RuntimeException(DeadObjectException())))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `notifyClientCharacteristic rethrows unrelated RuntimeException`() {
        val exception = IllegalStateException("exception")

        val thrown = assertThrows(IllegalStateException::class.java) {
            notifyThrowing(exception)
        }

        assertSame(exception, thrown)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `notifyClientCharacteristic rethrows RuntimeException with unrelated cause`() {
        val exception = RuntimeException(IllegalArgumentException("exception"))

        val thrown = assertThrows(RuntimeException::class.java) {
            notifyThrowing(exception)
        }

        assertSame(exception, thrown)
    }

    @Suppress("DEPRECATION")
    private fun notifyThrowing(throwable: Throwable): Boolean {
        val server = mockk<BluetoothGattServer>()
        val device = mockk<BluetoothDevice>()
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val value = byteArrayOf(0x02)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            every {
                server.notifyCharacteristicChanged(device, characteristic, false, value)
            } throws throwable
        } else {
            every {
                server.notifyCharacteristicChanged(device, characteristic, false)
            } throws throwable
        }

        return writer.notifyAndWriteToClientCharacteristic(server, device, characteristic, value)
    }

    @Suppress("DEPRECATION")
    private fun configureNotifyClientCharacteristic(notificationResponse: Int): Boolean {
        val gatt = mockk<BluetoothGattServer>()
        val device = mockk<BluetoothDevice>()
        val characteristic = mockk<BluetoothGattCharacteristic>(relaxed = true)
        val value = byteArrayOf(0x02)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            every {
                gatt.notifyCharacteristicChanged(device, characteristic, false, value)
            } returns notificationResponse
        } else {
            every {
                gatt.notifyCharacteristicChanged(device, characteristic, false)
            } returns (notificationResponse == BluetoothStatusCodes.SUCCESS)
        }

        val result =
            writer.notifyAndWriteToClientCharacteristic(gatt, device, characteristic, value)
        return result
    }
}
