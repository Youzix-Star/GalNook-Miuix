package top.youzix.gal.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.core.WorkSummary
import top.youzix.gal.core.primaryRating
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalBrandMark
import top.youzix.gal.ui.components.GalGlassTopAppBar
import top.youzix.gal.ui.components.GalCoverImage
import top.youzix.gal.ui.components.GalEmptyState
import top.youzix.gal.ui.components.GalErrorDialog
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalLoadingBox
import top.youzix.gal.ui.components.GalRatingPill
import top.youzix.gal.ui.components.GalSectionHeader
import top.youzix.gal.ui.components.GalSourceHint
import top.youzix.gal.ui.components.GalWorkWideCard
import top.youzix.gal.ui.icons.GalIcons
import top.youzix.gal.ui.navigation.GalRoute
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Home tab: recommendation pager + three horizontal shelves.
 * No pull-to-refresh by design: the original app only refreshes on the error dialog's retry.
 */
@Composable
fun HomeScreen(
    vm: GalViewModel,
    onOpenWork: (String) -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val state by vm.home.collectAsStateWithLifecycle()
    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        topBar = {
            GalGlassTopAppBar(
                title = "GalNook",
                subtitle = "Galgame 作品库",
                navigationIcon = { GalBrandMark() },
                actions = {
                    IconButton(onClick = onOpenDownloads) {
                        GalIcon(
                            symbol = GalIcons.download,
                            contentDescription = "下载",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            GalSourceHint(source = state.source, fallbackReason = state.fallbackReason)

            if (state.loading && state.recommendations.isEmpty()) {
                GalLoadingBox()
            }

            if (state.recommendations.isNotEmpty()) {
                GalSectionHeader(
                    title = "编辑推荐",
                    subtitle = "来自 NextMoe 多源对齐目录",
                )
                RecommendationPager(
                    works = state.recommendations.take(6),
                    onOpenWork = onOpenWork,
                )
            }

            if (state.recent.isNotEmpty()) {
                GalSectionHeader(title = "最近游玩", subtitle = "在网络里看过的作品")
                WorkShelf(works = state.recent, onOpenWork = onOpenWork)
            }

            if (state.weekly.isNotEmpty()) {
                GalSectionHeader(title = "本周热门", subtitle = "按 NextMoe 站内评分排序")
                WorkShelf(works = state.weekly, onOpenWork = onOpenWork)
            }

            if (state.highest.isNotEmpty()) {
                GalSectionHeader(title = "高分作品", subtitle = "按 VNDB 评分排序 · 刻度 100 分制")
                WorkShelf(works = state.highest, onOpenWork = onOpenWork)
            }

            if (!state.loading && state.recommendations.isEmpty() && state.error == null) {
                GalEmptyState(
                    title = "没有拿到数据",
                    description = "到「作品」页搜索，或检查网络后到错误提示里重试。",
                )
            }

            Spacer(Modifier.height(24.dp))
        }

        GalErrorDialog(
            error = state.error,
            onDismiss = { vm.refreshHome() },
            networkHint = true,
        )
    }
}

@Composable
private fun WorkShelf(
    works: List<WorkSummary>,
    onOpenWork: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(works, key = { it.id }) { work ->
            GalWorkWideCard(
                work = work,
                onClick = { onOpenWork(work.id) },
                modifier = Modifier.navTransitionSource(
                    route = GalRoute.Detail(work.id),
                    cornerRadius = 16.dp,
                    containerColor = MiuixTheme.colorScheme.surfaceContainer,
                ),
            )
        }
    }
}

@Composable
private fun RecommendationPager(
    works: List<WorkSummary>,
    onOpenWork: (String) -> Unit,
) {
    if (works.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { works.size })
    Column(Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
        ) { page ->
            val work = works[page]
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .navTransitionSource(
                        route = GalRoute.Detail(work.id),
                        cornerRadius = 20.dp,
                        containerColor = MiuixTheme.colorScheme.surfaceContainerHigh,
                    )
                    .clickable { onOpenWork(work.id) },
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(12.dp),
                colors = CardDefaults.defaultColors(
                    color = MiuixTheme.colorScheme.surfaceContainerHigh,
                ),
            ) {
                Row {
                    GalCoverImage(
                        url = work.coverUrl,
                        modifier = Modifier
                            .width(96.dp)
                            .height(128.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MiuixTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "编辑推荐",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = work.titleZh ?: work.title,
                            style = MiuixTheme.textStyles.title4,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        val meta = listOfNotNull(work.company, work.releaseDate).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        GalRatingPill(primaryRating(work.ratings))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(works.size) { index ->
                val selected = index == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (selected) 8.dp else 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (selected) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.outline
                            },
                        ),
                )
            }
        }
    }
}
