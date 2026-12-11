package uk.gov.onelogin.sharing.core.presentation.walkthrough

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

/**
 * The content of a single [Walkthrough] page.
 *
 * The content fills the page width and must not scroll vertically, as [Walkthrough] scrolls the
 * step indicator and content together.
 */
@Immutable
class WalkthroughStep(val content: @Composable () -> Unit)
