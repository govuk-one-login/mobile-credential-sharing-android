package uk.gov.onelogin.sharing.verification.cose.internal.path

import java.security.cert.X509Certificate
import javax.security.auth.x500.X500Principal
import uk.gov.onelogin.sharing.verification.cose.internal.nameAttributesFromDer

/**
 * @return The [X500Principal.RFC2253] variant of the [X509Certificate.getSubjectX500Principal]
 * value.
 * @see X500Principal.getName
 */
internal val X509Certificate.subjectPrincipalDn get() = subjectX500Principal.getName(
    X500Principal.RFC2253
)

/**
 *
 *
 * @see nameAttributesFromDer
 */
internal val X509Certificate.subjectPrincipalNameAttributes
    get() = subjectX500Principal.encoded.nameAttributesFromDer
