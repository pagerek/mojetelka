package cz.webshare.tv.ui.components

import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import cz.webshare.tv.model.CatalogItem
import cz.webshare.tv.model.MediaAvailability
import cz.webshare.tv.model.MediaType
import cz.webshare.tv.model.VideoQuality
import cz.webshare.tv.model.WatchProgressItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

class FocusRestoreRegistry {
    var lastFocusedRequester: FocusRequester? = null
}

val LocalFocusRestoreRegistry = staticCompositionLocalOf<FocusRestoreRegistry?> { null }

object TvColors {
    val Background = Color(0xFF0A0A0A)
    val SurfaceDark = Color(0xFF141414)
    val SurfaceCard = Color(0xFF14161D)
    val SurfaceElevated = Color(0xFF1F1F1F)
    val BorderSubtle = Color(0x1EFFFFFF)
    val NetflixRed = Color(0xFFE50914)
    val NetflixRedDark = Color(0xFFB81D24)
    val AccentGold = Color(0xFFF5C518)
    val VipGreen = Color(0xFF46D369)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB3B3B3)
    val TextMuted = Color(0xFF737373)
    val FocusBorder = Color(0xFFFFFFFF)
}

/**
 * Remote D-Pad + Click friendly TV button in sleek modern Netflix TV style.
 * Uses a single `.clickable()` modifier (which includes Compose's native focusable target
 * and D-Pad Center / Enter activation) so focus never gets trapped in nested focus nodes.
 */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = false,
    isSelected: Boolean = false,
    subtitle: String? = null,
    paddingValues: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(110),
        label = "btn_scale"
    )

    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isPrimary -> TvColors.NetflixRed
            isSelected -> Color(0x55FFFFFF)
            else -> Color(0x2EFFFFFF)
        },
        animationSpec = tween(110),
        label = "btn_bg"
    )

    val contentColor = when {
        isFocused -> Color(0xFF0A0A0A)
        isPrimary -> Color.White
        isSelected -> Color.White
        else -> Color(0xFFE5E5E5)
    }

    val borderColor = when {
        isFocused -> Color.White
        isSelected -> TvColors.NetflixRed
        else -> Color.Transparent
    }

    val borderWidth = if (isFocused) 2.dp else if (isSelected) 1.5.dp else 0.dp

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(borderWidth, borderColor, RoundedCornerShape(6.dp))
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(paddingValues),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
            }
            Column {
                Text(
                    text = text,
                    color = contentColor,
                    fontSize = 13.sp,
                    fontWeight = if (isFocused || isPrimary || isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrEmpty()) {
                    Text(
                        text = subtitle,
                        color = contentColor.copy(alpha = 0.75f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Symmetrical capsule top navigation tab item aligned with the outer glassmorphic pill bar.
 */
@Composable
fun TvNavTabItem(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "nav_scale"
    )

    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isSelected -> Color(0x2EFFFFFF)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 180),
        label = "nav_bg"
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isSelected -> Color(0x40FFFFFF)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 180),
        label = "nav_border"
    )

    val contentColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color(0xFF0A0A0A)
            isSelected -> Color.White
            else -> Color(0xB3E5E5E5)
        },
        animationSpec = tween(durationMillis = 180),
        label = "nav_content"
    )

    Box(
        modifier = modifier
            .height(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = if (icon != null) 14.dp else 16.dp),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Text(
                text = text,
                color = contentColor,
                fontSize = 13.sp,
                fontWeight = if (isFocused || isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Clean Netflix-style vertical poster card for Android TV D-Pad navigation.
 * Uncluttered poster artwork when unfocused; reveals crisp white focus frame and title when focused.
 */
@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvPosterCard(
    item: CatalogItem,
    onFocused: (CatalogItem) -> Unit,
    onClick: (CatalogItem) -> Unit,
    modifier: Modifier = Modifier,
    availability: MediaAvailability? = null,
    width: Dp = 136.dp,
    height: Dp = 200.dp,
    rankNumber: Int? = null,
    enableExpandedPreview: Boolean = false,
    bringIntoViewTop: Dp = 0.dp,
    bringIntoViewBottom: Dp = 0.dp,
    bringIntoViewHorizontal: Dp = 32.dp
) {
    val context = LocalContext.current
    val focusRegistry = LocalFocusRestoreRegistry.current
    val cardFocusRequester = remember { FocusRequester() }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var isFocused by remember { mutableStateOf(false) }
    var isExpanded by remember { mutableStateOf(false) }
    var imageFailed by remember(item.posterUrl) { mutableStateOf(false) }
    var backdropFailed by remember(item.backdropUrl) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    LaunchedEffect(isFocused, enableExpandedPreview, rankNumber) {
        if (isFocused && enableExpandedPreview && rankNumber == null) {
            delay(340L)
            isExpanded = true
        } else {
            isExpanded = false
        }
    }

    LaunchedEffect(isExpanded) {
        if (isExpanded) {
            delay(380L)
            runCatching { bringIntoViewRequester.bringIntoView() }
        }
    }

    val smoothEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "card_scale"
    )

    val animatedWidth by animateDpAsState(
        targetValue = if (isExpanded) 276.dp else width,
        animationSpec = tween(durationMillis = 360, easing = smoothEase),
        label = "card_width"
    )

    val expandProgress by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "card_expand_progress"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "card_border"
    )

    val shadowElevation by animateDpAsState(
        targetValue = if (isFocused) 12.dp else 0.dp,
        animationSpec = tween(durationMillis = 220),
        label = "card_shadow"
    )

    val imageRequest = remember(item.posterUrl) {
        item.posterUrl?.takeIf { it.isNotEmpty() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(272, 400)
                .crossfade(false)
                .build()
        }
    }

    val backdropRequest = remember(item.backdropUrl, item.posterUrl) {
        val url = item.backdropUrl?.takeIf { it.isNotEmpty() } ?: item.posterUrl?.takeIf { it.isNotEmpty() }
        url?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(552, 400)
                .crossfade(false)
                .build()
        }
    }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (isFocused || imageRequest == null || imageFailed) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "card_overlay_alpha"
    )

    val cardShape = RoundedCornerShape(10.dp)
    val cardBox: @Composable (Modifier) -> Unit = { cardMod ->
        Box(
            modifier = cardMod
                .width(animatedWidth)
                .height(height)
                .tvBringIntoViewPadding(
                    horizontalPadding = bringIntoViewHorizontal,
                    topPadding = bringIntoViewTop,
                    bottomPadding = bringIntoViewBottom
                )
                .bringIntoViewRequester(bringIntoViewRequester)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = shadowElevation,
                    shape = cardShape,
                    ambientColor = Color.White,
                    spotColor = Color.White
                )
                .clip(cardShape)
                .background(TvColors.SurfaceDark)
                .border(
                    width = if (isFocused) 2.5.dp else 0.dp,
                    color = borderColor,
                    shape = cardShape
                )
                .focusRequester(cardFocusRequester)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) {
                        focusRegistry?.lastFocusedRequester = cardFocusRequester
                        onFocused(item)
                    }
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onClick(item) }
                )
        ) {
            // Subtle dark fallback canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF24161A), Color(0xFF141414))
                        )
                    )
            )

            // Base layer: always keep poster mounted to avoid flicker/remounting on expand or collapse
            if (imageRequest != null && !imageFailed) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Layered backdrop smoothly fading in/out over the poster
            if ((isFocused || expandProgress > 0.01f) && backdropRequest != null && !backdropFailed) {
                AsyncImage(
                    model = backdropRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onError = { backdropFailed = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = expandProgress }
                )
            }

            // Minimal series badge (ranked Top 10 numbers are rendered cleanly beside the poster)
            if (rankNumber == null && item.type == MediaType.SERIES) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xCC0A0A0A))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "SERIÁL",
                        color = Color(0xFFE5E5E5),
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1
                    )
                }
            }

            // Compact Webshare quality/language badge from SQLite availability cache
            val badgeText = availability?.shortBadge
            if (!badgeText.isNullOrEmpty()) {
                val badgeTextColor = when {
                    availability.bestQuality == VideoQuality.UHD_4K -> TvColors.AccentGold
                    availability.hasCzDub -> TvColors.VipGreen
                    else -> Color(0xFFE5E5E5)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xD90A0A0A))
                        .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(3.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = badgeTextColor,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Show title overlay smoothly fading in/out on focus (or when poster is missing)
            val detailsAlpha = ((expandProgress - 0.15f) / 0.85f).coerceIn(0f, 1f)
            if (overlayAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { alpha = overlayAlpha }
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xCC0A0A0A),
                                    Color(0xF50A0A0A)
                                )
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = if (expandProgress > 0.5f) 13.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = if (expandProgress > 0.5f) 1 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.year != null) {
                                Text(
                                    text = item.year.toString(),
                                    color = TvColors.TextSecondary,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                            }
                            item.displayRating?.let { rating ->
                                Text(
                                    text = "★ $rating",
                                    color = TvColors.AccentGold,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            if (expandProgress > 0.05f && item.genres.isNotEmpty()) {
                                Text(
                                    text = item.genres.take(2).joinToString(" · "),
                                    color = TvColors.TextSecondary,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.graphicsLayer { alpha = detailsAlpha }
                                )
                            }
                        }
                        if (expandProgress > 0.05f) {
                            Column(
                                modifier = Modifier.graphicsLayer { alpha = detailsAlpha },
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (availability != null && availability.heroBadges.isNotEmpty()) {
                                    Text(
                                        text = availability.heroBadges.joinToString(" · "),
                                        color = if (availability.bestQuality == VideoQuality.UHD_4K) {
                                            TvColors.AccentGold
                                        } else {
                                            TvColors.VipGreen
                                        },
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val cleanOverview = item.overview.takeIf {
                                    it.isNotBlank() && !it.contains("dostupné ke streamování přes Webshare", ignoreCase = true)
                                }
                                if (!cleanOverview.isNullOrBlank()) {
                                    Text(
                                        text = cleanOverview,
                                        color = Color(0xFFD4D8E0),
                                        fontSize = 9.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (rankNumber != null) {
        val rankText = rankNumber.toString()
        val strokeColor by animateColorAsState(
            targetValue = if (isFocused) Color.White else Color(0xCC9EA4B0),
            animationSpec = tween(durationMillis = 200),
            label = "rank_stroke_color"
        )
        val strokeWidthPx = with(LocalDensity.current) { 2.8.dp.toPx() }
        Row(
            modifier = modifier.zIndex(if (isFocused) 1f else 0f),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                modifier = Modifier
                    .zIndex(0f)
                    .padding(bottom = 2.dp),
                contentAlignment = Alignment.BottomEnd
            ) {
                // Dark hollow interior fill
                Text(
                    text = rankText,
                    color = Color(0xFF0A0B0F),
                    fontSize = 86.sp,
                    lineHeight = 82.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-4).sp,
                    maxLines = 1,
                    softWrap = false
                )
                // Crisp outer stroke (Netflix hollow Top 10 look)
                Text(
                    text = rankText,
                    style = TextStyle(
                        color = strokeColor,
                        fontSize = 86.sp,
                        lineHeight = 82.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-4).sp,
                        drawStyle = Stroke(
                            width = strokeWidthPx,
                            join = StrokeJoin.Round
                        )
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
            cardBox(
                Modifier
                    .offset(x = (-12).dp)
                    .zIndex(1f)
            )
        }
    } else {
        cardBox(modifier.zIndex(if (isFocused) 1f else 0f))
    }
}

/**
 * Netflix TV-style horizontal carousel where the active movie/series is ALWAYS anchored in the
 * first (leftmost) slot as a wide rectangular card. Pressing D-Pad Left/Right keeps focus locked
 * on this first slot, smoothly transitions its artwork & details in place, and slides the strip
 * of portrait posters to the right (with a subtle left-edge peek of the previous poster).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvFixedActiveCarouselRow(
    items: List<CatalogItem>,
    availabilityMap: Map<String, MediaAvailability>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    onFocused: (CatalogItem) -> Unit,
    onClick: (CatalogItem) -> Unit,
    modifier: Modifier = Modifier,
    focusModifier: Modifier = Modifier,
    onRowFocusChanged: ((Boolean) -> Unit)? = null,
    portraitWidth: Dp = 136.dp,
    expandedWidth: Dp = 356.dp,
    cardHeight: Dp = 200.dp,
    itemSpacing: Dp = 14.dp,
    horizontalPadding: Dp = 32.dp
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val focusRegistry = LocalFocusRestoreRegistry.current
    val slotFocusRequester = remember { FocusRequester() }
    val rowBringIntoViewRequester = remember { BringIntoViewRequester() }
    val interactionSource = remember { MutableInteractionSource() }

    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val activeItem = items[safeIndex]
    val previousItem = items.getOrNull(safeIndex - 1)
    val trailingItems = remember(items) { if (items.size > 1) items.drop(1) else emptyList() }

    var isRowFocused by remember { mutableStateOf(false) }
    var scrollDirection by remember { mutableIntStateOf(1) }

    val stripListState = rememberLazyListState(initialFirstVisibleItemIndex = safeIndex)

    // Keep the right-side poster strip smoothly aligned with selectedIndex
    LaunchedEffect(safeIndex, trailingItems.size) {
        if (trailingItems.isEmpty()) return@LaunchedEffect
        val targetIndex = safeIndex.coerceIn(0, trailingItems.size)
        if (abs(stripListState.firstVisibleItemIndex - targetIndex) > 5) {
            stripListState.scrollToItem(targetIndex)
        } else {
            stripListState.animateScrollToItem(targetIndex)
        }
    }

    // Notify parent of focused item for ambient lighting / hero state
    LaunchedEffect(isRowFocused, activeItem.id) {
        if (isRowFocused) {
            onFocused(activeItem)
        }
    }

    // Prefetch adjacent backdrops so Left/Right transitions have zero loading flash
    LaunchedEffect(isRowFocused, safeIndex, items) {
        if (!isRowFocused) return@LaunchedEffect
        listOfNotNull(
            items.getOrNull(safeIndex + 1),
            items.getOrNull(safeIndex + 2),
            items.getOrNull(safeIndex - 1)
        ).forEach { neighbor ->
            val url = neighbor.backdropUrl?.takeIf { it.isNotEmpty() }
                ?: neighbor.posterUrl?.takeIf { it.isNotEmpty() }
            if (url != null) {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(712, 400)
                    .build()
                context.imageLoader.enqueue(request)
            }
        }
    }

    // Ensure expanded metadata below the active card is brought cleanly into viewport
    LaunchedEffect(isRowFocused) {
        if (isRowFocused) {
            delay(260L)
            runCatching { rowBringIntoViewRequester.bringIntoView() }
        }
    }

    val smoothEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    val animatedActiveWidth by animateDpAsState(
        targetValue = if (isRowFocused) expandedWidth else portraitWidth,
        animationSpec = tween(durationMillis = 300, easing = smoothEase),
        label = "active_slot_width"
    )

    val activeBorderColor by animateColorAsState(
        targetValue = if (isRowFocused) Color.White else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "active_slot_border"
    )

    val activeShadow by animateDpAsState(
        targetValue = if (isRowFocused) 12.dp else 0.dp,
        animationSpec = tween(durationMillis = 220),
        label = "active_slot_shadow"
    )

    val cardShape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(rowBringIntoViewRequester)
    ) {
        // Horizontal Strip: [Optional Left Peek] [Fixed First Active Card] [Sliding Portrait Strip]
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight + 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            // Subtle peek of the previous poster on the far left edge when scrolled past index 0
            val peekVisibleWidth = (horizontalPadding - itemSpacing).coerceAtLeast(0.dp)
            if (previousItem != null && peekVisibleWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(peekVisibleWidth)
                        .height(cardHeight)
                        .clipToBounds()
                ) {
                    AnimatedContent(
                        targetState = previousItem,
                        transitionSpec = {
                            fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                        },
                        label = "left_peek_poster"
                    ) { prev ->
                        val prevPosterRequest = remember(prev.posterUrl) {
                            prev.posterUrl?.takeIf { it.isNotEmpty() }?.let { url ->
                                ImageRequest.Builder(context)
                                    .data(url)
                                    .size(272, 400)
                                    .crossfade(false)
                                    .build()
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(portraitWidth)
                                .height(cardHeight)
                                .offset(x = -(portraitWidth - peekVisibleWidth))
                                .clip(cardShape)
                                .background(TvColors.SurfaceDark)
                                .graphicsLayer { alpha = if (isRowFocused) 0.55f else 0.4f }
                        ) {
                            if (prevPosterRequest != null) {
                                AsyncImage(
                                    model = prevPosterRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = horizontalPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Fixed First Position: Active Rectangular Card (the ONLY D-Pad focus target in this row)
                Box(
                    modifier = focusModifier
                        .width(animatedActiveWidth)
                        .height(cardHeight)
                        .zIndex(2f)
                        .shadow(
                            elevation = activeShadow,
                            shape = cardShape,
                            ambientColor = Color.White,
                            spotColor = Color.White
                        )
                        .clip(cardShape)
                        .background(TvColors.SurfaceDark)
                        .border(
                            width = if (isRowFocused) 2.5.dp else 0.dp,
                            color = activeBorderColor,
                            shape = cardShape
                        )
                        .focusRequester(slotFocusRequester)
                        .onFocusChanged { focusState ->
                            val nowFocused = focusState.isFocused
                            if (isRowFocused != nowFocused) {
                                isRowFocused = nowFocused
                                onRowFocusChanged?.invoke(nowFocused)
                            }
                            if (nowFocused) {
                                focusRegistry?.lastFocusedRequester = slotFocusRequester
                                onFocused(activeItem)
                            }
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                when (event.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                        if (safeIndex < items.lastIndex) {
                                            scrollDirection = 1
                                            onSelectedIndexChange(safeIndex + 1)
                                        }
                                        true
                                    }
                                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                                        if (safeIndex > 0) {
                                            scrollDirection = -1
                                            onSelectedIndexChange(safeIndex - 1)
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            } else {
                                false
                            }
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onClick(activeItem) }
                        )
                ) {
                    AnimatedContent(
                        targetState = activeItem,
                        transitionSpec = {
                            val dir = scrollDirection
                            (slideInHorizontally(
                                animationSpec = tween(durationMillis = 260, easing = smoothEase),
                                initialOffsetX = { fullWidth -> dir * (fullWidth / 5) }
                            ) + fadeIn(animationSpec = tween(durationMillis = 240))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(durationMillis = 220, easing = smoothEase),
                                    targetOffsetX = { fullWidth -> -dir * (fullWidth / 5) }
                                ) + fadeOut(animationSpec = tween(durationMillis = 180)))
                        },
                        label = "active_card_content"
                    ) { currentItem ->
                        FixedActiveSlotArtwork(
                            item = currentItem,
                            availability = availabilityMap[currentItem.id],
                            isExpanded = isRowFocused
                        )
                    }
                }

                Spacer(modifier = Modifier.width(itemSpacing))

                // 2. Sliding Strip of Portrait Posters (slides left/right while active card stays put)
                LazyRow(
                    state = stripListState,
                    userScrollEnabled = false,
                    modifier = Modifier
                        .weight(1f)
                        .height(cardHeight)
                        .clipToBounds(),
                    contentPadding = PaddingValues(end = 600.dp),
                    horizontalArrangement = Arrangement.spacedBy(itemSpacing)
                ) {
                    itemsIndexed(
                        items = trailingItems,
                        key = { _, it -> it.id }
                    ) { stripIdx, posterItem ->
                        val actualIndex = stripIdx + 1
                        StripPortraitPosterCard(
                            item = posterItem,
                            availability = availabilityMap[posterItem.id],
                            width = portraitWidth,
                            height = cardHeight,
                            onClick = {
                                scrollDirection = if (actualIndex >= safeIndex) 1 else -1
                                onSelectedIndexChange(actualIndex)
                                runCatching { slotFocusRequester.requestFocus() }
                            }
                        )
                    }
                }
            }
        }

        // 3. Netflix-style Metadata & Synopsis directly underneath the active rectangular card
        AnimatedVisibility(
            visible = isRowFocused,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 240, easing = smoothEase)
            ) + fadeIn(animationSpec = tween(durationMillis = 220)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 150))
        ) {
            Crossfade(
                targetState = activeItem,
                animationSpec = tween(durationMillis = 200),
                label = "active_item_metadata"
            ) { currentItem ->
                val availability = availabilityMap[currentItem.id]
                val cleanOverview = currentItem.overview.takeIf {
                    it.isNotBlank() && !it.contains("dostupné ke streamování přes Webshare", ignoreCase = true)
                }
                val runtimeLabel = currentItem.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                    val hours = mins / 60
                    val remMins = mins % 60
                    when {
                        hours > 0 && remMins > 0 -> "${hours} h ${remMins} m"
                        hours > 0 -> "${hours} h"
                        else -> "${remMins} m"
                    }
                }
                val metaParts = buildList {
                    add(currentItem.type.labelCz)
                    if (currentItem.genres.isNotEmpty()) {
                        add(currentItem.genres.take(2).joinToString(", "))
                    }
                    currentItem.year?.let { add(it.toString()) }
                    runtimeLabel?.let { add(it) }
                }

                Column(
                    modifier = Modifier
                        .padding(start = horizontalPadding, end = horizontalPadding, top = 8.dp, bottom = 4.dp)
                        .widthIn(max = 540.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = metaParts.joinToString("  •  "),
                            color = Color(0xFFE5E7EB),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        currentItem.displayRating?.let { rating ->
                            Text(
                                text = "★ $rating",
                                color = TvColors.AccentGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        if (availability != null && availability.heroBadges.isNotEmpty()) {
                            Text(
                                text = availability.heroBadges.joinToString(" · "),
                                color = if (availability.bestQuality == VideoQuality.UHD_4K) {
                                    TvColors.AccentGold
                                } else {
                                    TvColors.VipGreen
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!cleanOverview.isNullOrBlank()) {
                        Text(
                            text = cleanOverview,
                            color = Color(0xFFC8CDD6),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FixedActiveSlotArtwork(
    item: CatalogItem,
    availability: MediaAvailability?,
    isExpanded: Boolean
) {
    val context = LocalContext.current
    var posterFailed by remember(item.posterUrl) { mutableStateOf(false) }
    var backdropFailed by remember(item.backdropUrl) { mutableStateOf(false) }

    val posterRequest = remember(item.posterUrl) {
        item.posterUrl?.takeIf { it.isNotEmpty() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(272, 400)
                .crossfade(false)
                .build()
        }
    }

    val backdropRequest = remember(item.backdropUrl, item.posterUrl) {
        val url = item.backdropUrl?.takeIf { it.isNotEmpty() }
            ?: item.posterUrl?.takeIf { it.isNotEmpty() }
        url?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(712, 400)
                .crossfade(false)
                .build()
        }
    }

    val backdropAlpha by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "active_slot_backdrop_alpha"
    )

    // Subtle Ken Burns slow zoom + pan after dwelling on the active card
    val kenBurnsScale = remember(item.id) { Animatable(1f) }
    val kenBurnsOffsetX = remember(item.id) { Animatable(0f) }
    LaunchedEffect(item.id, isExpanded) {
        if (isExpanded) {
            delay(900L)
            launch {
                kenBurnsScale.animateTo(
                    targetValue = 1.07f,
                    animationSpec = tween(durationMillis = 9500, easing = FastOutSlowInEasing)
                )
            }
            launch {
                kenBurnsOffsetX.animateTo(
                    targetValue = -12f,
                    animationSpec = tween(durationMillis = 9500, easing = FastOutSlowInEasing)
                )
            }
        } else {
            kenBurnsScale.snapTo(1f)
            kenBurnsOffsetX.snapTo(0f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dark fallback canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF24161A), Color(0xFF141414))
                    )
                )
        )

        // Base poster layer (shown when row is unfocused or as fallback)
        if (posterRequest != null && !posterFailed) {
            AsyncImage(
                model = posterRequest,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                onError = { posterFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Wide landscape backdrop layer (fades in when row is focused, with subtle Ken Burns motion)
        if ((isExpanded || backdropAlpha > 0.01f) && backdropRequest != null && !backdropFailed) {
            AsyncImage(
                model = backdropRequest,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                onError = { backdropFailed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = backdropAlpha
                        scaleX = kenBurnsScale.value
                        scaleY = kenBurnsScale.value
                        translationX = kenBurnsOffsetX.value
                    }
            )
        }

        // Minimal series badge (shown only on the active expanded card so unfocused rows stay clean)
        if (backdropAlpha > 0.05f && item.type == MediaType.SERIES) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .graphicsLayer { alpha = backdropAlpha }
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xCC0A0A0A))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "SERIÁL",
                    color = Color(0xFFE5E5E5),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1
                )
            }
        }

        // Compact Webshare quality/language badge (shown only on the active expanded card)
        val badgeText = availability?.shortBadge
        if (backdropAlpha > 0.05f && !badgeText.isNullOrEmpty()) {
            val badgeTextColor = when {
                availability.bestQuality == VideoQuality.UHD_4K -> TvColors.AccentGold
                availability.hasCzDub -> TvColors.VipGreen
                else -> Color(0xFFE5E5E5)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .graphicsLayer { alpha = backdropAlpha }
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xD90A0A0A))
                    .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeText,
                    color = badgeTextColor,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.3.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Clean title scrim at bottom of the active wide card (or when poster is missing)
        if (backdropAlpha > 0.01f || posterRequest == null || posterFailed) {
            val scrimAlpha = if (posterRequest == null || posterFailed) 1f else backdropAlpha
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = scrimAlpha }
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xA60A0A0A),
                                Color(0xEB0A0A0A)
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = if (isExpanded) 18.sp else 11.sp,
                    lineHeight = if (isExpanded) 21.sp else 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StripPortraitPosterCard(
    item: CatalogItem,
    availability: MediaAvailability?,
    width: Dp,
    height: Dp,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var imageFailed by remember(item.posterUrl) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val imageRequest = remember(item.posterUrl) {
        item.posterUrl?.takeIf { it.isNotEmpty() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(272, 400)
                .crossfade(false)
                .build()
        }
    }

    val cardShape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(cardShape)
            .background(TvColors.SurfaceDark)
            .focusProperties { canFocus = false }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF24161A), Color(0xFF141414))
                    )
                )
        )

        if (imageRequest != null && !imageFailed) {
            AsyncImage(
                model = imageRequest,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xE60A0A0A))
                        )
                    )
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Continue Watching ("Rozkoukané") landscape card with Netflix red progress bar
 * and a compact anchored Popover menu triggered by holding OK / Enter (or pressing MENU).
 *
 * Importantly, uses `focusable()` + explicit key state tracking instead of `combinedClickable`
 * so releasing the OK button after a long-press NEVER accidentally triggers the first popover item!
 */
@Composable
fun TvContinueWatchingCard(
    item: WatchProgressItem,
    onClick: () -> Unit,
    onPlayFromBeginning: (() -> Unit)? = null,
    onMarkAsWatched: (() -> Unit)? = null,
    onRemoveFromRow: (() -> Unit)? = null,
    onOpenDetail: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    cardFocusRequester: FocusRequester = remember { FocusRequester() }
) {
    val context = LocalContext.current
    val focusRegistry = LocalFocusRestoreRegistry.current
    var isFocused by remember { mutableStateOf(false) }
    var isHoldingSelect by remember { mutableStateOf(false) }
    var longPressFired by remember { mutableStateOf(false) }
    var showPopoverMenu by remember { mutableStateOf(false) }
    var usePosterFallback by remember(item.backdropUrl) { mutableStateOf(false) }
    var imageFailed by remember(item.backdropUrl, item.posterUrl) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val hasPopoverActions = onPlayFromBeginning != null ||
        onMarkAsWatched != null ||
        onRemoveFromRow != null ||
        onOpenDetail != null

    // Timer for D-Pad OK/Enter long press (450ms hold opens compact popover right on the card)
    LaunchedEffect(isHoldingSelect) {
        if (isHoldingSelect && hasPopoverActions) {
            delay(450L)
            if (isHoldingSelect && !longPressFired) {
                longPressFired = true
                showPopoverMenu = true
            }
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused || showPopoverMenu) 1.06f else 1.0f,
        animationSpec = tween(120),
        label = "cw_scale"
    )

    val imageUrl = if (usePosterFallback) item.posterUrl else (item.backdropUrl ?: item.posterUrl)
    val imageRequest = remember(imageUrl) {
        imageUrl?.takeIf { it.isNotEmpty() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(396, 208)
                .crossfade(false)
                .build()
        }
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .width(198.dp)
                .height(104.dp)
                .tvBringIntoViewPadding(horizontalPadding = 32.dp, topPadding = 0.dp, bottomPadding = 0.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = if (isFocused || showPopoverMenu) 12.dp else 0.dp,
                    shape = RoundedCornerShape(10.dp),
                    ambientColor = Color.White,
                    spotColor = Color.White
                )
                .clip(RoundedCornerShape(10.dp))
                .background(TvColors.SurfaceDark)
                .border(
                    width = if (isFocused || showPopoverMenu) 3.dp else 1.dp,
                    color = when {
                        showPopoverMenu -> TvColors.NetflixRed
                        isFocused -> Color.White
                        else -> Color(0xFF222636)
                    },
                    shape = RoundedCornerShape(10.dp)
                )
                .focusRequester(cardFocusRequester)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) {
                        focusRegistry?.lastFocusedRequester = cardFocusRequester
                    } else {
                        isHoldingSelect = false
                    }
                }
                .onPreviewKeyEvent { event ->
                    val keyCode = event.nativeKeyEvent.keyCode
                    val action = event.nativeKeyEvent.action

                    // Dedicated Menu / Info / Guide remote buttons open popover immediately
                    if (hasPopoverActions && action == KeyEvent.ACTION_DOWN &&
                        (keyCode == KeyEvent.KEYCODE_MENU ||
                            keyCode == KeyEvent.KEYCODE_INFO ||
                            keyCode == KeyEvent.KEYCODE_BOOKMARK)
                    ) {
                        showPopoverMenu = true
                        return@onPreviewKeyEvent true
                    }

                    // D-Pad Center / Enter short-press vs long-press handling
                    if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                        keyCode == KeyEvent.KEYCODE_ENTER ||
                        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                    ) {
                        when (action) {
                            KeyEvent.ACTION_DOWN -> {
                                if (event.nativeKeyEvent.repeatCount == 0) {
                                    isHoldingSelect = true
                                    longPressFired = false
                                } else if (hasPopoverActions && event.nativeKeyEvent.repeatCount >= 1 && !longPressFired) {
                                    longPressFired = true
                                    isHoldingSelect = false
                                    showPopoverMenu = true
                                }
                                true
                            }
                            KeyEvent.ACTION_UP -> {
                                val wasLongPress = longPressFired
                                isHoldingSelect = false
                                longPressFired = false
                                // Only fire short click if long press did NOT open the popover!
                                if (!wasLongPress && !showPopoverMenu) {
                                    onClick()
                                }
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        if (!showPopoverMenu && !longPressFired) {
                            onClick()
                        }
                    }
                )
        ) {
            if (imageRequest != null && !imageFailed) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onError = {
                        if (!usePosterFallback && !item.posterUrl.isNullOrEmpty() && item.posterUrl != item.backdropUrl) {
                            usePosterFallback = true
                        } else {
                            imageFailed = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x11000000),
                                Color(0x770A0A0A),
                                Color(0xF20A0A0A)
                            )
                        )
                    )
            )

            // Show active indicator only while the options popover is open
            if (showPopoverMenu && hasPopoverActions) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(TvColors.NetflixRed)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Možnosti ▾",
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "▶",
                        color = TvColors.NetflixRed,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Pokračovat • ${item.formattedPosition}",
                        color = Color(0xFFE5E5E5),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x55FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(item.progressFraction)
                            .height(3.5.dp)
                            .background(TvColors.NetflixRed)
                    )
                }
            }
        }

        // Compact Anchored Popover Menu right under the card (no fullscreen overlay!)
        if (showPopoverMenu) {
            ContinueWatchingPopoverMenu(
                item = item,
                onResume = {
                    showPopoverMenu = false
                    onClick()
                },
                onPlayFromBeginning = {
                    showPopoverMenu = false
                    onPlayFromBeginning?.invoke()
                },
                onMarkAsWatched = {
                    showPopoverMenu = false
                    onMarkAsWatched?.invoke()
                },
                onRemoveFromRow = {
                    showPopoverMenu = false
                    onRemoveFromRow?.invoke()
                },
                onOpenDetail = {
                    showPopoverMenu = false
                    onOpenDetail?.invoke()
                },
                onDismiss = { showPopoverMenu = false }
            )
        }
    }
}

/**
 * Compact anchored popover menu attached directly below the Continue Watching card.
 * Ignores the trailing `ACTION_UP` from the initial long-press hold so releasing the OK button
 * never auto-triggers the first option or closes the menu.
 */
@Composable
private fun ContinueWatchingPopoverMenu(
    item: WatchProgressItem,
    onResume: () -> Unit,
    onPlayFromBeginning: () -> Unit,
    onMarkAsWatched: () -> Unit,
    onRemoveFromRow: () -> Unit,
    onOpenDetail: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstOptionFocusRequester = remember { FocusRequester() }
    // Arm selection only after we receive a fresh ACTION_DOWN inside the popover
    // (or after the user has released the initial long-press key).
    var armedForClick by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(30L)
        runCatching { firstOptionFocusRequester.requestFocus() }
        // Safety fallback if the long-press key was already released before focus arrived
        delay(700L)
        armedForClick = true
    }

    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, 130),
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        ),
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .width(236.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xF7121521))
                .border(1.5.dp, Color(0xFF38405C), RoundedCornerShape(12.dp))
                .onPreviewKeyEvent { event ->
                    val keyCode = event.nativeKeyEvent.keyCode
                    val action = event.nativeKeyEvent.action

                    if (action == KeyEvent.ACTION_DOWN &&
                        (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE)
                    ) {
                        onDismiss()
                        return@onPreviewKeyEvent true
                    }

                    // Swallow the lingering ACTION_UP or repeated ACTION_DOWN from the initial long-press
                    if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                        keyCode == KeyEvent.KEYCODE_ENTER ||
                        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                    ) {
                        if (action == KeyEvent.ACTION_DOWN) {
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                armedForClick = true
                            } else if (!armedForClick) {
                                // Still holding from the long press -> swallow repeat
                                return@onPreviewKeyEvent true
                            }
                        } else if (action == KeyEvent.ACTION_UP && !armedForClick) {
                            // User just released the long-press OK button!
                            // Swallow this ACTION_UP and arm the popover for the next normal press.
                            armedForClick = true
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                }
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = item.title,
                color = TvColors.TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )

            PopoverMenuItem(
                text = "▶ Pokračovat (${item.formattedPosition})",
                isPrimary = true,
                isArmed = { armedForClick },
                modifier = Modifier.focusRequester(firstOptionFocusRequester),
                onClick = onResume
            )

            PopoverMenuItem(
                text = "⏮ Přehrát od začátku",
                isArmed = { armedForClick },
                onClick = onPlayFromBeginning
            )

            PopoverMenuItem(
                text = "✓ Označit jako zhlédnuté",
                isArmed = { armedForClick },
                onClick = onMarkAsWatched
            )

            PopoverMenuItem(
                text = "✕ Odebrat z pásu",
                isDestructive = true,
                isArmed = { armedForClick },
                onClick = onRemoveFromRow
            )

            PopoverMenuItem(
                text = "ℹ Detail a epizody",
                isArmed = { armedForClick },
                onClick = onOpenDetail
            )
        }
    }
}

@Composable
private fun PopoverMenuItem(
    text: String,
    isArmed: () -> Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    isDestructive: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val bgColor = when {
        isFocused && isPrimary -> TvColors.NetflixRed
        isFocused && isDestructive -> Color(0xFFB91C1C)
        isFocused -> Color.White
        else -> Color.Transparent
    }

    val textColor = when {
        isFocused && (isPrimary || isDestructive) -> Color.White
        isFocused -> Color(0xFF06070A)
        isDestructive -> Color(0xFFFCA5A5)
        else -> Color(0xFFE5E7EB)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val keyCode = event.nativeKeyEvent.keyCode
                if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == KeyEvent.KEYCODE_ENTER ||
                    keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                ) {
                    // Block any key events (including the trailing ACTION_UP from the long-press)
                    // until the popover has been armed by a fresh key release / press cycle!
                    if (!isArmed()) {
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (isArmed()) {
                        onClick()
                    }
                }
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TechBadgePill(
    text: String,
    backgroundColor: Color = Color(0xCC1F1F1F),
    textColor: Color = Color(0xFFE5E5E5),
    borderColor: Color = Color(0x33FFFFFF)
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(backgroundColor)
            .border(0.75.dp, borderColor, RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Subtle icon-only button for Android TV D-Pad navigation (e.g. Git update check icon in Settings).
 */
@Composable
fun TvIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    borderlessInactive: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.12f else 1.0f,
        animationSpec = tween(110),
        label = "icon_btn_scale"
    )

    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            borderlessInactive -> Color.Transparent
            else -> Color(0xFF1A1A1A)
        },
        animationSpec = tween(110),
        label = "icon_btn_bg"
    )

    val iconTint = if (isFocused) Color(0xFF0A0A0A) else Color(0xFFE5E5E5)
    val borderColor = when {
        isFocused -> Color.White
        borderlessInactive -> Color.Transparent
        else -> Color(0x33FFFFFF)
    }
    val borderWidth = if (isFocused) 2.dp else if (borderlessInactive) 0.dp else 1.dp

    val fadeOutBrush = if (borderlessInactive && !isFocused) {
        Brush.radialGradient(
            colors = listOf(Color(0x36FFFFFF), Color(0x10FFFFFF), Color.Transparent)
        )
    } else null

    val shape = if (borderlessInactive) RoundedCornerShape(50) else RoundedCornerShape(8.dp)

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (fadeOutBrush != null) Modifier.background(fadeOutBrush)
                else Modifier.background(bgColor)
            )
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(borderWidth, borderColor, shape)
                } else {
                    Modifier
                }
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Ensures that when any focusable child inside a section/card gains focus (e.g. via D-Pad),
 * the parent LazyColumn scrolls to reveal the entire container (including section titles above
 * and breathing room below), preventing headers from getting clipped when scrolling back up.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tvBringIntoViewContainer(
    topPadding: Dp = 14.dp,
    bottomPadding: Dp = 28.dp
): Modifier = composed {
    val density = LocalDensity.current
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val topPx = with(density) { topPadding.toPx() }
    val bottomPx = with(density) { bottomPadding.toPx() }

    val responder = remember(topPx, bottomPx) {
        object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect): Rect {
                if (containerSize.height <= 0 || containerSize.width <= 0) {
                    return localRect
                }
                return Rect(
                    left = localRect.left,
                    top = -topPx,
                    right = localRect.right,
                    bottom = containerSize.height.toFloat() + bottomPx
                )
            }

            override suspend fun bringChildIntoView(localRect: () -> Rect?) = Unit
        }
    }

    this
        .onSizeChanged { containerSize = it }
        .bringIntoViewResponder(responder)
}

/**
 * Adds vertical/horizontal breathing room around a focusable item's bring-into-view rect
 * so scaled focus borders and titles are never clipped at scrollable viewport edges.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tvBringIntoViewPadding(
    topPadding: Dp = 16.dp,
    bottomPadding: Dp = 28.dp,
    horizontalPadding: Dp = 0.dp
): Modifier = composed {
    val density = LocalDensity.current
    val topPx = with(density) { topPadding.toPx() }
    val bottomPx = with(density) { bottomPadding.toPx() }
    val horizontalPx = with(density) { horizontalPadding.toPx() }

    val responder = remember(topPx, bottomPx, horizontalPx) {
        object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect): Rect {
                return Rect(
                    left = localRect.left - horizontalPx,
                    top = localRect.top - topPx,
                    right = localRect.right + horizontalPx,
                    bottom = localRect.bottom + bottomPx
                )
            }

            override suspend fun bringChildIntoView(localRect: () -> Rect?) = Unit
        }
    }

    this.bringIntoViewResponder(responder)
}

/**
 * Keeps D-Pad focus inside a horizontal row at its first/last item without wrapping the row
 * in `.focusGroup()`, so vertical UP/DOWN traversal between rows preserves the user's horizontal
 * column instead of snapping back to index 0.
 */
fun Modifier.tvTrapHorizontalEdge(
    isFirst: Boolean,
    isLast: Boolean
): Modifier = if (!isFirst && !isLast) {
    this
} else {
    this.onPreviewKeyEvent { event ->
        if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
            val keyCode = event.nativeKeyEvent.keyCode
            (isFirst && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) ||
                (isLast && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
        } else {
            false
        }
    }
}

@Composable
fun rememberShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translate"
    )
    return Brush.linearGradient(
        colors = listOf(
            Color(0xFF171923),
            Color(0xFF262A3B),
            Color(0xFF171923)
        ),
        start = Offset(translateAnim - 300f, 0f),
        end = Offset(translateAnim, 200f)
    )
}

@Composable
fun HomeCatalogSkeleton(modifier: Modifier = Modifier) {
    val shimmer = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 3 clean rows of poster card skeletons (hero-free layout)
        repeat(3) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .width(180.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmer)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    userScrollEnabled = false
                ) {
                    items(6) {
                        Box(
                            modifier = Modifier
                                .width(136.dp)
                                .height(200.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(shimmer)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EpisodeListSkeleton(count: Int = 4) {
    val shimmer = rememberShimmerBrush()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(count) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TvColors.SurfaceDark)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(144.dp)
                        .height(82.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(shimmer)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(240.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmer)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmer)
                    )
                }
            }
        }
    }
}

@Composable
fun SearchGridSkeleton(count: Int = 10) {
    val shimmer = rememberShimmerBrush()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 136.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 40.dp),
        userScrollEnabled = false,
        modifier = Modifier.fillMaxSize()
    ) {
        items(count) {
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(200.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(shimmer)
            )
        }
    }
}
