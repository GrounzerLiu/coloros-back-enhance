package io.github.grounzerliu.colorosbackenhance.ui

import android.os.Build

import io.github.grounzerliu.colorosbackenhance.ModuleCatalog

/** 应用版本与模块适配版本的对比结果。 */
data class AppVersionInfo(
    val installedLabel: String,
    val supportedLabel: String,
    val shortSupportedLabel: String,
    val matches: Boolean,
)

/** 读取已安装版本并与 ModuleCatalog 里记录的适配版本对比。 */
fun checkAppVersion(context: android.content.Context, spec: ModuleCatalog.AppSpec): AppVersionInfo {
    val info = runCatching {
        context.packageManager.getPackageInfo(spec.pkg, 0)
    }.getOrNull()
    if (spec.testedBuildPrefix != null) {
        val build = Build.DISPLAY ?: ""
        val pkgVersion = info?.versionName ?: ""
        val installed = listOf(build, pkgVersion).filter { it.isNotBlank() }.joinToString(" · ")
        val supported = "ColorOS " + spec.testedBuildPrefix.substringAfter('_') + " · " + spec.testedVersionName
        return AppVersionInfo(
            installedLabel = installed.ifBlank { "未知" },
            supportedLabel = supported,
            shortSupportedLabel = "ColorOS " + spec.testedBuildPrefix.substringAfter('_'),
            matches = build.startsWith(spec.testedBuildPrefix),
        )
    }
    val installedVersion = info?.versionName ?: ""
    val installedCode = info?.longVersionCode ?: -1L
    val installedLabel = when {
        installedVersion.isBlank() -> "未安装"
        installedCode > 0 -> "$installedVersion ($installedCode)"
        else -> installedVersion
    }
    val supported = spec.testedVersionName +
            if (spec.testedVersionCode > 0) " (${spec.testedVersionCode})" else ""
    return AppVersionInfo(
        installedLabel = installedLabel,
        supportedLabel = supported,
        shortSupportedLabel = supported,
        matches = info != null && spec.testedVersionCode > 0 && installedCode == spec.testedVersionCode,
    )
}