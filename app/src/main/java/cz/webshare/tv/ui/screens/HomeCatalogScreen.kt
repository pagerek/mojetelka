package cz.webshare.tv.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import cz.webshare.tv.model.CatalogItem
import cz.webshare.tv.model.CatalogSection
import cz.webshare.tv.model.CategoryFilter
import cz.webshare.tv.model.CategorySort
import cz.webshare.tv.model.MediaAvailability
import cz.webshare.tv.model.MediaType
import cz.webshare.tv.model.UserPreferences
import cz.webshare.tv.model.VideoQuality
import cz.webshare.tv.model.WatchProgressItem
import cz.webshare.tv.model.WebshareUserProfile
import cz.webshare.tv.ui.NavTab
import cz.webshare.tv.ui.components.HomeCatalogSkeleton
import cz.webshare.tv.ui.components.LocalFocusRestoreRegistry
import cz.webshare.tv.ui.components.TechBadgePill
import cz.webshare.tv.ui.components.TvButton
import cz.webshare.tv.ui.components.TvColors
import cz.webshare.tv.ui.components.TvContinueWatchingCard
import cz.webshare.tv.ui.components.TvNavTabItem
import cz.webshare.tv.ui.components.tvBringIntoViewContainer
import cz.webshare.tv.ui.components.tvBringIntoViewPadding
import cz.webshare.tv.ui.components.tvTrapHorizontalEdge
import cz.webshare.tv.ui.components.TvPosterCard
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TopNavigationBar(
    activeTab: NavTab,
    userProfile: WebshareUserProfile?,
    preferences: UserPreferences,
    onSelectTab: (NavTab) -> Unit,
    isScrolledDown: Boolean = false,
    settingsLeftFocusRequester: FocusRequester? = null,
    contentFocusRequester: FocusRequester? = null
) {
    val tabFocusRequesters = remember {
        NavTab.entries.associateWith { FocusRequester() }
    }
    var isNavBarFocused by remember { mutableStateOf(false) }
    var focusedTab by remember(activeTab) { mutableStateOf(activeTab) }

    val barAlpha by animateFloatAsState(
        targetValue = if (isScrolledDown && !isNavBarFocused) 0.58f else 1.0f,
        animationSpec = tween(durationMillis = 240),
        label = "nav_bar_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .graphicsLayer { alpha = barAlpha }
            .padding(horizontal = 32.dp)
    ) {
        // Minimalist Brand Icon on the left: Black fill, Red border, Red W
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(32.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF0A0A0A))
                .border(1.8.dp, TvColors.NetflixRed, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "W",
                color = TvColors.NetflixRed,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1
            )
        }

        // Centered Floating Glassmorphic Pill Navigation Menu
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .clip(RoundedCornerShape(50))
                .background(Color(0xA814161F))
                .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .onFocusChanged { isNavBarFocused = it.hasFocus }
                .onPreviewKeyEvent { event ->
                    if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                        event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                    ) {
                        val targetTab = focusedTab
                        if (targetTab != activeTab) {
                            onSelectTab(targetTab)
                        }
                        when {
                            targetTab == NavTab.SETTINGS && settingsLeftFocusRequester != null -> {
                                runCatching { settingsLeftFocusRequester.requestFocus(); true }.getOrDefault(false)
                            }
                            targetTab != NavTab.SETTINGS && contentFocusRequester != null -> {
                                runCatching { contentFocusRequester.requestFocus(); true }.getOrDefault(false)
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NavTab.entries.forEach { tab ->
                val requester = tabFocusRequesters[tab]
                val tabModifier = (if (requester != null) {
                    Modifier.focusRequester(requester)
                } else {
                    Modifier
                }).tvTrapHorizontalEdge(
                    isFirst = tab == NavTab.entries.first(),
                    isLast = tab == NavTab.entries.last()
                ).onFocusChanged {
                    if (it.isFocused) focusedTab = tab
                }.focusProperties {
                    canFocus = isNavBarFocused || tab == activeTab
                }
                val tabIcon = when (tab) {
                    NavTab.HOME -> Icons.Rounded.Home
                    NavTab.SEARCH -> Icons.Rounded.Search
                    NavTab.SETTINGS -> Icons.Rounded.Settings
                    else -> null
                }
                TvNavTabItem(
                    text = tab.labelCz,
                    icon = tabIcon,
                    isSelected = activeTab == tab,
                    onClick = { onSelectTab(tab) },
                    modifier = tabModifier
                )
            }
        }

        // Ultra-minimalist status text on the right (no heavy pill boxes or borders)
        val clockFormat = remember { SimpleDateFormat("EEE d. M. · HH:mm", Locale("cs", "CZ")) }
        var currentDateTime by remember { mutableStateOf(clockFormat.format(Date())) }
        LaunchedEffect(Unit) {
            while (true) {
                currentDateTime = clockFormat.format(Date())
                delay(15_000L)
            }
        }

        Column(
            modifier = Modifier.align(Alignment.CenterEnd),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${preferences.preferredQuality.badge} · ${preferences.preferredLanguage.badge}",
                    color = TvColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                if (userProfile != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (userProfile.isVip) TvColors.VipGreen else TvColors.AccentGold)
                        )
                        Text(
                            text = if (userProfile.isVip) "${userProfile.vipDaysLeft}d" else userProfile.username,
                            color = TvColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                text = currentDateTime,
                color = TvColors.TextMuted.copy(alpha = 0.78f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

@Composable
fun HomeCatalogScreen(
    sections: List<CatalogSection>,
    watchHistory: List<WatchProgressItem>,
    filterType: MediaType?,
    isLoading: Boolean,
    availabilityMap: Map<String, MediaAvailability> = emptyMap(),
    focusedHeroItem: CatalogItem? = null,
    listState: LazyListState = rememberLazyListState(),
    showCategoryTiles: Boolean = false,
    contentFocusRequester: FocusRequester? = null,
    onOpenCategory: (CatalogSection) -> Unit = {},
    onFocusItem: (CatalogItem) -> Unit,
    onOpenDetail: (CatalogItem) -> Unit,
    onResumeHistory: (WatchProgressItem) -> Unit,
    onRestartHistoryFromBeginning: (WatchProgressItem) -> Unit = {},
    onMarkHistoryWatched: (WatchProgressItem) -> Unit = {},
    onRemoveHistoryItem: (WatchProgressItem) -> Unit = {},
    onOpenHistoryDetail: (WatchProgressItem) -> Unit = {}
) {
    val filteredSections = remember(sections, filterType) {
        if (filterType == null) {
            sections
        } else {
            sections.mapNotNull { sec ->
                val matching = sec.items.filter { it.type == filterType }
                if (matching.isNotEmpty()) sec.copy(items = matching) else null
            }
        }
    }

    val historyFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val firstSectionItemFocusRequester = remember { FocusRequester() }
    var isHistoryRowFocused by remember { mutableStateOf(false) }
    var focusedRowId by remember { mutableStateOf<String?>(null) }
    var pendingHistoryFocusKey by remember { mutableStateOf<String?>(null) }
    var pendingHistoryFallback by remember { mutableStateOf(false) }
    var pendingFocusNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(pendingFocusNonce) {
        if (pendingFocusNonce == 0) return@LaunchedEffect
        val targetKey = pendingHistoryFocusKey
        val useFallback = pendingHistoryFallback
        // Wait for the Popup window to finish dismissing and LazyRow to recompose
        delay(60L)
        if (targetKey != null) {
            runCatching { historyFocusRequesters[targetKey]?.requestFocus() }
            delay(100L)
            if (!isHistoryRowFocused) {
                runCatching { historyFocusRequesters[targetKey]?.requestFocus() }
            }
        } else if (useFallback) {
            val moved = runCatching { firstSectionItemFocusRequester.requestFocus(); true }.getOrDefault(false)
            if (!moved && contentFocusRequester != null) {
                runCatching { contentFocusRequester.requestFocus() }
            }
        }
        pendingHistoryFocusKey = null
        pendingHistoryFallback = false
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        if (isLoading && filteredSections.isEmpty()) {
            HomeCatalogSkeleton()
        } else {
            val heroItem = remember(focusedHeroItem, filteredSections) {
                val matchingFilter = focusedHeroItem?.takeIf { filterType == null || it.type == filterType }
                matchingFilter ?: filteredSections.firstOrNull()?.items?.firstOrNull()
            }
            Column(modifier = Modifier.fillMaxSize()) {
                if (heroItem != null) {
                    HomeHeroBillboard(item = heroItem, availabilityMap = availabilityMap)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 42.dp)
                ) {
                    val hasTiles = showCategoryTiles && filteredSections.isNotEmpty()
                    val relevantHistory = if (filterType == null) {
                        watchHistory
                    } else {
                        watchHistory.filter { it.mediaType == filterType }
                    }

                    // 1. Continue Watching ("Pokračovat ve sledování")
                    if (relevantHistory.isNotEmpty()) {
                        item(key = "continue_watching") {
                            val isRowActive = focusedRowId == null || focusedRowId == "continue_watching"
                            val rowAlpha by animateFloatAsState(
                                targetValue = if (isRowActive) 1.0f else 0.72f,
                                animationSpec = tween(200),
                                label = "cw_row_alpha"
                            )
                            val headerColor by animateColorAsState(
                                targetValue = if (focusedRowId == "continue_watching") Color.White else Color(0x99E5E5E5),
                                animationSpec = tween(200),
                                label = "cw_header_color"
                            )
                            Column(
                                modifier = Modifier
                                    .graphicsLayer { alpha = rowAlpha }
                                    .tvBringIntoViewContainer(topPadding = 12.dp, bottomPadding = 24.dp)
                                    .padding(top = 2.dp, bottom = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 32.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Pokračovat ve sledování",
                                        color = headerColor,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "•  Podrž OK pro možnosti",
                                        color = TvColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                LazyRow(
                                    modifier = Modifier
                                        .onFocusChanged {
                                            isHistoryRowFocused = it.hasFocus
                                            if (it.hasFocus) focusedRowId = "continue_watching"
                                        },
                                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(
                                        relevantHistory,
                                        key = { _, it -> "${it.mediaId}_${it.seasonNumber}_${it.episodeNumber}" }
                                    ) { hIdx, hItem ->
                                        val itemKey = "${hItem.mediaId}_${hItem.seasonNumber}_${hItem.episodeNumber}"
                                        val itemFocusRequester = remember(itemKey) { FocusRequester() }
                                        DisposableEffect(itemKey) {
                                            historyFocusRequesters[itemKey] = itemFocusRequester
                                            onDispose {
                                                if (historyFocusRequesters[itemKey] === itemFocusRequester) {
                                                    historyFocusRequesters.remove(itemKey)
                                                }
                                            }
                                        }
                                        val scheduleFocusAfterRemoval: () -> Unit = {
                                            val remaining = relevantHistory.filterIndexed { idx, _ -> idx != hIdx }
                                            if (remaining.isNotEmpty()) {
                                                val nextItem = remaining[hIdx.coerceAtMost(remaining.lastIndex)]
                                                pendingHistoryFocusKey = "${nextItem.mediaId}_${nextItem.seasonNumber}_${nextItem.episodeNumber}"
                                                pendingHistoryFallback = false
                                            } else {
                                                pendingHistoryFocusKey = null
                                                pendingHistoryFallback = true
                                            }
                                            pendingFocusNonce++
                                        }
                                        val cwMod = (if (hIdx == 0 && contentFocusRequester != null) {
                                            Modifier.focusRequester(contentFocusRequester)
                                        } else {
                                            Modifier
                                        }).tvTrapHorizontalEdge(
                                            isFirst = hIdx == 0,
                                            isLast = hIdx == relevantHistory.lastIndex
                                        )
                                        TvContinueWatchingCard(
                                            item = hItem,
                                            modifier = cwMod,
                                            cardFocusRequester = itemFocusRequester,
                                            onClick = { onResumeHistory(hItem) },
                                            onPlayFromBeginning = { onRestartHistoryFromBeginning(hItem) },
                                            onMarkAsWatched = {
                                                scheduleFocusAfterRemoval()
                                                onMarkHistoryWatched(hItem)
                                            },
                                            onRemoveFromRow = {
                                                scheduleFocusAfterRemoval()
                                                onRemoveHistoryItem(hItem)
                                            },
                                            onOpenDetail = { onOpenHistoryDetail(hItem) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Netflix-style Glassmorphic Category Tiles (placed BELOW Continue Watching)
                    if (hasTiles) {
                        item(key = "category_tiles_row") {
                            val isRowActive = focusedRowId == null || focusedRowId == "category_tiles_row"
                            val rowAlpha by animateFloatAsState(
                                targetValue = if (isRowActive) 1.0f else 0.72f,
                                animationSpec = tween(200),
                                label = "tiles_row_alpha"
                            )
                            Box(
                                modifier = Modifier
                                    .graphicsLayer { alpha = rowAlpha }
                                    .onFocusChanged { if (it.hasFocus) focusedRowId = "category_tiles_row" }
                            ) {
                                CategoryTilesRow(
                                    sections = filteredSections,
                                    firstTileFocusRequester = if (relevantHistory.isEmpty()) contentFocusRequester else null,
                                    onSelectCategory = onOpenCategory
                                )
                            }
                        }
                    }

                    // 3. Horizontal Movie & Series Poster Rows
                    itemsIndexed(filteredSections, key = { _, sec -> sec.id }) { secIdx, section ->
                        val isRowActive = focusedRowId == null || focusedRowId == section.id
                        val rowAlpha by animateFloatAsState(
                            targetValue = if (isRowActive) 1.0f else 0.72f,
                            animationSpec = tween(200),
                            label = "sec_row_alpha_${section.id}"
                        )
                        val headerColor by animateColorAsState(
                            targetValue = if (focusedRowId == section.id) Color.White else Color(0x99E5E5E5),
                            animationSpec = tween(200),
                            label = "sec_header_color_${section.id}"
                        )
                        Column(
                            modifier = Modifier
                                .graphicsLayer { alpha = rowAlpha }
                                .onFocusChanged { if (it.hasFocus) focusedRowId = section.id }
                                .tvBringIntoViewContainer(topPadding = 12.dp, bottomPadding = 24.dp)
                                .padding(top = 6.dp, bottom = 4.dp)
                        ) {
                            Text(
                                text = section.title,
                                color = headerColor,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                val isRankedChart = section.id == "trending_movies" ||
                                    section.id == "top_movies" ||
                                    section.id == "trending_series" ||
                                    section.id == "top_series"
                                itemsIndexed(section.items, key = { _, item -> item.id }) { itemIdx, item ->
                                    val topRank = if (isRankedChart && itemIdx < 10) itemIdx + 1 else null
                                    var cardMod: Modifier = Modifier.tvTrapHorizontalEdge(
                                        isFirst = itemIdx == 0,
                                        isLast = itemIdx == section.items.lastIndex
                                    )
                                    if (secIdx == 0 && itemIdx == 0) {
                                        cardMod = cardMod.focusRequester(firstSectionItemFocusRequester)
                                        if (!hasTiles && relevantHistory.isEmpty() && contentFocusRequester != null) {
                                            cardMod = cardMod.focusRequester(contentFocusRequester)
                                        }
                                    }
                                    TvPosterCard(
                                        item = item,
                                        availability = availabilityMap[item.id],
                                        modifier = cardMod,
                                        rankNumber = topRank,
                                        enableExpandedPreview = (topRank == null),
                                        onFocused = onFocusItem,
                                        onClick = onOpenDetail
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeroBillboard(
    item: CatalogItem,
    availabilityMap: Map<String, MediaAvailability> = emptyMap()
) {
    Crossfade(
        targetState = item,
        animationSpec = tween(durationMillis = 320),
        label = "home_hero_crossfade",
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
    ) { hero ->
        val heroAvailability = availabilityMap[hero.id]
        Box(modifier = Modifier.fillMaxSize()) {
            val bgUrl = hero.backdropUrl ?: hero.posterUrl
            if (!bgUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = bgUrl,
                    contentDescription = hero.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Directional dark vignette so left metadata is crisp while right artwork breathes
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color(0xFA090A0F),
                            0.42f to Color(0xCC090A0F),
                            0.78f to Color(0x44090A0F),
                            1.0f to Color(0x22090A0F)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0x66090A0F),
                            0.45f to Color.Transparent,
                            1.0f to TvColors.Background
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 32.dp, vertical = 14.dp)
                    .width(560.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = hero.title,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val metaParts = buildList {
                    hero.year?.let { add(it.toString()) }
                    hero.displayRating?.let { add("★ $it") }
                    if (hero.genres.isNotEmpty()) add(hero.genres.take(3).joinToString(" · "))
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString("  ·  "),
                        color = Color(0xFFD4D8E0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val heroBadges = heroAvailability?.heroBadges.orEmpty()
                if (heroBadges.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        heroBadges.forEach { badge ->
                            val isGold = badge == "4K UHD" || badge == "Dolby Vision" || badge == "HDR"
                            val isGreen = badge == "CZ DAB"
                            TechBadgePill(
                                text = badge,
                                backgroundColor = when {
                                    isGold -> Color(0x33F5C518)
                                    isGreen -> Color(0x2E46D369)
                                    else -> Color(0xCC1F1F1F)
                                },
                                textColor = when {
                                    isGold -> TvColors.AccentGold
                                    isGreen -> TvColors.VipGreen
                                    else -> Color(0xFFE5E5E5)
                                },
                                borderColor = when {
                                    isGold -> Color(0x66F5C518)
                                    isGreen -> Color(0x5546D369)
                                    else -> Color(0x33FFFFFF)
                                }
                            )
                        }
                    }
                }

                val cleanOverview = hero.overview.takeIf {
                    it.isNotBlank() && !it.contains("dostupné ke streamování přes Webshare", ignoreCase = true)
                }
                if (!cleanOverview.isNullOrBlank()) {
                    Text(
                        text = cleanOverview,
                        color = TvColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun MyListScreen(
    myList: List<CatalogItem>,
    watchHistory: List<WatchProgressItem>,
    availabilityMap: Map<String, MediaAvailability> = emptyMap(),
    listState: LazyListState = rememberLazyListState(),
    contentFocusRequester: FocusRequester? = null,
    onFocusItem: (CatalogItem) -> Unit,
    onOpenDetail: (CatalogItem) -> Unit,
    onResumeHistory: (WatchProgressItem) -> Unit,
    onRestartHistoryFromBeginning: (WatchProgressItem) -> Unit = {},
    onMarkHistoryWatched: (WatchProgressItem) -> Unit = {},
    onRemoveHistoryItem: (WatchProgressItem) -> Unit = {},
    onOpenHistoryDetail: (WatchProgressItem) -> Unit = {}
) {
    val historyFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val firstMyListFocusRequester = remember { FocusRequester() }
    var isHistoryRowFocused by remember { mutableStateOf(false) }
    var pendingHistoryFocusKey by remember { mutableStateOf<String?>(null) }
    var pendingHistoryFallback by remember { mutableStateOf(false) }
    var pendingFocusNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(pendingFocusNonce) {
        if (pendingFocusNonce == 0) return@LaunchedEffect
        val targetKey = pendingHistoryFocusKey
        val useFallback = pendingHistoryFallback
        delay(60L)
        if (targetKey != null) {
            runCatching { historyFocusRequesters[targetKey]?.requestFocus() }
            delay(100L)
            if (!isHistoryRowFocused) {
                runCatching { historyFocusRequesters[targetKey]?.requestFocus() }
            }
        } else if (useFallback && myList.isNotEmpty()) {
            runCatching { firstMyListFocusRequester.requestFocus() }
        }
        pendingHistoryFocusKey = null
        pendingHistoryFallback = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 36.dp)
        ) {
            if (watchHistory.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.tvBringIntoViewContainer(
                            topPadding = 12.dp,
                            bottomPadding = 24.dp
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp)
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rozkoukané filmy a epizody",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Podrž OK na kartě pro další možnosti",
                                color = TvColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        LazyRow(
                            modifier = Modifier
                                .onFocusChanged { isHistoryRowFocused = it.hasFocus },
                            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(
                                watchHistory,
                                key = { _, it -> "${it.mediaId}_${it.seasonNumber}_${it.episodeNumber}" }
                            ) { hIdx, hItem ->
                                val itemKey = "${hItem.mediaId}_${hItem.seasonNumber}_${hItem.episodeNumber}"
                                val itemFocusRequester = remember(itemKey) { FocusRequester() }
                                DisposableEffect(itemKey) {
                                    historyFocusRequesters[itemKey] = itemFocusRequester
                                    onDispose {
                                        if (historyFocusRequesters[itemKey] === itemFocusRequester) {
                                            historyFocusRequesters.remove(itemKey)
                                        }
                                    }
                                }
                                val scheduleFocusAfterRemoval: () -> Unit = {
                                    val remaining = watchHistory.filterIndexed { idx, _ -> idx != hIdx }
                                    if (remaining.isNotEmpty()) {
                                        val nextItem = remaining[hIdx.coerceAtMost(remaining.lastIndex)]
                                        pendingHistoryFocusKey = "${nextItem.mediaId}_${nextItem.seasonNumber}_${nextItem.episodeNumber}"
                                        pendingHistoryFallback = false
                                    } else {
                                        pendingHistoryFocusKey = null
                                        pendingHistoryFallback = true
                                    }
                                    pendingFocusNonce++
                                }
                                val cwMod = (if (hIdx == 0 && contentFocusRequester != null) {
                                    Modifier.focusRequester(contentFocusRequester)
                                } else {
                                    Modifier
                                }).tvTrapHorizontalEdge(
                                    isFirst = hIdx == 0,
                                    isLast = hIdx == watchHistory.lastIndex
                                )
                                TvContinueWatchingCard(
                                    item = hItem,
                                    modifier = cwMod,
                                    cardFocusRequester = itemFocusRequester,
                                    onClick = { onResumeHistory(hItem) },
                                    onPlayFromBeginning = { onRestartHistoryFromBeginning(hItem) },
                                    onMarkAsWatched = {
                                        scheduleFocusAfterRemoval()
                                        onMarkHistoryWatched(hItem)
                                    },
                                    onRemoveFromRow = {
                                        scheduleFocusAfterRemoval()
                                        onRemoveHistoryItem(hItem)
                                    },
                                    onOpenDetail = { onOpenHistoryDetail(hItem) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier.tvBringIntoViewContainer(
                        topPadding = 12.dp,
                        bottomPadding = 28.dp
                    )
                ) {
                    Text(
                        text = "Můj seznam (${myList.size})",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = 32.dp)
                            .padding(bottom = 8.dp)
                    )

                    if (myList.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tvůj seznam je zatím prázdný. U libovolného filmu nebo seriálu klikni na '+ Můj seznam'.",
                                color = TvColors.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 6.dp)
                        ) {
                            itemsIndexed(myList, key = { _, it -> it.id }) { idx, item ->
                                var cardMod: Modifier = Modifier.tvTrapHorizontalEdge(
                                    isFirst = idx == 0,
                                    isLast = idx == myList.lastIndex
                                )
                                if (idx == 0) {
                                    cardMod = cardMod.focusRequester(firstMyListFocusRequester)
                                    if (watchHistory.isEmpty() && contentFocusRequester != null) {
                                        cardMod = cardMod.focusRequester(contentFocusRequester)
                                    }
                                }
                                TvPosterCard(
                                    item = item,
                                    availability = availabilityMap[item.id],
                                    modifier = cardMod,
                                    enableExpandedPreview = true,
                                    onFocused = onFocusItem,
                                    onClick = onOpenDetail
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTilesRow(
    sections: List<CatalogSection>,
    firstTileFocusRequester: FocusRequester? = null,
    onSelectCategory: (CatalogSection) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .tvBringIntoViewContainer(topPadding = 12.dp, bottomPadding = 20.dp)
            .padding(top = 4.dp, bottom = 10.dp),
        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(sections, key = { _, it -> "tile_${it.id}" }) { idx, section ->
            CategoryTileCard(
                label = categoryTileShortLabel(section),
                modifier = (if (idx == 0 && firstTileFocusRequester != null) {
                    Modifier.focusRequester(firstTileFocusRequester)
                } else {
                    Modifier
                }).tvTrapHorizontalEdge(
                    isFirst = idx == 0,
                    isLast = idx == sections.lastIndex
                ),
                onClick = { onSelectCategory(section) }
            )
        }
    }
}

@Composable
private fun CategoryTileCard(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val focusRegistry = LocalFocusRestoreRegistry.current
    val tileFocusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(durationMillis = 140),
        label = "cat_tile_scale"
    )

    val shape = RoundedCornerShape(12.dp)
    val bgBrush = if (isFocused) {
        Brush.verticalGradient(
            colors = listOf(Color(0x52FFFFFF), Color(0x28FFFFFF))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0x34FFFFFF), Color(0x16FFFFFF))
        )
    }

    Box(
        modifier = modifier
            .width(154.dp)
            .height(70.dp)
            .tvBringIntoViewPadding(horizontalPadding = 32.dp, topPadding = 0.dp, bottomPadding = 0.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgBrush)
            .border(
                width = if (isFocused) 2.5.dp else 1.dp,
                color = if (isFocused) Color.White else Color(0x2EFFFFFF),
                shape = shape
            )
            .focusRequester(tileFocusRequester)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) {
                    focusRegistry?.lastFocusedRequester = tileFocusRequester
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 16.sp,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun categoryTileShortLabel(section: CatalogSection): String = when (section.id) {
    "christmas_movies" -> "VÁNOČNÍ"
    "ws_recent_cz" -> "WEBSHARE CZ"
    "ws_4k_cz" -> "4K CZ HITY"
    "ws_top_rated" -> "TOP WEBSHARE"
    "streaming_cz_hits" -> "STREAMING HITY"
    "netflix_cz", "netflix_series_cz" -> "NETFLIX"
    "max_disney_cz", "max_disney_series_cz" -> "MAX & DISNEY+"
    "vod_releases" -> "HD & 4K NOVINKY"
    "cz_sk_hits" -> "ČESKÉ HITY"
    "trending_movies" -> "TRENDY"
    "top_movies" -> "TOP FILMY"
    "trending_series" -> "TRENDY SERIÁLY"
    "top_series" -> "TOP SERIÁLY"
    "drama_movies", "drama_series" -> "DRAMA"
    "thriller_movies" -> "THRILLERY"
    "crime_movies", "crime_series" -> "KRIMI"
    "fantasy_adventure_movies" -> "FANTASY"
    "horror_movies" -> "HORORY"
    "scifi_fantasy_series" -> "SCI-FI & FANTASY"
    "action_series" -> "AKČNÍ"
    "documentary_movies", "doc_series" -> "DOKUMENTY"
    "scifi_action" -> "AKČNÍ & SCI-FI"
    "comedy_movies", "comedy_series" -> "KOMEDIE"
    "recent_movies" -> "NOVINKY"
    "cz_sk_series" -> "ČESKÉ SERIÁLY"
    "kids_animated_movies" -> "ANIMOVANÉ"
    "kids_series" -> "SERIÁLY"
    "kids_adventure", "kids_family_movies" -> "DOBRODRUŽSTVÍ"
    "kids_curated_cz" -> "ČESKÉ POHÁDKY"
    else -> section.title.uppercase()
}

@Composable
fun CategoryGridScreen(
    section: CatalogSection,
    isExpanding: Boolean,
    isLoadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    selectedFilter: CategoryFilter = CategoryFilter.ALL,
    selectedSort: CategorySort = CategorySort.DEFAULT,
    availabilityMap: Map<String, MediaAvailability> = emptyMap(),
    firstGridFocusRequester: FocusRequester = remember { FocusRequester() },
    onBack: () -> Unit,
    onSelectFilter: (CategoryFilter) -> Unit = {},
    onSelectSort: (CategorySort) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onFocusItem: (CatalogItem) -> Unit,
    onOpenDetail: (CatalogItem) -> Unit
) {
    val gridState = rememberLazyGridState()
    val displayedItems = remember(section.items, availabilityMap, selectedFilter, selectedSort) {
        val availableOnly = section.items.filter { item ->
            availabilityMap[item.id]?.available != false
        }
        val filtered = when (selectedFilter) {
            CategoryFilter.ALL -> availableOnly
            CategoryFilter.UHD_4K -> availableOnly.filter { item ->
                availabilityMap[item.id]?.bestQuality == VideoQuality.UHD_4K
            }
            CategoryFilter.CZ_DUB -> availableOnly.filter { item ->
                availabilityMap[item.id]?.hasCzDub == true
            }
        }
        when (selectedSort) {
            CategorySort.DEFAULT -> filtered
            CategorySort.RATING -> filtered.sortedByDescending { it.rating ?: 0.0 }
            CategorySort.NEWEST -> filtered.sortedByDescending { it.year ?: 0 }
        }
    }

    LaunchedEffect(section.id) {
        delay(50L)
        if (displayedItems.isNotEmpty()) {
            runCatching { firstGridFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(gridState, displayedItems.size, canLoadMore, isLoadingMore) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastVisible ->
                if (lastVisible != null &&
                    lastVisible >= (displayedItems.size - 10).coerceAtLeast(0) &&
                    canLoadMore &&
                    !isLoadingMore
                ) {
                    onLoadMore()
                }
            }
    }

    LaunchedEffect(selectedFilter, displayedItems.size, canLoadMore, isLoadingMore, isExpanding) {
        if (selectedFilter != CategoryFilter.ALL &&
            displayedItems.size < 10 &&
            canLoadMore &&
            !isLoadingMore &&
            !isExpanding
        ) {
            onLoadMore()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TvButton(
                text = "Zpět",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack,
                paddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            )
            Text(
                text = section.title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "(${displayedItems.size})",
                color = TvColors.TextMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            if (isExpanding || isLoadingMore) {
                CircularProgressIndicator(
                    color = TvColors.NetflixRed,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Compact Filter & Sort Pill Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CategoryFilter.entries.forEach { filter ->
                TvButton(
                    text = filter.labelCz,
                    isSelected = selectedFilter == filter,
                    paddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    onClick = { onSelectFilter(filter) }
                )
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(20.dp)
                    .background(Color(0x33FFFFFF))
            )
            CategorySort.entries.forEach { sort ->
                TvButton(
                    text = sort.labelCz,
                    isSelected = selectedSort == sort,
                    paddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    onClick = { onSelectSort(sort) }
                )
            }
        }

        if (displayedItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isExpanding || isLoadingMore) {
                        CircularProgressIndicator(
                            color = TvColors.NetflixRed,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Hledám tituly odpovídající filtru...",
                            color = TvColors.TextSecondary,
                            fontSize = 14.sp
                        )
                    } else {
                        Text(
                            text = "Pro zvolený filtr '${selectedFilter.labelCz}' zatím nejsou v této kategorii žádné ověřené tituly.",
                            color = TvColors.TextSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(5),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(displayedItems.size, key = { idx -> displayedItems[idx].id }) { idx ->
                    val item = displayedItems[idx]
                    TvPosterCard(
                        item = item,
                        availability = availabilityMap[item.id],
                        onFocused = onFocusItem,
                        onClick = onOpenDetail,
                        bringIntoViewTop = 14.dp,
                        bringIntoViewBottom = 18.dp,
                        bringIntoViewHorizontal = 0.dp,
                        modifier = if (idx == 0) Modifier.focusRequester(firstGridFocusRequester) else Modifier
                    )
                }

                if (isLoadingMore) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "category_loading_more") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = TvColors.NetflixRed,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Načítám další tituly...",
                                color = TvColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
