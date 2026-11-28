package dev.rollink.chat.ui.components

/** Search decoration for one bubble: the query to mark, and whether it is the current hit. */
data class MessageSearch(val query: String, val active: Boolean)

/** Prev/next controls. Omitted when the caller only wants a match count. */
class SearchNav(val onPrevious: () -> Unit, val onNext: () -> Unit)
