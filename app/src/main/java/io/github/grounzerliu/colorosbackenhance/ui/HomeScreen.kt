package io.github.grounzerliu.colorosbackenhance.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import io.github.grounzerliu.colorosbackenhance.ModuleCatalog
import io.github.grounzerliu.colorosbackenhance.SettingsStore

private const val REPO_URL = "https://github.com/GrounzerLiu/coloros-back-enhance"
private const val REPO_DISPLAY = "github.com/GrounzerLiu/coloros-back-enhance"

/** 首页：模块状态、应用启用数、设备与框架信息、快捷操作。 */
@Composable
fun HomeScreen(store: SettingsStore) {
    val context = LocalContext.current
    var connected by remember { mutableStateOf(store.isConnected()) }
    var framework by remember { mutableStateOf(store.getFrameworkInfo()) }
    var enabledApps by remember { mutableIntStateOf(store.getEnabledAppCount()) }
    val listener = remember {
        object : SettingsStore.Listener {
            override fun onSettingsChanged() {
                connected = store.isConnected()
                framework = store.getFrameworkInfo()
                enabledApps = store.getEnabledAppCount()
            }
        }
    }
    DisposableEffect(store) {
        store.addListener(listener)
        onDispose { store.removeListener(listener) }
    }

    val versionText = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("")
    }

    PageColumn {
        BigTitle("返回增强", trailing = {
            IconButton(onClick = { store.refresh() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = MaterialTheme.colorScheme.onBackground)
            }
        })
        Text(
            "ColorOS 预测性返回修复 · 按应用增强",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        StatusHeroCard(connected, versionText)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("受支持应用", ModuleCatalog.APPS.size.toString(), Modifier.weight(1f))
            StatCard("已启用应用", enabledApps.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        TonalCard {
            InfoRow("设备型号", "${Build.MANUFACTURER} ${Build.MODEL}")
            InfoRow("Android 版本", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            InfoRow("系统构建", Build.DISPLAY ?: "未知")
            InfoRow("应用版本", versionText)
            InfoRow("Xposed 框架", framework.ifEmpty { "未连接" })
        }
        Spacer(Modifier.height(12.dp))
        RestartSystemUiCard()
        Spacer(Modifier.height(12.dp))
        LinkCard(
            icon = Icons.Rounded.Code,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "项目主页",
            desc = REPO_DISPLAY,
            onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL)))
                }
            },
        )
    }
}

@Composable
private fun StatusHeroCard(connected: Boolean, versionText: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = colors.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (connected) "已连接" else "等待服务",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (connected) "LSPosed 配置同步正常 · $versionText"
                    else "请在 LSPosed 中启用本模块并勾选作用域 · $versionText",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onPrimaryContainer.copy(alpha = 0.75f),
                )
            }
            Box(
                Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = if (connected) colors.primary else colors.tertiary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}