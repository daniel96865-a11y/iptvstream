@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package de.dgstudios.iptvstream
import de.dgstudios.iptvstream.core.data.Onboarding

import de.dgstudios.iptvstream.core.ui.ui
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import de.dgstudios.iptvstream.core.container
import de.dgstudios.iptvstream.core.data.db.ProfileEntity
import de.dgstudios.iptvstream.core.settings.AppSettings
import de.dgstudios.iptvstream.core.ui.AppBackground
import de.dgstudios.iptvstream.core.ui.AppTheme
import de.dgstudios.iptvstream.core.ui.ClockOverlay
import de.dgstudios.iptvstream.core.update.UpdateHost
import de.dgstudios.iptvstream.core.ui.LocalAppStyle
import de.dgstudios.iptvstream.core.vm.LiveViewModel
import de.dgstudios.iptvstream.core.vm.MainViewModel
import de.dgstudios.iptvstream.core.vm.MoviesViewModel
import de.dgstudios.iptvstream.core.vm.SearchViewModel
import de.dgstudios.iptvstream.core.vm.SeriesViewModel

enum class Tab(val label: String, val icon: ImageVector) {
    LIVE("Live TV", Icons.Rounded.LiveTv),
    MOVIES("Filme", Icons.Rounded.Movie),
    SERIES("Serien", Icons.Rounded.VideoLibrary),
    SEARCH("Suche", Icons.Rounded.Search),
    /** Öffnet den eingebauten Browser (Beta) als eigenes Fenster, kein Inhalt im Tab. */
    BROWSER("Browser", Icons.Rounded.Language),
    SETTINGS("Einstellungen", Icons.Rounded.Settings),
}

private val BAR_HEIGHT = 66.dp

@Composable
fun MobileApp(mainVm: MainViewModel = viewModel()) {
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val active by mainVm.active.collectAsStateWithLifecycle()
    val s = settings
    if (s == null || !active.loaded) {
        Box(Modifier.fillMaxSize().background(Color(0xFF05070F).ui))
        return
    }

    AppTheme(s, isTv = false) {
        AppBackground {
            val nav = rememberNavController()
            val ctx = LocalContext.current
            val updates = ctx.container.updates
            val backStack by nav.currentBackStackEntryAsState()
            val route = backStack?.destination?.route
            LaunchedEffect(route) {
                if (route == null || route == "home") updates.onStartScreenVisible()
                else updates.onStartScreenHidden()
            }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, route) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> if (route == null || route == "home") updates.onStartScreenResume()
                        Lifecycle.Event.ON_STOP -> updates.onAppBackground()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            // Widget: Sender direkt abspielen, Zurück führt zur App-Liste.
            val widgetReq by WidgetLaunch.pending.collectAsStateWithLifecycle()
            val tvTarget by TvSendLaunch.pending.collectAsStateWithLifecycle()
            LaunchedEffect(tvTarget) {
                if (tvTarget != null && route != "send_tv") {
                    nav.navigate("send_tv") { launchSingleTop = true }
                }
            }
            LaunchedEffect(widgetReq) {
                val (pid, ch) = widgetReq ?: return@LaunchedEffect
                WidgetLaunch.pending.value = null
                mainVm.consumeAutoStart()
                ctx.container.session.request = de.dgstudios.iptvstream.core.data.LiveRequest(pid, de.dgstudios.iptvstream.core.data.Cat.FAV, ch)
                nav.navigate("player") {
                    popUpTo("player") { inclusive = true }
                    launchSingleTop = false
                }
            }
            // Widget aktuell halten, wenn sich Favoriten oder das Profil ändern.
            LaunchedEffect(Unit) {
                ctx.container.active
                    .flatMapLatest { a ->
                        val p = a.profile
                        if (p == null) kotlinx.coroutines.flow.flowOf(emptyList()) else ctx.container.repo.favoriteIds(p.id, "LIVE")
                    }
                    .distinctUntilChanged()
                    .collect { de.dgstudios.iptvstream.widget.FavoritesWidget.refresh(ctx) }
            }
            val auto by mainVm.autoStart.collectAsStateWithLifecycle()
            LaunchedEffect(auto) {
                val req = auto ?: return@LaunchedEffect
                if (route == "player") {
                    // Schon im Player (z. B. vom Widget gestartet): Autostart nicht darüberlegen.
                    mainVm.consumeAutoStart()
                    return@LaunchedEffect
                }
                ctx.container.session.request = req
                mainVm.consumeAutoStart()
                nav.navigate("player")
            }

            val anim = s.animations
            NavHost(
                navController = nav,
                startDestination = "home",
                enterTransition = {
                    if (anim) fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240)) else EnterTransition.None
                },
                exitTransition = { if (anim) fadeOut(tween(160)) else ExitTransition.None },
                popEnterTransition = { if (anim) fadeIn(tween(220)) else EnterTransition.None },
                popExitTransition = { if (anim) fadeOut(tween(180)) else ExitTransition.None },
            ) {
                composable("home") {
                    HomeScreen(
                        mainVm = mainVm,
                        loaded = active.loaded,
                        profile = active.profile,
                        onPlay = { nav.navigate("player") },
                        onMovie = { nav.navigate("movie/$it") },
                        onSeries = { nav.navigate("series/$it") },
                        onProfiles = { nav.navigate("profiles") },
                        onAddAccess = { nav.navigate("profile_edit/0") },
                    )
                }
                composable("movie/{id}") {
                    MovieDetailScreen(onBack = { nav.popBackStack() }, onPlay = { nav.navigate("player") })
                }
                composable("series/{id}") {
                    SeriesDetailScreen(onBack = { nav.popBackStack() }, onPlay = { nav.navigate("player") })
                }
                composable("player") {
                    PlayerScreen(onBack = { nav.popBackStack() })
                }
                composable("profiles") {
                    ProfilesScreen(
                        mainVm = mainVm,
                        onBack = { nav.popBackStack() },
                        onEdit = { id -> nav.navigate("profile_edit/$id") },
                    )
                }
                composable("profile_edit/{id}") { entry ->
                    val id = entry.arguments?.getString("id")?.toLongOrNull() ?: 0L
                    ProfileFormScreen(mainVm = mainVm, profileId = id, first = false, onDone = { nav.popBackStack() })
                }
                composable("send_tv") {
                    SendToTvScreen(mainVm = mainVm, onDone = {
                        TvSendLaunch.pending.value = null
                        nav.popBackStack()
                    })
                }
            }
            // Im Player keine Uhr: sie lag über den Knöpfen der oberen Leiste.
            if (route != "player") ClockOverlay(s)
            UpdateHost(updates)
        }
    }
}

@Composable
private fun HomeScreen(
    mainVm: MainViewModel,
    loaded: Boolean,
    profile: ProfileEntity?,
    onPlay: () -> Unit,
    onMovie: (String) -> Unit,
    onSeries: (String) -> Unit,
    onProfiles: () -> Unit,
    onAddAccess: () -> Unit,
) {
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val s = settings ?: AppSettings()

    if (!loaded) return
    if (Onboarding.shouldShow(true, s.onboardingDone)) {
        ProfileFormScreen(
            mainVm = mainVm,
            profileId = 0L,
            first = true,
            onDone = {},
            onSkip = { mainVm.continueWithoutAccess() },
        )
        return
    }

    val liveVm: LiveViewModel = viewModel()
    val moviesVm: MoviesViewModel = viewModel()
    val seriesVm: SeriesViewModel = viewModel()
    val searchVm: SearchViewModel = viewModel()
    val sync by mainVm.sync.collectAsStateWithLifecycle()
    val epg by mainVm.epg.collectAsStateWithLifecycle()
    val profiles by mainVm.profiles.collectAsStateWithLifecycle()
    val needsAccess = !Onboarding.hasProvider(profiles)

    var tab by rememberSaveable { mutableStateOf(Tab.LIVE) }
    val barVisible = remember { mutableStateOf(true) }
    val connection = remember {
        object : NestedScrollConnection {
            private var acc = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy == 0f) return Offset.Zero
                if ((dy > 0f) != (acc > 0f)) acc = 0f
                acc += dy
                if (acc < -40f) barVisible.value = false
                if (acc > 40f) barVisible.value = true
                return Offset.Zero
            }
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad: Dp = BAR_HEIGHT + 36.dp + navBottom

    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .nestedScroll(connection),
    ) {
        Column(Modifier.fillMaxSize()) {
            SyncBanner(sync, epg, onRetry = { mainVm.reloadContent() })
            Box(Modifier.weight(1f)) {
                Crossfade(
                    targetState = tab,
                    animationSpec = tween(if (s.animations) 220 else 0),
                    label = "tab",
                ) { t ->
                    when (t) {
                        Tab.LIVE -> LiveScreen(liveVm, mainVm, s, bottomPad, onPlay, onSearch = { tab = Tab.SEARCH }, topBarVisible = barVisible.value, onAddAccess = onAddAccess)
                        Tab.MOVIES -> MoviesScreen(moviesVm, s, bottomPad, onMovie, needsAccess = needsAccess, onAddAccess = onAddAccess)
                        Tab.SERIES -> SeriesScreen(seriesVm, s, bottomPad, onSeries, needsAccess = needsAccess, onAddAccess = onAddAccess)
                        Tab.SEARCH -> SearchScreen(searchVm, s, bottomPad, onPlay, onMovie, onSeries)
                        Tab.SETTINGS -> SettingsScreen(mainVm, s, bottomPad, onProfiles, onAddAccess = onAddAccess)
                        Tab.BROWSER -> Unit
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = barVisible.value,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = if (s.animations) slideInVertically(spring(dampingRatio = 0.8f, stiffness = 300f)) { it } + fadeIn() else EnterTransition.None,
            exit = if (s.animations) slideOutVertically(tween(220)) { it } + fadeOut(tween(180)) else ExitTransition.None,
        ) {
            val context = LocalContext.current
            BottomBar(selected = tab, onSelect = {
                if (it == Tab.BROWSER) {
                    de.dgstudios.iptvstream.core.browser.BrowserActivity.start(context, tv = false)
                } else {
                    tab = it
                }
                barVisible.value = true
            })
        }
    }
}

/** Untere Navigation. Der gewählte Punkt ist eine Kapsel mit Name, die übrigen nur Symbole. */
@Composable
internal fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val s = LocalAppStyle.current
    val tabs = Tab.entries
    val shape = RoundedCornerShape(30.dp)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var hover by remember { mutableStateOf<Int?>(null) }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(BAR_HEIGHT),
    ) {
        val target = hover ?: selected.ordinal
        val motion = if (s.animations) spring<Dp>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow) else tween(0)
        val content = maxWidth - 12.dp
        val minIcon = 34.dp
        val capsuleW = 176.dp
            .coerceAtMost(content - minIcon * (tabs.size - 1))
            .coerceAtLeast(112.dp)
        val iconSlot = (content - capsuleW) / (tabs.size - 1)
        // Die Kapsel ist breiter als die übrigen Punkte. Der Wisch rechnet mit den
        // echten Breiten, sonst landet der Finger auf dem Nachbarpunkt.
        val density = LocalDensity.current
        val targetRef = rememberUpdatedState(target)
        val capsulePx = with(density) { capsuleW.toPx() }
        val iconPx = with(density) { iconSlot.toPx() }
        val edgePx = with(density) { 6.dp.toPx() }
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(s.backgroundColors[0], shape)
                .background(Brush.verticalGradient(listOf(glassTint.copy(alpha = 0.14f), glassTint.copy(alpha = 0.05f))), shape)
                .border(1.dp, Brush.linearGradient(listOf(glassTint.copy(alpha = 0.45f), glassTint.copy(alpha = 0.08f))), shape)
                .pointerInput(tabs.size) {
                    fun indexAt(x: Float): Int {
                        var edge = edgePx
                        val current = targetRef.value
                        for (i in tabs.indices) {
                            edge += if (i == current) capsulePx else iconPx
                            if (x < edge) return i
                        }
                        return tabs.lastIndex
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { pos ->
                            hover = indexAt(pos.x)
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        },
                        onDragEnd = {
                            hover?.let { onSelect(tabs[it]) }
                            hover = null
                        },
                        onDragCancel = { hover = null },
                        onHorizontalDrag = { change, _ ->
                            val i = indexAt(change.position.x)
                            if (i != hover) {
                                hover = i
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            }
                            change.consume()
                        },
                    )
                },
        ) {
            Row(
                Modifier.fillMaxSize().padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (t in tabs) {
                    val isSel = t.ordinal == target
                    val width by animateDpAsState(if (isSel) capsuleW else iconSlot, motion, label = "tabWidth")
                    Box(
                        Modifier
                            .width(width)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .then(if (isSel) Modifier.background(if (s.gradient) s.accentFillBrush else Brush.verticalGradient(listOf(s.accent.copy(alpha = 0.92f), s.accent)), RoundedCornerShape(24.dp)) else Modifier)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(t) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSel) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    t.icon,
                                    contentDescription = t.label,
                                    tint = Color.White,
                                    modifier = Modifier.height(22.dp).width(22.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    t.label,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Icon(
                                t.icon,
                                contentDescription = t.label,
                                tint = s.onSurfaceDim,
                                modifier = Modifier.height(24.dp).width(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
