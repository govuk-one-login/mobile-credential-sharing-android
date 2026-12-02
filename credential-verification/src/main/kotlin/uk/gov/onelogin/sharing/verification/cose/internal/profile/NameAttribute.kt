package uk.gov.onelogin.sharing.verification.cose.internal.profile

import uk.gov.onelogin.sharing.verification.cose.internal.profile.Tlv.Companion.readTlvs

internal data class NameAttribute(val oid: String, val name: String, val value: String) {
    internal companion object {
        private val OID_NAMES = mapOf(
            "2.5.4.3" to "CN",
            "2.5.4.5" to "SERIALNUMBER",
            "2.5.4.6" to "C",
            "2.5.4.7" to "L",
            "2.5.4.8" to "ST",
            "2.5.4.9" to "STREET",
            "2.5.4.10" to "O",
            "2.5.4.11" to "OU",
            "1.2.840.113549.1.9.1" to "EMAILADDRESS",
            "0.9.2342.19200300.100.1.25" to "DC",
        )

        // Decodes the content bytes of an OBJECT IDENTIFIER into dotted form.
        private fun decodeOid(b: ByteArray): String {
            require(b.isNotEmpty()) { "Empty OID" }
            val parts = mutableListOf<String>()
            val first = b[0].toInt() and 0xFF
            parts += (first / 40).coerceAtMost(2).toString()
            var acc = (first - (first / 40).coerceAtMost(2) * 40).toLong()
            var started = false
            // First sub-identifier is already split above; continue with the rest.
            parts += acc.toString()
            acc = 0
            for (i in 1 until b.size) {
                val v = b[i].toInt() and 0xFF
                acc = (acc shl 7) or (v and 0x7F).toLong()
                started = true
                if (v and 0x80 == 0) {
                    parts += acc.toString()
                    acc = 0
                    started = false
                }
            }
            require(!started) { "Truncated OID" }
            return parts.joinToString(".")
        }

        /** Attributes in DER order (typically most-significant first, e.g. C, O, CN). */
        internal fun ByteArray.attributesFromDer(
            mappings: Map<String, String> = OID_NAMES
        ): List<NameAttribute> {
            val name = readTlvs().singleOrNull()?.takeIf { it.tag == 0x30 }
                ?: throw IllegalArgumentException("Not an X.500 Name")
            val result = mutableListOf<NameAttribute>()
            for ((rdnTag, rdnValue) in name.value.readTlvs()) {
                if (rdnTag != 0x31) continue
                for ((atvTag, atvValue) in rdnValue.readTlvs()) {
                    if (atvTag != 0x30) continue
                    val items = atvValue.readTlvs()
                    if (items.size != 2 || items[0].tag != 0x06) continue
                    val oid = decodeOid(items[0].value)
                    result += NameAttribute(
                        oid,
                        mappings[oid] ?: oid,
                        items[1].decodeString()
                    )
                }
            }
            return result
        }
    }
}