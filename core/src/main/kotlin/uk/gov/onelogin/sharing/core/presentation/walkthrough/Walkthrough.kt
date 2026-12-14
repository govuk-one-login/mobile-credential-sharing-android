package uk.gov.onelogin.sharing.core.presentation.walkthrough

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import uk.gov.android.ui.componentsv2.button.ButtonTypeV2
import uk.gov.android.ui.componentsv2.button.GdsButton
import uk.gov.onelogin.sharing.core.R
import uk.gov.onelogin.sharing.core.presentation.preview.PreviewContent

private const val PREVIEW_STEP_COUNT = 3

/**
 * A multi-page guide that displays [steps] in order, starting on the first step.
 *
 * Back and the bottom button are disabled while a page transition is in progress, and only update
 * once the new page settles. System Back moves back a page and is consumed on the first page, so it
 * never closes the walkthrough.
 *
 * @param steps The pages to display, in order. Must not be empty and must stay fixed for the
 * presentation.
 * @param onComplete Called on each accepted tap of the final page's button. The caller controls
 * dismissal.
 * @param onExit Called at most once per presentation when the User taps the exit button.
 * @param finalButtonTitle The label for the final page's button.
 * @param exitButtonTitle The label for the exit button.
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

    Scaffold(
        modifier = modifier,
        topBar = {
            WalkthroughTopBar(
                showBack = !state.isFirstPage,
                backEnabled = !state.isTransitioning,
                exitButtonTitle = exitButtonTitle,
                onBack = state::back,
                onExit = {
                    if (!hasExited) {
                        hasExited = true
                        onExit()
                    }
                }
            )
        },
        bottomBar = {
            WalkthroughBottomButton(
                text = if (state.isFinalPage) {
                    finalButtonTitle
                } else {
                    stringResource(R.string.walkthrough_next)
                },
                onClick = {
                    when {
                        state.isTransitioning -> Unit
                        state.isFinalPage -> onComplete()
                        else -> state.next()
                    }
                }
            )
        }
    ) { contentPadding ->
        HorizontalPager(
            state = state.pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
        ) { index ->
            WalkthroughPage(
                step = steps[index],
                position = index + 1,
                total = steps.size
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalkthroughTopBar(
    showBack: Boolean,
    backEnabled: Boolean,
    exitButtonTitle: String,
    onBack: () -> Unit,
    onExit: () -> Unit
) {
    TopAppBar(
        title = {},
        navigationIcon = {
            if (showBack) {
                IconButton(onClick = onBack, enabled = backEnabled) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = stringResource(R.string.walkthrough_back)
                    )
                }
            }
        },
        actions = {
            TextButton(onClick = onExit) {
                Text(text = exitButtonTitle)
            }
        }
    )
}

@Composable
private fun WalkthroughBottomButton(text: String, onClick: () -> Unit) {
    GdsButton(
        text = text,
        buttonType = ButtonTypeV2.Primary(),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(16.dp)
    )
}

@Composable
private fun WalkthroughPage(step: WalkthroughStep, position: Int, total: Int) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = stringResource(R.string.walkthrough_step_indicator, position, total),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        step.content()
    }
}

@PreviewContent
@Composable
internal fun WalkthroughPreview() {
    MaterialTheme {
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
