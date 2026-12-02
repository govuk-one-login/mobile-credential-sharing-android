package uk.gov.onelogin.sharing.verification.cose.internal.profile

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

    fun decodeString(): String = when (tag) {
        // BMPString
        0x1E -> Charsets.UTF_16BE

        // UTF8String
        0x0C -> Charsets.UTF_8

        // Printable, IA5, T61
        0x13, 0x16, 0x14 -> Charsets.ISO_8859_1

        else -> Charsets.UTF_8
    }.let { String(value, it) }

    internal companion object {
        fun ByteArray.readTlvs(): List<Tlv> {
            val out = mutableListOf<Tlv>()
            var i = 0
            while (i < size) {
                val tag = this[i++].toInt() and 0xFF
                var len = this[i++].toInt() and 0xFF
                if (len and 0x80 != 0) {
                    val n = len and 0x7F
                    require(n in 1..4) { "Unsupported length" }
                    len = 0
                    repeat(n) { len = (len shl 8) or (this[i++].toInt() and 0xFF) }
                }
                require(i + len <= size) { "Truncated DER" }
                out += Tlv(tag, copyOfRange(i, i + len))
                i += len
            }
            return out
        }
    }
}
