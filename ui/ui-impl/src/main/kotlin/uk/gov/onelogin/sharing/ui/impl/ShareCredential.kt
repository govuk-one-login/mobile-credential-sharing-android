package uk.gov.onelogin.sharing.ui.impl

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import dev.zacsweers.metro.createGraphFactory
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.gov.android.ui.theme.m3.GdsLocalColorScheme
import uk.gov.logging.api.analytics.logging.v3.AnalyticsLogger
import uk.gov.onelogin.sharing.core.R as coreR
import uk.gov.onelogin.sharing.holder.HolderRoutes
import uk.gov.onelogin.sharing.holder.HolderRoutes.configureHolderRoutes
import uk.gov.onelogin.sharing.holder.SharingViewModel
import uk.gov.onelogin.sharing.holder.cancellation.dialog.HolderCancellationDialogNavigationExt.navigateToHolderUserCancellationDialog
import uk.gov.onelogin.sharing.holder.navigation.NavControllerSharingNavigation
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionState
import uk.gov.onelogin.sharing.sdk.api.presenter.CredentialPresenter
import uk.gov.onelogin.sharing.ui.impl.ShareCredentialAnalytics.closeButton
import uk.gov.onelogin.sharing.ui.impl.di.HolderUiGraph
import uk.gov.onelogin.sharing.ui.impl.di.SharingGraph

/**
 * Composable entry point for the Holder role (credential sharing).
 *
 * Renders the complete Holder UI flow including navigation, allowing users to share
 * their credentials with verifiers via QR code and Bluetooth.
 *
 * @param component The [CredentialPresenter] containing the app graph and configuration.
 * @param modifier Optional [Modifier] to apply to the root composable.
 */
@Composable
fun ShareCredential(component: CredentialPresenter, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val sharingNavigation = remember(navController, context) {
        NavControllerSharingNavigation(navController, context)
    }
    val uiGraph = remember(
        component.appGraph,
        component.credentialProvider,
        component.trustedReaderCertificates,
        sharingNavigation
    ) {
        createGraphFactory<HolderUiGraph.Factory>().create(
            component.appGraph,
            component.credentialProvider,
            component.trustedReaderCertificates,
            sharingNavigation
        )
    }
    val sharingGraph = remember(uiGraph) {
        createGraphFactory<SharingGraph.Factory>().create(
            sharingViewModel = uiGraph.sharingViewModel(),
            analyticsLogger = uiGraph.appGraph().analyticsLogger()
        )
    }
    val sharingViewModel = uiGraph.sharingViewModel()

    ShareCredential(
        analyticsLogger = uiGraph.appGraph().analyticsLogger(),
        navController = navController,
        modifier = modifier,
        sharingViewModel = sharingViewModel,
        viewModelFactory = sharingGraph.metroViewModelFactory
    )
}

private fun logCloseButtonEvent(analyticsLogger: AnalyticsLogger) {
    analyticsLogger.closeButton()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
internal fun ShareCredential(
    analyticsLogger: AnalyticsLogger,
    sharingViewModel: SharingViewModel,
    viewModelFactory: MetroViewModelFactory,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    uiDispatcher: CoroutineContext = Dispatchers.Main
) {
    val scope = rememberCoroutineScope { defaultDispatcher }
    val state: HolderSessionState by sharingViewModel.orchestrator.holderSessionState.collectAsStateWithLifecycle()

    val animationScope = rememberCoroutineScope()
    val dismissOffset = remember { Animatable(0f) }
    var contentHeight by remember { mutableIntStateOf(0) }
    var cancelJob by remember { mutableStateOf<Job?>(null) }
    var dismissJob by remember { mutableStateOf<Job?>(null) }

    val verticalDownAnimation: () -> Job = {
        dismissJob ?: animationScope.launch {
            dismissOffset.animateTo(targetValue = contentHeight.toFloat())
        }.also { dismissJob = it }
    }

    val onCancel: () -> Unit = {
        if (dismissJob == null && cancelJob?.isActive != true) {
            cancelJob = scope.launch {
                if (state.shouldConfirmCancellation()) {
                    withContext(uiDispatcher) {
                        navController.navigateToHolderUserCancellationDialog()
                    }
                } else {
                    sharingViewModel.orchestrator.cancel()
                    withContext(uiDispatcher) { verticalDownAnimation() }
                }
            }
        }
    }

    CompositionLocalProvider(LocalMetroViewModelFactory provides viewModelFactory) {
        Surface(
            modifier = modifier
                .onSizeChanged { contentHeight = it.height }
                .graphicsLayer { translationY = dismissOffset.value }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                if (state.userCanCancel()) {
                    CloseButtonAppBar(
                        showClose = !state.hideCloseButton(),
                        onCancel = {
                            scope.launch { logCloseButtonEvent(analyticsLogger) }
                            onCancel()
                        }
                    )
                }

                NavHost(
                    navController = navController,
                    startDestination = HolderRoutes,
                    modifier = Modifier.fillMaxSize()
                ) {
                    configureHolderRoutes()
                }

                var graphReady = rememberSaveable { false }

                LaunchedEffect(graphReady) {
                    if (graphReady) {
                        sharingViewModel.onLoad()
                    }
                }

                SideEffect {
                    graphReady = true
                }
            }
        }
    }

    BackHandler(enabled = state.userCanCancel() || state.blocksSystemBack()) {
        if (state.userCanCancel()) onCancel()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CloseButtonAppBar(
    showClose: Boolean,
    modifier: Modifier = Modifier,
    scrollBehaviour: TopAppBarScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(),
    onCancel: () -> Unit = {}
) {
    TopAppBar(
        title = {},
        modifier = modifier,
        navigationIcon = {
            if (showClose) {
                IconButton(onCancel) {
                    Icon(
                        painter = painterResource(coreR.drawable.filled_close),
                        contentDescription = "Close",
                        tint = GdsLocalColorScheme.current.topBarIcon
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = GdsLocalColorScheme.current.topBarScrolledBackground
        ),
        scrollBehavior = scrollBehaviour
    )
}
