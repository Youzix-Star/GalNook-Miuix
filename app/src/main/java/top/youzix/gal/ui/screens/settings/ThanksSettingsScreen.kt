package top.youzix.gal.ui.screens.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import top.youzix.gal.ui.components.GalPageScaffold
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class ThankCard(
    val name: String,
    val content: String,
    val avatar: String,
)

private val ThanksList = listOf(
    ThankCard(
        name = "轻语幽芸",
        content = "APP 开发/设计/维护",
        avatar = "https://q.qlogo.cn/g?b=qq&nk=3782426036&s=640",
    ),
    ThankCard(
        name = "是风风呀",
        content = "APP 宣传/推广",
        avatar = "https://q.qlogo.cn/g?b=qq&nk=2311764723&s=640",
    ),
    ThankCard(
        name = "minamo",
        content = "对APP的一路支持",
        avatar = "https://q.qlogo.cn/g?b=qq&nk=2309066711&s=640",
    ),
    ThankCard(
        name = "Eden",
        content = "对APP的一路支持",
        avatar = "https://q.qlogo.cn/g?b=qq&nk=3358765252&s=640",
    ),
    ThankCard(
        name = "Dreamy MoSnow🍂",
        content = "对APP的一路支持",
        avatar = "https://q.qlogo.cn/g?b=qq&nk=3467790295&s=640",
    ),
)

/** 特别鸣谢：5 张作者卡，56dp 圆形 QQ 头像 + 名字 + 贡献说明。 */
@Composable
fun ThanksSettingsScreen(onBack: () -> Unit) {
    GalPageScaffold(title = "特别鸣谢", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            ThanksList.forEach { card ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    cornerRadius = 18.dp,
                    insideMargin = PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            AsyncImage(
                                model = card.avatar,
                                contentDescription = "${card.name}的头像",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = card.name,
                                style = MiuixTheme.textStyles.title4,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = card.content,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
