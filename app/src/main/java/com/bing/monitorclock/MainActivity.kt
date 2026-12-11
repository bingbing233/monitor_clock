package com.bing.monitorclock

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bing.monitorclock.ui.AppNavigation
import com.bing.monitorclock.ui.theme.MonitorClockTheme
import com.bing.monitorclock.viewmodel.FocusViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沉浸式：系统栏透明，渐变背景延伸到底层。
        // 顶部是紫色渐变（深色）→ 状态栏用浅色图标；底部是浅色渐变 → 导航栏用深色图标。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            MonitorClockTheme {
                val vm: FocusViewModel = viewModel()
                vm.seedDemoSessionsIfNeeded()
                AppNavigation(vm, Modifier.fillMaxSize())
            }
        }
    }
}
