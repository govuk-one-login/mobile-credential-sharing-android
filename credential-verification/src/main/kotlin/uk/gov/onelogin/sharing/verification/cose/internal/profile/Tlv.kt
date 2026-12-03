package uk.gov.onelogin.sharing.verification.cose.internal.profile

import java.nio.charset.Charset
import kotlin.text.Charsets
import uk.gov.onelogin.sharing.verification.cose.internal.OID_NAMES
import uk.gov.onelogin.sharing.verification.cose.internal.decodeOid
import uk.gov.onelogin.sharing.verification.cose.internal.readTlvs

/**
 *
 * Also known as Tag-Length-Value.
 *
 * @see uk.gov.onelogin.sharing.verification.cose.internal.readTlvs
 */
internal data class Tlv(val tag: Int, val value: ByteArray) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Tlv

        if (tag != other.tag) return false
        if (!value.contentEquals(other.value)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = tag
        result = 31 * result + value.contentHashCode()
        return result
    }

    /**
     * A [String] representation of [value], using the [tag]'s defined character set.
     * Defaults to [Charsets.UTF_8] if it doesn't know how to convert the [tag].
     *
     * @sample convertCharset
     */
    val decoded: String get() = String(value, convertCharset())

    /**
     * Convert the [tag] to a [Charset]. Defaults to [Charsets.UTF_8] if the [tag] doesn't have
     * a defined mapping.
     *
     * @sample charsetMapping
     */
    private fun convertCharset(): Charset = charsetMapping.getOrDefault(tag, Charsets.UTF_8)

    internal companion object {
        const val TAG_DER: Int = 0x30
        const val TAG_END: Int = 0xFF
        const val TAG_OID: Int = 0x06
        const val TAG_SET: Int = 0x31
        const val TAG_BMP_STRING: Int = 0x1E
        const val TAG_IA5: Int = 0x16
        const val TAG_T61: Int = 0x14

        const val TAG_UTF8_STRING: Int = 0x0C
        const val TAG_PRINTABLE: Int = 0x13

        val charsetMapping = mapOf(
            TAG_BMP_STRING to Charsets.UTF_16BE,
            TAG_UTF8_STRING to Charsets.UTF_8,
            TAG_PRINTABLE to Charsets.ISO_8859_1,
            TAG_IA5 to Charsets.ISO_8859_1,
            TAG_T61 to Charsets.ISO_8859_1
        )

        /**
         * Converts a intermediary Tag-Length-Value list to a [List] of [NameAttribute] instances.
         *
         * @see oidValueToNameAttribute
         */
        fun List<Tlv>.atvsToNameAttributes(
            mappings: Map<String, String> = OID_NAMES
        ): List<NameAttribute> {
            return filter { (atvTag, _) -> atvTag == TAG_DER }
                .map { (_, atvValue) -> atvValue.readTlvs() }
                .mapNotNull { items -> items.oidValueToNameAttribute(mappings) }
        }

        /**
         * Converts leaf Tag-Length-Value lists to an Object Identifier tag and it's associated
         * value.
         *
         * @see decodeOid
         */
        fun List<Tlv>.oidValueToNameAttribute(
            mappings: Map<String, String> = OID_NAMES
        ): NameAttribute? = if (size != 2 || this[0].tag != TAG_OID) {
            null
        } else {
            val oid = this[0].value.decodeOid()
            NameAttribute(
                oid,
                mappings[oid] ?: oid,
                this[1].decoded
            )
        }
    }
}
