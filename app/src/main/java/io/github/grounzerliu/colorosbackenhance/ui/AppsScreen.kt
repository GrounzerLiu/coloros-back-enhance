package io.github.grounzerliu.colorosbackenhance.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import io.github.grounzerliu.colorosbackenhance.ModuleCatalog
import io.github.grounzerliu.colorosbackenhance.SettingsStore

private val AppRowShape = RoundedCornerShape(24.dp)
private val AppIconShape = RoundedCornerShape(15.dp)

/** 应用列表：搜索 + 全部/已启用筛选，每行一个总开关，点卡片进入详情。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(store: SettingsStore, onOpenApp: (String) -> Unit) {
    val context = LocalContext.current
    var enabledMap by remember {
        mutableStateOf(ModuleCatalog.APPS.associate { it.pkg to store.isAppEnabled(it.pkg) })
    }
    val listener = remember {
        object : SettingsStore.Listener {
            override fun onSettingsChanged() {
                enabledMap = ModuleCatalog.APPS.associate { it.pkg to store.isAppEnabled(it.pkg) }
            }
        }
    }
    DisposableEffect(store) {
        store.addListener(listener)
        onDispose { store.removeListener(listener) }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var onlyEnabled by rememberSaveable { mutableStateOf(false) }

    val entries = ModuleCatalog.APPS.filter { spec ->
        val label = appLabel(context, spec)
        val matchesQuery = query.isBlank() || label.contains(query.trim(), ignoreCase = true) ||
                spec.pkg.contains(query.trim(), ignoreCase = true)
        val matchesFilter = !onlyEnabled || enabledMap[spec.pkg] == true
        matchesQuery && matchesFilter
    }

    PageColumn {
        BigTitle("应用")
        Text(
            "每个应用一个总开关，点进详情单独控制它的 hook。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("搜索应用名或包名") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(50),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        Spacer(Modifier.height(12.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !onlyEnabled,
                onClick = { onlyEnabled = false },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                label = { Text("全部") },
            )
            SegmentedButton(
                selected = onlyEnabled,
                onClick = { onlyEnabled = true },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                label = { Text("已启用") },
            )
        }
        Spacer(Modifier.height(16.dp))
        if (entries.isEmpty()) {
            EmptyHint("没有匹配的应用，换个关键词或切换筛选试试。")
        } else {
            entries.forEach { spec ->
                val installed = isAppInstalled(context, spec.pkg)
                AppRow(
                    spec = spec,
                    label = appLabel(context, spec),
                    version = checkAppVersion(context, spec),
                    installed = installed,
                    enabled = enabledMap[spec.pkg] == true,
                    onOpen = { onOpenApp(spec.pkg) },
                    onToggle = { store.setAppEnabled(spec.pkg, it) },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AppRow(
    spec: ModuleCatalog.AppSpec,
    label: String,
    version: AppVersionInfo,
    installed: Boolean,
    enabled: Boolean,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val icon = rememberAppIcon(spec.pkg)
    Surface(
        shape = AppRowShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            AppBadge(icon, Modifier.size(46.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    spec.pkg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (version.matches) "适配 ${version.shortSupportedLabel}"
                    else "适配 ${version.shortSupportedLabel} · 已安装 ${version.installedLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (version.matches) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.error,
                )
            }
            Switch(checked = enabled, enabled = installed, onCheckedChange = onToggle)
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 应用图标圆角块；没有图标时用占位图标。 */
@Composable
fun AppBadge(icon: ImageBitmap?, modifier: Modifier = Modifier) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.clip(AppIconShape),
        )
    } else {
        Box(
            modifier.clip(AppIconShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Apps,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

fun appLabel(context: Context, spec: ModuleCatalog.AppSpec): String {
    return runCatching {
        val info = context.packageManager.getApplicationInfo(spec.pkg, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(spec.fallbackName)
}

fun isAppInstalled(context: Context, pkg: String): Boolean {
    return runCatching { context.packageManager.getApplicationInfo(pkg, 0) }.isSuccess
}