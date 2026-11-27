package dev.rollink.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.rollink.chat.R
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.ui.LocalPalette

@Composable
fun ChatSearchDialog(messages: List<ChatMessage>, onSelect: (ChatMessage) -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    var query by remember { mutableStateOf("") }
    val matches = remember(messages, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            emptyList()
        } else {
            messages.filter { it.text.contains(needle, ignoreCase = true) }.takeLast(40).reversed()
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.composer, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bubbleIn, RoundedCornerShape(10.dp))
                    .testTag("chat-search-input")
                    .padding(12.dp),
                singleLine = true,
                textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(palette.brand),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        BasicText(
                            text = stringResource(R.string.chat_search_hint),
                            style = TextStyle(color = palette.textSecondary, fontSize = 15.sp),
                        )
                    }
                    inner()
                },
            )
            if (query.isNotBlank() && matches.isEmpty()) {
                BasicText(
                    text = stringResource(R.string.chat_search_empty),
                    modifier = Modifier.padding(top = 16.dp),
                    style = TextStyle(color = palette.textSecondary, fontSize = 13.sp),
                )
            }
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                items(matches, key = { it.id }) { message ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(message) }
                            .testTag("chat-search-result-${message.id}")
                            .padding(vertical = 10.dp),
                    ) {
                        BasicText(
                            text = stringResource(
                                if (message.mine) R.string.chat_sender_you else R.string.chat_sender_agent,
                            ),
                            style = TextStyle(
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        BasicText(
                            text = message.text,
                            modifier = Modifier.padding(top = 2.dp),
                            style = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
