package uk.gov.onelogin.sharing.verification.cose.internal

import com.google.testing.junit.testparameterinjector.KotlinTestParameters.namedTestValues
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import org.hamcrest.Matcher
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import org.junit.runner.RunWith
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.LEAF_DN
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.ROOT_DN
import uk.gov.onelogin.sharing.verification.cose.internal.path.TestCertificateGenerator

@RunWith(TestParameterInjector::class)
class ByteArrayExtensionsTest {

    private var subject: String = LEAF_DN

    private val validLeaf by lazy {
        TestCertificateGenerator(
            subject = subject,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()
    }

    private val validLeafSubjectAttributeKeys by lazy {
        validLeaf.subjectX500Principal.encoded.nameAttributesFromDer
    }

    @Test
    fun `Subject string determines ordering of attributes`(
        @TestParameter input: Pair<String, Matcher<Iterable<String>>> = namedTestValues(
            "Valid Leaf DN" to (
                LEAF_DN to contains("C", "CN", "ST")
                ),
            "Non-first Country code" to (
                "CN=Leaf,C=GB,ST=London" to contains("CN", "C", "ST")
                )
        )
    ) = runTest {
        val (currentSubject, matcher) = input

        subject = currentSubject

        assertThat(
            validLeafSubjectAttributeKeys,
            matcher
        )
    }
}
