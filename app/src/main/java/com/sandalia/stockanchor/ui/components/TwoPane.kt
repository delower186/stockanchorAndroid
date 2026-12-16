package com.sandalia.stockanchor.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The window has room for two panes side by side (unfolded foldables, tablets); set in AppNav. */
val LocalTwoPane = compositionLocalOf { false }

/** Inside the detail pane of [ListDetail], next to a list that already shows messages. */
val LocalInDetailPane = compositionLocalOf { false }

/**
 * A list that opens its items in a pane beside it when there is room, and as their own screen ([openScreen]) when not.
 * Folding the device with an item open moves it to its own screen.
 */
@Composable
fun ListDetail(
    openScreen: (Long) -> Unit,
    list: @Composable (selected: Long?, open: (Long) -> Unit) -> Unit,
    detail: @Composable (id: Long, close: () -> Unit) -> Unit,
    placeholder: @Composable () -> Unit,
) {
    val twoPane = LocalTwoPane.current
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(twoPane) {
        if (!twoPane) selected?.let { selected = null; openScreen(it) }
    }
    BackHandler(twoPane && selected != null) { selected = null }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            list(selected.takeIf { twoPane }) { if (twoPane) selected = it else openScreen(it) }
        }
        if (twoPane) {
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.weight(1.1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                val id = selected
                if (id == null) placeholder()
                else CompositionLocalProvider(LocalInDetailPane provides true) { key(id) { detail(id) { selected = null } } }
            }
        }
    }
}

/** A form in one scrolling column, or in two that scroll on their own when there is room. */
@Composable
fun FormColumns(pad: PaddingValues, first: LazyListScope.() -> Unit, second: LazyListScope.() -> Unit) {
    val modifier = Modifier.padding(pad).fillMaxSize().imePadding()
    if (!LocalTwoPane.current) {
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { first(); second() }
        return
    }
    Row(modifier) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 16.dp, 8.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = first)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(8.dp, 16.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = second)
    }
}
