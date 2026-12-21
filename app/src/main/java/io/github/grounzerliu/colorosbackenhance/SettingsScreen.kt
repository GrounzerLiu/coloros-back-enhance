package io.github.grounzerliu.colorosbackenhance

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val ADB_CMD = "adb logcat -s ColorBackProbe"
private val ConnectedGreen = Color(0xFF10B981)
private val WaitingAmber = Color(0xFFF59E0B)

@Composable
fun ColorBackScreen() {
    val context = LocalContext.current
    val store = remember { SettingsStore.get(context) }
    var probe by remember { mutableStateOf(store.getProbe()) }
    var fix by remember { mutableStateOf(store.getFix()) }
    var connected by remember { mutableStateOf(store.isConnected()) }
    var restarting by remember { mutableStateOf(false) }
    var restartMsg by remember { mutableStateOf<String?>(null) }
    var restartOk by remember { mutableStateOf<Boolean?>(null) }
    val listener = remember {
        object : SettingsStore.Listener {
            override fun onSettingsChanged() {
                probe = store.getProbe()
                fix = store.getFix()
                connected = store.isConnected()
            }
        }
    }
    DisposableEffect(store) {
        store.addListener(listener)
        onDispose { store.removeListener(listener) }
    }

    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to colors.primary.copy(alpha = if (dark) 0.22f else 0.15f),
                    0.42f to colors.background,
                    1f to colors.background,
                )
            )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(18.dp))
            Header()
            Spacer(Modifier.height(16.dp))
            StatusCard(connected, probe, fix)
            Spacer(Modifier.height(12.dp))
            RestartSystemUiCard(
                restarting = restarting,
                message = restartMsg,
                ok = restartOk,
                onRestart = {
                    restarting = true
                    restartOk = null
                    restartMsg = "正在请求 Root 权限并重启系统界面…"
                    try {
                        SystemUiRestarter.restart { success, text ->
                            restarting = false
                            restartOk = success
                            restartMsg = text
                            try {
                                Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
                            } catch (ignored: Throwable) {
                            }
                        }
                    } catch (t: Throwable) {
                        restarting = false
                        restartOk = false
                        restartMsg = "重启失败：$t"
                    }
                },
            )
            Spacer(Modifier.height(22.dp))
            SectionLabel("功能开关")
            ToggleCard(
                icon = Icons.Rounded.BugReport,
                tint = colors.primary,
                title = "运行时诊断日志",
                desc = "在 SystemUI 进程记录预测性返回分发与修复钩子的调用（日志标签 ColorBackProbe），只读诊断，不改变业务行为。",
                checked = probe,
                onCheckedChange = {
                    probe = it
                    store.setProbe(it)
                },
            )
            Spacer(Modifier.height(12.dp))
            ToggleCard(
                icon = Icons.Rounded.Swipe,
                tint = colors.secondary,
                title = "恢复应用内跟手动画",
                desc = "强制关闭应用预测进度开关，让 SystemUI 重新接管触摸指针，并逐帧向应用派发 onBackProgressed 进度。切换后需重启系统界面（或重启手机）生效。",
                checked = fix,
                onCheckedChange = {
                    fix = it
                    store.setFix(it)
                },
            )
            Spacer(Modifier.height(22.dp))
            SectionLabel("复现与取证")
            StepsCard(context)
            Spacer(Modifier.height(22.dp))
            Text(
                "v0.2.0 · libxposed API 102 · 推荐作用域：com.android.systemui（可改）",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun Header() {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Color(0xFF4338CA)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_brand_mark),
                contentDescription = null,
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                "ColorOS 返回增强",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onBackground,
            )
            Text(
                "应用内预测性返回 · 诊断与修复",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusCard(connected: Boolean, probe: Boolean, fix: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (connected) ConnectedGreen else WaitingAmber)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (connected) "LSPosed 已连接" else "LSPosed 未连接",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                    )
                    Text(
                        if (connected) "设置修改会实时同步到 LSPosed 框架配置"
                        else "请在 LSPosed 管理器启用本模块，再回到这里查看连接状态",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(if (probe) "诊断日志 开" else "诊断日志 关")
                StatusChip(if (fix) "修复 开" else "修复 关")
                StatusChip("作用域可改")
            }
        }
    }
}

@Composable
private fun StatusChip(text: String) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(50), color = colors.surfaceVariant) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
}

@Composable
private fun RestartSystemUiCard(
    restarting: Boolean,
    message: String?,
    ok: Boolean?,
    onRestart: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.tertiary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = colors.tertiary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("重启系统界面", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "更新模块或切换功能后用 Root 结束 SystemUI，约 2 秒后系统会自动拉起并重新加载本模块。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onRestart,
                enabled = !restarting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (restarting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (restarting) "正在重启…" else "使用 Root 重启系统界面")
                } else {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("使用 Root 重启系统界面")
                }
            }
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = when (ok) {
                        true -> ConnectedGreen
                        false -> colors.error
                        null -> colors.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun ToggleCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Spacer(Modifier.height(4.dp))
                Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun StepsCard(context: Context) {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val copy: () -> Unit = {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("adb", ADB_CMD))
                Toast.makeText(context.applicationContext, "已复制命令", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context.applicationContext, "无法访问剪贴板", Toast.LENGTH_SHORT).show()
            }
        } catch (t: Throwable) {
            Toast.makeText(context.applicationContext, "复制失败：${t.message}", Toast.LENGTH_SHORT).show()
        }
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            StepRow("1", "在 LSPosed 管理器启用「ColorOS 返回增强」。推荐作用域只勾选 com.android.systemui；模块作用域可自由增删，但修复只在 SystemUI 进程生效。首次启用后重启一次手机；日常更新模块或切换开关后点上方「使用 Root 重启系统界面」即可。")
            Spacer(Modifier.height(10.dp))
            StepRow("2", "打开实现了 OnBackAnimationCallback 的应用，从屏幕最左或最右边缘向屏幕内慢慢滑 1~2 厘米，停顿一下再松手；也可滑回边缘取消。观察应用的跟手动画是否恢复。")
            Spacer(Modifier.height(10.dp))
            StepRow("3", "电脑连接手机后执行下面命令并复现，即可看到 ColorBackProbe 诊断日志：")
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (dark) Color(0xFF0F172A) else Color(0xFF111827),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        ADB_CMD,
                        color = Color(0xFFE2E8F0),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = copy, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "复制命令",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "完整抓取：adb logcat -d -v time > back.log",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun StepRow(index: String, text: String) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                index,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onPrimaryContainer,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
