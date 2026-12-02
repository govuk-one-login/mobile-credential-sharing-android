package uk.gov.onelogin.sharing.verification.cose.internal.path

import java.security.cert.X509Certificate

internal const val DN_FORMAT = "RFC2253"

internal fun X509Certificate.getPrincipalDn() = subjectX500Principal.getName(
    DN_FORMAT
)