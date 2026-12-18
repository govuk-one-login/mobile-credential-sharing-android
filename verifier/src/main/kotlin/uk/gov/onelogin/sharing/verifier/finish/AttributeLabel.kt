package uk.gov.onelogin.sharing.verifier.finish

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import uk.gov.onelogin.sharing.verifier.R

private const val AGE_OVER_PREFIX = "age_over_"
private const val ISO_MDL_NAMESPACE = "org.iso.18013.5.1"
private const val ISO_MDL_GB_NAMESPACE = "org.iso.18013.5.1.GB"

private data class AttributeKey(val nameSpace: String, val elementIdentifier: String)

private val labelResByAttribute: Map<AttributeKey, Int> = mapOf(
    AttributeKey(ISO_MDL_NAMESPACE, "document_number") to R.string.verifier_attr_document_number,
    AttributeKey(ISO_MDL_NAMESPACE, "portrait") to R.string.verifier_attr_portrait,
    AttributeKey(ISO_MDL_GB_NAMESPACE, "title") to R.string.verifier_attr_title,
    AttributeKey(ISO_MDL_NAMESPACE, "family_name") to R.string.verifier_attr_family_name,
    AttributeKey(ISO_MDL_NAMESPACE, "given_name") to R.string.verifier_attr_given_name,
    AttributeKey(ISO_MDL_NAMESPACE, "expiry_date") to R.string.verifier_attr_expiry_date,
    AttributeKey(ISO_MDL_NAMESPACE, "birth_date") to R.string.verifier_attr_birth_date,
    AttributeKey(ISO_MDL_NAMESPACE, "birth_place") to R.string.verifier_attr_birth_place,
    AttributeKey(ISO_MDL_NAMESPACE, "resident_address") to
        R.string.verifier_attr_resident_address,
    AttributeKey(ISO_MDL_NAMESPACE, "resident_city") to R.string.verifier_attr_resident_city,
    AttributeKey(ISO_MDL_NAMESPACE, "resident_postal_code") to
        R.string.verifier_attr_resident_postal_code,
    AttributeKey(ISO_MDL_NAMESPACE, "issue_date") to R.string.verifier_attr_issue_date,
    AttributeKey(ISO_MDL_NAMESPACE, "issuing_authority") to
        R.string.verifier_attr_issuing_authority,
    AttributeKey(ISO_MDL_NAMESPACE, "issuing_country") to R.string.verifier_attr_issuing_country,
    AttributeKey(ISO_MDL_NAMESPACE, "un_distinguishing_sign") to
        R.string.verifier_attr_un_distinguishing_sign,
    AttributeKey(ISO_MDL_NAMESPACE, "driving_privileges") to
        R.string.verifier_attr_driving_privileges,
    AttributeKey(ISO_MDL_GB_NAMESPACE, "provisional_driving_privileges") to
        R.string.verifier_attr_provisional_driving_privileges,
    AttributeKey(ISO_MDL_GB_NAMESPACE, "welsh_licence") to R.string.verifier_attr_welsh_licence
)

/** The NN from an `age_over_NN` identifier, or `null` for other identifiers. */
private fun ageOverValue(elementIdentifier: String): Int? =
    if (elementIdentifier.startsWith(AGE_OVER_PREFIX)) {
        elementIdentifier.removePrefix(AGE_OVER_PREFIX).toIntOrNull()
    } else {
        null
    }

@StringRes
private fun labelRes(nameSpace: String, elementIdentifier: String): Int? = when {
    ageOverValue(elementIdentifier) != null -> R.string.verifier_attr_age_over
    else -> labelResByAttribute[AttributeKey(nameSpace, elementIdentifier)]
}

/**
 * The friendly name of an attribute, or the raw [elementIdentifier] when it isn't a known
 * attribute so that unexpected attributes remain visible.
 */
@Composable
internal fun attributeLabel(nameSpace: String, elementIdentifier: String): String {
    val res = labelRes(nameSpace, elementIdentifier) ?: return elementIdentifier
    val ageOver = ageOverValue(elementIdentifier)
    return if (ageOver != null) stringResource(res, ageOver) else stringResource(res)
}
