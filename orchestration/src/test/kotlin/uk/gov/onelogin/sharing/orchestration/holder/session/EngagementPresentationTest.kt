package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderCancellation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.displayState

class EngagementPresentationTest {

    @Test
    fun `withoutQr clears the payload and retains the cancellation rule`() {
        val presentation = EngagementPresentation(
            qrPayload = "qr",
            cancelRequiresConfirmation = false
        )
        val hidden = presentation.withoutQr()

        assertNull(hidden.qrPayload)
        assertEquals(presentation.cancelRequiresConfirmation, hidden.cancelRequiresConfirmation)
    }

    @Test
    fun `Engagement presentation supplies the cancellation policy for the display`() {
        val presentation = EngagementPresentation(
            qrPayload = "qr",
            cancelRequiresConfirmation = false
        )

        assertEquals(
            HolderCancellation.Cancel,
            HolderPresentation.Engagement(presentation).displayState().cancellation
        )
        assertEquals(
            HolderCancellation.ConfirmCancel,
            HolderPresentation.Engagement(
                presentation.copy(cancelRequiresConfirmation = true)
            ).displayState().cancellation
        )
        assertEquals(
            HolderCancellation.Unavailable,
            HolderPresentation.Engagement(
                presentation.copy(cancelRequiresConfirmation = null)
            ).displayState().cancellation
        )
    }
}
