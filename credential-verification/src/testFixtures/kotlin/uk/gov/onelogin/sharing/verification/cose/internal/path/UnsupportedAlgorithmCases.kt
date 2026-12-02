package uk.gov.onelogin.sharing.verification.cose.internal.path

import com.google.testing.junit.testparameterinjector.TestParameterValuesProvider
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.LEAF_DN
import uk.gov.onelogin.sharing.verification.cose.internal.path.CertificateStubs.ROOT_DN
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec

/**
 * Supplies [UnsupportedAlgorithmCase]s for `@TestParameter`.
 */
data class UnsupportedAlgorithmCase(
    val description: String,
    val chain: List<X509Certificate>,
    val root: X509Certificate
) {
    override fun toString(): String = description
}

class UnsupportedAlgorithmProvider : TestParameterValuesProvider() {
    override fun provideValues(context: Context?): List<UnsupportedAlgorithmCase> {
        val rsaKeyPair = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048)
        }.generateKeyPair()

        val rsaLeaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = rsaKeyPair,
            issuer = ROOT_DN
        ).leaf().withSignatureAlgorithm("SHA256withRSA").build()

        val rsaRoot = TestCertificateGenerator(
            subject = ROOT_DN,
            keyPair = rsaKeyPair,
            issuerKeyPair = rsaKeyPair,
            issuer = ROOT_DN
        ).ca().withSignatureAlgorithm("SHA256withRSA").build()

        val p521KeyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp521r1"))
        }.generateKeyPair()

        val p521Root = TestCertificateGenerator(
            subject = ROOT_DN,
            keyPair = p521KeyPair,
            issuerKeyPair = p521KeyPair,
            issuer = ROOT_DN
        ).ca().withSignatureAlgorithm("SHA512withECDSA").build()

        val p521Leaf = TestCertificateGenerator(
            subject = LEAF_DN,
            keyPair = CertificateStubs.leafKeyPair,
            issuerKeyPair = p521KeyPair,
            issuer = ROOT_DN
        ).leaf().withSignatureAlgorithm("SHA512withECDSA").build()

        return listOf(
            UnsupportedAlgorithmCase(
                description = "RSA signing algorithm",
                chain = listOf(rsaLeaf),
                root = rsaRoot
            ),
            UnsupportedAlgorithmCase(
                description = "P-521 curve (outside P-256/P-384 allow-list)",
                chain = listOf(p521Leaf),
                root = p521Root
            )
        )
    }
}
