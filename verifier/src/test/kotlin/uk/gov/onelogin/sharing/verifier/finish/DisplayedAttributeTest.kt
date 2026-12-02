package uk.gov.onelogin.sharing.verifier.finish

import kotlin.test.Test
import kotlin.test.assertEquals
import uk.gov.onelogin.sharing.models.mdoc.cbor.CborMapper
import uk.gov.onelogin.sharing.models.mdoc.cbor.serializers.EmbeddedCbor
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.DeviceResponseStub
import uk.gov.onelogin.sharing.models.mdoc.sessionEstablishment.deviceResponse.SharingIssuerSigned

class DisplayedAttributeTest {

    @Test
    fun `valid PNG portrait is decoded as an image`() {
        assertEquals(
            DisplayedValue.Image(PortraitFixtures.PNG),
            decode("portrait", PortraitFixtures.PNG)
        )
    }

    @Test
    fun `portrait with unsupported bytes stays as text`() {
        assertEquals(
            DisplayedValue.Text("<3 bytes>"),
            decode("portrait", byteArrayOf(1, 2, 3))
        )
    }

    @Test
    fun `non portrait binary stays as text even if it is an image`() {
        assertEquals(
            DisplayedValue.Text("<${PortraitFixtures.PNG.size} bytes>"),
            decode("signature_usual_mark", PortraitFixtures.PNG)
        )
    }

    @Test
    fun `text values are decoded as text`() {
        assertEquals(DisplayedValue.Text("Jane"), decode("given_name", "Jane"))
    }

    private fun decode(elementIdentifier: String, value: Any): DisplayedValue {
        val document = DeviceResponseStub.document.copy(
            issuerSigned = SharingIssuerSigned(
                nameSpaces = mapOf(
                    "org.iso.18013.5.1" to listOf(encodeItem(elementIdentifier, value))
                ),
                issuerAuth = byteArrayOf(0x02)
            )
        )
        return document.toDisplayedAttributes().values.single().single().value
    }

    private fun encodeItem(elementIdentifier: String, elementValue: Any): ByteArray {
        val item = CborMapper.default.writeValueAsBytes(
            mapOf(
                "digestID" to 1,
                "random" to byteArrayOf(0),
                "elementIdentifier" to elementIdentifier,
                "elementValue" to elementValue
            )
        )
        return CborMapper.default.writeValueAsBytes(EmbeddedCbor(item))
    }
}
