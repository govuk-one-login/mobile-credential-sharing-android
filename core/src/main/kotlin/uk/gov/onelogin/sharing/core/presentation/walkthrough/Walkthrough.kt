package uk.gov.onelogin.sharing.core.presentation.walkthrough

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import uk.gov.android.ui.componentsv2.button.ButtonTypeV2
import uk.gov.android.ui.componentsv2.button.GdsButton
import uk.gov.android.ui.componentsv2.button.GdsIconButtonDefaults
import uk.gov.android.ui.componentsv2.topappbar.GdsTopAppBar
import uk.gov.android.ui.patterns.leftalignedscreen.v3.LeftAlignedScreen
import uk.gov.android.ui.theme.m3.GdsTheme
import uk.gov.android.ui.theme.spacingDouble
import uk.gov.onelogin.sharing.core.R
import uk.gov.onelogin.sharing.core.presentation.preview.PreviewContent

private const val PREVIEW_STEP_COUNT = 3

/**
 * Shows [steps] in order
 *
 * @param steps Must not be empty and must stay fixed for the presentation.
 * @param onComplete Called on each tap of the final page's button
 * @param onExit Called at most once per presentation.
 */
@Composable
fun Walkthrough(
    steps: List<WalkthroughStep>,
    onComplete: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    finalButtonTitle: String = stringResource(R.string.walkthrough_done),
    exitButtonTitle: String = stringResource(R.string.walkthrough_close)
) {
    require(steps.isNotEmpty()) { "Walkthrough requires at least one step" }

    val state = rememberWalkthroughState(pageCount = steps.size)
    var hasExited by rememberSaveable { mutableStateOf(false) }

    BackHandler(onBack = state::back)

    Surface(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            WalkthroughTopBar(
                state = state,
                exitButtonTitle = exitButtonTitle,
                onExit = {
                    if (!hasExited) {
                        hasExited = true
                        onExit()
                    }
                }
            )
            HorizontalPager(
                state = state.pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { index ->
                WalkthroughPage(step = steps[index], position = index + 1, total = steps.size)
            }
            WalkthroughPrimaryButton(
                state = state,
                finalButtonTitle = finalButtonTitle,
                onComplete = onComplete
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalkthroughTopBar(
    state: WalkthroughState,
    exitButtonTitle: String,
    onExit: () -> Unit
) {
    GdsTopAppBar(
        navigationButton = GdsIconButtonDefaults.defaultBackContent()
            .takeUnless { state.isFirstPage },
        onClick = state::back,
        menu = {
            TextButton(onClick = onExit) {
                Text(text = exitButtonTitle)
            }
        }
    )
}

@Composable
private fun WalkthroughPrimaryButton(
    state: WalkthroughState,
    finalButtonTitle: String,
    onComplete: () -> Unit
) {
    GdsButton(
        text = if (state.isFinalPage) {
            finalButtonTitle
        } else {
            stringResource(R.string.walkthrough_next)
        },
        buttonType = ButtonTypeV2.Primary(),
        onClick = {
            when {
                state.isTransitioning -> Unit
                state.isFinalPage -> onComplete()
                else -> state.next()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(spacingDouble)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalkthroughPage(step: WalkthroughStep, position: Int, total: Int) {
    LeftAlignedScreen(
        body = { horizontalPadding ->
            Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                Text(
                    text = stringResource(R.string.walkthrough_step_indicator, position, total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                step.content()
            }
        }
    )
}

@PreviewContent
@Composable
internal fun WalkthroughPreview() {
    GdsTheme {
        Walkthrough(
            steps = List(PREVIEW_STEP_COUNT) { index ->
                WalkthroughStep {
                    Text(
                        text = "Step ${index + 1} content",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            },
            onComplete = {},
            onExit = {}
        )
    }
}
