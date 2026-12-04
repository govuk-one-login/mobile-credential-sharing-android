package uk.gov.onelogin.sharing.holder.error

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import uk.gov.android.ui.componentsv2.button.ButtonTypeV2
import uk.gov.android.ui.componentsv2.button.GdsButton
import uk.gov.android.ui.componentsv2.heading.GdsHeading
import uk.gov.android.ui.componentsv2.heading.GdsHeadingAlignment
import uk.gov.android.ui.componentsv2.images.GdsIcon
import uk.gov.android.ui.patterns.errorscreen.v2.ErrorScreenIcon
import uk.gov.onelogin.sharing.holder.R

fun errorTemplateTitle(titleText: String): @Composable (Dp) -> Unit = { horizontalPadding ->
    GdsHeading(
        text = titleText,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        textAlign = GdsHeadingAlignment.CenterAligned
    )
}

val errorIconContent: @Composable (Dp) -> Unit = { horizontalPadding ->
    GdsIcon(
        image = ImageVector.vectorResource(ErrorScreenIcon.ErrorIcon.icon),
        contentDescription = stringResource(ErrorScreenIcon.ErrorIcon.description),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        color = MaterialTheme.colorScheme.onBackground
    )
}