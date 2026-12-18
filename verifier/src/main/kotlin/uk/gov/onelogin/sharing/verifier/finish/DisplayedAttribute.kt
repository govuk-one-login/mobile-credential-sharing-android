package uk.gov.onelogin.sharing.verifier.finish

import com.fasterxml.jackson.databind.JsonNode
import uk.gov.onelogin.sharing.models.mdoc.cbor.CborMapper
import uk.gov.onelogin.sharing.models.mdoc.cbor.serializers.EmbeddedCbor
import uk.gov.onelogin.sharing.verification.format.document.VerifiableDocument

/**
 * A single decoded IssuerSignedItem, formatted for display.
 */
internal data class DisplayedAttribute(val elementIdentifier: String, val value: DisplayedValue)

/**
 * The value of a [DisplayedAttribute]: either text, or image bytes that should be rendered.
 */
internal sealed interface DisplayedValue {
    data class Text(val text: String) : DisplayedValue

    class Image(val bytes: ByteArray) : DisplayedValue {
        override fun equals(other: Any?): Boolean =
            this === other || (other is Image && bytes.contentEquals(other.bytes))

        override fun hashCode(): Int = bytes.contentHashCode()

        override fun toString(): String = "Image(${bytes.size} bytes)"
    }
}

/**
 * A document ready to be rendered: its [docType] and its attributes grouped by namespace.
 */
internal data class DisplayedDocument(
    val docType: String,
    val attributes: Map<String, List<DisplayedAttribute>>
)

internal fun VerifiableDocument.toDisplayedDocument() =
    DisplayedDocument(docType = docType, attributes = toDisplayedAttributes())

/**
 * Decodes the Tag 24 encoded IssuerSignedItemBytes of this document into displayable
 * attributes, grouped by namespace.
 */
internal fun VerifiableDocument.toDisplayedAttributes(): Map<String, List<DisplayedAttribute>> =
    issuerSigned.nameSpaces.orEmpty().mapValues { (_, items) ->
        items.mapNotNull(::decodeIssuerSignedItem)
    }

private fun decodeIssuerSignedItem(itemBytes: ByteArray): DisplayedAttribute? = try {
    val inner = CborMapper.default.readValue(itemBytes, EmbeddedCbor::class.java).encoded
    val item = CborMapper.default.readTree(inner)
    val elementIdentifier = item.get(ELEMENT_IDENTIFIER).asText()
    DisplayedAttribute(
        elementIdentifier = elementIdentifier,
        value = item.get(ELEMENT_VALUE).toDisplayValue(elementIdentifier)
    )
} catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
    null
}

private fun JsonNode?.toDisplayValue(elementIdentifier: String): DisplayedValue = when {
    this == null || isNull -> DisplayedValue.Text("")

    isBinary -> binaryValue().let { bytes ->
        if (elementIdentifier == PORTRAIT && PortraitImageValidator.isSupportedImage(bytes)) {
            DisplayedValue.Image(bytes)
        } else {
            DisplayedValue.Text("<${bytes.size} bytes>")
        }
    }

    isValueNode -> DisplayedValue.Text(asText())

    else -> DisplayedValue.Text(toString())
}

private const val ELEMENT_IDENTIFIER = "elementIdentifier"
private const val ELEMENT_VALUE = "elementValue"
private const val PORTRAIT = "portrait"
