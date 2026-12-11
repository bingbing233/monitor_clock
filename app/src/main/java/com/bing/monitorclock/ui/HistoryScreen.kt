package com.bing.monitorclock.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bing.monitorclock.model.FocusSession
import com.bing.monitorclock.ui.components.AppBackground
import com.bing.monitorclock.ui.components.ColumnSpacer
import com.bing.monitorclock.ui.components.GlassCard
import com.bing.monitorclock.ui.components.SectionTitle
import com.bing.monitorclock.ui.components.SpacerW
import com.bing.monitorclock.ui.components.TopBar
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.viewmodel.FocusViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    AppBackground {
        Column(modifier = modifier.fillMaxSize()) {
            TopBar("历史记录", onBack = { vm.navigate(com.bing.monitorclock.model.Screen.Home) })

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text("共 ${vm.sessions.size} 条专注记录", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                ColumnSpacer(12)

                if (vm.sessions.isEmpty()) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.History, null, tint = InkSecondary, modifier = Modifier.size(44.dp))
                            ColumnSpacer(12)
                            Text("还没有专注记录", color = InkSecondary, fontSize = 14.sp)
                        }
                    }
                } else {
                    vm.sessions.forEach { session ->
                        SessionCard(session)
                        ColumnSpacer(12)
                    }
                }
                ColumnSpacer(16)
                Text(
                    "仅保存时间统计，不保存摄像头画面。",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

@Composable
private fun SessionCard(session: FocusSession) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    null,
                    tint = Color(0xFF17A673),
                    modifier = Modifier.size(20.dp)
                )
                SpacerW(8)
                Text(formatDate(session.startTime), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color(0xFF1F2430))
            }
            ColumnSpacer(12)
            Row(Modifier.fillMaxWidth()) {
                HistoryStat("实际专注", session.actualMinutesText, Modifier.weight(1f))
                HistoryStat("分心", "${session.distractionCount} 次", Modifier.weight(1f))
                HistoryStat("暂停", "${session.pauseCount} 次", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HistoryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1F2430))
        ColumnSpacer(2)
        Text(label, fontSize = 11.sp, color = InkSecondary)
    }
}

private fun formatDate(ts: Long): String {
    val fmt = SimpleDateFormat("MM月dd日 HH:mm", Locale.getDefault())
    return fmt.format(Date(ts))
}
