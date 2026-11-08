package com.dayzero.app.ui.util

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember

/**
 * Asks for the next page when the list is within [buffer] items of its end. [derivedStateOf] keeps the check out of
 * recomposition: the composable only re-runs when the boolean flips, not on every scroll pixel.
 */
@Composable
fun LoadMoreEffect(state: LazyListState, buffer: Int = 8, onLoadMore: () -> Unit) {
    val nearEnd by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - buffer
        }
    }
    val count = state.layoutInfo.totalItemsCount
    LaunchedEffect(nearEnd, count) { if (nearEnd) onLoadMore() }
}
