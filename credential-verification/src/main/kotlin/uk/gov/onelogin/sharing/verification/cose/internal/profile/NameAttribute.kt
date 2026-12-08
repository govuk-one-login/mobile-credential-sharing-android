package uk.gov.onelogin.sharing.verification.cose.internal.profile

import javax.security.auth.x500.X500Principal

/**
 * Domain object representation of the [X500Principal.getEncoded] property.
 *
 * @see javax.security.auth.x500.X500Principal.getEncoded
 * @see uk.gov.onelogin.sharing.verification.cose.internal.attributesFromDer
 */
internal data class NameAttribute(val oid: String, val name: String, val value: String)
