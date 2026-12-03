package uk.gov.onelogin.sharing.verification.cose.internal.path

import java.security.cert.X509Certificate
import javax.security.auth.x500.X500Principal
import uk.gov.onelogin.sharing.verification.cose.internal.exampleNameAttributesFromDer
import uk.gov.onelogin.sharing.verification.cose.internal.nameAttributesFromDer

/**
 * @return The [X500Principal.RFC2253] variant of the [X509Certificate.getSubjectX500Principal]
 * value.
 * @see X500Principal.getName
 */
internal val X509Certificate.subjectPrincipalDn: String
    get() = subjectX500Principal.getName(X500Principal.RFC2253)

/**
 * @return An ordered [List] of OID names from the subject principal's [ByteArray].
 * @see nameAttributesFromDer
 * @sample exampleNameAttributesFromDer
 */
internal val X509Certificate.subjectPrincipalNameAttributes: List<String>
    get() = subjectX500Principal.encoded.nameAttributesFromDer
