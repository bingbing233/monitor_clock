package com.bing.monitorclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bing.monitorclock.model.Screen
import com.bing.monitorclock.ui.components.AppBackground
import com.bing.monitorclock.ui.components.ColumnSpacer
import com.bing.monitorclock.ui.components.GlassCard
import com.bing.monitorclock.ui.components.PrimaryButton
import com.bing.monitorclock.ui.components.SpacerW
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.viewmodel.FocusViewModel

@Composable
fun HomeScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    val todayMinutes = vm.sessions.sumOf { it.actualDurationSec } / 60

    AppBackground {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // 顶部品牌 + 入口
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .size(44.dp)
                        .background(Color.White.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("盯", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                SpacerW(12)
                Column(Modifier.weight(1f)) {
                    Text("盯盯", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("本地 AI 自律监督 · 保护隐私", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                }
                IconButton(onClick = { vm.navigate(Screen.History) }) {
                    Icon(Icons.Rounded.History, "历史记录", tint = Color.White)
                }
                IconButton(onClick = { vm.navigate(Screen.Settings) }) {
                    Icon(Icons.Rounded.Settings, "设置", tint = Color.White)
                }
            }

            ColumnSpacer(28)

            // 今日数据卡片
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("今日专注", color = InkSecondary, fontSize = 14.sp)
                    ColumnSpacer(6)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(todayMinutes.toString(), color = Color(0xFF1F2430), fontSize = 52.sp, fontWeight = FontWeight.Bold)
                        SpacerW(8)
                        Text("分钟", color = InkSecondary, fontSize = 16.sp, modifier = Modifier.padding(bottom = 10.dp))
                    }
                    ColumnSpacer(16)
                    androidx.compose.material3.HorizontalDivider(color = Color(0xFFEDEAF7))
                    ColumnSpacer(16)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatItem("今日完成", "${vm.sessions.size} 次")
                        StatItem("累计分心", "${vm.sessions.sumOf { it.distractionCount }} 次")
                        StatItem("平均时长", if (vm.sessions.isEmpty()) "0 分" else "${todayMinutes / vm.sessions.size} 分")
                    }
                }
            }

            ColumnSpacer(28)

            // 开始专注
            PrimaryButton(
                text = "开始专注",
                onClick = { vm.prepareFocus() },
                icon = Icons.Rounded.PlayArrow,
                modifier = Modifier.fillMaxWidth()
            )

            ColumnSpacer(14)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SecondaryEntry("历史记录", Icons.Rounded.History, Modifier.weight(1f)) { vm.navigate(Screen.History) }
                SecondaryEntry("监督设置", Icons.Rounded.Settings, Modifier.weight(1f)) { vm.navigate(Screen.Settings) }
            }

            ColumnSpacer(28)

            // 产品说明
            GlassCard(modifier = Modifier.fillMaxWidth(), alpha = 0.75f) {
                Column(Modifier.padding(18.dp)) {
                    Text("如何使用", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1F2430))
                    ColumnSpacer(8)
                    listOf(
                        "1. 将手机竖直放在桌面支架上",
                        "2. 前置摄像头对准自己的上半身",
                        "3. 设置专注时长后开始监督",
                        "4. 持续玩手机时会收到温和语音提醒"
                    ).forEach {
                        Text(it, fontSize = 13.sp, color = InkSecondary, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }

            ColumnSpacer(24)
            Text(
                "所有画面仅在设备本地处理，不上传、不保存。",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF1F2430))
        ColumnSpacer(2)
        Text(label, fontSize = 12.sp, color = InkSecondary)
    }
}

@Composable
private fun SecondaryEntry(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier
            .size(height = 56.dp, width = 150.dp)
            .background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(16.dp)),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = Color(0xFF1F2430)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        SpacerW(8)
        Text(label, fontSize = 14.sp)
    }
}
