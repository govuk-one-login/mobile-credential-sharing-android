package uk.gov.onelogin.sharing.sdk.internal.presenter

import uk.gov.onelogin.sharing.orchestration.CredentialProvider
import uk.gov.onelogin.sharing.sdk.api.presenter.CredentialPresenter
import uk.gov.onelogin.sharing.sdk.api.presenter.PresentCredentialSdk
import uk.gov.onelogin.sharing.sdk.api.shared.CredentialSharingAppGraph

@Suppress("DEPRECATION")
class PresentCredentialSdkImpl(private val appGraph: CredentialSharingAppGraph) :
    PresentCredentialSdk {
    override fun presenter(credentialProvider: CredentialProvider): CredentialPresenter =
        CredentialPresenterImpl(
            credentialProvider = credentialProvider,
            trustedReaderCertificates = emptyList(),
            appGraph = appGraph
        )
}
