package com.bing.monitorclock.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bing.monitorclock.model.Screen
import com.bing.monitorclock.ui.components.AppBackground
import com.bing.monitorclock.ui.components.ColumnSpacer
import com.bing.monitorclock.ui.components.GlassCard
import com.bing.monitorclock.ui.components.PrimaryButton
import com.bing.monitorclock.ui.components.SectionTitle
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.ui.theme.StatusNormal
import com.bing.monitorclock.viewmodel.FocusViewModel

@Composable
fun FocusResultScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    val s = vm.summary
    var visible by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { visible = true }
    val scale by animateFloatAsState(if (visible) 1f else 0.6f, tween(400))

    AppBackground {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ColumnSpacer(30)
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = StatusNormal,
                modifier = Modifier.size(80.dp).scale(scale)
            )
            ColumnSpacer(16)
            Text("专注完成！", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            ColumnSpacer(6)
            Text("又向目标迈进了一步", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)

            ColumnSpacer(28)

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp)) {
                    SectionTitle("本次数据")
                    ColumnSpacer(12)
                    s?.let {
                        ResultRow("计划专注", it.plannedSec.formatDuration())
                        ResultRow("实际专注", it.actualSec.formatDuration())
                        ResultRow("有效专注", it.effectiveSec.formatDuration(), highlight = true)
                        ResultRow("分心次数", "${it.distractionCount} 次")
                        ResultRow("暂停次数", "${it.pauseCount} 次")
                    }
                }
            }

            ColumnSpacer(24)
            PrimaryButton(
                text = "再来一次",
                onClick = { vm.prepareFocus() },
                icon = Icons.Rounded.Refresh
            )
            ColumnSpacer(12)
            androidx.compose.material3.TextButton(onClick = { vm.navigate(Screen.Home) }) {
                Text("返回首页", color = Color.White, fontSize = 14.sp)
            }
            ColumnSpacer(20)
        }
    }
}

@Composable
private fun ResultRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp)
    ) {
        Text(label, Modifier.weight(1f), color = InkSecondary, fontSize = 14.sp)
        Text(
            value,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            color = if (highlight) Color(0xFF17A673) else Color(0xFF1F2430),
            fontSize = 15.sp
        )
    }
}

private fun Long.formatDuration(): String = "${this / 60} 分 ${this % 60} 秒"
