package uk.gov.onelogin.sharing.orchestration.holder.session

/**
 * User-facing failure buckets.
 *
 * Internal session errors are mapped to these for display; raw diagnostics are not surfaced.
 */
enum class FailureCategory {
    ReaderAuthentication,
    UnfulfillableRequest,
    PortraitMissing,
    TooManyAgeAttributes,
    BluetoothTurnedOff,
    BluetoothPermissionsRevoked,
    BluetoothConnection,
    Generic
}

/**
 * The user-facing result of a resolved Holder journey.
 */
sealed interface ResolutionResult {
    /**
     * Confirmation awaiting dismissal: the holder's response was sent
     */
    data object DetailsShared : ResolutionResult

    /**
     * Error explanation awaiting dismissal: nothing matched the request
     */
    data object Unfulfillable : ResolutionResult

    /**
     * Local error explanation awaiting dismissal for a terminal failure
     */
    data class Failed(val category: FailureCategory) : ResolutionResult
}

/**
 * Presentation payload for a resolved Holder journey.
 *
 * The UI selects localised text and success or error styling from [result] the calls
 * [dismissJourney] after user dismissal. A `null` [result] causes immediate dismissal.
 */
data class ResolutionPresentation(val result: ResolutionResult?)
