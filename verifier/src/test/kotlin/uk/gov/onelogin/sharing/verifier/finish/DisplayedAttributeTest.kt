package uk.gov.onelogin.sharing.verifier.finish

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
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

    @Test
    fun `boolean values are decoded as text`() {
        assertEquals(DisplayedValue.Text("true"), decode("age_over_21", true))
    }

    @Test
    fun `numeric values are decoded as text`() {
        assertEquals(DisplayedValue.Text("42"), decode("height", 42))
    }

    @Test
    fun `null values are decoded as empty text`() {
        assertEquals(DisplayedValue.Text(""), decode("given_name", null))
    }

    @Test
    fun `array values are decoded as their JSON text`() {
        assertEquals(DisplayedValue.Text("[1,2]"), decode("list", listOf(1, 2)))
    }

    @Test
    fun `map values are decoded as their JSON text`() {
        assertEquals(DisplayedValue.Text("{\"a\":1}"), decode("map", mapOf("a" to 1)))
    }

    @Test
    fun `items that cannot be decoded are skipped`() {
        val attributes = documentWith(
            "org.iso.18013.5.1" to listOf(
                byteArrayOf(0x00),
                encodeItem("given_name", "Jane")
            )
        ).toDisplayedAttributes()

        assertEquals(
            mapOf(
                "org.iso.18013.5.1" to listOf(
                    DisplayedAttribute("given_name", DisplayedValue.Text("Jane"))
                )
            ),
            attributes
        )
    }

    @Test
    fun `attributes are grouped by namespace`() {
        val attributes = documentWith(
            "org.iso.18013.5.1" to listOf(encodeItem("given_name", "Jane")),
            "org.iso.18013.5.1.GB" to listOf(encodeItem("title", "Dr"))
        ).toDisplayedAttributes()

        assertEquals(
            mapOf(
                "org.iso.18013.5.1" to listOf(
                    DisplayedAttribute("given_name", DisplayedValue.Text("Jane"))
                ),
                "org.iso.18013.5.1.GB" to listOf(
                    DisplayedAttribute("title", DisplayedValue.Text("Dr"))
                )
            ),
            attributes
        )
    }

    @Test
    fun `a document without namespaces has no attributes`() {
        val document = DeviceResponseStub.document.copy(
            issuerSigned = SharingIssuerSigned(
                nameSpaces = null,
                issuerAuth = byteArrayOf(0x02)
            )
        )

        assertEquals(emptyMap(), document.toDisplayedAttributes())
    }

    @Test
    fun `a document is converted with its doc type and attributes`() {
        val document = documentWith("org.iso.18013.5.1" to listOf(encodeItem("given_name", "Jane")))

        assertEquals(
            DisplayedDocument(
                docType = document.docType,
                attributes = mapOf(
                    "org.iso.18013.5.1" to listOf(
                        DisplayedAttribute("given_name", DisplayedValue.Text("Jane"))
                    )
                )
            ),
            document.toDisplayedDocument()
        )
    }

    @Test
    fun `images with the same bytes are equal and share a hash code`() {
        val first = DisplayedValue.Image(byteArrayOf(1, 2, 3))
        val second = DisplayedValue.Image(byteArrayOf(1, 2, 3))

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertTrue(first == first)
    }

    @Test
    fun `images with different bytes or types are not equal`() {
        val image = DisplayedValue.Image(byteArrayOf(1, 2, 3))

        assertNotEquals<DisplayedValue>(image, DisplayedValue.Image(byteArrayOf(4)))
        assertNotEquals<DisplayedValue>(image, DisplayedValue.Text("<3 bytes>"))
    }

    @Test
    fun `image toString reports the size and not the bytes`() {
        assertEquals("Image(3 bytes)", DisplayedValue.Image(byteArrayOf(1, 2, 3)).toString())
    }

    private fun decode(elementIdentifier: String, value: Any?): DisplayedValue =
        documentWith("org.iso.18013.5.1" to listOf(encodeItem(elementIdentifier, value)))
            .toDisplayedAttributes().values.single().single().value

    private fun documentWith(vararg nameSpaces: Pair<String, List<ByteArray>>) =
        DeviceResponseStub.document.copy(
            issuerSigned = SharingIssuerSigned(
                nameSpaces = mapOf(*nameSpaces),
                issuerAuth = byteArrayOf(0x02)
            )
        )

    private fun encodeItem(elementIdentifier: String, elementValue: Any?): ByteArray {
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
