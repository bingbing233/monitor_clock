package com.bing.monitorclock.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.bing.monitorclock.model.Screen
import com.bing.monitorclock.viewmodel.FocusViewModel

/** 轻量导航：根据 ViewModel 中的当前屏幕路由到对应页面。 */
@Composable
fun AppNavigation(vm: FocusViewModel, modifier: Modifier = Modifier) {
    // 首页之外的页面支持系统返回键。
    if (vm.screen != Screen.Home) {
        BackHandler { vm.navigateBack() }
    }

    when (vm.screen) {
        Screen.Home -> HomeScreen(vm, modifier)
        Screen.Setup -> FocusSetupScreen(vm, modifier)
        Screen.Calibration -> CalibrationScreen(vm, modifier)
        Screen.Focus -> FocusScreen(vm, modifier)
        Screen.Result -> FocusResultScreen(vm, modifier)
        Screen.History -> HistoryScreen(vm, modifier)
        Screen.Settings -> SettingsScreen(vm, modifier)
        Screen.ModelManager -> ModelManagerScreen(vm, modifier)
    }
}
