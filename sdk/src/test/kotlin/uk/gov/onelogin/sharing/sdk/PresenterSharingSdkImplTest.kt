package uk.gov.onelogin.sharing.sdk

import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.gov.onelogin.sharing.orchestration.FakeCredentialProvider
import uk.gov.onelogin.sharing.sdk.api.shared.CredentialSharingAppGraph
import uk.gov.onelogin.sharing.sdk.internal.presenter.CredentialPresenterImpl
import uk.gov.onelogin.sharing.sdk.internal.presenter.PresentCredentialSdkImpl

class PresenterSharingSdkImplTest {
    private val appGraph = mockk<CredentialSharingAppGraph>()

    @Test
    fun `holder returns CredentialHolder with expected dependencies`() {
        val credentialProvider = FakeCredentialProvider()

        val sdk = PresentCredentialSdkImpl(appGraph = appGraph)

        val result = sdk.presenter(credentialProvider = credentialProvider)

        assertTrue(result is CredentialPresenterImpl)

        result as CredentialPresenterImpl
        assertSame(appGraph, result.appGraph)
        assertSame(credentialProvider, result.credentialProvider)
        assertEquals(emptyList<Any>(), result.trustedReaderCertificates)
    }
}
