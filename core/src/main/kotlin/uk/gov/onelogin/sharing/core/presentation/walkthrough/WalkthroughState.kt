package uk.gov.onelogin.sharing.core.presentation.walkthrough

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Navigation state for [Walkthrough].
 *
 * Controls are derived from the settled page, so they only update once a transition completes.
 * Page changes are ignored while a transition is in progress, so repeated input cannot skip pages.
 */
@Stable
internal class WalkthroughState(val pagerState: PagerState, private val scope: CoroutineScope) {
    private var isAnimating by mutableStateOf(false)

    val page: Int get() = pagerState.settledPage
    val isFirstPage: Boolean get() = page == 0
    val isFinalPage: Boolean get() = page == pagerState.pageCount - 1
    val isTransitioning: Boolean get() = isAnimating || pagerState.isScrollInProgress

    fun back() {
        if (!isFirstPage) goToPage(page - 1)
    }

    fun next() {
        if (!isFinalPage) goToPage(page + 1)
    }

    private fun goToPage(target: Int) {
        if (isTransitioning) return
        isAnimating = true
        scope.launch {
            try {
                pagerState.animateScrollToPage(target)
            } finally {
                isAnimating = false
            }
        }
    }
}

/**
 * Restores the last settled page rather than the default [PagerState] saver's current page, which
 * can point at the incoming page when recreation interrupts a swipe.
 */
@Composable
internal fun rememberWalkthroughState(pageCount: Int): WalkthroughState {
    var savedPage by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = remember { PagerState(currentPage = savedPage) { pageCount } }
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { savedPage = it }
    }

    return remember(pagerState, scope) { WalkthroughState(pagerState, scope) }
}
