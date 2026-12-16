package uk.gov.onelogin.sharing.orchestration.holder.session

/**
 * The information shown to the User on a transitional loading screen.
 *
 * The Orchestrator publishes this value in Holder display state as the Session progresses.
 * The display policy uses [isCancellable] to handle Back and [showCloseButton] to decide
 * whether the toolbar shows a Close button.
 *
 * The Orchestrator uses [Phase.SharingDetails] when sending the response and when waiting
 * for the Verifier. Both protocol phases share the same loading screen.
 *
 * @param phase Which loading phase is in progress. Drives the displayed label and the GA4 identity.
 * @param isCancellable Whether the User may cancel (system back, and in future a secondary "back"
 * button) during this phase.
 * @param showCloseButton Whether the toolbar close icon is shown during this phase. Independent of
 * [isCancellable]: a phase can be cancellable while still hiding the close icon.
 */
data class ProgressPresentation(
    val phase: Phase,
    val isCancellable: Boolean,
    val showCloseButton: Boolean
) {
    /**
     * The loading phase currently in progress.
     */
    enum class Phase {
        /** The device is establishing the connection and getting the list of requested details. */
        GettingDetails,

        /** The device is sharing the User's details and awaiting the Verifier to resolve. */
        SharingDetails
    }

    companion object {
        /**
         * "Getting list of details" — cancellable with the close icon shown while the connection is
         * established and the request is processed.
         */
        val GettingDetails = ProgressPresentation(
            phase = Phase.GettingDetails,
            isCancellable = true,
            showCloseButton = true
        )

        /**
         * "Sharing your details" — no cancel behaviour: the User cannot back out and the close
         * icon is hidden. Used from sending the response through to awaiting the Verifier's
         * resolution so the screen does not change on send and an in-flight transaction cannot be
         * cancelled.
         */
        val SharingDetails = ProgressPresentation(
            phase = Phase.SharingDetails,
            isCancellable = false,
            showCloseButton = false
        )
    }
}
