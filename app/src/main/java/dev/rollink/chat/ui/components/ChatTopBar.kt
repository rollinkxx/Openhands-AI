package dev.rollink.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.util.Initials

@Composable
fun ChatTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    onSubtitle: (() -> Unit)? = null,
) {
    val palette = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.brand)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(
            drawableRes = R.drawable.ic_arrow_back,
            contentDescription = stringResource(R.string.cd_back),
            onClick = onBack,
        )
        Avatar(initials = Initials.of(title))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, end = 8.dp),
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = palette.textOnBrand,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = subtitle,
                style = TextStyle(color = palette.textOnBrand, fontSize = 12.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (onSubtitle == null) {
                    Modifier
                } else {
                    Modifier.clickable(role = Role.Button, onClick = onSubtitle)
                },
            )
        }
        BarIcon(
            drawableRes = R.drawable.ic_more_vert,
            contentDescription = stringResource(R.string.cd_more),
            onClick = onMore,
        )
    }
}

@Composable
private fun BarIcon(
    drawableRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        TintedIcon(
            painter = painterResource(drawableRes),
            contentDescription = contentDescription,
            tint = palette.textOnBrand,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun Avatar(initials: String) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(palette.textOnBrand.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = initials,
            style = TextStyle(
                color = palette.textOnBrand,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
