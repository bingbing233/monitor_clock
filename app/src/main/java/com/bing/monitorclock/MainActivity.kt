package com.bing.monitorclock

import android.os.Bundle
import androidx.activity.ComponentActivity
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
        enableEdgeToEdge()
        setContent {
            MonitorClockTheme {
                val vm: FocusViewModel = viewModel()
                vm.seedDemoSessionsIfNeeded()
                AppNavigation(vm, Modifier.fillMaxSize())
            }
        }
    }
}
