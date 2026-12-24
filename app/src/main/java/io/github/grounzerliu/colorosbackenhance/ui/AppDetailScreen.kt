package io.github.grounzerliu.colorosbackenhance.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import io.github.grounzerliu.colorosbackenhance.ModuleCatalog
import io.github.grounzerliu.colorosbackenhance.Prefs
import io.github.grounzerliu.colorosbackenhance.SettingsStore

/** 单个应用的 hook 详情：总开关 + 各 hook 独立开关 + 依赖与生效说明。 */
@Composable
fun AppDetailScreen(
    store: SettingsStore,
    pkg: String,
    onBack: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val context = LocalContext.current
    val spec = ModuleCatalog.find(pkg)
    if (spec == null) {
        PageColumn {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text("应用详情", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            EmptyHint("这个应用不在模块的支持目录里。")
        }
        return
    }

    var enabled by remember(pkg) { mutableStateOf(store.isAppEnabled(pkg)) }
    var hooksOn by remember(pkg) {
        mutableStateOf(spec.hooks.associate { it.id to store.isHookEnabled(pkg, it.id) })
    }
    val listener = remember(pkg) {
        object : SettingsStore.Listener {
            override fun onSettingsChanged() {
                enabled = store.isAppEnabled(pkg)
                hooksOn = spec.hooks.associate { it.id to store.isHookEnabled(pkg, it.id) }
            }
        }
    }
    DisposableEffect(store, pkg) {
        store.addListener(listener)
        onDispose { store.removeListener(listener) }
    }

    val label = remember(pkg) { appLabel(context, spec) }
    val installed = remember(pkg) { isAppInstalled(context, pkg) }
    val icon = rememberAppIcon(pkg)

    PageColumn {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            BackButton(onBack)
            Spacer(Modifier.width(4.dp))
            Text(
                "应用详情",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        TonalCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppBadge(icon, Modifier.size(56.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        pkg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!installed) {
                        Spacer(Modifier.height(2.dp))
                        Text("未安装", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                Switch(
                    checked = enabled,
                    enabled = installed,
                    onCheckedChange = { store.setAppEnabled(pkg, it) },
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (enabled) "已启用 ${store.getActiveHookCount(pkg)} / ${spec.hooks.size} 项功能"
                else "已停用：下面的 hook 全部不生效",
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val versionInfo = remember(pkg) { checkAppVersion(context, spec) }
        Spacer(Modifier.height(12.dp))
        if (!versionInfo.matches && installed) {
            TonalCard(color = MaterialTheme.colorScheme.errorContainer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "与适配版本不一致",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "模块实测的是 ${versionInfo.supportedLabel}，当前安装的是 ${versionInfo.installedLabel}。hook 依赖被 hook 应用的类结构，版本不同可能失效；若开关打开但功能无效，请反馈此版本号。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        TonalCard(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            InfoRow("适配版本", versionInfo.supportedLabel)
            InfoRow("已安装版本", versionInfo.installedLabel)
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("Hook 行为")
        spec.hooks.forEach { hook ->
            val ui = hookUi(hook.id)
            ToggleCard(
                icon = ui.icon,
                iconTint = ui.tint,
                title = ui.title,
                desc = ui.desc,
                checked = hooksOn[hook.id] == true,
                enabled = enabled && installed,
                onCheckedChange = { store.setHookEnabled(pkg, hook.id, it) },
            )
            Spacer(Modifier.height(10.dp))
        }
        if (pkg == Prefs.BILI_PACKAGE) {
            val systemUiReady = store.isHookActive(
                Prefs.SYSTEMUI_PACKAGE,
                ModuleCatalog.HOOK_PROGRESS_DISPATCH,
            )
            DependencyCard(systemUiReady) { onOpenApp(Prefs.SYSTEMUI_PACKAGE) }
            Spacer(Modifier.height(10.dp))
        }
        if (pkg == Prefs.SYSTEMUI_PACKAGE) {
            RestartSystemUiCard()
            Spacer(Modifier.height(10.dp))
        }
        TonalCard(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Text(
                "生效方式",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (pkg == Prefs.BILI_PACKAGE)
                    "切换后需要强停并重开哔哩哔哩（从最近任务划掉后重新打开），新配置才会加载。LSPosed 作用域需要包含此应用。"
                else "切换后重启系统界面即可生效（可用上方按钮或首页的快捷操作）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}