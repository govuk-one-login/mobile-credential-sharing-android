package uk.gov.onelogin.sharing.verifier.finish

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortraitImageValidatorTest {

    @Test
    fun `accepts JPEG signatures`() {
        listOf(0xE0, 0xE1, 0xEE, 0xDB).forEach { marker ->
            assertTrue(
                PortraitImageValidator.isSupportedImage(
                    bytesOf(0xFF, 0xD8, 0xFF, marker, 0x00)
                ),
                "Expected JPEG marker ${marker.toString(16)} to be accepted"
            )
        }
    }

    @Test
    fun `accepts JFIF signature`() {
        assertTrue(
            PortraitImageValidator.isSupportedImage(
                bytesOf(0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01)
            )
        )
    }

    @Test
    fun `accepts PNG signature`() {
        assertTrue(
            PortraitImageValidator.isSupportedImage(
                bytesOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
            )
        )
    }

    @Test
    fun `rejects GIF`() {
        assertFalse(PortraitImageValidator.isSupportedImage("GIF89a".toByteArray()))
    }

    @Test
    fun `rejects WebP`() {
        assertFalse(
            PortraitImageValidator.isSupportedImage("RIFF....WEBP".toByteArray())
        )
    }

    @Test
    fun `rejects arbitrary bytes`() {
        assertFalse(PortraitImageValidator.isSupportedImage(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun `rejects empty bytes`() {
        assertFalse(PortraitImageValidator.isSupportedImage(byteArrayOf()))
    }

    @Test
    fun `rejects truncated signatures`() {
        assertFalse(PortraitImageValidator.isSupportedImage(bytesOf(0xFF, 0xD8)))
        assertFalse(
            PortraitImageValidator.isSupportedImage(bytesOf(0x89, 0x50, 0x4E, 0x47))
        )
    }

    private fun bytesOf(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
}
