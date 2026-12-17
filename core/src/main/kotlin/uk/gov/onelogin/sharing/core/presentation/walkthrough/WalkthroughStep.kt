package uk.gov.onelogin.sharing.core.presentation.walkthrough

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

/** Page content; must not scroll vertically, as [Walkthrough] scrolls each page. */
@Immutable
class WalkthroughStep(val content: @Composable () -> Unit)
