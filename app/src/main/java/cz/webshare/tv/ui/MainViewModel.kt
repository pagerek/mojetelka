package cz.webshare.tv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.webshare.tv.api.CatalogApi
import cz.webshare.tv.api.WebshareApi
import cz.webshare.tv.data.LocalCacheDb
import cz.webshare.tv.data.PreferencesStore
import cz.webshare.tv.model.AudioLanguage
import cz.webshare.tv.model.CatalogItem
import cz.webshare.tv.model.CatalogSection
import cz.webshare.tv.model.CategoryFilter
import cz.webshare.tv.model.CategorySort
import cz.webshare.tv.model.EpisodeInfo
import cz.webshare.tv.model.LaunchMode
import cz.webshare.tv.model.MediaAvailability
import cz.webshare.tv.model.MediaDetails
import cz.webshare.tv.model.MediaType
import cz.webshare.tv.model.ParsedStream
import cz.webshare.tv.model.SearchFilter
import cz.webshare.tv.model.StreamResolutionResult
import cz.webshare.tv.model.UserPreferences
import cz.webshare.tv.model.VideoQuality
import cz.webshare.tv.model.WatchProgressItem
import cz.webshare.tv.model.WebshareFile
import cz.webshare.tv.model.WebshareUserProfile
import cz.webshare.tv.stream.StreamResolver
import cz.webshare.tv.update.AppUpdater
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NavTab(val labelCz: String) {
    HOME("Domů"),
    SEARCH("Hledat"),
    MOVIES("Filmy"),
    SERIES("Seriály"),
    KIDS("Děti"),
    MY_LIST("Můj seznam"),
    SETTINGS("Nastavení")
}

data class ActivePlaybackSession(
    val item: CatalogItem,
    val episode: EpisodeInfo?,
    val nextEpisode: EpisodeInfo?,
    val activeStream: ParsedStream,
    val directVideoUrl: String,
    val resolutionResult: StreamResolutionResult?,
    val startPositionMs: Long = 0L,
    val bannerMessage: String? = null,
    val playbackError: String? = null,
    val isKids: Boolean = false,
    val logoUrl: String? = null
)

data class UiState(
    val isLoggedIn: Boolean = false,
    val isAuthLoading: Boolean = false,
    val authError: String? = null,
    val savedUsername: String = "",
    val userProfile: WebshareUserProfile? = null,

    val activeTab: NavTab = NavTab.HOME,
    val isCatalogLoading: Boolean = false,
    val sections: List<CatalogSection> = emptyList(),
    val isMoviesLoading: Boolean = false,
    val moviesSections: List<CatalogSection> = emptyList(),
    val isSeriesLoading: Boolean = false,
    val seriesSections: List<CatalogSection> = emptyList(),
    val isKidsLoading: Boolean = false,
    val kidsSections: List<CatalogSection> = emptyList(),
    val availabilityMap: Map<String, MediaAvailability> = emptyMap(),
    val activeCategorySection: CatalogSection? = null,
    val isCategoryExpanding: Boolean = false,
    val activeCategoryPage: Int = 1,
    val canLoadMoreCategory: Boolean = false,
    val isCategoryLoadingMore: Boolean = false,
    val categoryFilter: CategoryFilter = CategoryFilter.ALL,
    val categorySort: CategorySort = CategorySort.DEFAULT,
    val focusedHeroItem: CatalogItem? = null,

    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<CatalogItem> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val searchFilter: SearchFilter = SearchFilter.ALL,
    val searchWebshareFiles: List<WebshareFile> = emptyList(),

    val watchHistory: List<WatchProgressItem> = emptyList(),
    val myList: List<CatalogItem> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),

    // Detail & Stream Resolution State
    val activeDetailItem: CatalogItem? = null,
    val activeMediaDetails: MediaDetails? = null,
    val isDetailLoading: Boolean = false,
    val isSeasonLoading: Boolean = false,
    val selectedSeasonNumber: Int = 1,
    val selectedEpisode: EpisodeInfo? = null,
    val isResolvingStreams: Boolean = false,
    val streamResolution: StreamResolutionResult? = null,
    val streamError: String? = null,
    val showStreamPickerModal: Boolean = false,

    // Active Video Player State
    val activePlayback: ActivePlaybackSession? = null,

    // Git Auto-Updater State (in Settings)
    val appVersionName: String = "1.2.0",
    val appVersionCode: Int = 3,
    val isUpdatingApp: Boolean = false,
    val updateProgressPercent: Int = 0,
    val updateStatusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsStore = PreferencesStore(application.applicationContext)
    private val cacheDb = LocalCacheDb(application.applicationContext)
    private val sharedHttpClient = WebshareApi.defaultHttpClient(application.cacheDir)
    private val webshareApi = WebshareApi(sharedHttpClient)
    private val catalogApi = CatalogApi(sharedHttpClient)
    private val streamResolver = StreamResolver(webshareApi)
    private val appUpdater = AppUpdater(sharedHttpClient)

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var resolveJob: Job? = null
    private var heroFocusJob: Job? = null
    private var seasonLoadJob: Job? = null
    private var catalogVerificationJob: Job? = null
    private var moviesVerificationJob: Job? = null
    private var seriesVerificationJob: Job? = null
    private var kidsVerificationJob: Job? = null
    private var categoryVerificationJob: Job? = null
    private var detailRelatedVerificationJob: Job? = null
    private var wsDiscoveryJob: Job? = null
    private var cachedWsDiscoverySections: List<CatalogSection> = emptyList()
    private val detailBackStack = ArrayDeque<CatalogItem>()
    private val availabilityCache = java.util.concurrent.ConcurrentHashMap<String, MediaAvailability>()
    private val cacheReady = CompletableDeferred<Unit>()

    private val rankedSectionIds = setOf("trending_movies", "top_movies", "trending_series", "top_series")
    private val directVideoExtensions = setOf("mkv", "mp4", "avi", "mov", "m4v", "ts", "m2ts", "webm", "mpg", "mpeg")

    private companion object {
        const val MAX_CATEGORY_PAGES = 10
    }

    init {
        val ctx = application.applicationContext
        val currentVerCode = AppUpdater.getCurrentVersionCode(ctx)
        val currentVerName = AppUpdater.getCurrentVersionName(ctx)
        val token = prefsStore.getWebshareToken()
        val username = prefsStore.getSavedUsername()
        val userPrefs = prefsStore.getUserPreferences()
        val history = prefsStore.getWatchHistory()
        val myList = prefsStore.getMyList()

        _uiState.update {
            it.copy(
                isLoggedIn = !token.isNullOrEmpty(),
                savedUsername = username,
                preferences = userPrefs,
                watchHistory = history,
                myList = myList,
                appVersionCode = currentVerCode,
                appVersionName = currentVerName
            )
        }

        // One-time migration from legacy SharedPreferences boolean cache into SQLite + load valid entries
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val legacy = prefsStore.getAvailabilityCache()
                if (legacy.isNotEmpty()) {
                    cacheDb.migrateLegacyAvailability(legacy)
                    prefsStore.clearAvailabilityCache()
                }
                cacheDb.pruneExpiredAvailability()
                val loaded = cacheDb.getAllValidAvailability()
                val recentSearches = cacheDb.getRecentSearches(10)
                if (loaded.isNotEmpty()) {
                    availabilityCache.putAll(loaded)
                }
                _uiState.update {
                    it.copy(
                        availabilityMap = if (loaded.isNotEmpty()) availabilityCache.toMap() else it.availabilityMap,
                        searchHistory = recentSearches
                    )
                }
            } finally {
                cacheReady.complete(Unit)
            }
        }

        if (!token.isNullOrEmpty()) {
            refreshUserProfile(token)
            loadHomeCatalog()
        }
    }

    fun login(usernameOrEmail: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthLoading = true, authError = null) }
            val result = webshareApi.login(usernameOrEmail, password)
            result.onSuccess { token ->
                prefsStore.saveWebshareSession(token, usernameOrEmail.trim())
                _uiState.update {
                    it.copy(
                        isLoggedIn = true,
                        isAuthLoading = false,
                        savedUsername = usernameOrEmail.trim(),
                        authError = null
                    )
                }
                refreshUserProfile(token)
                loadHomeCatalog()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = err.message ?: "Přihlášení k Webshare.cz selhalo."
                    )
                }
            }
        }
    }

    fun logout(errorMessage: String? = null) {
        catalogVerificationJob?.cancel()
        moviesVerificationJob?.cancel()
        seriesVerificationJob?.cancel()
        kidsVerificationJob?.cancel()
        wsDiscoveryJob?.cancel()
        cachedWsDiscoverySections = emptyList()
        categoryVerificationJob?.cancel()
        detailRelatedVerificationJob?.cancel()
        detailBackStack.clear()
        wsDiscoveryJob?.cancel()
        cachedWsDiscoverySections = emptyList()
        searchJob?.cancel()
        resolveJob?.cancel()
        heroFocusJob?.cancel()
        seasonLoadJob?.cancel()
        availabilityCache.clear()
        viewModelScope.launch(Dispatchers.IO) {
            cacheDb.clearAvailability()
        }
        prefsStore.clearAvailabilityCache()
        prefsStore.clearWebshareSession()
        _uiState.update {
            it.copy(
                isLoggedIn = false,
                authError = errorMessage,
                userProfile = null,
                sections = emptyList(),
                moviesSections = emptyList(),
                seriesSections = emptyList(),
                kidsSections = emptyList(),
                availabilityMap = emptyMap(),
                activeCategorySection = null,
                isCategoryExpanding = false,
                activeCategoryPage = 1,
                canLoadMoreCategory = false,
                isCategoryLoadingMore = false,
                categoryFilter = CategoryFilter.ALL,
                categorySort = CategorySort.DEFAULT,
                focusedHeroItem = null,
                searchQuery = "",
                searchResults = emptyList(),
                searchFilter = SearchFilter.ALL,
                searchWebshareFiles = emptyList(),
                activeDetailItem = null,
                activeMediaDetails = null,
                streamResolution = null,
                streamError = null,
                showStreamPickerModal = false,
                activePlayback = null
            )
        }
    }

    private fun refreshUserProfile(token: String) {
        viewModelScope.launch {
            webshareApi.getUserProfile(token).onSuccess { profile ->
                _uiState.update { it.copy(userProfile = profile) }
            }.onFailure { err ->
                // Only force re-login when Webshare explicitly rejects the session token,
                // not on transient offline/timeout errors.
                if (err is IllegalStateException && err.message?.contains("Session token", ignoreCase = true) == true) {
                    logout("Přihlášení k Webshare vypršelo. Přihlas se prosím znovu.")
                }
            }
        }
    }

    fun loadHomeCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCatalogLoading = true) }
            val tmdbKey = _uiState.value.preferences.tmdbApiKey
            val loadedSections = catalogApi.loadHomeSections(tmdbKey)
            val combinedSections = spliceWsSections(loadedSections, cachedWsDiscoverySections)
            val hero = combinedSections.firstOrNull()?.items?.firstOrNull()
            _uiState.update {
                it.copy(
                    isCatalogLoading = false,
                    sections = combinedSections,
                    focusedHeroItem = it.focusedHeroItem ?: hero
                )
            }
            catalogVerificationJob?.cancel()
            catalogVerificationJob = verifySectionsOnWebshare(
                initialSections = loadedSections,
                getSections = { it.sections },
                setSections = { state, updated, nextHero ->
                    state.copy(sections = updated, focusedHeroItem = nextHero)
                }
            )
            loadWebshareDiscoveryAsync()
        }
    }

    private fun loadWebshareDiscoveryAsync() {
        val token = prefsStore.getWebshareToken()?.takeIf { it.isNotEmpty() } ?: return
        val tmdbKey = _uiState.value.preferences.tmdbApiKey
        if (tmdbKey.trim().isEmpty()) return
        if (wsDiscoveryJob?.isActive == true) return
        wsDiscoveryJob = viewModelScope.launch(Dispatchers.IO) {
            cacheReady.await()
            val outcome = runCatching {
                catalogApi.loadWebshareDiscoverySections(
                    tmdbApiKey = tmdbKey,
                    webshareApi = webshareApi,
                    webshareToken = token,
                    cacheDb = cacheDb,
                    streamResolver = streamResolver
                )
            }.getOrNull() ?: return@launch

            if (outcome.availabilityEntries.isNotEmpty()) {
                outcome.availabilityEntries.forEach { availabilityCache[it.mediaId] = it }
                cacheDb.upsertAvailabilityBatch(outcome.availabilityEntries)
            }
            if (outcome.sections.isNotEmpty()) {
                cachedWsDiscoverySections = outcome.sections
                val availSnapshot = availabilityCache.toMap()
                _uiState.update { state ->
                    state.copy(
                        sections = spliceWsSections(state.sections, outcome.sections),
                        moviesSections = if (state.moviesSections.isNotEmpty()) {
                            spliceWsSections(state.moviesSections, outcome.sections)
                        } else {
                            state.moviesSections
                        },
                        availabilityMap = availSnapshot
                    )
                }
            }
        }
    }

    private fun spliceWsSections(
        base: List<CatalogSection>,
        wsSections: List<CatalogSection>
    ): List<CatalogSection> {
        if (wsSections.isEmpty()) return base
        val cleaned = base.filterNot { it.id.startsWith("ws_") }
        val insertIdx = minOf(2, cleaned.size)
        return cleaned.take(insertIdx) + wsSections + cleaned.drop(insertIdx)
    }

    fun loadMoviesCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(isMoviesLoading = true) }
            val tmdbKey = _uiState.value.preferences.tmdbApiKey
            val loadedSections = catalogApi.loadMoviesSections(tmdbKey)
            val combinedSections = spliceWsSections(loadedSections, cachedWsDiscoverySections)
            val hero = combinedSections.firstOrNull()?.items?.firstOrNull()
            _uiState.update {
                it.copy(
                    isMoviesLoading = false,
                    moviesSections = combinedSections,
                    focusedHeroItem = hero ?: it.focusedHeroItem
                )
            }
            moviesVerificationJob?.cancel()
            moviesVerificationJob = verifySectionsOnWebshare(
                initialSections = loadedSections,
                getSections = { it.moviesSections },
                setSections = { state, updated, nextHero ->
                    state.copy(moviesSections = updated, focusedHeroItem = nextHero)
                }
            )
            if (cachedWsDiscoverySections.isEmpty()) {
                loadWebshareDiscoveryAsync()
            }
        }
    }

    fun loadSeriesCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSeriesLoading = true) }
            val tmdbKey = _uiState.value.preferences.tmdbApiKey
            val loadedSections = catalogApi.loadSeriesSections(tmdbKey)
            val hero = loadedSections.firstOrNull()?.items?.firstOrNull()
            _uiState.update {
                it.copy(
                    isSeriesLoading = false,
                    seriesSections = loadedSections,
                    focusedHeroItem = hero ?: it.focusedHeroItem
                )
            }
            seriesVerificationJob?.cancel()
            seriesVerificationJob = verifySectionsOnWebshare(
                initialSections = loadedSections,
                getSections = { it.seriesSections },
                setSections = { state, updated, nextHero ->
                    state.copy(seriesSections = updated, focusedHeroItem = nextHero)
                }
            )
        }
    }

    fun loadKidsCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(isKidsLoading = true) }
            val tmdbKey = _uiState.value.preferences.tmdbApiKey
            val loadedSections = catalogApi.loadKidsSections(tmdbKey)
            val hero = loadedSections.firstOrNull()?.items?.firstOrNull()
            _uiState.update {
                it.copy(
                    isKidsLoading = false,
                    kidsSections = loadedSections,
                    focusedHeroItem = hero ?: it.focusedHeroItem
                )
            }
            kidsVerificationJob?.cancel()
            kidsVerificationJob = verifySectionsOnWebshare(
                initialSections = loadedSections,
                getSections = { it.kidsSections },
                setSections = { state, updated, nextHero ->
                    state.copy(kidsSections = updated, focusedHeroItem = nextHero)
                }
            )
        }
    }

    /**
     * Progressively probes catalog cards against Webshare.cz in the background, stores rich
     * [MediaAvailability] metadata (quality, language, HDR/DV, audio) into SQLite, removes titles
     * with zero matching files, and gently prioritizes items matching the user's preferred language.
     */
    private fun verifySectionsOnWebshare(
        initialSections: List<CatalogSection>,
        getSections: (UiState) -> List<CatalogSection>,
        setSections: (UiState, List<CatalogSection>, CatalogItem?) -> UiState
    ): Job? {
        val token = prefsStore.getWebshareToken()?.takeIf { it.isNotEmpty() } ?: return null
        return viewModelScope.launch(Dispatchers.IO) {
            cacheReady.await()
            val prefs = _uiState.value.preferences
            for (section in initialSections) {
                if (section.id.startsWith("ws_")) continue
                val verifiedItems = mutableListOf<CatalogItem>()
                val newlyChecked = mutableMapOf<String, MediaAvailability>()
                var hadNetworkCall = false

                for (chunk in section.items.chunked(3)) {
                    var chunkMadeCall = false
                    val checks = coroutineScope {
                        chunk.map { item ->
                            async {
                                val cached = availabilityCache[item.id]
                                if (cached != null && cached.isEnriched) {
                                    item to cached.available
                                } else {
                                    chunkMadeCall = true
                                    val probed = runCatching {
                                        streamResolver.probeAvailability(item, token)
                                    }.getOrNull()
                                    if (probed != null) {
                                        availabilityCache[item.id] = probed
                                        synchronized(newlyChecked) { newlyChecked[item.id] = probed }
                                        item to probed.available
                                    } else {
                                        // Keep item visible on transient network error without poisoning cache
                                        item to (cached?.available ?: true)
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                    checks.filter { it.second }.forEach { verifiedItems.add(it.first) }
                    if (chunkMadeCall) {
                        hadNetworkCall = true
                        delay(200L)
                    }
                }

                if (newlyChecked.isNotEmpty()) {
                    cacheDb.upsertAvailabilityBatch(newlyChecked.values)
                }

                val finalItems = if (verifiedItems.isNotEmpty() && section.id !in rankedSectionIds) {
                    val preferredLang = prefs.preferredLanguage
                    val (matchingLang, otherLang) = verifiedItems.partition { item ->
                        availabilityCache[item.id]?.matchesLanguage(preferredLang) == true
                    }
                    matchingLang + otherLang
                } else {
                    verifiedItems
                }

                val availabilitySnapshot = if (hadNetworkCall || newlyChecked.isNotEmpty()) {
                    availabilityCache.toMap()
                } else {
                    null
                }

                if (availabilitySnapshot != null || (finalItems.isNotEmpty() && finalItems != section.items)) {
                    _uiState.update { state ->
                        val updatedSections = if (finalItems.isNotEmpty()) {
                            getSections(state).map { sec ->
                                if (sec.id == section.id) sec.copy(items = finalItems) else sec
                            }
                        } else {
                            getSections(state)
                        }
                        val currentHero = state.focusedHeroItem
                        val heroStillAvailable = currentHero == null ||
                            availabilityCache[currentHero.id]?.available != false
                        val nextHero = if (heroStillAvailable) {
                            currentHero
                        } else {
                            updatedSections.firstOrNull()?.items?.firstOrNull()
                        }
                        val withAvailability = if (availabilitySnapshot != null) {
                            state.copy(availabilityMap = availabilitySnapshot)
                        } else {
                            state
                        }
                        setSections(withAvailability, updatedSections, nextHero)
                    }
                }
            }
        }
    }

    fun selectTab(tab: NavTab) {
        categoryVerificationJob?.cancel()
        detailRelatedVerificationJob?.cancel()
        detailBackStack.clear()
        _uiState.update {
            it.copy(
                activeTab = tab,
                activeDetailItem = null,
                activeCategorySection = null,
                isCategoryExpanding = false,
                activeCategoryPage = 1,
                canLoadMoreCategory = false,
                isCategoryLoadingMore = false,
                categoryFilter = CategoryFilter.ALL,
                categorySort = CategorySort.DEFAULT,
                showStreamPickerModal = false
            )
        }
        when (tab) {
            NavTab.MOVIES -> if (_uiState.value.moviesSections.isEmpty() && !_uiState.value.isMoviesLoading) {
                loadMoviesCatalog()
            }
            NavTab.SERIES -> if (_uiState.value.seriesSections.isEmpty() && !_uiState.value.isSeriesLoading) {
                loadSeriesCatalog()
            }
            NavTab.KIDS -> if (_uiState.value.kidsSections.isEmpty() && !_uiState.value.isKidsLoading) {
                loadKidsCatalog()
            }
            else -> {}
        }
    }

    fun openCategory(section: CatalogSection) {
        categoryVerificationJob?.cancel()
        val tmdbKey = _uiState.value.preferences.tmdbApiKey
        val canPaginate = catalogApi.supportsCategoryPagination(section.id, tmdbKey)
        _uiState.update {
            it.copy(
                activeCategorySection = section,
                isCategoryExpanding = true,
                activeCategoryPage = 2,
                canLoadMoreCategory = canPaginate,
                isCategoryLoadingMore = false,
                categoryFilter = CategoryFilter.ALL,
                categorySort = CategorySort.DEFAULT
            )
        }
        viewModelScope.launch {
            val expanded = catalogApi.loadExpandedCategoryItems(
                sectionId = section.id,
                tmdbApiKey = tmdbKey,
                baseItems = section.items
            )
            _uiState.update { state ->
                if (state.activeCategorySection?.id == section.id) {
                    state.copy(
                        activeCategorySection = section.copy(items = expanded),
                        isCategoryExpanding = false
                    )
                } else {
                    state.copy(isCategoryExpanding = false)
                }
            }
            probeCategoryItems(expanded)
        }
    }

    fun loadMoreCategoryItems() {
        val snapshot = _uiState.value
        val activeSection = snapshot.activeCategorySection ?: return
        if (snapshot.isCategoryExpanding || snapshot.isCategoryLoadingMore ||
            !snapshot.canLoadMoreCategory || snapshot.activeCategoryPage >= MAX_CATEGORY_PAGES
        ) {
            return
        }
        val nextPage = snapshot.activeCategoryPage + 1
        val tmdbKey = snapshot.preferences.tmdbApiKey
        _uiState.update { it.copy(isCategoryLoadingMore = true) }

        viewModelScope.launch {
            val newItems = catalogApi.loadCategoryPage(
                sectionId = activeSection.id,
                page = nextPage,
                tmdbApiKey = tmdbKey
            )
            var itemsToProbe: List<CatalogItem> = emptyList()
            _uiState.update { state ->
                val current = state.activeCategorySection
                if (current == null || current.id != activeSection.id) {
                    state.copy(isCategoryLoadingMore = false)
                } else {
                    val existingIds = current.items.map { it.id }.toSet()
                    val trulyNew = newItems.filter { it.id !in existingIds }
                    val merged = current.items + trulyNew
                    itemsToProbe = merged
                    state.copy(
                        activeCategorySection = current.copy(items = merged),
                        activeCategoryPage = nextPage,
                        canLoadMoreCategory = newItems.isNotEmpty() && nextPage < MAX_CATEGORY_PAGES,
                        isCategoryLoadingMore = false
                    )
                }
            }
            if (itemsToProbe.isNotEmpty()) {
                probeCategoryItems(itemsToProbe)
            }
        }
    }

    fun setCategoryFilter(filter: CategoryFilter) {
        _uiState.update { it.copy(categoryFilter = filter) }
    }

    fun setCategorySort(sort: CategorySort) {
        _uiState.update { it.copy(categorySort = sort) }
    }

    private fun probeCategoryItems(items: List<CatalogItem>) {
        val token = prefsStore.getWebshareToken()?.takeIf { it.isNotEmpty() } ?: return
        val uncached = items.filter { item ->
            val cached = availabilityCache[item.id]
            cached == null || !cached.isEnriched
        }
        if (uncached.isEmpty()) return

        categoryVerificationJob?.cancel()
        categoryVerificationJob = viewModelScope.launch(Dispatchers.IO) {
            cacheReady.await()
            val newlyChecked = mutableMapOf<String, MediaAvailability>()
            for (chunk in uncached.chunked(3)) {
                var madeCall = false
                coroutineScope {
                    chunk.map { item ->
                        async {
                            val cached = availabilityCache[item.id]
                            if (cached == null || !cached.isEnriched) {
                                madeCall = true
                                val probed = runCatching {
                                    streamResolver.probeAvailability(item, token)
                                }.getOrNull()
                                if (probed != null) {
                                    availabilityCache[item.id] = probed
                                    synchronized(newlyChecked) { newlyChecked[item.id] = probed }
                                }
                            }
                        }
                    }.awaitAll()
                }
                if (madeCall) {
                    val snapshot = availabilityCache.toMap()
                    _uiState.update { it.copy(availabilityMap = snapshot) }
                    delay(180L)
                }
            }
            if (newlyChecked.isNotEmpty()) {
                cacheDb.upsertAvailabilityBatch(newlyChecked.values)
            }
        }
    }

    fun closeCategory() {
        categoryVerificationJob?.cancel()
        _uiState.update {
            it.copy(
                activeCategorySection = null,
                isCategoryExpanding = false,
                activeCategoryPage = 1,
                canLoadMoreCategory = false,
                isCategoryLoadingMore = false,
                categoryFilter = CategoryFilter.ALL,
                categorySort = CategorySort.DEFAULT
            )
        }
    }

    fun updateFocusedHero(item: CatalogItem) {
        if (_uiState.value.focusedHeroItem?.id == item.id) return
        heroFocusJob?.cancel()
        heroFocusJob = viewModelScope.launch {
            delay(140L)
            _uiState.update { it.copy(focusedHeroItem = item) }
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        _uiState.update { it.copy(searchQuery = newQuery) }
        searchJob?.cancel()
        val trimmed = newQuery.trim()
        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchResults = emptyList(),
                    searchWebshareFiles = emptyList(),
                    searchFilter = SearchFilter.ALL
                )
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(350)
            performSearch(trimmed)
        }
    }

    fun triggerImmediateSearch() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isNotEmpty()) {
            recordSearchHistory(q)
            searchJob?.cancel()
            searchJob = viewModelScope.launch { performSearch(q) }
        }
    }

    fun setSearchFilter(filter: SearchFilter) {
        _uiState.update { it.copy(searchFilter = filter) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            cacheDb.clearSearchHistory()
        }
        _uiState.update { it.copy(searchHistory = emptyList()) }
    }

    private fun recordSearchHistory(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            cacheDb.recordSearchQuery(trimmed)
            val updated = cacheDb.getRecentSearches(10)
            _uiState.update { it.copy(searchHistory = updated) }
        }
    }

    fun openMediaDetailFromSearch(item: CatalogItem) {
        val q = _uiState.value.searchQuery.trim()
        if (q.length >= 2) {
            recordSearchHistory(q)
        }
        openMediaDetail(item)
    }

    fun playDirectWebshareFile(file: WebshareFile) {
        val token = prefsStore.getWebshareToken() ?: return
        val q = _uiState.value.searchQuery.trim()
        if (q.length >= 2) {
            recordSearchHistory(q)
        }
        val parsed = streamResolver.parseDirectFile(file)
        val cleanTitle = file.name.substringBeforeLast('.')
            .replace(Regex("[._]+"), " ")
            .trim()
        val syntheticItem = CatalogItem(
            id = "wsfile_${file.ident}",
            type = MediaType.MOVIE,
            title = cleanTitle.ifEmpty { file.name },
            originalTitle = file.name,
            year = null,
            overview = file.name,
            posterUrl = file.stripeUrl,
            backdropUrl = file.stripeUrl,
            genres = listOf("Webshare")
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStreams = true, streamError = null) }
            webshareApi.getDirectStreamUrl(file.ident, token).onSuccess { directUrl ->
                _uiState.update {
                    it.copy(
                        isResolvingStreams = false,
                        activePlayback = ActivePlaybackSession(
                            item = syntheticItem,
                            episode = null,
                            nextEpisode = null,
                            activeStream = parsed,
                            directVideoUrl = directUrl,
                            resolutionResult = null,
                            startPositionMs = 0L,
                            bannerMessage = "${parsed.language.badge} • ${parsed.quality.badge} (${file.formattedSize})",
                            isKids = false
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isResolvingStreams = false,
                        streamError = err.message ?: "Nepodařilo se získat VIP odkaz z Webshare."
                    )
                }
            }
        }
    }

    private suspend fun performSearch(query: String) {
        _uiState.update { it.copy(isSearching = true) }
        val token = prefsStore.getWebshareToken()
        val outcome = catalogApi.searchCatalog(
            query = query,
            tmdbApiKey = _uiState.value.preferences.tmdbApiKey,
            webshareApi = webshareApi,
            webshareToken = token,
            cacheDb = cacheDb
        )

        val cleanDirectFiles = outcome.webshareFiles
            .filter { file ->
                !file.passwordProtected &&
                    file.sizeBytes >= 50L * 1024L * 1024L &&
                    file.name.substringAfterLast('.', "").lowercase() in directVideoExtensions
            }
            .sortedWith(
                compareByDescending<WebshareFile> { it.posVotes - it.negVotes }
                    .thenByDescending { it.sizeBytes }
            )
            .take(60)

        // Filter and prioritize search results so only titles actually available on Webshare are shown
        val newlyCached = mutableListOf<MediaAvailability>()
        val verifiedResults = if (!token.isNullOrEmpty() && outcome.webshareFiles.isNotEmpty()) {
            val fastMatched = outcome.items.filter { item ->
                if (item.id.startsWith("ws_")) {
                    true
                } else {
                    val matched = streamResolver.findMatchingStreams(item, outcome.webshareFiles)
                    if (matched.isNotEmpty()) {
                        val summary = streamResolver.summarizeAvailability(item.id, matched)
                        availabilityCache[item.id] = summary
                        newlyCached.add(summary)
                        true
                    } else {
                        false
                    }
                }
            }

            // For top DB items (including actor/director filmographies or alternate CZ/EN titles),
            // probe Webshare in parallel so valid hits are never dropped.
            val uncheckedCandidates = outcome.items
                .filter { it !in fastMatched && !it.id.startsWith("ws_") }
                .take(12)
            val extraVerified = mutableListOf<CatalogItem>()
            for (chunk in uncheckedCandidates.chunked(4)) {
                val checkedChunk = coroutineScope {
                    chunk.map { candidate ->
                        async {
                            val cached = availabilityCache[candidate.id]
                            val summary = if (cached != null && cached.isEnriched) {
                                cached
                            } else {
                                runCatching {
                                    streamResolver.probeAvailability(candidate, token)
                                }.getOrNull()
                            }
                            candidate to summary
                        }
                    }.awaitAll()
                }
                for ((candidate, summary) in checkedChunk) {
                    if (summary != null) {
                        availabilityCache[candidate.id] = summary
                        newlyCached.add(summary)
                        if (summary.available) extraVerified.add(candidate)
                    }
                }
            }
            (fastMatched + extraVerified).distinctBy { it.id }
        } else {
            outcome.items
        }

        if (newlyCached.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                cacheDb.upsertAvailabilityBatch(newlyCached)
            }
        }

        _uiState.update {
            it.copy(
                isSearching = false,
                searchResults = verifiedResults,
                searchWebshareFiles = cleanDirectFiles,
                availabilityMap = if (newlyCached.isNotEmpty()) availabilityCache.toMap() else it.availabilityMap
            )
        }
    }

    /**
     * Launches playback of a [CatalogItem] directly from the Home Hero Banner without forcing the user
     * to open the detail screen first (for movies, or when launchMode is AUTO_PREFERRED_WITH_FALLBACK).
     */
    fun quickPlayFromHero(item: CatalogItem) {
        if (item.type == MediaType.SERIES || _uiState.value.preferences.launchMode == LaunchMode.ALWAYS_ASK) {
            openMediaDetail(item)
            return
        }
        resolveJob?.cancel()
        _uiState.update {
            it.copy(
                activeDetailItem = item,
                activeMediaDetails = MediaDetails(item),
                isDetailLoading = false,
                selectedSeasonNumber = 1,
                selectedEpisode = null,
                streamResolution = null,
                streamError = null,
                showStreamPickerModal = false
            )
        }
        resolveStreamsForCurrentSelection(autoLaunchWhenDone = true, openModalWhenDone = false)
    }

    fun openRelatedMediaDetail(item: CatalogItem) {
        val current = _uiState.value.activeDetailItem
        if (current?.id == item.id) return
        openMediaDetail(item, pushCurrentToBackStack = true, preserveBackStack = true)
    }

    fun openMediaDetail(
        item: CatalogItem,
        pushCurrentToBackStack: Boolean = false,
        preserveBackStack: Boolean = false
    ) {
        resolveJob?.cancel()
        detailRelatedVerificationJob?.cancel()
        if (pushCurrentToBackStack) {
            val current = _uiState.value.activeDetailItem
            if (current != null && current.id != item.id) {
                detailBackStack.addLast(current)
            }
        } else if (!preserveBackStack) {
            detailBackStack.clear()
        }

        _uiState.update {
            it.copy(
                activeDetailItem = item,
                activeMediaDetails = MediaDetails(item),
                isDetailLoading = true,
                selectedSeasonNumber = 1,
                selectedEpisode = null,
                streamResolution = null,
                streamError = null,
                showStreamPickerModal = false
            )
        }

        viewModelScope.launch {
            val details = catalogApi.getMediaDetails(item, _uiState.value.preferences.tmdbApiKey)
            val firstSeason = details.seasons.firstOrNull()?.seasonNumber ?: 1
            val firstEpisode = details.episodesBySeason[firstSeason]?.firstOrNull()

            _uiState.update {
                it.copy(
                    activeMediaDetails = details,
                    isDetailLoading = false,
                    selectedSeasonNumber = firstSeason,
                    selectedEpisode = firstEpisode
                )
            }

            // Pre-resolve streams in the background (using TMDB alternative titles as fallback)
            resolveStreamsForCurrentSelection(autoLaunchWhenDone = false, openModalWhenDone = false)
            verifyDetailRelatedItems(details)
        }
    }

    private fun verifyDetailRelatedItems(details: MediaDetails) {
        val token = prefsStore.getWebshareToken()?.takeIf { it.isNotEmpty() } ?: return
        val related = (details.collectionItems + details.similarItems).distinctBy { it.id }
        if (related.isEmpty()) return

        detailRelatedVerificationJob?.cancel()
        detailRelatedVerificationJob = viewModelScope.launch(Dispatchers.IO) {
            cacheReady.await()
            val newlyChecked = mutableMapOf<String, MediaAvailability>()
            for (chunk in related.chunked(3)) {
                var madeCall = false
                coroutineScope {
                    chunk.map { relItem ->
                        async {
                            val cached = availabilityCache[relItem.id]
                            if (cached == null || !cached.isEnriched) {
                                madeCall = true
                                val probed = runCatching {
                                    streamResolver.probeAvailability(relItem, token)
                                }.getOrNull()
                                if (probed != null) {
                                    availabilityCache[relItem.id] = probed
                                    synchronized(newlyChecked) { newlyChecked[relItem.id] = probed }
                                }
                            }
                        }
                    }.awaitAll()
                }
                if (madeCall) {
                    val availSnapshot = availabilityCache.toMap()
                    _uiState.update { state ->
                        val cur = state.activeMediaDetails
                        if (cur != null && cur.item.id == details.item.id) {
                            val filteredSimilar = cur.similarItems.filter { sim ->
                                availSnapshot[sim.id]?.available != false
                            }
                            state.copy(
                                activeMediaDetails = cur.copy(similarItems = filteredSimilar),
                                availabilityMap = availSnapshot
                            )
                        } else {
                            state.copy(availabilityMap = availSnapshot)
                        }
                    }
                    delay(180L)
                }
            }
            if (newlyChecked.isNotEmpty()) {
                cacheDb.upsertAvailabilityBatch(newlyChecked.values)
            }
            // Final filter pass in case cached negatives existed before probing
            val finalSnapshot = availabilityCache.toMap()
            _uiState.update { state ->
                val cur = state.activeMediaDetails
                if (cur != null && cur.item.id == details.item.id) {
                    val filteredSimilar = cur.similarItems.filter { sim ->
                        finalSnapshot[sim.id]?.available != false
                    }
                    state.copy(activeMediaDetails = cur.copy(similarItems = filteredSimilar))
                } else {
                    state
                }
            }
        }
    }

    fun closeMediaDetail() {
        resolveJob?.cancel()
        detailRelatedVerificationJob?.cancel()
        val previous = detailBackStack.removeLastOrNull()
        if (previous != null) {
            openMediaDetail(previous, pushCurrentToBackStack = false, preserveBackStack = true)
            return
        }
        _uiState.update {
            it.copy(
                activeDetailItem = null,
                activeMediaDetails = null,
                streamResolution = null,
                streamError = null,
                showStreamPickerModal = false,
                isResolvingStreams = false
            )
        }
    }

    fun selectSeason(seasonNumber: Int) {
        val details = _uiState.value.activeMediaDetails ?: return
        seasonLoadJob?.cancel()
        val cachedEps = details.episodesBySeason[seasonNumber]
        if (!cachedEps.isNullOrEmpty()) {
            val firstEp = cachedEps.firstOrNull()
            _uiState.update {
                it.copy(
                    selectedSeasonNumber = seasonNumber,
                    selectedEpisode = firstEp,
                    isSeasonLoading = false,
                    streamResolution = null,
                    streamError = null
                )
            }
            resolveStreamsForCurrentSelection(autoLaunchWhenDone = false, openModalWhenDone = false)
            return
        }

        _uiState.update {
            it.copy(
                selectedSeasonNumber = seasonNumber,
                selectedEpisode = null,
                isSeasonLoading = true,
                streamResolution = null,
                streamError = null
            )
        }
        seasonLoadJob = viewModelScope.launch {
            val loadedEps = catalogApi.loadSeasonEpisodes(
                item = details.item,
                seasonNumber = seasonNumber,
                tmdbApiKey = _uiState.value.preferences.tmdbApiKey
            )
            val fallbackEps = if (loadedEps.isNotEmpty()) {
                loadedEps
            } else {
                val count = details.seasons.firstOrNull { it.seasonNumber == seasonNumber }?.episodeCount ?: 10
                (1..count).map { ep ->
                    EpisodeInfo(
                        seasonNumber = seasonNumber,
                        episodeNumber = ep,
                        title = "Epizoda $ep",
                        overview = "${details.item.title} – $seasonNumber. série, $ep. díl"
                    )
                }
            }
            _uiState.update { state ->
                val curDetails = state.activeMediaDetails ?: return@update state.copy(isSeasonLoading = false)
                if (curDetails.item.id != details.item.id) return@update state.copy(isSeasonLoading = false)
                val updatedMap = curDetails.episodesBySeason + (seasonNumber to fallbackEps)
                state.copy(
                    activeMediaDetails = curDetails.copy(episodesBySeason = updatedMap),
                    selectedSeasonNumber = seasonNumber,
                    selectedEpisode = fallbackEps.firstOrNull(),
                    isSeasonLoading = false
                )
            }
            resolveStreamsForCurrentSelection(autoLaunchWhenDone = false, openModalWhenDone = false)
        }
    }

    fun selectEpisode(episode: EpisodeInfo, autoPlay: Boolean, openPicker: Boolean = false) {
        _uiState.update {
            it.copy(
                selectedSeasonNumber = episode.seasonNumber,
                selectedEpisode = episode,
                streamResolution = null,
                streamError = null
            )
        }
        when {
            autoPlay -> onPrimaryPlayClicked(episodeOverride = episode)
            openPicker -> resolveStreamsForCurrentSelection(autoLaunchWhenDone = false, openModalWhenDone = true)
            else -> resolveStreamsForCurrentSelection(autoLaunchWhenDone = false, openModalWhenDone = false)
        }
    }

    /**
     * Triggered when user clicks the primary "▶ Přehrát" button.
     * Respects UserPreferences:
     * - AUTO_PREFERRED_WITH_FALLBACK: automatically starts recommended stream (with fallback notice).
     * - ALWAYS_ASK: opens the grouped Quality x Language modal.
     */
    fun onPrimaryPlayClicked(episodeOverride: EpisodeInfo? = null) {
        val state = _uiState.value
        val item = state.activeDetailItem ?: return
        val episode = episodeOverride ?: state.selectedEpisode
        val existingResolution = state.streamResolution

        // Check if we already have resolved streams for this selection
        if (existingResolution != null && episodeOverride == null && !state.isResolvingStreams) {
            if (existingResolution.allStreams.isEmpty()) {
                _uiState.update {
                    it.copy(streamError = "Na Webshare.cz nebyly pro '${item.title}' nalezeny žádné video streamy.")
                }
                return
            }
            if (state.preferences.launchMode == LaunchMode.ALWAYS_ASK) {
                _uiState.update { it.copy(showStreamPickerModal = true) }
            } else {
                val targetStream = existingResolution.recommendedStream ?: existingResolution.allStreams.first()
                startStreamPlayback(
                    item = item,
                    episode = episode,
                    stream = targetStream,
                    resolution = existingResolution,
                    bannerMessage = existingResolution.selectionNotice
                )
            }
            return
        }

        val shouldOpenModal = state.preferences.launchMode == LaunchMode.ALWAYS_ASK
        resolveStreamsForCurrentSelection(
            autoLaunchWhenDone = !shouldOpenModal,
            openModalWhenDone = shouldOpenModal
        )
    }

    fun openStreamPickerModal() {
        val state = _uiState.value
        if (state.streamResolution != null && !state.isResolvingStreams) {
            _uiState.update { it.copy(showStreamPickerModal = true) }
        } else {
            resolveStreamsForCurrentSelection(autoLaunchWhenDone = false, openModalWhenDone = true)
        }
    }

    fun closeStreamPickerModal() {
        _uiState.update { it.copy(showStreamPickerModal = false) }
    }

    private fun resolveStreamsForCurrentSelection(
        autoLaunchWhenDone: Boolean,
        openModalWhenDone: Boolean
    ) {
        val state = _uiState.value
        val item = state.activeDetailItem ?: return
        val episode = if (item.type == MediaType.SERIES) state.selectedEpisode else null
        val token = prefsStore.getWebshareToken() ?: return

        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isResolvingStreams = true,
                    streamError = null
                )
            }

            val altTitles = state.activeMediaDetails
                ?.takeIf { it.item.id == item.id }
                ?.alternativeTitles
                .orEmpty()
            val resolution = streamResolver.resolveStreams(
                item = item,
                episode = episode,
                token = token,
                preferences = _uiState.value.preferences,
                alternativeTitles = altTitles
            )

            if (resolution.allStreams.isNotEmpty()) {
                val summary = streamResolver.summarizeAvailability(item.id, resolution.allStreams)
                availabilityCache[item.id] = summary
                viewModelScope.launch(Dispatchers.IO) {
                    cacheDb.upsertAvailability(summary)
                }
            }

            _uiState.update {
                it.copy(
                    isResolvingStreams = false,
                    streamResolution = resolution,
                    availabilityMap = if (resolution.allStreams.isNotEmpty()) availabilityCache.toMap() else it.availabilityMap,
                    showStreamPickerModal = openModalWhenDone && resolution.allStreams.isNotEmpty(),
                    streamError = if (resolution.allStreams.isEmpty()) {
                        "Pro '${resolution.queryTitle}' nebyly na Webshare nalezeny žádné video soubory."
                    } else null
                )
            }

            if (autoLaunchWhenDone && resolution.recommendedStream != null) {
                startStreamPlayback(
                    item = item,
                    episode = episode,
                    stream = resolution.recommendedStream,
                    resolution = resolution,
                    bannerMessage = resolution.selectionNotice
                )
            }
        }
    }

    /**
     * Resolves the Webshare `file_link` VIP URL and launches the Media3 ExoPlayer screen.
     */
    fun startStreamPlayback(
        item: CatalogItem,
        episode: EpisodeInfo?,
        stream: ParsedStream,
        resolution: StreamResolutionResult?,
        bannerMessage: String? = null
    ) {
        val token = prefsStore.getWebshareToken() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStreams = true, streamError = null, showStreamPickerModal = false) }
            val urlResult = webshareApi.getDirectStreamUrl(stream.file.ident, token)
            urlResult.onSuccess { directUrl ->
                // Check saved resume position
                val savedProgress = _uiState.value.watchHistory.firstOrNull {
                    it.mediaId == item.id &&
                        it.seasonNumber == episode?.seasonNumber &&
                        it.episodeNumber == episode?.episodeNumber
                }
                val nextEp = computeNextEpisode(episode)

                _uiState.update {
                    it.copy(
                        isResolvingStreams = false,
                        activePlayback = ActivePlaybackSession(
                            item = item,
                            episode = episode,
                            nextEpisode = nextEp,
                            activeStream = stream,
                            directVideoUrl = directUrl,
                            resolutionResult = resolution,
                            startPositionMs = savedProgress?.positionMs ?: 0L,
                            bannerMessage = bannerMessage
                                ?: "${stream.language.badge} • ${stream.quality.badge} (${stream.file.formattedSize})",
                            isKids = _uiState.value.activeTab == NavTab.KIDS
                        )
                    )
                }
                fetchLogoForActivePlayback(item)
            }.onFailure { err ->
                // Automatic stream link fallback if another stream exists
                val alternatives = resolution?.allStreams?.filter { it.file.ident != stream.file.ident }.orEmpty()
                if (alternatives.isNotEmpty()) {
                    val fallbackStream = alternatives.first()
                    val secondTry = webshareApi.getDirectStreamUrl(fallbackStream.file.ident, token)
                    secondTry.onSuccess { fallbackUrl ->
                        _uiState.update {
                            it.copy(
                                isResolvingStreams = false,
                                activePlayback = ActivePlaybackSession(
                                    item = item,
                                    episode = episode,
                                    nextEpisode = computeNextEpisode(episode),
                                    activeStream = fallbackStream,
                                    directVideoUrl = fallbackUrl,
                                    resolutionResult = resolution,
                                    startPositionMs = 0L,
                                    bannerMessage = "Primární soubor nebyl dostupný → Automatický fallback na ${fallbackStream.language.badge} • ${fallbackStream.quality.badge}",
                                    isKids = _uiState.value.activeTab == NavTab.KIDS
                                )
                            )
                        }
                        fetchLogoForActivePlayback(item)
                        return@launch
                    }
                }
                _uiState.update {
                    it.copy(
                        isResolvingStreams = false,
                        streamError = err.message ?: "Nepodařilo se získat VIP streamovací odkaz z Webshare.cz."
                    )
                }
            }
        }
    }

    /**
     * Switches to a different quality/language stream while already inside the video player,
     * preserving the current playback position!
     */
    fun switchStreamInPlayer(newStream: ParsedStream, currentPositionMs: Long) {
        val currentSession = _uiState.value.activePlayback ?: return
        val token = prefsStore.getWebshareToken() ?: return
        viewModelScope.launch {
            webshareApi.getDirectStreamUrl(newStream.file.ident, token).onSuccess { newUrl ->
                _uiState.update {
                    it.copy(
                        activePlayback = currentSession.copy(
                            activeStream = newStream,
                            directVideoUrl = newUrl,
                            startPositionMs = currentPositionMs,
                            playbackError = null,
                            bannerMessage = "Přepnuto na: ${newStream.language.badge} • ${newStream.quality.badge} (${newStream.file.formattedSize})"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    val active = state.activePlayback ?: return@update state
                    state.copy(
                        activePlayback = active.copy(
                            playbackError = err.message ?: "Nepodařilo se načíst zvolený stream z Webshare.cz."
                        )
                    )
                }
            }
        }
    }

    /**
     * Called automatically if ExoPlayer encounters a corrupt/unsupported container on the 1st stream.
     */
    fun onPlaybackErrorFallback(currentPositionMs: Long, errorMessage: String? = null) {
        val session = _uiState.value.activePlayback ?: return
        val allStreams = session.resolutionResult?.allStreams.orEmpty()
        val currentIdx = allStreams.indexOfFirst { it.file.ident == session.activeStream.file.ident }
        val nextCandidate = if (currentIdx >= 0) allStreams.getOrNull(currentIdx + 1) else null
        if (nextCandidate != null) {
            switchStreamInPlayer(nextCandidate, currentPositionMs)
        } else {
            _uiState.update { state ->
                val active = state.activePlayback ?: return@update state
                state.copy(
                    activePlayback = active.copy(
                        playbackError = errorMessage
                            ?: "Přehrávání tohoto streamu selhalo. Zkus prosím jiný zdroj nebo opakuj pokus."
                    )
                )
            }
        }
    }

    fun retryCurrentPlayback(currentPositionMs: Long) {
        val session = _uiState.value.activePlayback ?: return
        switchStreamInPlayer(session.activeStream, currentPositionMs)
    }

    fun playNextEpisodeFromPlayer() {
        val session = _uiState.value.activePlayback ?: return
        val nextEp = session.nextEpisode ?: return
        _uiState.update {
            it.copy(
                activePlayback = null,
                selectedSeasonNumber = nextEp.seasonNumber,
                selectedEpisode = nextEp,
                streamResolution = null
            )
        }
        onPrimaryPlayClicked(episodeOverride = nextEp)
    }

    fun resumeFromWatchHistory(historyItem: WatchProgressItem, startFromBeginning: Boolean = false) {
        val token = prefsStore.getWebshareToken() ?: return
        val catalogItem = CatalogItem(
            id = historyItem.mediaId,
            type = historyItem.mediaType,
            title = historyItem.title,
            originalTitle = historyItem.originalTitle,
            year = historyItem.year,
            overview = historyItem.subtitle ?: "",
            posterUrl = historyItem.posterUrl,
            backdropUrl = historyItem.backdropUrl
        )
        val episode = if (historyItem.seasonNumber != null && historyItem.episodeNumber != null) {
            EpisodeInfo(
                seasonNumber = historyItem.seasonNumber,
                episodeNumber = historyItem.episodeNumber,
                title = historyItem.subtitle ?: "Epizoda ${historyItem.episodeNumber}",
                overview = ""
            )
        } else null

        val targetStartMs = if (startFromBeginning) 0L else historyItem.positionMs

        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStreams = true) }
            webshareApi.getDirectStreamUrl(historyItem.ident, token).onSuccess { directUrl ->
                val dummyStream = ParsedStream(
                    file = cz.webshare.tv.model.WebshareFile(
                        ident = historyItem.ident,
                        name = historyItem.streamFileName,
                        sizeBytes = historyItem.sizeBytes,
                        posVotes = 0,
                        negVotes = 0,
                        passwordProtected = false
                    ),
                    quality = _uiState.value.preferences.preferredQuality,
                    language = _uiState.value.preferences.preferredLanguage,
                    isHdr = false,
                    isDolbyVision = false,
                    isHevc = false,
                    isSurround51 = false,
                    extension = "MKV",
                    score = 100
                )
                _uiState.update {
                    it.copy(
                        isResolvingStreams = false,
                        activePlayback = ActivePlaybackSession(
                            item = catalogItem,
                            episode = episode,
                            nextEpisode = null,
                            activeStream = dummyStream,
                            directVideoUrl = directUrl,
                            resolutionResult = null,
                            startPositionMs = targetStartMs,
                            bannerMessage = if (startFromBeginning) {
                                "Spuštěno od začátku"
                            } else {
                                "Pokračování od ${historyItem.formattedPosition}"
                            },
                            isKids = historyItem.isKids || _uiState.value.activeTab == NavTab.KIDS
                        )
                    )
                }
                fetchLogoForActivePlayback(catalogItem)
            }.onFailure {
                // If old file ident was deleted on Webshare, open detail and resolve fresh streams
                _uiState.update { it.copy(isResolvingStreams = false) }
                openMediaDetail(catalogItem)
            }
        }
    }

    private fun fetchLogoForActivePlayback(item: CatalogItem) {
        val tmdbKey = _uiState.value.preferences.tmdbApiKey
        if (tmdbKey.trim().isEmpty()) return
        viewModelScope.launch {
            val logoUrl = runCatching { catalogApi.getTitleLogoUrl(item, tmdbKey) }.getOrNull()
            if (!logoUrl.isNullOrBlank()) {
                _uiState.update { current ->
                    val active = current.activePlayback
                    if (active != null && active.item.id == item.id && active.logoUrl != logoUrl) {
                        current.copy(activePlayback = active.copy(logoUrl = logoUrl))
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun removeFromWatchHistory(historyItem: WatchProgressItem) {
        val updated = prefsStore.removeWatchHistoryItem(historyItem)
        _uiState.update { it.copy(watchHistory = updated) }
    }

    fun markWatchHistoryAsWatched(historyItem: WatchProgressItem) {
        val updated = prefsStore.removeWatchHistoryItem(historyItem)
        _uiState.update { it.copy(watchHistory = updated) }
    }

    fun openDetailFromWatchHistory(historyItem: WatchProgressItem) {
        val imdbId = historyItem.mediaId.removePrefix("imdb_").takeIf { historyItem.mediaId.startsWith("imdb_") }
        val tmdbId = historyItem.mediaId
            .substringAfterLast('_')
            .toIntOrNull()
            ?.takeIf { historyItem.mediaId.startsWith("tmdb_") }
        val catalogItem = CatalogItem(
            id = historyItem.mediaId,
            imdbId = imdbId,
            tmdbId = tmdbId,
            type = historyItem.mediaType,
            title = historyItem.title,
            originalTitle = historyItem.originalTitle,
            year = historyItem.year,
            overview = historyItem.subtitle ?: "",
            posterUrl = historyItem.posterUrl,
            backdropUrl = historyItem.backdropUrl
        )
        openMediaDetail(catalogItem)
    }

    fun updatePlaybackProgress(positionMs: Long, durationMs: Long) {
        val session = _uiState.value.activePlayback ?: return
        if (durationMs <= 0L) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val progressItem = WatchProgressItem(
                mediaId = session.item.id,
                mediaType = session.item.type,
                title = session.item.title,
                originalTitle = session.item.originalTitle,
                year = session.item.year,
                subtitle = session.episode?.let { "${it.code} – ${it.title}" },
                posterUrl = session.item.posterUrl,
                backdropUrl = session.item.backdropUrl,
                ident = session.activeStream.file.ident,
                streamFileName = session.activeStream.file.name,
                sizeBytes = session.activeStream.file.sizeBytes,
                positionMs = positionMs,
                durationMs = durationMs,
                seasonNumber = session.episode?.seasonNumber,
                episodeNumber = session.episode?.episodeNumber,
                isKids = session.isKids
            )
            val updatedHistory = prefsStore.saveWatchProgress(progressItem)
            _uiState.update { it.copy(watchHistory = updatedHistory) }
        }
    }

    fun closePlayer() {
        _uiState.update { it.copy(activePlayback = null) }
    }

    fun toggleFavorite(item: CatalogItem) {
        val updated = prefsStore.toggleMyList(item)
        _uiState.update { it.copy(myList = updated) }
    }

    fun updatePreferredQuality(quality: VideoQuality) {
        val updated = _uiState.value.preferences.copy(preferredQuality = quality)
        prefsStore.saveUserPreferences(updated)
        _uiState.update { it.copy(preferences = updated) }
    }

    fun updatePreferredLanguage(language: AudioLanguage) {
        val updated = _uiState.value.preferences.copy(preferredLanguage = language)
        prefsStore.saveUserPreferences(updated)
        _uiState.update { it.copy(preferences = updated) }
    }

    fun updateLaunchMode(mode: LaunchMode) {
        val updated = _uiState.value.preferences.copy(launchMode = mode)
        prefsStore.saveUserPreferences(updated)
        _uiState.update { it.copy(preferences = updated) }
    }

    fun updateTmdbApiKey(apiKey: String) {
        val updated = _uiState.value.preferences.copy(tmdbApiKey = apiKey.trim())
        prefsStore.saveUserPreferences(updated)
        moviesVerificationJob?.cancel()
        seriesVerificationJob?.cancel()
        kidsVerificationJob?.cancel()
        wsDiscoveryJob?.cancel()
        cachedWsDiscoverySections = emptyList()
        _uiState.update {
            it.copy(
                preferences = updated,
                moviesSections = emptyList(),
                seriesSections = emptyList(),
                kidsSections = emptyList()
            )
        }
        loadHomeCatalog()
    }

    fun updateSubtitleSizeMode(mode: Int) {
        val updated = _uiState.value.preferences.copy(subtitleSizeMode = mode.coerceIn(0, 2))
        prefsStore.saveUserPreferences(updated)
        _uiState.update { it.copy(preferences = updated) }
    }

    fun updateSubtitleStyleMode(mode: Int) {
        val updated = _uiState.value.preferences.copy(subtitleStyleMode = mode.coerceIn(0, 2))
        prefsStore.saveUserPreferences(updated)
        _uiState.update { it.copy(preferences = updated) }
    }

    /**
     * Checks `https://raw.githubusercontent.com/pagerek/mojetelka/main/version.json`
     * and if a newer versionCode is available, downloads `WebshareTV.apk` and triggers Android TV installer.
     */
    fun checkAndInstallGitUpdate() {
        if (_uiState.value.isUpdatingApp) return
        val ctx = getApplication<Application>().applicationContext
        val currentCode = AppUpdater.getCurrentVersionCode(ctx)
        val currentName = AppUpdater.getCurrentVersionName(ctx)

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUpdatingApp = true,
                    updateProgressPercent = 0,
                    updateStatusMessage = "Kontroluji novou verzi v Git repozitáři (${AppUpdater.GITHUB_REPO_DISPLAY})..."
                )
            }

            val remoteResult = appUpdater.fetchRemoteVersion()
            remoteResult.onSuccess { remote ->
                if (remote.versionCode <= currentCode) {
                    _uiState.update {
                        it.copy(
                            isUpdatingApp = false,
                            updateStatusMessage = "✓ Aplikace je aktuální (verze $currentName, build $currentCode)."
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        updateProgressPercent = 1,
                        updateStatusMessage = "Nalezena nová verze ${remote.versionName} (build ${remote.versionCode})! Stahuji APK z Gitu..."
                    )
                }

                val downloadResult = appUpdater.downloadUpdateApk(
                    context = ctx,
                    apkUrl = remote.apkUrl,
                    onProgressPercent = { pct ->
                        _uiState.update { state ->
                            state.copy(
                                updateProgressPercent = pct,
                                updateStatusMessage = "Stahuji aktualizaci ${remote.versionName} z Gitu... $pct %"
                            )
                        }
                    }
                )

                downloadResult.onSuccess { apkFile ->
                    val launched = runCatching {
                        appUpdater.triggerInstallApk(ctx, apkFile)
                    }.getOrElse { err ->
                        _uiState.update {
                            it.copy(
                                isUpdatingApp = false,
                                updateStatusMessage = "Chyba při spuštění instalátoru: ${err.message}"
                            )
                        }
                        return@launch
                    }

                    if (launched) {
                        _uiState.update {
                            it.copy(
                                isUpdatingApp = false,
                                updateProgressPercent = 100,
                                updateStatusMessage = "✓ Aktualizace ${remote.versionName} stažena – potvrď instalaci na obrazovce TV."
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isUpdatingApp = false,
                                updateStatusMessage = "Povol instalaci z neznámých zdrojů pro Webshare TV a klikni na ikonu aktualizace znovu."
                            )
                        }
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isUpdatingApp = false,
                            updateStatusMessage = "Chyba při stahování aktualizace: ${err.message}"
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUpdatingApp = false,
                        updateStatusMessage = "Nepodařilo se ověřit verzi na Gitu: ${err.message}"
                    )
                }
            }
        }
    }

    private fun computeNextEpisode(current: EpisodeInfo?): EpisodeInfo? {
        if (current == null) return null
        val details = _uiState.value.activeMediaDetails ?: return null
        val currentSeasonEps = details.episodesBySeason[current.seasonNumber].orEmpty()
        val nextInSeason = currentSeasonEps.firstOrNull { it.episodeNumber == current.episodeNumber + 1 }
        if (nextInSeason != null) return nextInSeason
        val nextSeasonEps = details.episodesBySeason[current.seasonNumber + 1].orEmpty()
        return nextSeasonEps.firstOrNull()
    }
}
