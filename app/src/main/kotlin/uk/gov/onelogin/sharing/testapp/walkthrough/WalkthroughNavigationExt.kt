package uk.gov.onelogin.sharing.testapp.walkthrough

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.datasource.LoremIpsum
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import uk.gov.onelogin.sharing.core.presentation.walkthrough.Walkthrough
import uk.gov.onelogin.sharing.core.presentation.walkthrough.WalkthroughStep

private const val LONG_CONTENT_PARAGRAPHS = 15

object WalkthroughNavigationExt {
    fun NavController.navigateToWalkthrough() = navigate(WalkthroughRoute)

    internal fun NavGraphBuilder.configureWalkthrough(controller: NavController) {
        composable<WalkthroughRoute> {
            Walkthrough(
                steps = sampleSteps,
                onComplete = dropUnlessResumed { controller.popBackStack() },
                onExit = dropUnlessResumed { controller.popBackStack() },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    private val sampleSteps = listOf(
        sampleStep(heading = "First step", paragraphs = 1),
        sampleStep(heading = "Second step", paragraphs = 1),
        sampleStep(heading = "Long content step", paragraphs = LONG_CONTENT_PARAGRAPHS),
        sampleStep(heading = "Final step", paragraphs = 1)
    )

    private fun sampleStep(heading: String, paragraphs: Int) = WalkthroughStep {
        Column {
            Text(
                text = heading,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(vertical = 16.dp)
                    .semantics { heading() }
            )
            repeat(paragraphs) { index ->
                Text(
                    text = "Paragraph ${index + 1} ${LoremIpsum(words = 50).values.first()}",
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
        }
    }
}
