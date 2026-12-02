package uk.gov.onelogin.sharing.verification.cose.internal.path

import java.security.cert.X509Certificate
import javax.security.auth.x500.X500Principal

internal val X509Certificate.subjectPrincipalDn get() = subjectX500Principal.getName(
    X500Principal.RFC2253
)
