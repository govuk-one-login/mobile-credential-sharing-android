package uk.gov.onelogin.sharing.testapp.walkthrough

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import uk.gov.android.ui.componentsv2.heading.GdsHeading
import uk.gov.android.ui.componentsv2.heading.GdsHeadingAlignment
import uk.gov.onelogin.sharing.core.presentation.walkthrough.Walkthrough
import uk.gov.onelogin.sharing.core.presentation.walkthrough.WalkthroughStep
import uk.gov.onelogin.sharing.testapp.R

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
        sampleStep(
            heading = "Share your licence, do not show it",
            body = R.string.walkthrough_step_1_body,
            image = R.drawable.walkthrough_step_1
        ),
        sampleStep(
            heading = "Use Bluetooth to connect securely",
            body = R.string.walkthrough_step_2_body,
            image = R.drawable.walkthrough_step_2
        ),
        sampleStep(
            heading = "Share details needed for the check",
            body = R.string.walkthrough_step_3_body,
            image = R.drawable.walkthrough_step_3
        ),
        sampleStep(
            heading = "Get ready to use your digital diving licence",
            body = R.string.walkthrough_step_4_body
        )
    )

    private fun sampleStep(heading: String, @StringRes body: Int, @DrawableRes image: Int? = null) =
        WalkthroughStep {
            Column {
                GdsHeading(
                    text = heading,
                    modifier = Modifier.padding(vertical = 16.dp),
                    textAlign = GdsHeadingAlignment.LeftAligned
                )
                if (image != null) {
                    Image(
                        painter = painterResource(image),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp)
                    )
                }
                Text(
                    text = stringResource(body),
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
}
