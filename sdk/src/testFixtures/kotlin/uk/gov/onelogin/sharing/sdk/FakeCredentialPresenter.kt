package uk.gov.onelogin.sharing.sdk

import java.security.cert.X509Certificate
import uk.gov.onelogin.sharing.orchestration.CredentialProvider
import uk.gov.onelogin.sharing.orchestration.FakeCredentialProvider
import uk.gov.onelogin.sharing.orchestration.Orchestrator
import uk.gov.onelogin.sharing.sdk.api.presenter.CredentialPresenter
import uk.gov.onelogin.sharing.sdk.api.shared.CredentialSharingAppGraph

/**
 * Test double for [CredentialPresenter].
 *
 * The [orchestrator] is not part of the [CredentialPresenter] contract. It exists so that UI
 * tests can supply a fake [Orchestrator.Holder] to a test graph.
 */
class FakeCredentialPresenter(
    override val appGraph: CredentialSharingAppGraph,
    val orchestrator: Orchestrator.Holder,
    override val credentialProvider: CredentialProvider = FakeCredentialProvider(),
    override val trustedReaderCertificates: List<X509Certificate> = emptyList()
) : CredentialPresenter
