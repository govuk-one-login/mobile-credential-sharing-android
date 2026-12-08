package uk.gov.onelogin.sharing.verification.cose.internal.path

import com.google.testing.junit.testparameterinjector.KotlinTestParameters.namedTestValues
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import org.hamcrest.Matcher
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.contains
import org.hamcrest.Matchers.equalTo
import org.junit.runner.RunWith
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.LEAF_DN
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.ROOT_DN

@RunWith(TestParameterInjector::class)
class X509CertificateExtensionsTest {

    private var subject = LEAF_DN

    private val validLeaf by lazy {
        TestCertificateGenerator(
            subject = subject,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()
    }

    private val subjectPrincipalNameAttributes: List<String> by lazy {
        validLeaf.subjectPrincipalNameAttributes
    }

    private val formattedAttributeValues: String by lazy {
        validLeaf.subjectPrincipalDn
    }

    @Test
    fun `Subject string determines ordering of attributes`(
        @TestParameter input: Pair<String, Matcher<Iterable<String>>> = namedTestValues(
            "Valid Leaf DN" to (
                LEAF_DN to contains("C", "CN", "ST")
                ),
            "Non-first Country code" to (
                COUNTRY_CODE_SECOND to contains("CN", "C", "ST")
                )
        )
    ) = runTest {
        val (currentSubject, matcher) = input

        subject = currentSubject

        assertThat(
            subjectPrincipalNameAttributes,
            matcher
        )
    }

    @Test
    fun `Provides RFC2253 format for principal attributes`(
        @TestParameter input: Pair<String, Matcher<String>> = namedTestValues(
            "Valid Leaf DN" to (
                LEAF_DN to equalTo("ST=London,CN=Leaf,C=GB")
                ),
            "Non-first Country code" to (
                COUNTRY_CODE_SECOND to equalTo("ST=London,C=GB,CN=Leaf")
                )
        )
    ) = runTest {
        val (currentSubject, assertion) = input
        subject = currentSubject

        assertThat(
            formattedAttributeValues,
            assertion
        )
    }

    internal companion object {
        const val COUNTRY_CODE_SECOND = "CN=Leaf,C=GB,ST=London"
    }
}
