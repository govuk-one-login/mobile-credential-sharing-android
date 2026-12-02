package uk.gov.onelogin.sharing.verification.cose.internal.profile

import com.google.testing.junit.testparameterinjector.KotlinTestParameters.namedTestValues
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import java.util.Date
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.MatcherAssert.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import uk.gov.logging.api.v3.matchers.LogEntryMatchers.hasMessage
import uk.gov.onelogin.sharing.verification.cose.CertificateProfileReason
import uk.gov.onelogin.sharing.verification.cose.CoseVerificationFailure.CertificateProfileViolation
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.LEAF_DN
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.intermediateKeyPair
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.leafKeyPair
import uk.gov.onelogin.sharing.verification.cose.internal.path.TestCertificateGenerator
import kotlin.test.assertFailsWith

@RunWith(TestParameterInjector::class)
class CertificateProfileValidatorTest {

    private val validator = CertificateProfileValidator()

    private val validIssuerLeaf = CertificateStubs.leaf
    private val intermediate = CertificateStubs.intermediateCa

    @Test
    fun `valid IssuerAuth certificate path is approved and returns leaf`() {
        val result = validator.validate(
            listOf(validIssuerLeaf, intermediate),
            CertificatePurpose.ISSUER_AUTH
        )

        assertThat(result, equalTo(validIssuerLeaf))
    }

    @Test
    fun `valid ReaderAuth certificate path is approved and returns leaf`() {
        val now = System.currentTimeMillis()
        val readerLeaf = TestCertificateGenerator(
            subject = "C=GB,CN=Reader Leaf,ST=London",
            keyPair = leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leaf()
            .withEkuOids(listOf("1.0.18013.5.1.6"))
            .withValidity(Date(now), Date(now + 1000L * 86400000L))
            .build()

        val result = validator.validate(
            listOf(readerLeaf),
            CertificatePurpose.READER_AUTH
        )

        assertThat(result, equalTo(readerLeaf))
    }

    @Test
    fun `leaf with BasicConstraints cA true fails with INVALID_KEY_USAGE`() {
        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(
                listOf(CertificateStubs.rootCa),
                CertificatePurpose.ISSUER_AUTH
            )
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    @Test
    fun `intermediate with non-critical BasicConstraints fails with INVALID_KEY_USAGE`() {
        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(
                listOf(validIssuerLeaf, CertificateStubs.caNotCriticalBasicConstraints),
                CertificatePurpose.ISSUER_AUTH
            )
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    @Test
    fun `IssuerAuth intermediate with extra KeyUsage bits is approved`() {
        val result = validator.validate(
            listOf(validIssuerLeaf, CertificateStubs.caWithExtraKeyUsageBits),
            CertificatePurpose.ISSUER_AUTH
        )

        assertThat(result, equalTo(validIssuerLeaf))
    }

    @Test
    fun `IssuerAuth leaf with extra KeyUsage bits is approved`() {
        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leafWithExtraBits()
            .withEkuOids(listOf(ISSUER_AUTH_EKU))
            .build()

        val result = validator.validate(listOf(leaf), CertificatePurpose.ISSUER_AUTH)

        assertThat(result, equalTo(leaf))
    }

    @Test
    fun `IssuerAuth leaf missing digitalSignature fails with INVALID_KEY_USAGE`() {
        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).caKeyUsage()
            .withEkuOids(listOf(ISSUER_AUTH_EKU))
            .build()

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(leaf), CertificatePurpose.ISSUER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    @Test
    fun `IssuerAuth intermediate missing cRLSign fails with INVALID_KEY_USAGE`() {
        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(
                listOf(validIssuerLeaf, CertificateStubs.caKeyCertSignOnly),
                CertificatePurpose.ISSUER_AUTH
            )
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    @Test
    fun `IssuerAuth leaf without KeyUsage extension fails with INVALID_KEY_USAGE`() {
        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).noKeyUsage()
            .withEkuOids(listOf(ISSUER_AUTH_EKU))
            .build()

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(leaf), CertificatePurpose.ISSUER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    private fun readerLeaf(configure: TestCertificateGenerator.() -> TestCertificateGenerator) =
        TestCertificateGenerator(
            subject = "C=GB,CN=Reader Leaf,ST=London",
            keyPair = leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).configure().withEkuOids(listOf(READER_AUTH_EKU)).build()

    @Test
    fun `ReaderAuth leaf with extra KeyUsage bits is approved`() {
        val leaf = readerLeaf { leafWithExtraBits() }

        val result = validator.validate(listOf(leaf), CertificatePurpose.READER_AUTH)

        assertThat(result, equalTo(leaf))
    }

    @Test
    fun `ReaderAuth intermediate with extra KeyUsage bits is approved`() {
        val leaf = readerLeaf { leaf() }

        val result = validator.validate(
            listOf(leaf, CertificateStubs.caWithExtraKeyUsageBits),
            CertificatePurpose.READER_AUTH
        )

        assertThat(result, equalTo(leaf))
    }

    @Test
    fun `ReaderAuth leaf missing digitalSignature fails with INVALID_KEY_USAGE`() {
        val leaf = readerLeaf { caKeyUsage() }

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(leaf), CertificatePurpose.READER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    @Test
    fun `ReaderAuth intermediate missing cRLSign fails with INVALID_KEY_USAGE`() {
        val leaf = readerLeaf { leaf() }

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(
                listOf(leaf, CertificateStubs.caKeyCertSignOnly),
                CertificatePurpose.READER_AUTH
            )
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    @Test
    fun `ReaderAuth intermediate with only leaf KeyUsage fails with INVALID_KEY_USAGE`() {
        val leaf = readerLeaf { leaf() }

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(
                listOf(leaf, CertificateStubs.caWithLeafKeyUsage),
                CertificatePurpose.READER_AUTH
            )
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    @Test
    fun `ReaderAuth leaf without KeyUsage extension fails with INVALID_KEY_USAGE`() {
        val leaf = readerLeaf { noKeyUsage() }

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(leaf), CertificatePurpose.READER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_KEY_USAGE))
    }

    @Test
    fun `Country of origin doesn't matter`(
        @TestParameter countryCode: String = namedTestValues(
            "UK country code" to "GB",
            "Valid non-UK country code" to "US",
        )
    ) {
        val cert = TestCertificateGenerator(
            subject = "C=$countryCode,CN=Leaf,ST=California",
            keyPair = leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leaf().build()

        validator.validate(listOf(cert), CertificatePurpose.ISSUER_AUTH)
    }

    @Test
    fun `Having a country code is mandatory`() {
        val cert = TestCertificateGenerator(
            subject = "CN=Leaf,ST=California",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leaf().build()

        assertFailsWith<CertificateProfileViolation> {
            validator.validate(listOf(cert), CertificatePurpose.ISSUER_AUTH)
        }
    }

    @Test
    fun `System can't generate country codes`() {
        assertFailsWith<IllegalArgumentException> {
            TestCertificateGenerator(
                subject = "CN=Leaf,C=,ST=California",
                keyPair = CertificateStubs.leafKeyPair,
                issuerKeyPair = CertificateStubs.rootKeyPair,
                issuer = "CN=Root,C=GB,ST=London"
            ).leaf().build()
        }
    }

    @Test
    fun `certificate without CommonName fails with profile violation`() {
        val noCnCert = TestCertificateGenerator(
            subject = "C=GB,ST=London",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leaf().build()

        assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(noCnCert), CertificatePurpose.ISSUER_AUTH)
        }
    }

    @Test
    fun `IssuerAuth leaf with duration exceeding 457 days fails with INVALID_VALIDITY_PERIOD`() {
        val now = System.currentTimeMillis()
        val longValidityLeaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leaf()
            .withValidity(Date(now), Date(now + 458L * 86400000L))
            .build()

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(longValidityLeaf), CertificatePurpose.ISSUER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_VALIDITY_PERIOD))
    }

    @Test
    fun `leaf with duration exceeding 457 days by 1 hour fails with INVALID_VALIDITY_PERIOD`() {
        val now = System.currentTimeMillis()
        val oneHourMs = 3_600_000L
        val longValidityLeaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leaf()
            .withValidity(Date(now), Date(now + 457L * 86400000L + oneHourMs))
            .build()

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(longValidityLeaf), CertificatePurpose.ISSUER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_VALIDITY_PERIOD))
    }

    @Test
    fun `ReaderAuth leaf with duration exceeding 1187 days fails with INVALID_VALIDITY_PERIOD`() {
        val now = System.currentTimeMillis()
        val longValidityReaderLeaf = TestCertificateGenerator(
            subject = "C=GB,CN=Reader Leaf,ST=London",
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leaf()
            .withEkuOids(listOf("1.0.18013.5.1.6"))
            .withValidity(Date(now), Date(now + 1188L * 86400000L))
            .build()

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(longValidityReaderLeaf), CertificatePurpose.READER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.INVALID_VALIDITY_PERIOD))
    }

    @Test
    fun `IssuerAuth with Reader EKU fails with CROSS_PURPOSE_REJECTION`() {
        val readerLeaf = TestCertificateGenerator(
            subject = "C=GB,CN=Reader Leaf,ST=London",
            keyPair = leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = "CN=Root,C=GB,ST=London"
        ).leaf()
            .withEkuOids(listOf("1.0.18013.5.1.6"))
            .build()

        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(readerLeaf), CertificatePurpose.ISSUER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.CROSS_PURPOSE_REJECTION))
    }

    @Test
    fun `ReaderAuth with Issuer EKU fails with CROSS_PURPOSE_REJECTION`() {
        val violation = assertThrows(CertificateProfileViolation::class.java) {
            validator.validate(listOf(validIssuerLeaf), CertificatePurpose.READER_AUTH)
        }

        assertThat(violation.reason, equalTo(CertificateProfileReason.CROSS_PURPOSE_REJECTION))
    }

    @Test
    fun `Country code must come first within the subject`() {
        val cert = TestCertificateGenerator(
            subject = "CN=Leaf,C=GB,ST=London",
            keyPair = leafKeyPair,
            issuerKeyPair = intermediateKeyPair,
            issuer = "C=GB,CN=Intermediate,ST=London"
        ).leaf().build()
        val result = assertFailsWith<CertificateProfileViolation> {
            validator.validate(
                listOf(cert, CertificateStubs.rootCa),
                CertificatePurpose.ISSUER_AUTH
            )
        }

        val cause = result.cause
        assertThat(
            cause?.message,
            equalTo("Country property isn't first")
        )
    }

    private companion object {
        const val READER_AUTH_EKU = "1.0.18013.5.1.6"
        const val ISSUER_AUTH_EKU = "1.0.18013.5.1.2"
    }
}
