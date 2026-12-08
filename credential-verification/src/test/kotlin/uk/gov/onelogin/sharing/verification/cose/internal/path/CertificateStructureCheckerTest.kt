package uk.gov.onelogin.sharing.verification.cose.internal.path

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import uk.gov.onelogin.sharing.verification.cose.CoseVerificationFailure
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.LEAF_DN
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.ROOT_DN

@RunWith(TestParameterInjector::class)
class CertificateStructureCheckerTest {
    private val validator = CertificateChainValidatorImpl()

    @Test
    fun `valid structural integrity passes`() {
        validator.verify(
            listOf(CertificateStubs.leafSignedByRoot),
            CertificateStubs.rootCa
        )
    }

    @Test
    fun `valid chain with intermediate passes`() {
        validator.verify(
            listOf(CertificateStubs.leaf, CertificateStubs.intermediateCa),
            CertificateStubs.rootCa
        )
    }

    // AC2: Disallowed critical extension
    @Test
    fun `cert with disallowed critical extension throws UNTRUSTED_CERTIFICATE`(
        @TestParameter(valuesProvider = DisallowedCriticalExtProvider::class) case: StructureCase
    ) {
        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(case.chain, case.root)
        }
    }

    // AC3: Forbidden extension present
    @Test
    fun `cert with forbidden extension throws UNTRUSTED_CERTIFICATE`(
        @TestParameter(valuesProvider = ForbiddenExtensionProvider::class) case: StructureCase
    ) {
        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(case.chain, case.root)
        }
    }

    // AC5: Invalid serial number
    @Test
    fun `cert with invalid serial number throws UNTRUSTED_CERTIFICATE`(
        @TestParameter(valuesProvider = InvalidSerialProvider::class) case: StructureCase
    ) {
        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(case.chain, case.root)
        }
    }

    // AC6: Invalid SubjectKeyIdentifier - absent or critical
    @Test
    fun `cert without SKI throws UNTRUSTED_CERTIFICATE`() {
        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().withoutSki().build()

        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(listOf(leaf), CertificateStubs.rootCa)
        }
    }

    @Test
    fun `cert with critical SKI extension throws UNTRUSTED_CERTIFICATE`() {
        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().withCriticalSki().build()

        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(listOf(leaf), CertificateStubs.rootCa)
        }
    }

    // AC7: Invalid AuthorityKeyIdentifier - absent or critical
    @Test
    fun `cert without AKI throws UNTRUSTED_CERTIFICATE`() {
        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().withoutAki().build()

        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(listOf(leaf), CertificateStubs.rootCa)
        }
    }

    @Test
    fun `cert with critical AKI extension throws UNTRUSTED_CERTIFICATE`() {
        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().withCriticalAki().build()

        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(listOf(leaf), CertificateStubs.rootCa)
        }
    }

    // AC8: Disallowed signing algorithm
    @Test
    fun `cert with RSA signing algorithm throws UNSUPPORTED_ALGORITHM`() {
        val rsaKeyPair = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048)
        }.generateKeyPair()

        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = rsaKeyPair,
            issuer = ROOT_DN
        ).leaf().withSignatureAlgorithm("SHA256withRSA").build()

        val root = TestCertificateGenerator(
            subject = ROOT_DN,
            keyPair = rsaKeyPair,
            issuerKeyPair = rsaKeyPair,
            issuer = ROOT_DN
        ).ca().withSignatureAlgorithm("SHA256withRSA").build()

        assertThrows(CoseVerificationFailure.UnsupportedAlgorithm::class.java) {
            validator.verify(listOf(leaf), root)
        }
    }

    @Test
    fun `empty certificate chain throws UNTRUSTED_CERTIFICATE`() {
        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(emptyList(), CertificateStubs.rootCa)
        }
    }

    @Test
    fun `chain containing trusted root certificate throws UNTRUSTED_CERTIFICATE`() {
        assertThrows(CoseVerificationFailure.UntrustedCertificate::class.java) {
            validator.verify(listOf(CertificateStubs.rootCa), CertificateStubs.rootCa)
        }
    }

    // AC9: Insufficient algorithm strength
    @Test
    fun `cert signed with SHA256 under P-384 issuer is supported`() {
        val p384KeyPair = generateEcKeyPair("secp384r1")

        val root = TestCertificateGenerator(
            subject = ROOT_DN,
            keyPair = p384KeyPair,
            issuerKeyPair = p384KeyPair,
            issuer = ROOT_DN
        ).ca().withSignatureAlgorithm("SHA384withECDSA").build()

        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = p384KeyPair,
            issuer = ROOT_DN
        ).leaf().withSignatureAlgorithm("SHA256withECDSA").build()

        validator.verify(listOf(leaf), root)
    }

    @Test
    fun `P-384 leaf certified by P-256 issuer using SHA256 passes`() {
        val p384LeafKeyPair = generateEcKeyPair("secp384r1")

        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = p384LeafKeyPair,
            issuerKeyPair = CertificateStubs.rootKeyPair,
            issuer = ROOT_DN
        ).leaf().withSignatureAlgorithm("SHA256withECDSA").build()

        validator.verify(listOf(leaf), CertificateStubs.rootCa)
    }

    @Test
    fun `cert signed with SHA384 under P-521 issuer throws UNSUPPORTED_ALGORITHM`() {
        val p521KeyPair = generateEcKeyPair("secp521r1")

        val root = TestCertificateGenerator(
            subject = ROOT_DN,
            keyPair = p521KeyPair,
            issuerKeyPair = p521KeyPair,
            issuer = ROOT_DN
        ).ca().withSignatureAlgorithm("SHA512withECDSA").build()

        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = p521KeyPair,
            issuer = ROOT_DN
        ).leaf().withSignatureAlgorithm("SHA384withECDSA").build()

        assertThrows(CoseVerificationFailure.UnsupportedAlgorithm::class.java) {
            validator.verify(listOf(leaf), root)
        }
    }

    // AC9: Valid strength
    @Test
    fun `cert signed with SHA384 under P-384 issuer passes`() {
        val p384KeyPair = generateEcKeyPair("secp384r1")

        val root = TestCertificateGenerator(
            subject = ROOT_DN,
            keyPair = p384KeyPair,
            issuerKeyPair = p384KeyPair,
            issuer = ROOT_DN
        ).ca().withSignatureAlgorithm("SHA384withECDSA").build()

        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = p384KeyPair,
            issuer = ROOT_DN
        ).leaf().withSignatureAlgorithm("SHA384withECDSA").build()

        validator.verify(listOf(leaf), root)
    }

    @Test
    fun `cert signed with SHA512 under P-521 issuer throws UNSUPPORTED_ALGORITHM`() {
        val p521KeyPair = generateEcKeyPair("secp521r1")

        val root = TestCertificateGenerator(
            subject = ROOT_DN,
            keyPair = p521KeyPair,
            issuerKeyPair = p521KeyPair,
            issuer = ROOT_DN
        ).ca().withSignatureAlgorithm("SHA512withECDSA").build()

        val leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = p521KeyPair,
            issuer = ROOT_DN
        ).leaf().withSignatureAlgorithm("SHA512withECDSA").build()

        assertThrows(CoseVerificationFailure.UnsupportedAlgorithm::class.java) {
            validator.verify(listOf(leaf), root)
        }
    }

    private fun generateEcKeyPair(curve: String): KeyPair =
        KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec(curve))
        }.generateKeyPair()
}
