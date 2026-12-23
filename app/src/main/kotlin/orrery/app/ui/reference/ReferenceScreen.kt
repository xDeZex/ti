package orrery.app.ui.reference

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.ToggleChip
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.grouped
import orrery.app.ui.design.tappable
import orrery.catalog.Box
import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.catalog.reference.Entry
import orrery.catalog.reference.EntryKey
import orrery.catalog.reference.EntryKind
import orrery.catalog.reference.ReferenceIndex
import orrery.catalog.reference.referenceEntries
import orrery.catalog.reference.referenceKeys

private val TwoPaneWidth = 840.dp
private val ListWidth = 420.dp
private val TextWidth = 640.dp

/**
 * [catalog] is null while the facts load. Without [onBack] the surrounding shell leads away.
 * With the [ruleset] of a game, what is not part of it is marked, never hidden.
 */
@Composable
fun ReferenceScreen(catalog: Catalog?, onBack: (() -> Unit)? = null, ruleset: Ruleset? = null) {
    val entries = remember(catalog) { catalog?.referenceEntries() }
    val outside = remember(entries, ruleset) {
        val inGame = ruleset?.referenceKeys() ?: return@remember emptySet<EntryKey>()
        entries.orEmpty().map { it.key }.filterNot { it in inGame }.toSet()
    }
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<EntryKind?>(null) }
    var box by rememberSaveable { mutableStateOf<Box?>(null) }
    var openKind by rememberSaveable { mutableStateOf<EntryKind?>(null) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }

    val index = remember(entries) { ReferenceIndex(entries.orEmpty()) }
    val results = remember(index, query, kind, box) { index.search(query, kind, box) }
    val open = remember(entries, openKind, openId) {
        entries?.firstOrNull { it.kind == openKind && it.id == openId }
    }
    val kinds = remember(entries) { entries.orEmpty().map { it.kind }.distinct().sorted() }
    val boxes = remember(entries) { entries.orEmpty().map { it.box }.distinct().sorted() }

    val listState = rememberLazyListState()
    // A new search starts at its best match. Coming back from an entry keeps the place.
    var searched by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query, kind, box) {
        val search = "$query|$kind|$box"
        if (search != searched) {
            searched = search
            listState.scrollToItem(0)
        }
    }

    val list: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.grouped(), Arrangement.spacedBy(8.dp)) {
            SearchField("Search", query) { query = it }
            Filters(kinds, kind, { it.label }) { kind = it }
            Filters(boxes, box, { it.label }) { box = it }
            Results(entries == null, results, open?.key, outside, listState) {
                openKind = it.kind
                openId = it.id
            }
        }
    }
    val close = {
        openKind = null
        openId = null
    }

    // In a game the frame has the window and the top bar, whose arrow leaves; an entry then has a cross of its own.
    val inGame = onBack == null
    val body: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val margin = Modifier.padding(horizontal = if (LocalExpanded.current) 24.dp else 16.dp, vertical = 16.dp)
            if (maxWidth >= TwoPaneWidth) {
                Row(margin, Arrangement.spacedBy(24.dp)) {
                    list(Modifier.width(ListWidth).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        if (open == null) {
                            Text("Choose an entry.", style = MaterialTheme.typography.bodyLarge)
                        } else {
                            Detail(open, open.key in outside)
                        }
                    }
                }
            } else if (open == null) {
                list(margin.widthIn(max = TextWidth).fillMaxSize())
            } else {
                BackHandler(onBack = close)
                Column(margin.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
                    if (inGame) {
                        Row(Modifier.widthIn(max = TextWidth).fillMaxWidth().grouped(), Arrangement.End) {
                            IconAction(OrreryIcons.Close, "Close", close)
                        }
                    }
                    Detail(open, open.key in outside)
                }
            }
        }
    }

    if (onBack == null) {
        body()
    } else {
        Window {
            Column(Modifier.safeDrawingPadding()) {
                BoxWithConstraints {
                    // One arrow: beside the list it leaves, over an entry that fills the screen it closes that.
                    val covered = maxWidth < TwoPaneWidth && open != null
                    TopBar("Reference", if (covered) close else onBack)
                }
                body()
            }
        }
    }
}

@Composable
private fun <T : Any> Filters(options: List<T>, chosen: T?, label: (T) -> String, onChoose: (T?) -> Unit) {
    // One option filters nothing.
    if (options.size < 2) return
    val scroll = rememberScrollState()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(scroll), Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                // A chip shares out the width it is given, and a row that scrolls gives none.
                Column(Modifier.width(IntrinsicSize.Max)) {
                    ToggleChip(label(option), option == chosen) { onChoose(option.takeIf { it != chosen }) }
                }
            }
        }
        MoreFilters(scroll)
    }
}

/** Shows that a row of filters goes on beyond its edge, and pages through it; at the end it leads back. */
@Composable
private fun MoreFilters(row: ScrollState) {
    // Unmeasured, the row reports the largest number there is.
    val overflows by remember(row) { derivedStateOf { row.maxValue in 1..<Int.MAX_VALUE } }
    val atEnd by remember(row) { derivedStateOf { !row.canScrollForward } }
    if (!overflows) return
    val coroutines = rememberCoroutineScope()
    val description = if (atEnd) "First filters" else "More filters"
    TextButton(
        { coroutines.launch { row.animateScrollTo(if (atEnd) 0 else row.value + row.viewportSize * 3 / 4) } },
        Modifier.tappable().semantics { contentDescription = description },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) { Text(if (atEnd) "‹" else "›", style = MaterialTheme.typography.headlineMedium) }
}

@Composable
private fun Results(
    loading: Boolean,
    results: List<Entry>,
    open: EntryKey?,
    outside: Set<EntryKey>,
    state: LazyListState,
    onOpen: (Entry) -> Unit,
) {
    when {
        loading -> Text("Loading")

        results.isEmpty() -> Text("Nothing found.")

        else -> LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { "${it.kind}/${it.id}" }) { entry ->
                ListRow(
                    entry.title,
                    { onOpen(entry) },
                    support = entry.subtitle,
                    trailing = if (entry.key in outside) {
                        { NotInThisGame() }
                    } else {
                        null
                    },
                    selected = entry.key == open,
                )
            }
        }
    }
}

@Composable
private fun Detail(entry: Entry, outside: Boolean) {
    // Keyed, so the next entry starts at its top.
    val scroll = remember(entry.key) { ScrollState(0) }
    Column(Modifier.verticalScroll(scroll).widthIn(max = TextWidth).fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(entry.title, style = MaterialTheme.typography.headlineLarge)
        Text(entry.subtitle, style = MaterialTheme.typography.titleMedium)
        Text(entry.box.label, style = MaterialTheme.typography.bodyMedium)
        if (outside) NotInThisGame()
        entry.details.filter { it.lines.isNotEmpty() }.forEach { section ->
            section.title?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
            section.lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

@Composable
private fun NotInThisGame() {
    Text("Not in this game", style = MaterialTheme.typography.labelLarge)
}
