package io.github.grounzerliu.colorosbackenhance.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

import io.github.grounzerliu.colorosbackenhance.AppearanceStore
import io.github.grounzerliu.colorosbackenhance.ColorBackTheme
import io.github.grounzerliu.colorosbackenhance.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 应用根。页签切换使用 Material 的淡入缩放（fade through）；应用详情是覆盖在列表之上的独立页面，
 * 自带滑入滑出动画，预测性返回时列表始终留在下方可见（shared axis 风格）。
 */
@Composable
fun ColorBackApp() {
    val context = LocalContext.current
    val appearance = remember { AppearanceStore.get(context) }
    var mode by remember { mutableStateOf(appearance.getThemeMode()) }
    var dynamic by remember { mutableStateOf(appearance.isDynamicColor()) }
    val appearanceListener = remember {
        object : AppearanceStore.Listener {
            override fun onAppearanceChanged() {
                mode = appearance.getThemeMode()
                dynamic = appearance.isDynamicColor()
            }
        }
    }
    DisposableEffect(appearance) {
        appearance.addListener(appearanceListener)
        onDispose { appearance.removeListener(appearanceListener) }
    }

    ColorBackTheme(mode = mode, dynamicColor = dynamic) {
        val store = remember { SettingsStore.get(context) }
        val scope = rememberCoroutineScope()
        var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
        var detailPkg by rememberSaveable { mutableStateOf<String?>(null) }
        // 0 = 详情完全显示，1 = 详情完全移出屏幕右侧。
        val detailOffset = remember { Animatable(1f) }

        LaunchedEffect(detailPkg) {
            if (detailPkg != null) {
                detailOffset.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
            }
        }

        PredictiveBackHandler(enabled = detailPkg != null) { progress ->
            try {
                progress.collect { event -> detailOffset.snapTo(event.progress.coerceIn(0f, 1f)) }
                detailOffset.animateTo(1f, tween(200))
                detailPkg = null
            } catch (e: CancellationException) {
                detailOffset.animateTo(0f, tween(220))
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Column(Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        // Material fade-through：旧页先淡出，新页稍后淡入并放大，避免两张页面互相透视。
                        (fadeIn(tween(210, delayMillis = 90)) +
                                scaleIn(tween(210, delayMillis = 90), initialScale = 0.92f)) togetherWith
                                fadeOut(tween(120))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            // 详情打开时列表后退一点并略微缩小，形成层次。
                            val depth = 1f - detailOffset.value
                            scaleX = 1f - 0.05f * depth
                            scaleY = 1f - 0.05f * depth
                            translationX = -size.width * 0.04f * depth
                        },
                    label = "tabs",
                ) { stateTab ->
                    when (stateTab) {
                        MainTab.HOME -> HomeScreen(store)
                        MainTab.APPS -> AppsScreen(
                            store = store,
                            onOpenApp = { pkg -> detailPkg = pkg },
                        )
                        MainTab.SETTINGS -> SettingsScreen(store = store, appearance = appearance)
                    }
                }
                AnimatedVisibility(
                    visible = detailPkg == null,
                    enter = slideInVertically(tween(220)) { it } + fadeIn(tween(220)),
                    exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(180)),
                ) {
                    MainNavigationBar(selected = tab, onSelect = { tab = it })
                }
            }

            val pkg = detailPkg
            if (pkg != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = detailOffset.value
                            translationX = size.width * p
                            val scale = 0.97f + 0.03f * (1f - p)
                            scaleX = scale
                            scaleY = scale
                        }
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    AppDetailScreen(
                        store = store,
                        pkg = pkg,
                        onBack = {
                            scope.launch {
                                detailOffset.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
                                detailPkg = null
                            }
                        },
                        onOpenApp = { next ->
                            if (next != pkg) {
                                detailPkg = next
                            }
                        },
                    )
                }
            }
        }
    }
}