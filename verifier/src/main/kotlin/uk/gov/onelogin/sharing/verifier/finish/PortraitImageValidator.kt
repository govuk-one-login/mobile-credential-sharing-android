package uk.gov.onelogin.sharing.verifier.finish

/**
 * Checks that portrait bytes look like a JPEG or PNG image, the only formats supported by
 * GOV.UK Wallet photos.
 *
 * The portrait of an mdoc is a raw CBOR byte string, so no Base64 decoding is needed.
 *
 * No size limit is applied here: the bluetooth transport already caps the message size.
 */
@Suppress("MagicNumber")
internal object PortraitImageValidator {
    private val jpegSignature = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val pngSignature = byteArrayOf(
        0x89.toByte(),
        0x50,
        0x4E,
        0x47,
        0x0D,
        0x0A,
        0x1A,
        0x0A
    )

    fun isSupportedImage(bytes: ByteArray): Boolean =
        bytes.startsWith(jpegSignature) || bytes.startsWith(pngSignature)

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }
}
