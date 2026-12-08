package uk.gov.onelogin.sharing.verification.cose.internal.path

import com.google.testing.junit.testparameterinjector.KotlinTestParameters.namedTestValues
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import io.mockk.mockk
import java.security.cert.CertPathValidatorException
import java.security.cert.Certificate
import java.util.Date
import kotlin.test.assertFailsWith
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.junit.Assert.assertThrows
import org.junit.Ignore
import org.junit.Test
import org.junit.internal.matchers.ThrowableMessageMatcher
import org.junit.runner.RunWith
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.LEAF_DN
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.ROOT_DN

@RunWith(TestParameterInjector::class)
class IacaContentCheckerCheckTest {

    private fun validLeaf() = TestCertificateGenerator(
        subject = LEAF_DN,
        keyPair = CertificateStubs.leafKeyPair,
        issuerKeyPair = CertificateStubs.rootKeyPair,
        issuer = ROOT_DN
    ).leaf()

    private fun checkerFor(leaf: java.security.cert.X509Certificate) = IacaContentChecker(
        orderedChain = listOf(leaf),
        trustedRoot = CertificateStubs.rootCa
    )

    @Test
    fun `check passes for leaf with mdlDS EKU`() {
        val leaf = validLeaf().build()
        checkerFor(leaf).check(leaf, mutableSetOf())
    }

    @Test
    fun `check passes for leaf with mdlDS and mdocDS EKU`() {
        val leaf = validLeaf().withEku(
            listOf(IacaContentChecker.OID_MDL_DS, IacaContentChecker.OID_MDOC_DS)
        ).build()
        checkerFor(leaf).check(leaf, mutableSetOf())
    }

    @Test
    fun `check throws for leaf without EKU`() {
        val leaf = validLeaf().withoutEku().build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws for leaf with non-critical EKU`() {
        val leaf = validLeaf().withEku(
            listOf(IacaContentChecker.OID_MDL_DS),
            critical = false
        ).build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws for leaf with EKU missing mdlDS`() {
        val leaf = validLeaf().withEku(listOf(IacaContentChecker.OID_MDOC_DS)).build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws for leaf with disallowed EKU OID`() {
        val leaf = validLeaf().withEku(
            listOf(IacaContentChecker.OID_MDL_DS, "1.3.6.1.5.5.7.3.1")
        ).build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws for leaf without countryName`() {
        val leaf = TestCertificateGenerator(
            subject = "CN=Leaf,ST=London",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws for leaf without commonName`() {
        val leaf = TestCertificateGenerator(
            subject = "C=GB,ST=London",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `Country of origin doesn't matter`(
        @TestParameter countryCode: String = namedTestValues(
            "UK country code" to "GB",
            "Valid non-UK country code" to "US"
        )
    ) {
        val leaf = TestCertificateGenerator(
            subject = "C=$countryCode,CN=Leaf,ST=London",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()

        checkerFor(leaf).check(leaf, mutableSetOf())
    }

    @Test
    fun `DC attribute doesn't get mixed up with country code`() {
        val leaf = TestCertificateGenerator(
            subject = "DC=UnitTest,CN=Leaf,ST=London",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()

        val exception = assertFailsWith<CertPathValidatorException> {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }

        assertThat(
            exception.cause,
            ThrowableMessageMatcher.hasMessage(
                equalTo("Missing country code")
            )
        )
    }

    @Test
    fun `Invalid country codes can't enter the system`(
        @TestParameter countryCode: String = namedTestValues(
            "Empty string" to "",
            "One character country code" to "G",
            "Three character country code" to "GBR",
            "Full country name" to "UNITED KINGDOM",
            "Not a country" to "example"
        )
    ) {
        assertFailsWith<IllegalArgumentException> {
            TestCertificateGenerator(
                subject = "C=$countryCode,CN=Leaf,ST=London",
                keyPair = CertificateStubs.leafKeyPair,
                issuerKeyPair = CertificateStubs.rootKeyPair,
                issuer = ROOT_DN
            ).leaf().build()
        }
    }

    @Test
    fun `Country code ordering doesn't matter`() {
        val leaf = TestCertificateGenerator(
            subject = "CN=Leaf,C=GB,ST=London",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()

        checkerFor(leaf).check(leaf, mutableSetOf())
    }

    @Test
    fun `check throws for issuer not matching parent subject`() {
        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "C=GB,CN=WrongIssuer,ST=London"
        ).leaf().build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws for leaf missing ST when root has ST`() {
        val leaf = TestCertificateGenerator(
            subject = "C=GB,CN=Leaf",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws for leaf with different ST than root`() {
        val leaf = TestCertificateGenerator(
            subject = "C=GB,CN=Leaf,ST=Manchester",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check passes when root has no ST`() {
        val rootNoState = TestCertificateGenerator(
            subject = "C=GB,CN=Root",
            keyPair = CertificateStubs.rootKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "C=GB,CN=Root"
        ).ca().build()
        val leaf = TestCertificateGenerator(
            subject = "C=GB,CN=Leaf",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "C=GB,CN=Root"
        ).leaf().build()
        val checker = IacaContentChecker(listOf(leaf), rootNoState)
        checker.check(leaf, mutableSetOf())
    }

    @Test
    fun `check throws for leaf validity exceeding max days`() {
        val now = System.currentTimeMillis()
        val leaf = validLeaf()
            .withValidity(
                notBefore = Date(now - 86400000L),
                notAfter = Date(now + (IacaContentChecker.MAX_LEAF_VALIDITY_DAYS + 1) * 86400000L)
            )
            .build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws for leaf validity exceeding max days by 1 hour`() {
        val now = System.currentTimeMillis()
        val oneHourMs = 3_600_000L
        val leaf = validLeaf()
            .withValidity(
                notBefore = Date(now),
                notAfter = Date(
                    now + IacaContentChecker.MAX_LEAF_VALIDITY_DAYS * 86400000L + oneHourMs
                )
            )
            .build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check passes for leaf validity at exactly max days`() {
        val now = System.currentTimeMillis()
        val leaf = validLeaf()
            .withValidity(
                notBefore = Date(now),
                notAfter = Date(now + IacaContentChecker.MAX_LEAF_VALIDITY_DAYS * 86400000L)
            )
            .build()
        checkerFor(leaf).check(leaf, mutableSetOf())
    }

    @Test
    fun `check throws for missing IssuerAltName`() {
        val leaf = validLeaf().withoutIssuerAltName().build()
        assertThrows(CertPathValidatorException::class.java) {
            checkerFor(leaf).check(leaf, mutableSetOf())
        }
    }

    @Test
    fun `check throws ClassCastException for non-X509 certificate`() {
        val nonX509 = mockk<Certificate>()
        val checker = checkerFor(validLeaf().build())
        assertThrows(ClassCastException::class.java) {
            checker.check(nonX509, mutableSetOf())
        }
    }
}
