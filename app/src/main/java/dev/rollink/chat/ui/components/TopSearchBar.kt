package dev.rollink.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.ui.LocalPalette

/**
 * Search as a mode, not a modal: the bar takes the place under the top bar, focuses itself,
 * and reports how many matches there are so the reader can walk through them in place.
 */
@Composable
fun TopSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    matchCount: Int,
    currentMatch: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    nav: SearchNav? = null,
    tag: String = "top-search-bar",
) {
    val palette = LocalPalette.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.composer)
            .height(56.dp)
            .testTag(tag)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchBarIcon(
            drawableRes = R.drawable.ic_arrow_back,
            contentDescription = stringResource(R.string.cd_close_search),
            onClick = onClose,
            tag = "search-close",
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
                .focusRequester(focusRequester)
                .testTag("search-input"),
            singleLine = true,
            textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
            cursorBrush = SolidColor(palette.brand),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = placeholder,
                        style = TextStyle(color = palette.textSecondary, fontSize = 15.sp),
                    )
                }
                inner()
            },
        )
        if (query.isNotBlank()) {
            BasicText(
                text = when {
                    matchCount == 0 -> stringResource(R.string.search_no_match)
                    nav != null -> stringResource(R.string.search_match_position, currentMatch, matchCount)
                    else -> stringResource(R.string.search_result_count, matchCount)
                },
                modifier = Modifier
                    .widthIn(min = 36.dp)
                    .padding(horizontal = 4.dp)
                    .testTag("search-count"),
                style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (nav != null) {
            SearchBarIcon(
                drawableRes = R.drawable.ic_arrow_down,
                contentDescription = stringResource(R.string.cd_search_previous),
                onClick = nav.onPrevious,
                tag = "search-prev",
                rotation = 180f,
            )
            SearchBarIcon(
                drawableRes = R.drawable.ic_arrow_down,
                contentDescription = stringResource(R.string.cd_search_next),
                onClick = nav.onNext,
                tag = "search-next",
            )
        }
    }
}

@Composable
private fun SearchBarIcon(
    drawableRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    tag: String,
    rotation: Float = 0f,
) {
    val palette = LocalPalette.current
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        TintedIcon(
            painter = painterResource(drawableRes),
            contentDescription = null,
            tint = palette.icon,
            modifier = Modifier.size(20.dp).rotate(rotation),
        )
    }
}
