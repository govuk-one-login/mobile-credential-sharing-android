package uk.gov.onelogin.sharing.testapp.credential.attribute.select

import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.gov.onelogin.sharing.orchestration.verificationrequest.DocumentType
import uk.gov.onelogin.sharing.orchestration.verificationrequest.VerificationRequest
import uk.gov.onelogin.sharing.testapp.home.HomeRoute
import uk.gov.onelogin.sharing.testapp.verifier.VerifierTestAppJourneyNavigationExt.navigateToTestAppVerifierJourney

object SelectCredentialAttributesNavigationExt {

    fun NavController.navigateToVerifierAttributesSelection(
        options: NavOptionsBuilder.() -> Unit = {}
    ) = navigate(
        SelectCredentialAttributesRoute,
        options
    )

    internal fun NavGraphBuilder.configureVerifierAttributesSelection(controller: NavController) {
        dialog<SelectCredentialAttributesRoute> {
            val scope = rememberCoroutineScope { Dispatchers.Main }
            SelectCredentialAttributesScreen(
                onSelectAttributeGroup = { verifierOption ->
                    scope.launch {
                        val docType = when (verifierOption.docRequestMode) {
                            DocRequestMode.SINGLE -> DocumentType.Mdl

                            DocRequestMode.MULTI_DOC_REQUEST -> DocumentType.Custom(
                                "MULTI_UNSUPPORTED_AND_VALID"
                            )

                            DocRequestMode.MULTI_CUSTOM_UK_AND_VALID -> DocumentType.Custom(
                                "MULTI_CUSTOM_UK_AND_VALID"
                            )

                            DocRequestMode.MULTI_UNTRUSTED_MISSING_PORTRAIT_VALID ->
                                DocumentType.Custom(
                                    "MULTI_UNTRUSTED_MISSING_PORTRAIT_VALID"
                                )

                            DocRequestMode.INVALID_NAMESPACE -> DocumentType.Custom(
                                "org.iso.5.1"
                            )
                        }
                        controller.navigateToTestAppVerifierJourney(
                            VerificationRequest.typed(
                                docType,
                                attributeGroup = verifierOption.attributeGroup
                            )
                        ) {
                            popUpTo<HomeRoute> {
                                inclusive = false
                            }
                        }
                    }
                }
            )
        }
    }
}
