package dev.rollink.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.ui.LocalPalette

/**
 * A compact repository chip. It is intentionally text-only so it stays legible on the
 * narrow list rows and on the tinted chat header without adding another icon asset.
 */
@Composable
internal fun RepoBadge(
    provider: String?,
    fullName: String?,
    branch: String?,
    onBrand: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (fullName.isNullOrBlank()) return
    val palette = LocalPalette.current
    val label = if (provider.equals("github", ignoreCase = true)) {
        stringResource(R.string.repo_badge_github)
    } else {
        stringResource(R.string.repo_badge_repo)
    }
    val shortName = fullName.substringAfterLast('/').ifBlank { fullName }
    val description = stringResource(R.string.cd_repo_connected, label, fullName)
    val foreground: Color = if (onBrand) palette.textOnBrand else palette.brand
    val background: Color = if (onBrand) {
        palette.textOnBrand.copy(alpha = 0.16f)
    } else {
        palette.brand.copy(alpha = 0.12f)
    }
    Row(
        modifier = modifier
            .background(background, RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (!branch.isNullOrBlank()) stateDescription = branch
            },
    ) {
        BasicText(
            text = "$label · $shortName",
            style = TextStyle(
                color = foreground,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
