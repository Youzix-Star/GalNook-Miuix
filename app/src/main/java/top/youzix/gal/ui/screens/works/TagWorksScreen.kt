package top.youzix.gal.ui.screens.works

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalLoadingBox
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.components.GalWorkGridCard
import top.youzix.gal.ui.navigation.GalRoute
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Second-level page listing all works carrying one tag (max 60, two fixed columns). */
@Composable
fun TagWorksScreen(
    vm: GalViewModel,
    tagId: String,
    tagName: String,
    onBack: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    val state by vm.tagWorks.collectAsStateWithLifecycle()
    LaunchedEffect(tagId) { vm.loadTagWorks(tagId, tagName) }

    GalPageScaffold(
        title = tagName.ifBlank { "标签" },
        onBack = onBack,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            when {
                state.loading -> {
                    GalLoadingBox()
                    Text(
                        text = "正在取这个标签的作品…",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                state.error != null -> {
                    Text(
                        text = "没取到这个标签的作品：${state.error}",
                        style = MiuixTheme.textStyles.footnote2,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { vm.loadTagWorks(tagId, tagName) }) { Text("重试") }
                }
                state.works.isEmpty() -> {
                    Text(
                        text = "这个标签下暂时没有作品。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                else -> {
                    Text(
                        text = "共 ${state.works.size} 部作品",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(10.dp))
                    state.works.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { work ->
                                Box(Modifier.weight(1f)) {
                                    GalWorkGridCard(
                                        work = work,
                                        onClick = { onOpenWork(work.id) },
                                        modifier = Modifier.navTransitionSource(
                                            route = GalRoute.Detail(work.id),
                                            cornerRadius = 12.dp,
                                            containerColor = MiuixTheme.colorScheme.surface,
                                        ),
                                    )
                                }
                            }
                            if (row.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
