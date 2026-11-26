package dev.rollink.chat.ui.components

data class MessageBubbleActions(
    val onClick: (() -> Unit)? = null,
    val onLongPress: (() -> Unit)? = null,
    val onImageClick: ((String) -> Unit)? = null,
)
