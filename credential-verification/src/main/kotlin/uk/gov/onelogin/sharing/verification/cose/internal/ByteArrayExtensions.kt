package uk.gov.onelogin.sharing.verification.cose.internal

import javax.security.auth.x500.X500Principal
import uk.gov.onelogin.sharing.verification.cose.internal.path.BYTE_MASK
import uk.gov.onelogin.sharing.verification.cose.internal.path.LONG_FORM_FLAG
import uk.gov.onelogin.sharing.verification.cose.internal.path.LONG_FORM_LENGTH_MASK
import uk.gov.onelogin.sharing.verification.cose.internal.profile.NameAttribute
import uk.gov.onelogin.sharing.verification.cose.internal.profile.Tlv
import uk.gov.onelogin.sharing.verification.cose.internal.profile.Tlv.Companion.TAG_DER
import uk.gov.onelogin.sharing.verification.cose.internal.profile.Tlv.Companion.TAG_END
import uk.gov.onelogin.sharing.verification.cose.internal.profile.Tlv.Companion.TAG_SET
import uk.gov.onelogin.sharing.verification.cose.internal.profile.Tlv.Companion.atvsToNameAttributes

/**
 * Obtain the stored [NameAttribute] objects within the byte array.
 *
 * Example arrays that meet the expected structure include:
 *
 * - [X500Principal.getEncoded]
 *
 * Attributes maintain the [ByteArray]'s ordering. This is typically the most-significant first.
 *
 * @sample exampleAttributesFromDerOutput
 */
internal fun ByteArray.attributesFromDer(
    mappings: Map<String, String> = OID_NAMES
): List<NameAttribute> {
    val name = readTlvs().singleOrNull()?.takeIf { it.tag == TAG_DER }
        ?: throw IllegalArgumentException("Not an X.500 Name")

    return name.value.readTlvs()
        // remove values that don't have `0x31` as a tag
        .filter { (rdnTag, _) -> rdnTag == TAG_SET }
        .map { (_, rdnValue) -> rdnValue.readTlvs() }
        .flatMap { atvs -> atvs.atvsToNameAttributes(mappings) }
}

/**
 * Assumes that this [ByteArray] is represented as an Tag-Length-Value ([Tlv]) [List].
 */
internal fun ByteArray.readTlvs(): List<Tlv> {
    val out = mutableListOf<Tlv>()
    var index = 0
    val validLengthRange = LENGTH_MINIMUM..LENGTH_MAXIMUM

    while (index < size) {
        val tag = this[index++].toInt() and BYTE_MASK
        var len = this[index++].toInt() and BYTE_MASK
        if (len and LONG_FORM_FLAG != ZERO) {
            val n = len and LONG_FORM_LENGTH_MASK
            require(n in validLengthRange) { "Unsupported length" }
            len = ZERO
            repeat(n) { len = (len shl TLV_LEFT_SHIFT) or (this[index++].toInt() and TAG_END) }
        }
        require(index + len <= size) { "Truncated DER" }
        out += Tlv(tag, copyOfRange(index, index + len))
        index += len
    }
    return out
}

/**
 * @return The [NameAttribute.name] values when extracting the [attributesFromDer].
 * @sample exampleNameAttributesFromDer
 * @see attributesFromDer
 */
internal val ByteArray.nameAttributesFromDer: List<String>
    get() = attributesFromDer().map(NameAttribute::name)

@Suppress("UnusedPrivateProperty")
internal val exampleNameAttributesFromDer =
    """
    [C, O, CN]
    """.trimIndent()

@Suppress("UnusedPrivateProperty")
private val exampleAttributesFromDerOutput =
    """
    [C=GB, O=Org, CN=CommonName]
    """.trimIndent()

/**
 * [Map] of interested properties of the [X500Principal]. Acts as a conversion table
 * between numeric representation (Object Identifier) and the property names.
 */
internal val OID_NAMES = mapOf(
    "2.5.4.3" to "CN",
    "2.5.4.5" to "SERIALNUMBER",
    "2.5.4.6" to "C",
    "2.5.4.7" to "L",
    "2.5.4.8" to "ST",
    "2.5.4.9" to "STREET",
    "2.5.4.10" to "O",
    "2.5.4.11" to "OU",
    "1.2.840.113549.1.9.1" to "EMAILADDRESS",
    "0.9.2342.19200300.100.1.25" to "DC"
)

/**
 * Decodes the content bytes of an OBJECT IDENTIFIER into dotted form.
 *
 * @see OID_NAMES
 */
internal fun ByteArray.decodeOid(): String {
    require(isNotEmpty()) { "Empty OID" }
    val parts = mutableListOf<String>()
    val first = this[ZERO].toInt() and BYTE_MASK
    parts += (first / MAX_PART_SIZE)
        .coerceAtMost(MAX_PART_COUNT).toString()
    var acc = (
        first - (first / MAX_PART_SIZE)
            .coerceAtMost(MAX_PART_COUNT) * MAX_PART_SIZE
        )
        .toLong()

    var started = false
    // First sub-identifier is already split above; continue with the rest.
    parts += acc.toString()
    acc = ZERO.toLong()
    for (i in 1 until size) {
        val v = this[i].toInt() and BYTE_MASK
        acc = (acc shl OID_LEFT_SHIFT) or (v and LONG_FORM_LENGTH_MASK).toLong()
        started = true
        if (v and LONG_FORM_FLAG == ZERO) {
            parts += acc.toString()
            acc = ZERO.toLong()
            started = false
        }
    }
    require(!started) { "Truncated OID" }
    return parts.joinToString(".")
}

internal const val MAX_PART_COUNT = 2
internal const val MAX_PART_SIZE = 40
internal const val OID_LEFT_SHIFT = 7
internal const val TLV_LEFT_SHIFT = 8
internal const val ZERO = 0
internal const val LENGTH_MINIMUM = 1
internal const val LENGTH_MAXIMUM = 4
