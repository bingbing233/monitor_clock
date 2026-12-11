package com.bing.monitorclock.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = BrandSecondary,
    secondary = BrandAccent,
    tertiary = GradientEnd,
    background = Color(0xFF12131A),
    surface = Color(0xFF1E202B),
    onPrimary = Color.White,
    onBackground = Color(0xFFECECF3),
    onSurface = Color(0xFFECECF3),
)

private val LightColorScheme = lightColorScheme(
    primary = BrandPrimary,
    secondary = BrandAccent,
    tertiary = BrandSecondary,
    background = SurfaceLight,
    surface = GlassWhite,
    onPrimary = Color.White,
    onBackground = InkPrimary,
    onSurface = InkPrimary,
    onSurfaceVariant = InkSecondary,
)

@Composable
fun MonitorClockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // 系统栏透明由 MainActivity 的 enableEdgeToEdge 负责（API 35 起已不能设置栏颜色）；
            // 此处只调整图标外观与对比度策略。
            val window = (view.context as Activity).window
            val controller = WindowCompat.getInsetsController(window, view)
            // 页面头部固定为紫色渐变（深色）→ 状态栏图标用浅色，与白色标题一致；
            // 页面底部为浅色渐变 → 导航栏图标用深色。深浅主题下背景一致，故不跟随 darkTheme。
            // 这里必须与 MainActivity 的 enableEdgeToEdge 保持一致，否则会覆盖沉浸式设置。
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = true
            // 关闭导航栏对比度强制，避免系统叠加半透明遮罩破坏沉浸效果（API 29+）。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
