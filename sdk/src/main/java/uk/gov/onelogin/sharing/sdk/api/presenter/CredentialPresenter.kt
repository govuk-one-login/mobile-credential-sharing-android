package uk.gov.onelogin.sharing.sdk.api.presenter

import java.security.cert.X509Certificate
import uk.gov.onelogin.sharing.orchestration.CredentialProvider
import uk.gov.onelogin.sharing.sdk.api.shared.CredentialSharingAppGraph

interface CredentialPresenter {
    val appGraph: CredentialSharingAppGraph

    val credentialProvider: CredentialProvider

    val trustedReaderCertificates: List<X509Certificate>
}
