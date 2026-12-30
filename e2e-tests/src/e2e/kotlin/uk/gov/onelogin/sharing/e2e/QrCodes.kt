package uk.gov.onelogin.sharing.e2e

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import java.awt.image.BufferedImage
import java.io.File
import java.util.Base64
import java.util.UUID
import javax.imageio.ImageIO
import uk.gov.onelogin.sharing.models.mdoc.cbor.CborMapper
import uk.gov.onelogin.sharing.models.mdoc.engagment.DeviceEngagementDto

/**
 * Reads and draws the QR codes the holder shows and the verifier scans.
 *
 * The app's own QR code code is tied to Android (`Bitmap`, the camera), so this uses ZXing on the
 * JVM. The QR content is read with the app's own `exchange-format` models.
 */
internal object QrCodes {
    private const val MDOC_SCHEME = "mdoc:"
    private const val POSTER_SCALE = 12
    private const val POSTER_MARGIN = 4
    private const val BLACK = 0x000000
    private const val WHITE = 0xFFFFFF

    /** Reads the QR code text from a screenshot. */
    fun decode(screenshot: File): String {
        val image = requireNotNull(ImageIO.read(screenshot)) { "Can't read ${screenshot.path}" }
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        val bitmap = BinaryBitmap(
            HybridBinarizer(RGBLuminanceSource(image.width, image.height, pixels))
        )
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true
        )
        return MultiFormatReader().decode(bitmap, hints).text
    }

    /** Draws [text] as a QR code image, large enough for the emulator camera to read. */
    fun render(text: String, file: File) {
        val matrix = QRCodeWriter().encode(
            text,
            BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(EncodeHintType.MARGIN to POSTER_MARGIN)
        )
        val image = BufferedImage(
            matrix.width * POSTER_SCALE,
            matrix.height * POSTER_SCALE,
            BufferedImage.TYPE_INT_RGB
        )
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val dark = matrix[x / POSTER_SCALE, y / POSTER_SCALE]
                image.setRGB(x, y, if (dark) BLACK else WHITE)
            }
        }
        ImageIO.write(image, "png", file)
    }

    /** The Bluetooth service UUID in the device engagement of a QR code the holder showed. */
    fun serviceUuid(qr: String): UUID {
        require(qr.startsWith(MDOC_SCHEME)) {
            "Not an mdoc QR code: ${qr.take(MDOC_SCHEME.length)}"
        }
        val engagement = CborMapper.default.readValue(
            Base64.getUrlDecoder().decode(qr.removePrefix(MDOC_SCHEME)),
            DeviceEngagementDto::class.java
        )
        return requireNotNull(engagement.getFirstPeripheralServerModeUuid()) {
            "The QR code has no Bluetooth service UUID"
        }
    }
}
