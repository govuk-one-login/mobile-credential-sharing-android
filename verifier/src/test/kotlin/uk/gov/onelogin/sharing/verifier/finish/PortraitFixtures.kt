package uk.gov.onelogin.sharing.verifier.finish

import java.util.Base64

internal object PortraitFixtures {
    /** A valid 1x1 pixel PNG. */
    val PNG: ByteArray = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="
    )

    /** Starts with the PNG signature, but is not a decodable image. */
    val CORRUPT_PNG: ByteArray = byteArrayOf(
        0x89.toByte(),
        0x50,
        0x4E,
        0x47,
        0x0D,
        0x0A,
        0x1A,
        0x0A,
        0x00
    )
}
