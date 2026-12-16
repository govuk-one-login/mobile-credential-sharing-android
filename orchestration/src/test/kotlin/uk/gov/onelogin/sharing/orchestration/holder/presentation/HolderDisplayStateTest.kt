package uk.gov.onelogin.sharing.orchestration.holder.presentation

import com.google.testing.junit.testparameterinjector.KotlinTestParameters.testValues
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionStateStubs.consentPresentationStub
import uk.gov.onelogin.sharing.orchestration.holder.session.ProgressPresentation.Companion.GettingDetails
import uk.gov.onelogin.sharing.orchestration.holder.session.ProgressPresentation.Companion.SharingDetails
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites

@RunWith(TestParameterInjector::class)
class HolderDisplayStateTest {

    @Test
    fun `Bluetooth readiness hides Close after the user declines to turn Bluetooth on`(
        @TestParameter enableBluetoothDenied: Boolean
    ) {
        val bluetooth = MissingPrerequisites.Bluetooth(BluetoothState.PoweredOff)
        val display = HolderPresentation.Readiness(
            missingPrerequisites = listOf(bluetooth),
            enableBluetoothDenied = enableBluetoothDenied
        ).displayState()

        assertTrue(display.userCanCancel())
        assertEquals(enableBluetoothDenied, display.hideCloseButton())
        assertFalse(display.shouldConfirmCancellation())
        assertFalse(display.blocksSystemBack())
    }

    @Test
    fun `Readiness without prerequisites has no Bluetooth action and allows cancellation`() {
        val readiness = HolderPresentation.Readiness(emptyList())
        val display = readiness.displayState()

        assertFalse(readiness.requiresBluetoothEnabled())
        assertFalse(readiness.requiresBluetoothPermission())
        assertFalse(readiness.requiresBluetoothEnabledAfterDenial())
        assertTrue(display.userCanCancel())
        assertFalse(display.hideCloseButton())
        assertFalse(display.shouldConfirmCancellation())
        assertFalse(display.blocksSystemBack())
    }

    @Test
    fun `Readiness selects the Bluetooth action for the reported prerequisite`(
        @TestParameter bluetooth: BluetoothState = testValues(
            BluetoothState.PoweredOff,
            BluetoothState.PermissionNotGranted,
            BluetoothState.PermissionUndetermined,
            BluetoothState.PermissionDeniedPermanently
        )
    ) {
        val readiness = HolderPresentation.Readiness(
            missingPrerequisites = listOf(MissingPrerequisites.Bluetooth(bluetooth))
        )
        val afterDenial = readiness.copy(enableBluetoothDenied = true)

        assertEquals(bluetooth == BluetoothState.PoweredOff, readiness.requiresBluetoothEnabled())
        assertEquals(
            bluetooth == BluetoothState.PermissionNotGranted,
            readiness.requiresBluetoothPermission()
        )
        assertFalse(readiness.requiresBluetoothEnabledAfterDenial())
        assertEquals(
            bluetooth == BluetoothState.PoweredOff,
            afterDenial.requiresBluetoothEnabledAfterDenial()
        )
    }

    @Test
    fun `Consent confirms denial without exposing a Close button`() {
        val display = HolderPresentation.Consent(consentPresentationStub).displayState()

        assertEquals(HolderCancellation.ConfirmDenial, display.cancellation)
        assertTrue(display.userCanCancel())
        assertTrue(display.hideCloseButton())
        assertTrue(display.shouldConfirmCancellation())
        assertFalse(display.blocksSystemBack())
    }

    @Test
    fun `Getting details allows confirmed cancellation`() {
        val display = HolderPresentation.Progress(GettingDetails).displayState()

        assertTrue(display.userCanCancel())
        assertFalse(display.hideCloseButton())
        assertTrue(display.shouldConfirmCancellation())
        assertFalse(display.blocksSystemBack())
    }

    @Test
    fun `Sharing details blocks Back and hides Close`() {
        val display = HolderPresentation.Progress(SharingDetails).displayState()

        assertFalse(display.userCanCancel())
        assertTrue(display.hideCloseButton())
        assertFalse(display.shouldConfirmCancellation())
        assertTrue(display.blocksSystemBack())
    }

    @Test
    fun `Progress can allow Back and hide Close`() {
        val progress = SharingDetails.copy(isCancellable = true)
        val display = HolderPresentation.Progress(progress).displayState()

        assertTrue(display.userCanCancel())
        assertTrue(display.hideCloseButton())
        assertTrue(display.shouldConfirmCancellation())
        assertFalse(display.blocksSystemBack())
    }

    @Test
    fun `Idle and resolution disable cancellation and leave Back available`(
        @TestParameter presentation: HolderPresentation = testValues(
            HolderPresentation.Idle,
            HolderPresentation.Resolution(HolderResolution.Approved),
            HolderPresentation.Resolution(HolderResolution.Cancelled),
            HolderPresentation.Resolution(
                HolderResolution.Failure(HolderFailureKind.Generic, "Failed")
            )
        )
    ) {
        val display = presentation.displayState()

        assertFalse(display.userCanCancel())
        assertTrue(display.hideCloseButton())
        assertFalse(display.shouldConfirmCancellation())
        assertFalse(display.blocksSystemBack())
    }
}
