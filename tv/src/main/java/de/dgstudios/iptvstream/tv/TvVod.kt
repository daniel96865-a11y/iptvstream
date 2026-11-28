@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package de.dgstudios.iptvstream.tv
import de.dgstudios.iptvstream.core.data.Onboarding

import de.dgstudios.iptvstream.core.ui.scrollToItemSafe


import de.dgstudios.iptvstream.core.ui.AccentBar
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.dgstudios.iptvstream.core.data.Cat
import de.dgstudios.iptvstream.core.data.EpisodeInfo
import de.dgstudios.iptvstream.core.data.VodDuration
import de.dgstudios.iptvstream.core.data.WatchPos
import de.dgstudios.iptvstream.core.settings.AppSettings
import de.dgstudios.iptvstream.core.ui.LocalAppStyle
import de.dgstudios.iptvstream.core.ui.Poster
import de.dgstudios.iptvstream.core.ui.PosterFrame
import de.dgstudios.iptvstream.core.ui.RiseIn
import de.dgstudios.iptvstream.core.ui.formatDuration
import de.dgstudios.iptvstream.core.ui.formatRating
import de.dgstudios.iptvstream.core.vm.BrowseViewModel
import de.dgstudios.iptvstream.core.vm.MovieDetailViewModel
import de.dgstudios.iptvstream.core.vm.MoviesViewModel
import de.dgstudios.iptvstream.core.vm.SeriesDetailViewModel
import de.dgstudios.iptvstream.core.vm.SeriesViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PosterItem(val id: String, val name: String, val poster: String?, val rating: Double)

@Composable
fun TvMoviesScreen(
    vm: MoviesViewModel,
    settings: AppSettings,
    entry: EntryHandle,
    first: FirstFocus,
    onOpen: (String) -> Unit,
    onEscapeUp: () -> Unit,
    needsAccess: Boolean = false,
    onAddAccess: () -> Unit = {},
) {
    PosterBrowse(vm, settings.categoryDrawer, entry, first, onOpen, onEscapeUp, toItem = { PosterItem(it.streamId, it.name, it.poster, it.rating) }, emptyFav = "Favoriten setzt du in der Detailansicht.", needsAccess = needsAccess, onAddAccess = onAddAccess)
}

@Composable
fun TvSeriesScreen(
    vm: SeriesViewModel,
    settings: AppSettings,
    entry: EntryHandle,
    first: FirstFocus,
    onOpen: (String) -> Unit,
    onEscapeUp: () -> Unit,
    needsAccess: Boolean = false,
    onAddAccess: () -> Unit = {},
) {
    PosterBrowse(vm, settings.categoryDrawer, entry, first, onOpen, onEscapeUp, toItem = { PosterItem(it.seriesId, it.name, it.poster, it.rating) }, emptyFav = "Favoriten setzt du in der Detailansicht.", needsAccess = needsAccess, onAddAccess = onAddAccess)
}

@Composable
private fun <T> PosterBrowse(
    vm: BrowseViewModel<T>,
    drawer: Boolean,
    entry: EntryHandle,
    first: FirstFocus,
    onOpen: (String) -> Unit,
    onEscapeUp: () -> Unit,
    toItem: (T) -> PosterItem,
    emptyFav: String,
    needsAccess: Boolean = false,
    onAddAccess: () -> Unit = {},
) {
    if (needsAccess) {
        val accessBtn = remember { FocusRequester() }
        RegisterEntry(entry) {
            first.pending = false
            try {
                accessBtn.requestFocus()
            } catch (_: IllegalStateException) {
                onEscapeUp()
            }
        }
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize(),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            TvAccessNeeded(onAddAccess, accessBtn)
        }
        return
    }
    val cats by vm.categories.collectAsStateWithLifecycle()
    val selected by vm.selectedCategory.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val restored by vm.restored.collectAsStateWithLifecycle()

    val gridState = rememberLazyGridState()
    val catListState = rememberLazyListState()
    val gridReg = remember { FocusRegistry() }
    val catReg = remember { FocusRegistry() }
    val scope = rememberCoroutineScope()
    val itemsRef = rememberUpdatedState(items)
    val selectedRef = rememberUpdatedState(selected)
    var pendingFrom by remember { mutableStateOf<List<T>?>(null) }
    val catItems = remember(cats) { buildCatItems(cats) }
    val catItemsRef = rememberUpdatedState(catItems)
    val openButton = remember { FocusRequester() }
    var drawerOpen by remember { mutableStateOf(false) }
    val drawerListState = rememberLazyListState(vm.drawerIndex.coerceAtLeast(0), vm.drawerOffset.coerceAtLeast(0))
    val drawerBottom = drawerSystemBottom()
    var railOpen by remember { mutableStateOf(true) }
    var railHold by remember { mutableStateOf(false) }
    val move = remember { MoveGate() }
    val follow = remember { ScrollFollow() }
    val anim = LocalAppStyle.current.animations
    val escapeRef = rememberUpdatedState(onEscapeUp)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var skipFirst = !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_START) return@LifecycleEventObserver
            if (skipFirst) {
                skipFirst = false
                return@LifecycleEventObserver
            }
            railOpen = true
            vm.focusIndex = 0
            vm.onScroll(0, 0)
            scope.launch {
                gridState.scrollToItemSafe(0)
                escapeRef.value()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(drawerListState) {
        snapshotFlow { drawerListState.firstVisibleItemIndex to drawerListState.firstVisibleItemScrollOffset }
            .collect { (i, o) -> vm.onDrawerScroll(i, o) }
    }

    suspend fun focusCategoryNow() {
        val catsNow = catItemsRef.value
        if (catsNow.isEmpty()) {
            onEscapeUp()
            return
        }
        railHold = true
        railOpen = true
        try {
            val ci = catsNow.indexOfFirst { it.id == selectedRef.value }.coerceAtLeast(0)
            withFrameNanos { }
            withFrameNanos { }
            catListState.ensureVisible(ci)
            val landed = catReg.focus(ci, tries = 40) || run {
                catListState.scrollToItemSafe(ci)
                catReg.focus(ci, tries = 40)
            }
            if (!landed) onEscapeUp()
        } finally {
            railHold = false
        }
    }

    suspend fun focusGridNow() {
        val list = itemsRef.value
        if (list.isEmpty()) {
            if (drawer) {
                try {
                    openButton.requestFocus()
                } catch (_: IllegalStateException) {
                }
            }
            return
        }
        val idx = gridState.firstVisibleItemIndex.coerceIn(0, list.lastIndex)
        if (gridState.layoutInfo.visibleItemsInfo.none { it.index == idx }) {
            gridState.scrollToItemSafe(idx)
        }
        val landed = gridReg.focus(idx) || run {
            gridState.scrollToItemSafe(0)
            gridReg.focus(0)
        }
        if (!landed) {
            onEscapeUp()
            return
        }
        withFrameNanos { }
        if (!drawer && !railHold) railOpen = false
    }

    fun focusCategory() {
        move.launch(scope) { focusCategoryNow() }
    }

    fun focusGrid() {
        first.pending = false
        move.launch(scope) { focusGridNow() }
    }

    fun enterFromTab() {
        first.pending = false
        move.launch(scope) {
            if (!drawer && (railOpen || itemsRef.value.isEmpty())) focusCategoryNow() else focusGridNow()
        }
    }

    suspend fun focusGridIndex(target: Int): Boolean {
        if (gridState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
            gridState.scrollToItemSafe(target)
        }
        if (gridReg.focus(target)) return true
        gridState.scrollToItemSafe(target)
        return gridReg.focus(target)
    }

    fun stepVertical(index: Int, deltaRows: Int) {
        move.launch(scope) {
            val cols = gridColumns(gridState)
            val last = itemsRef.value.lastIndex
            var target = index + deltaRows * cols
            if (deltaRows > 0 && target > last && index / cols < last / cols) target = last
            if (target < 0) {
                if (drawer) {
                    try {
                        openButton.requestFocus()
                    } catch (_: IllegalStateException) {
                        onEscapeUp()
                    }
                } else {
                    onEscapeUp()
                }
                return@launch
            }
            if (target > last) return@launch
            gridState.slideInNeighbor(target, anim)
            if (!focusGridIndex(target)) {
                if (deltaRows < 0) onEscapeUp()
            } else {
                follow.grid(scope, gridState, target, anim)
            }
        }
    }

    fun stepLeft(index: Int) {
        val col = gridState.layoutInfo.visibleItemsInfo.find { it.index == index }?.column ?: 0
        if (col <= 0) {
            if (!drawer) focusCategory()
            return
        }
        move.launch(scope) {
            val left = index - 1
            if (left >= 0) focusGridIndex(left)
        }
    }

    fun stepRight(index: Int) {
        val info = gridState.layoutInfo.visibleItemsInfo.find { it.index == index }
        val next = gridState.layoutInfo.visibleItemsInfo.find { it.index == index + 1 }
        if (info != null && next != null && next.row != info.row) return
        if (next == null && info != null && info.column >= gridColumns(gridState) - 1) return
        val right = index + 1
        if (right > itemsRef.value.lastIndex) return
        move.launch(scope) { focusGridIndex(right) }
    }

    fun moveCategory(index: Int, delta: Int) {
        move.launch(scope) {
            val target = index + delta
            if (target !in catItemsRef.value.indices) {
                if (delta < 0) onEscapeUp()
                return@launch
            }
            railHold = true
            try {
                if (!catListState.slideInNeighbor(target, anim)) catListState.ensureVisible(target)
                if (!catReg.focus(target)) {
                    catListState.scrollToItemSafe(target)
                    if (!catReg.focus(target)) onEscapeUp()
                }
                follow.list(scope, catListState, target, anim)
            } finally {
                railHold = false
            }
        }
    }

    fun chooseCategory(id: String) {
        if (id == selected) {
            focusGrid()
        } else {
            pendingFrom = items
            vm.selectCategory(id)
        }
    }
    RegisterEntry(entry) { enterFromTab() }

    LaunchedEffect(restored) {
        if (!restored) return@LaunchedEffect
        first.pending = false
        vm.focusIndex = 0
        vm.onScroll(0, 0)
        gridState.scrollToItemSafe(0)
    }

    LaunchedEffect(items, pendingFrom) {
        val p = pendingFrom ?: return@LaunchedEffect
        if (items !== p) {
            pendingFrom = null
            gridState.scrollToItemSafe(0)
            if (items.isNotEmpty() && gridReg.focus(0)) {
                withFrameNanos { }
                if (!drawer && !railHold) railOpen = false
            }
        }
    }
    LaunchedEffect(pendingFrom) {
        if (pendingFrom != null) {
            delay(2_000)
            pendingFrom = null
        }
    }

    @Composable
    fun Posters() {
        if (items.isEmpty()) {
            when (selected) {
                Cat.FAV -> TvEmpty("Noch keine Favoriten", emptyFav)
                Cat.RECENT -> TvEmpty("Noch nichts angesehen")
                else -> TvEmpty("Keine Einträge", "Inhalte werden geladen oder die Kategorie ist leer.")
            }
        } else {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides NoAutoScroll) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(138.dp),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = tvFocusContentPadding(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(items, key = { _, it -> toItem(it).id }, contentType = { _, _ -> "poster" }) { index, raw ->
                    val p = toItem(raw)
                    PosterCell(
                        p = p,
                        index = index,
                        registry = gridReg,
                        onUp = { stepVertical(index, -1) },
                        onDown = { stepVertical(index, 1) },
                        onLeft = { stepLeft(index) },
                        onRight = { stepRight(index) },
                        onClick = { onOpen(p.id) },
                    )
                }
            }
            }
        }
    }

    if (drawer) {
        Column(Modifier.fillMaxSize()) {
            TvButton(
                text = "Kategorien: ${Cat.label(selected, cats.firstOrNull { it.id == selected }?.name)}",
                onClick = { drawerOpen = true },
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
                icon = Icons.Rounded.Menu,
                requester = openButton,
            )
            Box(Modifier.weight(1f).fillMaxSize()) { Posters() }
        }
        if (drawerOpen) {
            TvCategoryDrawer(
                items = catItems,
                selected = selected,
                listState = drawerListState,
                outerBottom = drawerBottom,
                onSelect = {
                    drawerOpen = false
                    chooseCategory(it)
                },
                onDismiss = { drawerOpen = false },
            )
        }
    } else {
        TvSplitRail(
            open = railOpen,
            rail = {
                TvCategoryList(
                    items = catItems,
                    selected = selected,
                    registry = catReg,
                    listState = catListState,
                    onSelect = ::chooseCategory,
                    onUp = { moveCategory(it, -1) },
                    onDown = { moveCategory(it, 1) },
                    onRight = ::focusGrid,
                )
            },
            content = { Posters() },
        )
    }
}

@Composable
private fun PosterCell(
    p: PosterItem,
    index: Int,
    registry: FocusRegistry,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onClick: () -> Unit,
) {
    val s = LocalAppStyle.current
    Column(
        Modifier
            .fillMaxWidth()
            .registered(registry, index)
            .tvMove(onUp = onUp, onDown = onDown, onLeft = onLeft, onRight = onRight)
            .tvFocus(onClick = onClick, shape = RoundedCornerShape(12.dp), lockDirections = true)
            .padding(6.dp),
    ) {
        Poster(p.poster, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)), frame = PosterFrame.Poster, lite = true)
        Spacer(Modifier.height(6.dp))
        Text(p.name, color = s.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
        formatRating(p.rating)?.let { Text(it, color = s.onSurfaceDim, fontSize = 13.sp) }
    }
}

// ---------------------------------------------------------------------- Details

@Composable
private fun Backdrop(url: String?) {
    val s = LocalAppStyle.current
    val enabled = s.animations
    val alpha = remember(url) { Animatable(if (enabled) 0f else 0.30f) }
    LaunchedEffect(url) {
        if (enabled) alpha.animateTo(0.30f, tween(700))
    }
    Box(Modifier.fillMaxSize()) {
        Poster(url, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }, frame = PosterFrame.Backdrop)
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, s.backgroundColors[0].copy(alpha = 0.92f), s.backgroundColors[0]))),
        )
    }
}

private fun metaLine(parts: List<String?>): String = parts.filterNotNull().filter { it.isNotBlank() }.joinToString("  ·  ")

private fun gridColumns(state: LazyGridState): Int {
    val cols = state.layoutInfo.visibleItemsInfo.maxOfOrNull { it.column } ?: 0
    return (cols + 1).coerceAtLeast(1)
}

internal suspend fun FocusRequester.tryFocus() {
    repeat(12) {
        withFrameNanos { }
        try {
            requestFocus()
            return
        } catch (e: IllegalStateException) {
        }
    }
}

@Composable
fun TvMovieDetail(onPlay: () -> Unit) {
    val s = LocalAppStyle.current
    val vm: MovieDetailViewModel = viewModel()
    val movie by vm.movie.collectAsStateWithLifecycle()
    val detail by vm.detail.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val fav by vm.favorite.collectAsStateWithLifecycle()
    val notFound by vm.notFound.collectAsStateWithLifecycle()
    val playFocus = remember { FocusRequester() }
    val m = movie

    LaunchedEffect(m != null) { if (m != null) playFocus.tryFocus() }

    Box(Modifier.fillMaxSize()) {
        Backdrop(detail?.backdrop ?: m?.poster)
        if (m == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (notFound) Text("Film nicht gefunden", color = s.onSurface, fontSize = 22.sp) else CircularProgressIndicator(color = s.accent)
            }
            return@Box
        }
        val d = detail
        val resume = progress?.positionMs ?: 0L
        RiseIn {
        Row(Modifier.fillMaxSize().tvSafePadding(minVertical = 40.dp)) {
            Poster(m.poster, Modifier.width(240.dp).height(360.dp).clip(RoundedCornerShape(16.dp)))
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f)) {
                Text(m.name, color = s.onSurface, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                val meta = metaLine(
                    listOf(
                        d?.year ?: m.year,
                        VodDuration.shown(d?.durationMin ?: 0, progress?.durationMs ?: 0L),
                        formatRating(d?.rating?.takeIf { it > 0 } ?: m.rating),
                        d?.genre,
                    ),
                )
                if (meta.isNotEmpty()) Text(meta, color = s.onSurfaceDim, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (resume > 10_000) {
                        TvButton("Fortsetzen ab ${formatDuration(resume)}", {
                            vm.play(false)
                            onPlay()
                        }, icon = Icons.Rounded.PlayArrow, requester = playFocus)
                        TvButton("Von vorn", {
                            vm.play(true)
                            onPlay()
                        })
                    } else {
                        TvButton("Abspielen", {
                            vm.play(false)
                            onPlay()
                        }, icon = Icons.Rounded.PlayArrow, requester = playFocus)
                    }
                    TvButton(
                        if (fav) "Favorit" else "Merken",
                        { vm.toggleFavorite() },
                        icon = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    )
                }
                val plot = d?.plot
                if (!plot.isNullOrBlank()) {
                    Spacer(Modifier.height(20.dp))
                    Text(plot, color = s.onSurface.copy(alpha = 0.9f), fontSize = 17.sp, lineHeight = 24.sp, maxLines = 7, overflow = TextOverflow.Ellipsis)
                }
                val cast = d?.cast
                if (!cast.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text("Besetzung: $cast", color = s.onSurfaceDim, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val director = d?.director
                if (!director.isNullOrBlank()) {
                    Text("Regie: $director", color = s.onSurfaceDim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }
    }
}

@Composable
fun TvSeriesDetail(onPlay: () -> Unit) {
    val s = LocalAppStyle.current
    val vm: SeriesDetailViewModel = viewModel()
    val series by vm.series.collectAsStateWithLifecycle()
    val detail by vm.detail.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val notFound by vm.notFound.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val fav by vm.favorite.collectAsStateWithLifecycle()
    val season by vm.selectedSeason.collectAsStateWithLifecycle()
    val playFocus = remember { FocusRequester() }
    val sr = series
    val d = detail

    LaunchedEffect(sr != null, loading) { if (sr != null) playFocus.tryFocus() }

    Box(Modifier.fillMaxSize()) {
        Backdrop(d?.backdrop ?: sr?.poster)
        if (sr == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (notFound) Text("Serie nicht gefunden", color = s.onSurface, fontSize = 22.sp) else CircularProgressIndicator(color = s.accent)
            }
            return@Box
        }
        val progressById = progress.associateBy { it.itemId }
        val next = d?.let { vm.continueEpisode(it, progress) }
        val episodes = d?.seasons?.firstOrNull { it.number == season }?.episodes.orEmpty()

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = tvSafeContentPadding(minVertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row {
                    Poster(sr.poster, Modifier.width(170.dp).height(255.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.width(26.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sr.name, color = s.onSurface, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        val meta = metaLine(listOf(d?.year ?: sr.year, formatRating(d?.rating?.takeIf { it > 0 } ?: sr.rating), d?.genre ?: sr.genre))
                        if (meta.isNotEmpty()) Text(meta, color = s.onSurfaceDim, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (next != null) {
                                TvButton(
                                    "Weiter: S%02d E%02d".format(next.season, next.number),
                                    {
                                        vm.play(next)
                                        onPlay()
                                    },
                                    icon = Icons.Rounded.PlayArrow,
                                    requester = playFocus,
                                )
                            }
                            TvButton(
                                if (fav) "Favorit" else "Merken",
                                { vm.toggleFavorite() },
                                icon = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                requester = if (next == null) playFocus else null,
                            )
                        }
                        val plot = d?.plot ?: sr.plot
                        if (!plot.isNullOrBlank()) {
                            Spacer(Modifier.height(14.dp))
                            Text(plot, color = s.onSurface.copy(alpha = 0.9f), fontSize = 16.sp, lineHeight = 22.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (loading) {
                item { TvEmpty("Staffeln werden geladen …", busy = true) }
            } else if (d == null || d.seasons.isEmpty()) {
                item { TvEmpty("Keine Episoden gefunden", "Der Anbieter liefert für diese Serie keine Folgen.") }
            } else {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = tvFocusContentPadding(),
                    ) {
                        items(d.seasons, key = { it.number }) { se ->
                            TvButton("Staffel ${se.number}", { vm.selectSeason(se.number) }, selected = se.number == season)
                        }
                    }
                }
                items(episodes, key = { it.id }) { ep ->
                    val pr = progressById[ep.id]
                    EpisodeRow(ep, pr?.positionMs ?: 0L, pr?.durationMs ?: 0L, pr != null) {
                        vm.play(ep)
                        onPlay()
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(ep: EpisodeInfo, positionMs: Long, durationMs: Long, hasProgress: Boolean, onClick: () -> Unit) {
    val s = LocalAppStyle.current
    val watched = hasProgress && positionMs == WatchPos.COMPLETED_MS
    val fraction = if (durationMs > 0 && positionMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocus(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("E${ep.number}", color = s.accent, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.width(60.dp))
        Column(Modifier.weight(1f)) {
            Text(ep.title, color = s.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (ep.durationSec > 0) Text("${ep.durationSec / 60} Min.", color = s.onSurfaceDim, fontSize = 14.sp)
            if (fraction > 0f) {
                AccentBar(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp),
                    trackColor = Color.White.copy(alpha = 0.14f),
                )
            }
        }
        if (watched) Text("✓", color = s.accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}
