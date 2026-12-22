package cz.webshare.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import cz.webshare.tv.model.CatalogItem
import cz.webshare.tv.model.MediaDetails
import cz.webshare.tv.model.MediaType
import cz.webshare.tv.ui.ActivePlaybackSession
import cz.webshare.tv.ui.MainViewModel
import cz.webshare.tv.ui.NavTab
import cz.webshare.tv.ui.components.AppSplashOverlay
import cz.webshare.tv.ui.components.FocusRestoreRegistry
import cz.webshare.tv.ui.components.KidsAmbilightContainer
import cz.webshare.tv.ui.components.LocalFocusRestoreRegistry
import cz.webshare.tv.ui.components.TvColors
import cz.webshare.tv.ui.components.rememberDominantTintColor
import kotlinx.coroutines.launch
import cz.webshare.tv.ui.screens.CategoryGridScreen
import cz.webshare.tv.ui.screens.HomeCatalogScreen
import cz.webshare.tv.ui.screens.LoginScreen
import cz.webshare.tv.ui.screens.MediaDetailScreen
import cz.webshare.tv.ui.screens.MyListScreen
import cz.webshare.tv.ui.screens.SearchScreen
import cz.webshare.tv.ui.screens.SettingsScreen
import cz.webshare.tv.ui.screens.TopNavigationBar
import cz.webshare.tv.ui.screens.VideoPlayerScreen

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.uiState.collectAsState()

            // Keep TV screen awake during video playback
            DisposableEffect(state.activePlayback != null) {
                if (state.activePlayback != null) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {}
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = TvColors.NetflixRed,
                    background = TvColors.Background,
                    surface = TvColors.SurfaceDark
                )
            ) {
                WebshareTvApp(
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
fun WebshareTvApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    var showSplash by remember { mutableStateOf(true) }
    val tabListStates = remember {
        NavTab.entries.associateWith { LazyListState() }
    }
    val homeListState = tabListStates[NavTab.HOME] ?: remember { LazyListState() }
    val tabContentFocusRequesters = remember {
        NavTab.entries.associateWith { FocusRequester() }
    }

    // Back button navigation stack for TV remote (smart scroll-to-top on Home)
    BackHandler(
        enabled = state.activePlayback != null ||
            state.showStreamPickerModal ||
            state.activeDetailItem != null ||
            state.activeCategorySection != null ||
            state.activeTab != NavTab.HOME ||
            homeListState.firstVisibleItemIndex > 0
    ) {
        when {
            state.activePlayback != null -> viewModel.closePlayer()
            state.showStreamPickerModal -> viewModel.closeStreamPickerModal()
            state.activeDetailItem != null -> viewModel.closeMediaDetail()
            state.activeCategorySection != null -> viewModel.closeCategory()
            state.activeTab != NavTab.HOME -> viewModel.selectTab(NavTab.HOME)
            homeListState.firstVisibleItemIndex > 0 -> {
                coroutineScope.launch {
                    homeListState.animateScrollToItem(0)
                    runCatching { tabContentFocusRequesters[NavTab.HOME]?.requestFocus() }
                }
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background)
    ) {
        if (!state.isLoggedIn) {
            LoginScreen(
                initialUsername = state.savedUsername,
                isLoading = state.isAuthLoading,
                errorMessage = state.authError,
                onLoginSubmit = { user, pass -> viewModel.login(user, pass) }
            )
        } else {
            val focusRegistry = remember { FocusRestoreRegistry() }
            val hasOverlay = state.activePlayback != null || state.activeDetailItem != null
            val isShellBlocked = hasOverlay || showSplash
            var wasOverlayOpen by remember { mutableStateOf(false) }
            var initialFocusDone by remember { mutableStateOf(false) }

            LaunchedEffect(showSplash, state.isCatalogLoading) {
                if (!initialFocusDone && !showSplash && state.isLoggedIn && !hasOverlay && !state.isCatalogLoading) {
                    initialFocusDone = true
                    kotlinx.coroutines.delay(80L)
                    runCatching { tabContentFocusRequesters[state.activeTab]?.requestFocus() }
                }
            }

            LaunchedEffect(hasOverlay) {
                if (hasOverlay) {
                    wasOverlayOpen = true
                } else if (wasOverlayOpen) {
                    wasOverlayOpen = false
                    kotlinx.coroutines.delay(80L)
                    val restored = focusRegistry.lastFocusedRequester?.let { req ->
                        runCatching {
                            req.requestFocus()
                            true
                        }.getOrDefault(false)
                    } ?: false
                    if (!restored) {
                        kotlinx.coroutines.delay(140L)
                        runCatching { tabContentFocusRequesters[state.activeTab]?.requestFocus() }
                    }
                }
            }

            CompositionLocalProvider(LocalFocusRestoreRegistry provides focusRegistry) {
                val settingsLeftFocusRequester = remember { FocusRequester() }
                val categoryGridFocusRequester = remember { FocusRequester() }

                // 1. Main Netflix-style Shell (kept mounted so scroll & focus survive Detail/Player overlays)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusProperties {
                            if (isShellBlocked) {
                                enter = { FocusRequester.Cancel }
                            }
                        }
                        .focusGroup()
                ) {
                    val targetTint = when (state.activeTab) {
                        NavTab.HOME -> Color(0xFF280B10)      // Subtle crimson
                        NavTab.MOVIES -> Color(0xFF0A2347)    // Rich sapphire blue
                        NavTab.SERIES -> Color(0xFF09211C)    // Deep emerald teal
                        NavTab.KIDS -> Color(0xFF091B2E)      // Vivid kids teal-blue
                        NavTab.SEARCH -> Color(0xFF1E0F2E)    // Deep violet
                        NavTab.MY_LIST -> Color(0xFF261A09)   // Warm amber
                        NavTab.SETTINGS -> Color(0xFF17181C)  // Neutral cool charcoal
                    }
                    val ambientImageUrl = if (state.activeTab in setOf(NavTab.HOME, NavTab.MOVIES, NavTab.SERIES, NavTab.MY_LIST)) {
                        state.focusedHeroItem?.backdropUrl ?: state.focusedHeroItem?.posterUrl
                    } else {
                        null
                    }
                    val animatedTint = rememberDominantTintColor(
                        imageUrl = ambientImageUrl,
                        fallbackColor = targetTint
                    )
                    val activeListState = tabListStates[state.activeTab]
                    val isScrolledDown = activeListState != null &&
                        (activeListState.firstVisibleItemIndex > 0 || activeListState.firstVisibleItemScrollOffset > 40)
                    val shellContent: @Composable () -> Unit = {
                        Column(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            TopNavigationBar(
                                activeTab = state.activeTab,
                                userProfile = state.userProfile,
                                preferences = state.preferences,
                                isScrolledDown = isScrolledDown,
                                onSelectTab = { viewModel.selectTab(it) },
                                settingsLeftFocusRequester = settingsLeftFocusRequester,
                                contentFocusRequester = if (state.activeCategorySection != null) {
                                    categoryGridFocusRequester
                                } else {
                                    tabContentFocusRequesters[state.activeTab]
                                }
                            )

                            Crossfade(
                                targetState = state.activeTab,
                                animationSpec = tween(durationMillis = 220),
                                label = "tab_content_crossfade",
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            ) { activeTab ->
                                when (activeTab) {
                                    NavTab.HOME -> {
                                        CatalogTabWithCategoryOverlay(
                                            tab = NavTab.HOME,
                                            sections = state.sections,
                                            watchHistory = state.watchHistory,
                                            isLoading = state.isCatalogLoading,
                                            availabilityMap = state.availabilityMap,
                                            focusedHeroItem = state.focusedHeroItem,
                                            expandedCategory = state.activeCategorySection,
                                            isCategoryExpanding = state.isCategoryExpanding,
                                            isCategoryLoadingMore = state.isCategoryLoadingMore,
                                            canLoadMoreCategory = state.canLoadMoreCategory,
                                            categoryFilter = state.categoryFilter,
                                            categorySort = state.categorySort,
                                            listState = homeListState,
                                            contentFocusRequester = tabContentFocusRequesters[NavTab.HOME],
                                            categoryGridFocusRequester = categoryGridFocusRequester,
                                            focusRegistry = focusRegistry,
                                            onOpenCategory = { viewModel.openCategory(it) },
                                            onCloseCategory = { viewModel.closeCategory() },
                                            onSelectCategoryFilter = { viewModel.setCategoryFilter(it) },
                                            onSelectCategorySort = { viewModel.setCategorySort(it) },
                                            onLoadMoreCategory = { viewModel.loadMoreCategoryItems() },
                                            onFocusItem = { viewModel.updateFocusedHero(it) },
                                            onOpenDetail = { viewModel.openMediaDetail(it) },
                                            onResumeHistory = { viewModel.resumeFromWatchHistory(it, startFromBeginning = false) },
                                            onRestartHistoryFromBeginning = { viewModel.resumeFromWatchHistory(it, startFromBeginning = true) },
                                            onMarkHistoryWatched = { viewModel.markWatchHistoryAsWatched(it) },
                                            onRemoveHistoryItem = { viewModel.removeFromWatchHistory(it) },
                                            onOpenHistoryDetail = { viewModel.openDetailFromWatchHistory(it) }
                                        )
                                    }

                                NavTab.MOVIES -> {
                                    CatalogTabWithCategoryOverlay(
                                        tab = NavTab.MOVIES,
                                        sections = state.moviesSections,
                                        watchHistory = state.watchHistory.filter { it.mediaType == MediaType.MOVIE },
                                        isLoading = state.isMoviesLoading,
                                        availabilityMap = state.availabilityMap,
                                        focusedHeroItem = state.focusedHeroItem,
                                        expandedCategory = state.activeCategorySection,
                                        isCategoryExpanding = state.isCategoryExpanding,
                                        isCategoryLoadingMore = state.isCategoryLoadingMore,
                                        canLoadMoreCategory = state.canLoadMoreCategory,
                                        categoryFilter = state.categoryFilter,
                                        categorySort = state.categorySort,
                                        listState = tabListStates[NavTab.MOVIES] ?: remember { LazyListState() },
                                        contentFocusRequester = tabContentFocusRequesters[NavTab.MOVIES],
                                        categoryGridFocusRequester = categoryGridFocusRequester,
                                        focusRegistry = focusRegistry,
                                        onOpenCategory = { viewModel.openCategory(it) },
                                        onCloseCategory = { viewModel.closeCategory() },
                                        onSelectCategoryFilter = { viewModel.setCategoryFilter(it) },
                                        onSelectCategorySort = { viewModel.setCategorySort(it) },
                                        onLoadMoreCategory = { viewModel.loadMoreCategoryItems() },
                                        onFocusItem = { viewModel.updateFocusedHero(it) },
                                        onOpenDetail = { viewModel.openMediaDetail(it) },
                                        onResumeHistory = { viewModel.resumeFromWatchHistory(it, startFromBeginning = false) },
                                        onRestartHistoryFromBeginning = { viewModel.resumeFromWatchHistory(it, startFromBeginning = true) },
                                        onMarkHistoryWatched = { viewModel.markWatchHistoryAsWatched(it) },
                                        onRemoveHistoryItem = { viewModel.removeFromWatchHistory(it) },
                                        onOpenHistoryDetail = { viewModel.openDetailFromWatchHistory(it) }
                                    )
                                }

                                NavTab.SERIES -> {
                                    CatalogTabWithCategoryOverlay(
                                        tab = NavTab.SERIES,
                                        sections = state.seriesSections,
                                        watchHistory = state.watchHistory.filter { it.mediaType == MediaType.SERIES },
                                        isLoading = state.isSeriesLoading,
                                        availabilityMap = state.availabilityMap,
                                        focusedHeroItem = state.focusedHeroItem,
                                        expandedCategory = state.activeCategorySection,
                                        isCategoryExpanding = state.isCategoryExpanding,
                                        isCategoryLoadingMore = state.isCategoryLoadingMore,
                                        canLoadMoreCategory = state.canLoadMoreCategory,
                                        categoryFilter = state.categoryFilter,
                                        categorySort = state.categorySort,
                                        listState = tabListStates[NavTab.SERIES] ?: remember { LazyListState() },
                                        contentFocusRequester = tabContentFocusRequesters[NavTab.SERIES],
                                        categoryGridFocusRequester = categoryGridFocusRequester,
                                        focusRegistry = focusRegistry,
                                        onOpenCategory = { viewModel.openCategory(it) },
                                        onCloseCategory = { viewModel.closeCategory() },
                                        onSelectCategoryFilter = { viewModel.setCategoryFilter(it) },
                                        onSelectCategorySort = { viewModel.setCategorySort(it) },
                                        onLoadMoreCategory = { viewModel.loadMoreCategoryItems() },
                                        onFocusItem = { viewModel.updateFocusedHero(it) },
                                        onOpenDetail = { viewModel.openMediaDetail(it) },
                                        onResumeHistory = { viewModel.resumeFromWatchHistory(it, startFromBeginning = false) },
                                        onRestartHistoryFromBeginning = { viewModel.resumeFromWatchHistory(it, startFromBeginning = true) },
                                        onMarkHistoryWatched = { viewModel.markWatchHistoryAsWatched(it) },
                                        onRemoveHistoryItem = { viewModel.removeFromWatchHistory(it) },
                                        onOpenHistoryDetail = { viewModel.openDetailFromWatchHistory(it) }
                                    )
                                }

                                NavTab.KIDS -> {
                                    CatalogTabWithCategoryOverlay(
                                        tab = NavTab.KIDS,
                                        sections = state.kidsSections,
                                        watchHistory = state.watchHistory.filter { it.isKids },
                                        isLoading = state.isKidsLoading,
                                        availabilityMap = state.availabilityMap,
                                        focusedHeroItem = state.focusedHeroItem,
                                        expandedCategory = state.activeCategorySection,
                                        isCategoryExpanding = state.isCategoryExpanding,
                                        isCategoryLoadingMore = state.isCategoryLoadingMore,
                                        canLoadMoreCategory = state.canLoadMoreCategory,
                                        categoryFilter = state.categoryFilter,
                                        categorySort = state.categorySort,
                                        listState = tabListStates[NavTab.KIDS] ?: remember { LazyListState() },
                                        contentFocusRequester = tabContentFocusRequesters[NavTab.KIDS],
                                        categoryGridFocusRequester = categoryGridFocusRequester,
                                        focusRegistry = focusRegistry,
                                        onOpenCategory = { viewModel.openCategory(it) },
                                        onCloseCategory = { viewModel.closeCategory() },
                                        onSelectCategoryFilter = { viewModel.setCategoryFilter(it) },
                                        onSelectCategorySort = { viewModel.setCategorySort(it) },
                                        onLoadMoreCategory = { viewModel.loadMoreCategoryItems() },
                                        onFocusItem = { viewModel.updateFocusedHero(it) },
                                        onOpenDetail = { viewModel.openMediaDetail(it) },
                                        onResumeHistory = { viewModel.resumeFromWatchHistory(it, startFromBeginning = false) },
                                        onRestartHistoryFromBeginning = { viewModel.resumeFromWatchHistory(it, startFromBeginning = true) },
                                        onMarkHistoryWatched = { viewModel.markWatchHistoryAsWatched(it) },
                                        onRemoveHistoryItem = { viewModel.removeFromWatchHistory(it) },
                                        onOpenHistoryDetail = { viewModel.openDetailFromWatchHistory(it) }
                                    )
                                }

                            NavTab.SEARCH -> {
                                val trendingSuggestions = remember(state.sections) {
                                    state.sections.flatMap { it.items }.distinctBy { it.id }.take(15)
                                }
                                SearchScreen(
                                    query = state.searchQuery,
                                    isSearching = state.isSearching,
                                    results = state.searchResults,
                                    suggestedItems = trendingSuggestions,
                                    searchHistory = state.searchHistory,
                                    selectedFilter = state.searchFilter,
                                    webshareFiles = state.searchWebshareFiles,
                                    availabilityMap = state.availabilityMap,
                                    firstKeyFocusRequester = tabContentFocusRequesters[NavTab.SEARCH] ?: remember { FocusRequester() },
                                    onQueryChange = { viewModel.onSearchQueryChange(it) },
                                    onTriggerSearch = { viewModel.triggerImmediateSearch() },
                                    onSelectFilter = { viewModel.setSearchFilter(it) },
                                    onClearHistory = { viewModel.clearSearchHistory() },
                                    onPlayWebshareFile = { viewModel.playDirectWebshareFile(it) },
                                    onFocusItem = { viewModel.updateFocusedHero(it) },
                                    onOpenDetail = { viewModel.openMediaDetailFromSearch(it) }
                                )
                            }

                            NavTab.MY_LIST -> {
                                MyListScreen(
                                    myList = state.myList,
                                    watchHistory = state.watchHistory,
                                    availabilityMap = state.availabilityMap,
                                    listState = tabListStates[NavTab.MY_LIST] ?: remember { LazyListState() },
                                    contentFocusRequester = tabContentFocusRequesters[NavTab.MY_LIST],
                                    onFocusItem = { viewModel.updateFocusedHero(it) },
                                    onOpenDetail = { viewModel.openMediaDetail(it) },
                                    onResumeHistory = { viewModel.resumeFromWatchHistory(it, startFromBeginning = false) },
                                    onRestartHistoryFromBeginning = { viewModel.resumeFromWatchHistory(it, startFromBeginning = true) },
                                    onMarkHistoryWatched = { viewModel.markWatchHistoryAsWatched(it) },
                                    onRemoveHistoryItem = { viewModel.removeFromWatchHistory(it) },
                                    onOpenHistoryDetail = { viewModel.openDetailFromWatchHistory(it) }
                                )
                            }

                            NavTab.SETTINGS -> {
                                SettingsScreen(
                                    preferences = state.preferences,
                                    userProfile = state.userProfile,
                                    savedUsername = state.savedUsername,
                                    appVersionName = state.appVersionName,
                                    appVersionCode = state.appVersionCode,
                                    isUpdatingApp = state.isUpdatingApp,
                                    updateProgressPercent = state.updateProgressPercent,
                                    updateStatusMessage = state.updateStatusMessage,
                                    onSelectQuality = { viewModel.updatePreferredQuality(it) },
                                    onSelectLanguage = { viewModel.updatePreferredLanguage(it) },
                                    onSelectLaunchMode = { viewModel.updateLaunchMode(it) },
                                    onSaveTmdbKey = { viewModel.updateTmdbApiKey(it) },
                                    onCheckGitUpdate = { viewModel.checkAndInstallGitUpdate() },
                                    onLogout = { viewModel.logout() },
                                    leftMenuFocusRequester = settingsLeftFocusRequester
                                )
                            }
                        }
                    }
                }
                }

                if (state.activeTab == NavTab.KIDS) {
                    val ambilightImageUrl = state.focusedHeroItem?.backdropUrl
                        ?: state.focusedHeroItem?.posterUrl
                    KidsAmbilightContainer(imageUrl = ambilightImageUrl) {
                        shellContent()
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        animatedTint,
                                        TvColors.Background,
                                        TvColors.Background
                                    )
                                )
                            )
                    ) {
                        shellContent()
                    }
                }
                } // end Main Shell focus-guarded Box

                // 2. Movie / Series Detail & Grouped Stream Selection Overlay (animated transition)
                var lastDetailItem by remember { mutableStateOf<CatalogItem?>(null) }
                if (state.activeDetailItem != null) {
                    lastDetailItem = state.activeDetailItem
                }
                val isDetailVisible = state.activeDetailItem != null && state.activePlayback == null
                AnimatedVisibility(
                    visible = isDetailVisible,
                    enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = tween(260)),
                    exit = fadeOut(tween(180))
                ) {
                    val item = lastDetailItem
                    if (item != null) {
                        val details = state.activeMediaDetails ?: MediaDetails(item)
                        val inMyList = state.myList.any { it.id == item.id }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(TvColors.Background)
                        ) {
                            MediaDetailScreen(
                                details = details,
                                selectedSeasonNumber = state.selectedSeasonNumber,
                                selectedEpisode = state.selectedEpisode,
                                watchHistory = state.watchHistory,
                                isSeasonLoading = state.isSeasonLoading,
                                isResolvingStreams = state.isResolvingStreams,
                                streamResolution = state.streamResolution,
                                streamError = state.streamError,
                                showStreamPickerModal = state.showStreamPickerModal,
                                isInMyList = inMyList,
                                availabilityMap = state.availabilityMap,
                                onBack = { viewModel.closeMediaDetail() },
                                onPrimaryPlay = { viewModel.onPrimaryPlayClicked() },
                                onOpenStreamPicker = { viewModel.openStreamPickerModal() },
                                onCloseStreamPicker = { viewModel.closeStreamPickerModal() },
                                onPlaySpecificStream = { stream ->
                                    viewModel.startStreamPlayback(
                                        item = item,
                                        episode = if (item.type == MediaType.SERIES) state.selectedEpisode else null,
                                        stream = stream,
                                        resolution = state.streamResolution,
                                        bannerMessage = "Vybraný stream: ${stream.language.badge} • ${stream.quality.badge} (${stream.file.formattedSize})"
                                    )
                                },
                                onSelectSeason = { sNum -> viewModel.selectSeason(sNum) },
                                onSelectEpisode = { ep, autoPlay -> viewModel.selectEpisode(ep, autoPlay) },
                                onOpenEpisodeStreams = { ep -> viewModel.selectEpisode(ep, autoPlay = false, openPicker = true) },
                                onToggleMyList = { viewModel.toggleFavorite(it) },
                                onOpenRelatedItem = { viewModel.openRelatedMediaDetail(it) }
                            )
                        }
                    }
                }

                // 3. Fullscreen Media3 Video Player Overlay (animated transition)
                var lastPlaybackSession by remember { mutableStateOf<ActivePlaybackSession?>(null) }
                if (state.activePlayback != null) {
                    lastPlaybackSession = state.activePlayback
                }
                AnimatedVisibility(
                    visible = state.activePlayback != null,
                    enter = fadeIn(tween(240)),
                    exit = fadeOut(tween(180))
                ) {
                    val session = lastPlaybackSession
                    if (session != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                        ) {
                            VideoPlayerScreen(
                                session = session,
                                preferredLanguage = state.preferences.preferredLanguage,
                                subtitleSizeMode = state.preferences.subtitleSizeMode,
                                subtitleStyleMode = state.preferences.subtitleStyleMode,
                                onSubtitleSizeChange = { viewModel.updateSubtitleSizeMode(it) },
                                onSubtitleStyleChange = { viewModel.updateSubtitleStyleMode(it) },
                                onBack = { viewModel.closePlayer() },
                                onProgressUpdate = { pos, dur -> viewModel.updatePlaybackProgress(pos, dur) },
                                onSwitchStream = { newStream, pos -> viewModel.switchStreamInPlayer(newStream, pos) },
                                onStreamErrorFallback = { pos, msg -> viewModel.onPlaybackErrorFallback(pos, msg) },
                                onRetryPlayback = { pos -> viewModel.retryCurrentPlayback(pos) },
                                onNextEpisode = { viewModel.playNextEpisodeFromPlayer() }
                            )
                        }
                    }
                }
            }
        }

        // Cinematic Launch Animation Overlay while initial catalog loads in background
        if (showSplash) {
            val splashReady = !state.isLoggedIn || (!state.isCatalogLoading && state.sections.isNotEmpty())
            AppSplashOverlay(
                isDataReady = splashReady,
                onFinished = { showSplash = false }
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CatalogTabWithCategoryOverlay(
    tab: NavTab,
    sections: List<cz.webshare.tv.model.CatalogSection>,
    watchHistory: List<cz.webshare.tv.model.WatchProgressItem>,
    isLoading: Boolean,
    availabilityMap: Map<String, cz.webshare.tv.model.MediaAvailability>,
    focusedHeroItem: CatalogItem?,
    expandedCategory: cz.webshare.tv.model.CatalogSection?,
    isCategoryExpanding: Boolean,
    isCategoryLoadingMore: Boolean,
    canLoadMoreCategory: Boolean,
    categoryFilter: cz.webshare.tv.model.CategoryFilter,
    categorySort: cz.webshare.tv.model.CategorySort,
    listState: LazyListState,
    contentFocusRequester: FocusRequester?,
    categoryGridFocusRequester: FocusRequester,
    focusRegistry: FocusRestoreRegistry,
    onOpenCategory: (cz.webshare.tv.model.CatalogSection) -> Unit,
    onCloseCategory: () -> Unit,
    onSelectCategoryFilter: (cz.webshare.tv.model.CategoryFilter) -> Unit,
    onSelectCategorySort: (cz.webshare.tv.model.CategorySort) -> Unit,
    onLoadMoreCategory: () -> Unit,
    onFocusItem: (CatalogItem) -> Unit,
    onOpenDetail: (CatalogItem) -> Unit,
    onResumeHistory: (cz.webshare.tv.model.WatchProgressItem) -> Unit,
    onRestartHistoryFromBeginning: (cz.webshare.tv.model.WatchProgressItem) -> Unit,
    onMarkHistoryWatched: (cz.webshare.tv.model.WatchProgressItem) -> Unit,
    onRemoveHistoryItem: (cz.webshare.tv.model.WatchProgressItem) -> Unit,
    onOpenHistoryDetail: (cz.webshare.tv.model.WatchProgressItem) -> Unit
) {
    var wasCategoryExpanded by remember(tab) { mutableStateOf(false) }
    var savedTabFocusRequester by remember(tab) { mutableStateOf<FocusRequester?>(null) }

    LaunchedEffect(expandedCategory) {
        if (expandedCategory != null) {
            if (!wasCategoryExpanded) {
                savedTabFocusRequester = focusRegistry.lastFocusedRequester
            }
            wasCategoryExpanded = true
        } else if (wasCategoryExpanded) {
            wasCategoryExpanded = false
            kotlinx.coroutines.delay(50L)
            val target = savedTabFocusRequester ?: contentFocusRequester
            runCatching { target?.requestFocus() }
            savedTabFocusRequester = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties {
                    if (expandedCategory != null) {
                        enter = { FocusRequester.Cancel }
                    }
                }
                .focusGroup()
        ) {
            HomeCatalogScreen(
                sections = sections,
                watchHistory = watchHistory,
                filterType = null,
                isLoading = isLoading,
                availabilityMap = availabilityMap,
                focusedHeroItem = focusedHeroItem,
                listState = listState,
                showCategoryTiles = true,
                contentFocusRequester = contentFocusRequester,
                onOpenCategory = onOpenCategory,
                onFocusItem = onFocusItem,
                onOpenDetail = onOpenDetail,
                onResumeHistory = onResumeHistory,
                onRestartHistoryFromBeginning = onRestartHistoryFromBeginning,
                onMarkHistoryWatched = onMarkHistoryWatched,
                onRemoveHistoryItem = onRemoveHistoryItem,
                onOpenHistoryDetail = onOpenHistoryDetail
            )
        }
        if (expandedCategory != null) {
            BackHandler { onCloseCategory() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvColors.Background.copy(alpha = 0.96f))
            ) {
                CategoryGridScreen(
                    section = expandedCategory,
                    isExpanding = isCategoryExpanding,
                    isLoadingMore = isCategoryLoadingMore,
                    canLoadMore = canLoadMoreCategory,
                    selectedFilter = categoryFilter,
                    selectedSort = categorySort,
                    availabilityMap = availabilityMap,
                    firstGridFocusRequester = categoryGridFocusRequester,
                    onBack = onCloseCategory,
                    onSelectFilter = onSelectCategoryFilter,
                    onSelectSort = onSelectCategorySort,
                    onLoadMore = onLoadMoreCategory,
                    onFocusItem = onFocusItem,
                    onOpenDetail = onOpenDetail
                )
            }
        }
    }
}
