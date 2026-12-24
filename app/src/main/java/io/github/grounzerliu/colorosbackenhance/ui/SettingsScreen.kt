package io.github.grounzerliu.colorosbackenhance.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SingleChoiceSegmentedButtonRowScope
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

import io.github.grounzerliu.colorosbackenhance.AppearanceStore
import io.github.grounzerliu.colorosbackenhance.SettingsStore

private const val REPO_URL = "https://github.com/GrounzerLiu/coloros-back-enhance"
private const val REPO_DISPLAY = "github.com/GrounzerLiu/coloros-back-enhance"

/** 设置页：本软件外观（主题模式、动态取色）与其他信息；以后可在此继续加分组。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: SettingsStore, appearance: AppearanceStore) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(appearance.getThemeMode()) }
    var dynamic by remember { mutableStateOf(appearance.isDynamicColor()) }
    val listener = remember {
        object : AppearanceStore.Listener {
            override fun onAppearanceChanged() {
                mode = appearance.getThemeMode()
                dynamic = appearance.isDynamicColor()
            }
        }
    }
    DisposableEffect(appearance) {
        appearance.addListener(listener)
        onDispose { appearance.removeListener(listener) }
    }

    val versionText = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("")
    }
    val appLabel = remember { context.applicationInfo.loadLabel(context.packageManager).toString() }
    val appIcon = rememberAppIcon(context.packageName)

    PageColumn {
        BigTitle("设置")
        Text(
            "调整本软件的外观。功能开关在「应用」页签里按软件管理。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        SectionLabel("外观")
        TonalCard {
            Text(
                "主题模式",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ModeSegment(0, 3, "跟随系统", mode == AppearanceStore.ThemeMode.SYSTEM) {
                    mode = AppearanceStore.ThemeMode.SYSTEM
                    appearance.setThemeMode(AppearanceStore.ThemeMode.SYSTEM)
                }
                ModeSegment(1, 3, "浅色", mode == AppearanceStore.ThemeMode.LIGHT) {
                    mode = AppearanceStore.ThemeMode.LIGHT
                    appearance.setThemeMode(AppearanceStore.ThemeMode.LIGHT)
                }
                ModeSegment(2, 3, "深色", mode == AppearanceStore.ThemeMode.DARK) {
                    mode = AppearanceStore.ThemeMode.DARK
                    appearance.setThemeMode(AppearanceStore.ThemeMode.DARK)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ToggleCard(
            icon = Icons.Rounded.Palette,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "动态取色",
            desc = "使用壁纸颜色生成配色（Material You，Android 12+）；关闭后使用本软件的品牌配色。",
            checked = dynamic,
            onCheckedChange = {
                dynamic = it
                appearance.setDynamicColor(it)
            },
        )
        Spacer(Modifier.height(20.dp))
        SectionLabel("其他")
        TonalCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppBadge(appIcon, Modifier.size(52.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(appLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(2.dp))
                    Text("版本 $versionText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LinkCard(
            icon = Icons.Rounded.Code,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "项目主页",
            desc = REPO_DISPLAY,
            onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL))) } },
        )
        Spacer(Modifier.height(12.dp))
        RestartSystemUiCard()
    }
}

@Composable
private fun SingleChoiceSegmentedButtonRowScope.ModeSegment(index: Int, count: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    SegmentedButton(
        selected = selected,
        onClick = onClick,
        shape = SegmentedButtonDefaults.itemShape(index = index, count = count),
        label = { Text(label, maxLines = 1) },
    )
}