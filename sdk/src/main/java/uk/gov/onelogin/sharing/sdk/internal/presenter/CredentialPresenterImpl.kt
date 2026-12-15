package uk.gov.onelogin.sharing.sdk.internal.presenter

import java.security.cert.X509Certificate
import uk.gov.onelogin.sharing.orchestration.CredentialProvider
import uk.gov.onelogin.sharing.sdk.api.presenter.CredentialPresenter
import uk.gov.onelogin.sharing.sdk.api.shared.CredentialSharingAppGraph

class CredentialPresenterImpl(
    override val credentialProvider: CredentialProvider,
    override val trustedReaderCertificates: List<X509Certificate>,
    override val appGraph: CredentialSharingAppGraph
) : CredentialPresenter
