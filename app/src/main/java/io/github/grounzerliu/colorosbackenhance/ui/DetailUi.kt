package io.github.grounzerliu.colorosbackenhance.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

import io.github.grounzerliu.colorosbackenhance.ModuleCatalog

/** hook 在 UI 上的标题、说明、图标与主题色。 */
internal data class HookUi(
    val title: String,
    val desc: String,
    val icon: ImageVector,
    val tint: Color,
)

@Composable
internal fun hookUi(hookId: String): HookUi = when (hookId) {
    ModuleCatalog.HOOK_PROGRESS_DISPATCH -> HookUi(
        title = "恢复应用内跟手动画",
        desc = "强制关闭应用预测进度开关，让 SystemUI 重新接管触摸指针并逐帧派发 onBackProgressed 进度。",
        icon = Icons.Rounded.Swipe,
        tint = MaterialTheme.colorScheme.secondary,
    )
    ModuleCatalog.HOOK_FORCE_PREDICTIVE -> HookUi(
        title = "强制启用预测性返回",
        desc = "哔哩哔哩清单关闭了预测性返回开关，开启后用 hook 强制打开它内置的预测返回代码。",
        icon = Icons.Rounded.PlayArrow,
        tint = MaterialTheme.colorScheme.primary,
    )
    else -> HookUi(
        title = "关闭 ViewSeamless 无缝过渡",
        desc = "拦掉封面点击登记的无缝过渡，视频详情页返回时恢复跟手动画；代价是打开视频的缩放过渡消失。",
        icon = Icons.Rounded.BlurOn,
        tint = MaterialTheme.colorScheme.tertiary,
    )
}

/** 哔哩哔哩详情页的依赖提示：应用内跟手动画还依赖 SystemUI 侧进度修复。 */
@Composable
internal fun DependencyCard(systemUiReady: Boolean, onOpenSystemUi: () -> Unit) {
    TonalCard(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Text(
            "依赖：系统界面的进度修复",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (systemUiReady)
                "已开启，SystemUI 会把逐帧返回进度派发给哔哩哔哩。"
            else "未开启。没有它，即使这里全开，哔哩哔哩的返回动画也不会跟手。",
            style = MaterialTheme.typography.bodySmall,
            color = if (systemUiReady) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.error,
        )
        if (!systemUiReady) {
            TextButton(onClick = onOpenSystemUi) {
                Text("前往系统界面详情")
            }
        }
    }
}