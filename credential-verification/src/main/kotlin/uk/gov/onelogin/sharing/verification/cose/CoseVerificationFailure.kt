package uk.gov.onelogin.sharing.verification.cose

/**
 * Sealed hierarchy for typed COSE verification failures.
 */
sealed class CoseVerificationFailure(
    override val message: String? = null,
    override val cause: Throwable? = null
) : Exception(message, cause) {
    /** The COSE_Sign1 structure is invalid or malformed. */
    data object MalformedCoseSign1 : CoseVerificationFailure()

    /** The required x5chain (certificate chain) is missing from the COSE headers. */
    data object MissingX5Chain : CoseVerificationFailure()

    /** The algorithm used in the COSE_Sign1 is not supported (only ES256 and ES384 allowed). */
    data object UnsupportedAlgorithm : CoseVerificationFailure()

    /** The cryptographic signature could not be verified. */
    data object InvalidSignature : CoseVerificationFailure()

    /** The certificate chain is not trusted or invalid. */
    data class UntrustedCertificate(
        override val message: String? = null,
        override val cause: Throwable? = null
    ) : CoseVerificationFailure(message, cause)

    /** A certificate in the chain has expired. */
    data object ExpiredCertificate : CoseVerificationFailure()

    /**
     * The certificate does not match the required profile (e.g., Issuer vs Reader).
     *
     * @param reason The high-level reason for the violation.
     * @param cause The underlying exception if available. Defaults to `null`, meaning that the
     * [reason] best represents the failure.
     */
    data class CertificateProfileViolation(
        val reason: CertificateProfileReason,
        override val cause: Throwable? = null
    ) : CoseVerificationFailure(cause = cause)
}

/**
 * Stable reason identifiers for certificate profile validation failures.
 */
enum class CertificateProfileReason {
    INVALID_VALIDITY_PERIOD,
    INVALID_KEY_USAGE,
    INVALID_EXTENDED_KEY_USAGE,
    MISSING_CRITICAL_EXTENSION,
    UNSUPPORTED_ALGORITHM,
    CROSS_PURPOSE_REJECTION
}
