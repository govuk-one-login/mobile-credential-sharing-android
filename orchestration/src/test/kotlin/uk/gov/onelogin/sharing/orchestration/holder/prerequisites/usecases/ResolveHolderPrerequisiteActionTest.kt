package uk.gov.onelogin.sharing.orchestration.holder.prerequisites.usecases

import androidx.activity.result.ActivityResultLauncher
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.Called
import io.mockk.confirmVerified
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.orchestration.FakeOrchestrator
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderCancellation
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderDisplayState
import uk.gov.onelogin.sharing.orchestration.holder.presentation.HolderPresentation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.prerequisites.api.PrerequisiteAction
import uk.gov.onelogin.sharing.prerequisites.api.state.BluetoothState
import uk.gov.onelogin.sharing.prerequisites.api.state.CameraState
import uk.gov.onelogin.sharing.prerequisites.impl.MissingPrerequisites
import uk.gov.onelogin.sharing.prerequisites.permissions.FakePermissionChecker

@RunWith(AndroidJUnit4::class)
class ResolveHolderPrerequisiteActionTest {

    private lateinit var initialHolderState: HolderSessionState

    private val launcher: ActivityResultLauncher<PrerequisiteAction> = mockk(relaxed = true)

    private val orchestrator by lazy {
        FakeOrchestrator(
            initialHolderState = MutableStateFlow(initialHolderState)
        )
    }

    private val logger = MemorisedLogger()
    private val permissionChecker = FakePermissionChecker()

    private val resolver by lazy {
        ResolveHolderPrerequisiteAction(
            logger = logger,
            orchestrator = orchestrator,
            permissionChecker = permissionChecker
        )
    }

    @Test
    fun `Launches actions from Missing prerequisites`() = runTest {
        val missingPrerequisite = MissingPrerequisites.Bluetooth(
            BluetoothState.PermissionNotGranted
        )
        initialHolderState = HolderSessionState.Preflight(
            listOf(missingPrerequisite)
        )
        resolver.resolve(launcher)

        verify { launcher.launch(withArg { missingPrerequisite.getAction() }) }
        confirmVerified(launcher)
    }

    @Test
    fun `Launches occur based on the number of recoverable actions`() = runTest {
        val missingPrerequisites = listOf(
            MissingPrerequisites.Bluetooth(BluetoothState.PermissionNotGranted),
            MissingPrerequisites.Camera(CameraState.Restricted)
        )
        initialHolderState = HolderSessionState.Preflight(missingPrerequisites)
        resolver.resolve(launcher)

        verify(exactly = missingPrerequisites.size - 1) {
            launcher.launch(any())
        }
        confirmVerified(launcher)
    }

    @Test
    fun `Unrecoverable prerequisites cannot launch actions`() = runTest {
        initialHolderState = HolderSessionState.Preflight(
            listOf(
                MissingPrerequisites.Bluetooth(BluetoothState.Unsupported)
            )
        )

        resolver.resolve(launcher)

        verify { launcher wasNot Called }
        confirmVerified(launcher)
    }

    @Test
    fun `Non-preflight states cannot launch actions`() = runTest {
        initialHolderState = HolderSessionState.NotStarted

        resolver.resolve(launcher)

        verify { launcher wasNot Called }
        confirmVerified(launcher)
    }

    @Test
    fun `Blocked display never launches pending Bluetooth actions`() = runTest {
        val readiness = HolderPresentation.Readiness(
            listOf(MissingPrerequisites.Bluetooth(BluetoothState.PermissionUndetermined))
        )
        val orchestrator = FakeOrchestrator(
            displayState = MutableStateFlow(
                HolderDisplayState(readiness, HolderCancellation.Blocked)
            )
        )
        val resolver = ResolveHolderPrerequisiteAction(orchestrator, permissionChecker, logger)

        resolver.resolve(launcher)

        verify { launcher wasNot Called }
        assertTrue(permissionChecker.markedPermissions.isEmpty())
    }

    @Test
    fun `Marks permissions as requested when launching RequestPermissions action`() = runTest {
        val missingPrerequisite = MissingPrerequisites.Bluetooth(
            BluetoothState.PermissionUndetermined
        )
        initialHolderState = HolderSessionState.Preflight(
            listOf(missingPrerequisite)
        )
        resolver.resolve(launcher)

        val expectedPermissions =
            (missingPrerequisite.getAction() as PrerequisiteAction.RequestPermissions).permissions
        assertTrue(permissionChecker.markedPermissions.containsAll(expectedPermissions))
    }

    @Test
    fun `Does not mark permissions when action is not RequestPermissions`() = runTest {
        initialHolderState = HolderSessionState.Preflight(
            listOf(
                MissingPrerequisites.Bluetooth(BluetoothState.PermissionDeniedPermanently)
            )
        )
        resolver.resolve(launcher)

        assertTrue(permissionChecker.markedPermissions.isEmpty())
    }
}
