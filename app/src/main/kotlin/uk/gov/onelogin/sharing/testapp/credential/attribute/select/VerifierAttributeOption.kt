package uk.gov.onelogin.sharing.testapp.credential.attribute.select

import uk.gov.onelogin.sharing.orchestration.verificationrequest.AttributeGroup
import uk.gov.onelogin.sharing.orchestration.verificationrequest.GbAttribute
import uk.gov.onelogin.sharing.orchestration.verificationrequest.MdlAttribute

private const val AGE_18 = 18
private const val AGE_21 = 21
private const val AGE_23 = 23
private const val AGE_30 = 30

enum class DocRequestMode {
    SINGLE,
    MULTI_DOC_REQUEST,
    MULTI_CUSTOM_UK_AND_VALID,
    MULTI_UNTRUSTED_MISSING_PORTRAIT_VALID,
    INVALID_NAMESPACE
}

enum class VerifierAttributeOption(
    val displayName: String,
    val attributeGroup: AttributeGroup,
    val docRequestMode: DocRequestMode = DocRequestMode.SINGLE
) {
    PORTRAIT_AND_AGE_OVER_21(
        displayName = "Portrait and Age Over 21",
        attributeGroup = AttributeGroup(
            mapOf(
                MdlAttribute.Portrait to false,
                MdlAttribute.AgeOver(AGE_21) to true
            )
        )
    ),
    PORTRAIT_NAME_RETAIN_AND_AGE_OVER_18(
        displayName = "Portrait and Name and Age Over 30 and Eye Colour",
        attributeGroup = AttributeGroup(
            mapOf(
                MdlAttribute.Portrait to true,
                MdlAttribute.GivenName to true,
                MdlAttribute.FamilyName to true,
                MdlAttribute.AgeOver(AGE_30) to false,
                MdlAttribute.EyeColour to true
            )
        )
    ),
    PORTRAIT_AND_DRIVING_PRIVILEGES_RETAIN(
        displayName = "Portrait and Driving Privileges (Retain)",
        attributeGroup = AttributeGroup(
            mapOf(
                MdlAttribute.Portrait to true,
                MdlAttribute.DrivingPrivileges to true
            )
        )
    ),
    MULTI_DOC_REQUEST(
        displayName = "Multi Doc Request: Unsupported + Valid (eVRC + mDL)",
        attributeGroup = AttributeGroup(
            mapOf(
                MdlAttribute.Portrait to false,
                MdlAttribute.AgeOver(AGE_21) to false
            )
        ),
        docRequestMode = DocRequestMode.MULTI_DOC_REQUEST
    ),
    MULTI_CUSTOM_UK_AND_VALID(
        displayName = "Multi Doc Request: Custom UK Namespace + Valid (UK PID + mDL)",
        attributeGroup = AttributeGroup(
            mapOf(
                MdlAttribute.Portrait to false,
                MdlAttribute.AgeOver(AGE_21) to false
            )
        ),
        docRequestMode = DocRequestMode.MULTI_CUSTOM_UK_AND_VALID
    ),
    MULTI_UNTRUSTED_MISSING_PORTRAIT_VALID(
        displayName = "Multi Doc Request: Untrusted + Missing Portrait + Valid",
        attributeGroup = AttributeGroup(
            mapOf(
                MdlAttribute.Portrait to false,
                MdlAttribute.AgeOver(AGE_21) to false
            )
        ),
        docRequestMode = DocRequestMode.MULTI_UNTRUSTED_MISSING_PORTRAIT_VALID
    ),
    MISSING_PORTRAIT(
        displayName = "Name (Missing Portrait)",
        attributeGroup = AttributeGroup(
            mapOf(
                MdlAttribute.GivenName to false
            )
        )
    ),
    NAME_TITLE_RETAIN_AND_AGE_OVER_23(
        displayName = "Name + Title (Retain) and Age Over 23",
        attributeGroup = AttributeGroup(
            attributes = mapOf(
                MdlAttribute.GivenName to true,
                MdlAttribute.AgeOver(AGE_23) to false
            ),
            gbAttributes = mapOf(
                GbAttribute.Title to true
            )
        )
    ),
    REQUEST_AGE_OVER_LIMIT(
        displayName = "Exceed age over NN Limit",
        attributeGroup = AttributeGroup(
            attributes = mapOf(
                MdlAttribute.Portrait to true,
                MdlAttribute.GivenName to true,
                MdlAttribute.AgeOver(AGE_23) to false,
                MdlAttribute.AgeOver(AGE_21) to false,
                MdlAttribute.AgeOver(AGE_18) to false
            )
        )
    ),
    PORTRAIT_INVALID_NAMESPACE(
        displayName = "Portrait (Invalid Namespace)",
        attributeGroup = AttributeGroup(
            attributes = mapOf(
                MdlAttribute.Portrait to true,
            )
        ),
        docRequestMode = DocRequestMode.INVALID_NAMESPACE
    )
}
