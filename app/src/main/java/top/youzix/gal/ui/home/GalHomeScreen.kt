package top.youzix.gal.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import top.youzix.gal.core.WorkSummary
import top.youzix.gal.core.primaryRating
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.LocalGalBackdrop
import top.youzix.gal.ui.components.GalBrandMark
import top.youzix.gal.ui.components.GalCoverImage
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalRatingPill
import top.youzix.gal.ui.icons.GalIcons
import top.youzix.gal.ui.theme.LocalGalDarkTheme
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.absoluteValue

/**
 * Home page rebuilt in the Melox style: a large glass top bar that samples the scrolling content,
 * a hero recommendation carousel with mirrored reflections and press-scale feedback, and three
 * animated shelves (recent / weekly / top rated).
 */
@Composable
fun GalHomeScreen(
    vm: GalViewModel,
    onRefresh: () -> Unit,
) {
    val state by vm.home.collectAsStateWithLifecycle()
    val backdrop = LocalGalBackdrop.current
    val scrollBehavior = MiuixScrollBehavior()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            contentPadding = PaddingValues(bottom = 110.dp),
        ) {
            item { Spacer(Modifier.height(112.dp)) }

            when {
                state.loading && state.recommendations.isEmpty() -> {
                    item { HeroSkeleton() }
                    item { ShelfSkeleton(title = "最近游玩") }
                    item { ShelfSkeleton(title = "本周热门") }
                }
                state.error != null && state.recommendations.isEmpty() -> {
                    item {
                        ErrorCard(
                            message = state.error?.detail.orEmpty(),
                            onRetry = onRefresh,
                        )
                    }
                }
                state.recommendations.isEmpty() && !state.loading -> {
                    item {
                        EmptyCard(onRetry = onRefresh)
                    }
                }
                else -> {
                    item {
                        StaggeredEntrance(index = 0) {
                            HeroCarousel(works = state.recommendations.take(8))
                        }
                    }
                    if (state.recent.isNotEmpty()) {
                        item {
                            StaggeredEntrance(index = 1) {
                                WorkShelf(
                                    title = "最近游玩",
                                    subtitle = "在网络里看过的作品",
                                    works = state.recent,
                                )
                            }
                        }
                    }
                    if (state.weekly.isNotEmpty()) {
                        item {
                            StaggeredEntrance(index = 2) {
                                WorkShelf(
                                    title = "本周热门",
                                    subtitle = "按 NextMoe 站内评分排序",
                                    works = state.weekly,
                                )
                            }
                        }
                    }
                    if (state.highest.isNotEmpty()) {
                        item {
                            StaggeredEntrance(index = 3) {
                                WorkShelf(
                                    title = "高分作品",
                                    subtitle = "按 VNDB 评分排序",
                                    works = state.highest,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Glass chrome, sampling the content layer recorded above.
        GlassTopAppBar(
            title = "GalNook",
            subtitle = "Galgame 作品库",
            backdrop = backdrop,
            scrollBehavior = scrollBehavior,
            style = GlassDefaults.style(LocalGalDarkTheme.current),
            navigationIcon = { GalBrandMark() },
            actions = {
                IconButton(onClick = onRefresh) {
                    GalIcon(GalIcons.refresh, contentDescription = "刷新")
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Hero carousel
// ---------------------------------------------------------------------------

@Composable
private fun HeroCarousel(works: List<WorkSummary>) {
    if (works.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { works.size })
    Column(Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 30.dp),
            pageSpacing = 18.dp,
        ) { page ->
            val work = works[page]
            val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                .absoluteValue.coerceIn(0f, 1f)
            val scale = 1f - 0.14f * offset
            val alpha = 1f - 0.35f * offset
            Pressable {
                Column(
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    },
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 26.dp,
                        colors = CardDefaults.defaultColors(
                            color = MiuixTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.86f)
                                .clip(RoundedCornerShape(26.dp)),
                        ) {
                            AsyncImage(
                                model = work.coverUrl,
                                contentDescription = work.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                            // Bottom scrim for the overlaid title block.
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.45f to Color.Transparent,
                                            1f to Color.Black.copy(alpha = 0.72f),
                                        ),
                                    ),
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = "编辑推荐",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = Color.White.copy(alpha = 0.85f),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = work.titleZh ?: work.title,
                                    style = MiuixTheme.textStyles.title2,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(6.dp))
                                val meta = listOfNotNull(work.company, work.releaseDate).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = Color.White.copy(alpha = 0.8f),
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                GalRatingPill(primaryRating(work.ratings))
                            }
                        }
                    }
                    MirrorReflection(url = work.coverUrl)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(works.size) { index ->
                val selected = index == pagerState.currentPage
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (selected) 18.dp else 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (selected) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.outline.copy(alpha = 0.5f),
                        ),
                )
            }
        }
    }
}

/** Flipped, fading cover used as the Melox-style reflection under the hero card. */
@Composable
private fun MirrorReflection(url: String?) {
    if (url.isNullOrBlank()) return
    val surface = MiuixTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clipToBounds(),
    ) {
        AsyncImage(
            model = url,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .graphicsLayer {
                    scaleY = -1f
                    alpha = 0.32f
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    // Fade the reflection out toward the bottom of the page.
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to surface.copy(alpha = 0.55f),
                            1f to surface,
                        ),
                    )
                },
            contentScale = ContentScale.Crop,
        )
    }
}

// ---------------------------------------------------------------------------
// Shelves
// ---------------------------------------------------------------------------

@Composable
private fun WorkShelf(title: String, subtitle: String, works: List<WorkSummary>) {
    Column(Modifier.padding(top = 10.dp, bottom = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MiuixTheme.textStyles.title3)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(works, key = { it.id }) { work ->
                Pressable {
                    WorkPosterCard(work = work)
                }
            }
        }
    }
}

@Composable
private fun WorkPosterCard(work: WorkSummary) {
    Column(modifier = Modifier.width(136.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(18.dp)),
        ) {
            AsyncImage(
                model = work.coverUrl,
                contentDescription = work.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = work.titleZh ?: work.title,
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        GalRatingPill(primaryRating(work.ratings))
    }
}

// ---------------------------------------------------------------------------
// Interaction & animation primitives
// ---------------------------------------------------------------------------

/** Press-scale feedback: the card gently shrinks while a finger is on it. */
@Composable
private fun Pressable(content: @Composable () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "press-scale",
    )
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                )
            },
    ) {
        content()
    }
}

/** Staggered slide+fade entrance used when the home content first appears. */
@Composable
private fun StaggeredEntrance(index: Int, content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60L + index * 90L)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(520, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(520, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 6 },
            ),
    ) {
        content()
    }
}

// ---------------------------------------------------------------------------
// Loading / empty / error
// ---------------------------------------------------------------------------

@Composable
private fun HeroSkeleton() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeleton-alpha",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp)
            .height(420.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)),
    )
}

@Composable
private fun ShelfSkeleton(title: String) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.title3,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) {
                Column(Modifier.width(110.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        cornerRadius = 20.dp,
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.errorContainer),
    ) {
        GalIcon(GalIcons.error, contentDescription = null, tint = MiuixTheme.colorScheme.onErrorContainer)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "首页加载失败",
            style = MiuixTheme.textStyles.title4,
            color = MiuixTheme.colorScheme.onErrorContainer,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = message.take(300),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onErrorContainer,
        )
        Spacer(Modifier.height(10.dp))
        top.yukonga.miuix.kmp.basic.Button(onClick = onRetry) {
            Text("重试")
        }
    }
}

@Composable
private fun EmptyCard(onRetry: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        cornerRadius = 20.dp,
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainerHigh),
    ) {
        GalIcon(
            GalIcons.search,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        Text("还没有拿到数据", style = MiuixTheme.textStyles.title4)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "检查网络后点刷新；也可以在构建时注入数据源端点。",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        top.yukonga.miuix.kmp.basic.Button(onClick = onRetry) { Text("刷新") }
    }
}
