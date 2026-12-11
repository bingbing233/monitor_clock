package com.bing.monitorclock.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bing.monitorclock.model.Behavior
import com.bing.monitorclock.model.BehaviorState
import com.bing.monitorclock.model.FocusPhase
import com.bing.monitorclock.ui.components.AppBackground
import com.bing.monitorclock.ui.components.BehaviorChip
import com.bing.monitorclock.ui.components.ColumnSpacer
import com.bing.monitorclock.ui.components.CountdownText
import com.bing.monitorclock.ui.components.GlassCard
import com.bing.monitorclock.ui.components.SectionTitle
import com.bing.monitorclock.ui.components.SpacerW
import com.bing.monitorclock.ui.components.behaviorColor
import com.bing.monitorclock.ui.components.behaviorIcon
import com.bing.monitorclock.ui.components.stateColor
import com.bing.monitorclock.ui.theme.BrandPrimary
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.viewmodel.FocusViewModel

@Composable
fun FocusScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    val snapshot = vm.behaviorSnapshot
    val paused = vm.focusPhase == FocusPhase.PAUSED
    var showDemoPanel by remember { mutableStateOf(false) }
    val thresholdMs = vm.settings.phoneReminderSec * 1_000L
    val progress = (snapshot.phoneUseAccumMs.toFloat() / thresholdMs).coerceIn(0f, 1f)

    AppBackground {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // 顶部状态栏
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(if (paused) "监督已暂停" else "专注监督中", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                com.bing.monitorclock.ui.components.StatusBadge(state = snapshot.state)
            }

            ColumnSpacer(12)

            // 摄像头预览（POSE 模式为真实 CameraX 画面）
            com.bing.monitorclock.ui.components.CameraPreview(
                vm = vm,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                overlay = {
                    // 录角标
                    Row(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(if (paused) Color.Gray else Color(0xFFFF5A5A)))
                        SpacerW(6)
                        Text(
                            if (paused) "已暂停" else when (vm.visionMode) {
                                com.bing.monitorclock.model.VisionMode.POSE -> "姿态识别中"
                                com.bing.monitorclock.model.VisionMode.GEMMA -> "Gemma 语义识别中"
                                com.bing.monitorclock.model.VisionMode.HYBRID -> "融合识别中"
                                com.bing.monitorclock.model.VisionMode.MOCK -> "模拟采集中"
                            },
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }
                    // 当前行为角标（右下）
                    Row(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val behavior = snapshot.lastResult?.behavior ?: Behavior.UNCERTAIN
                        Icon(behaviorIcon(behavior), null, tint = behaviorColor(behavior), modifier = Modifier.size(14.dp))
                        SpacerW(4)
                        Text(behavior.label, color = Color.White, fontSize = 11.sp)
                    }
                }
            )

            ColumnSpacer(16)

            // 计时 + 状态
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("剩余专注时间", color = InkSecondary, fontSize = 13.sp)
                    CountdownText(vm.remainingSec, paused = paused)
                    ColumnSpacer(8)
                    if (paused) {
                        Text("⏸ 已暂停（摄像头与推理已停止）", color = com.bing.monitorclock.ui.theme.StatusPaused, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        com.bing.monitorclock.ui.components.StatusBadge(snapshot.state)
                    }
                }
            }

            ColumnSpacer(12)

            // 识别详情
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    SectionTitle("AI 识别结果")
                    ColumnSpacer(10)
                    val result = snapshot.lastResult
                    if (result == null) {
                        Text("等待首帧识别…", color = InkSecondary, fontSize = 13.sp)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(behaviorIcon(result.behavior), null, tint = behaviorColor(result.behavior), modifier = Modifier.size(20.dp))
                            SpacerW(8)
                            Text("当前行为：", color = InkSecondary, fontSize = 14.sp)
                            Text(result.behavior.label, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = behaviorColor(result.behavior))
                        }
                        ColumnSpacer(6)
                        Text("判断依据：${result.reason}", color = InkSecondary, fontSize = 12.sp)
                        ColumnSpacer(6)
                        Text("置信度参考：${(result.confidence * 100).toInt()}%（仅供参考）", color = InkSecondary, fontSize = 12.sp)
                    }

                    ColumnSpacer(14)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("分心累计", fontSize = 12.sp, color = InkSecondary)
                        SpacerW(8)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = stateColor(snapshot.state),
                            trackColor = Color(0xFFEDEAF7)
                        )
                        SpacerW(8)
                        Text("${snapshot.phoneUseAccumMs / 1000}s / ${vm.settings.phoneReminderSec}s", fontSize = 12.sp, color = InkSecondary)
                    }
                }
            }

            // 提醒横幅
            AnimatedVisibility(visible = vm.reminderText.isNotEmpty()) {
                ColumnSpacer(12)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFE5484D).copy(alpha = 0.12f))
                        .border(1.dp, Color(0xFFE5484D).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔔", fontSize = 20.sp)
                    SpacerW(10)
                    Text(vm.reminderText, color = Color(0xFFC5383D), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            ColumnSpacer(12)

            // 识别模式切换
            GlassCard(Modifier.fillMaxWidth(), alpha = 0.85f) {
                Column(Modifier.padding(16.dp)) {
                    SectionTitle("识别模式")
                    ColumnSpacer(6)
                    Text(
                        if (vm.gemmaEnabled)
                            "姿态：实时但无法识别手机物体；Gemma：端侧语义复核（需下载模型）；融合：姿态判不出时低频调用 Gemma。"
                        else
                            "端侧模型功能默认关闭，当前仅提供姿态识别与模拟演示。如需 Gemma 语义 / 融合识别，请在「设置 → 端侧模型功能」开启。",
                        color = InkSecondary, fontSize = 12.sp, lineHeight = 17.sp
                    )
                    ColumnSpacer(10)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        vm.availableVisionModes.forEach { mode ->
                            val selected = vm.visionMode == mode
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = { vm.switchVisionMode(mode) },
                                label = { Text(mode.label, fontSize = 12.sp) },
                                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF6C5CE7).copy(alpha = 0.18f),
                                    selectedLabelColor = Color(0xFF5344C4)
                                )
                            )
                        }
                    }
                    if (
                        vm.visionMode != com.bing.monitorclock.model.VisionMode.MOCK && !vm.cameraReady
                    ) {
                        ColumnSpacer(6)
                        Text("摄像头未就绪，请授权摄像头权限。", color = Color(0xFFC5383D), fontSize = 12.sp)
                    }

                    // Gemma 状态与手动复核（仅模型功能开启且切到相关模式时显示）
                    if (
                        vm.gemmaEnabled &&
                        (vm.visionMode == com.bing.monitorclock.model.VisionMode.GEMMA ||
                            vm.visionMode == com.bing.monitorclock.model.VisionMode.HYBRID)
                    ) {
                        ColumnSpacer(10)
                        Text(
                            "Gemma 后端：${vm.gemmaStatus.backend.name} · ${if (vm.gemmaStatus.ready) "就绪" else "未就绪"}"
                                + " · 已推理 ${vm.gemmaStatus.inferenceCount} 次",
                            color = Color(0xFF5344C4), fontSize = 12.sp
                        )
                        if (vm.gemmaReviewText.isNotEmpty()) {
                            ColumnSpacer(4)
                            Text("最近复核：${vm.gemmaReviewText}", color = InkSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                        ColumnSpacer(6)
                        TextButton(onClick = { vm.testGemmaReview() }, enabled = !vm.gemmaReviewing) {
                            Text(
                                if (vm.gemmaReviewing) "复核中…" else "手动触发 Gemma 复核",
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            ColumnSpacer(12)

            // Demo 行为切换面板
            GlassCard(Modifier.fillMaxWidth(), alpha = 0.7f) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("🎮 演示控制台", Modifier.weight(1f))
                        Text("DEMO", fontSize = 10.sp, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(BrandPrimary).padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    ColumnSpacer(6)
                    Text("点击切换模拟行为，观察状态机与提醒流程", color = InkSecondary, fontSize = 12.sp)
                    ColumnSpacer(12)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Behavior.READING, Behavior.WRITING, Behavior.COMPUTER_WORK).forEach { b ->
                            BehaviorChip(b, snapshot.lastResult?.behavior == b, { vm.injectBehavior(b) }, Modifier.weight(1f))
                        }
                    }
                    ColumnSpacer(8)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Behavior.PHONE_USE, Behavior.ABSENT, Behavior.UNCERTAIN).forEach { b ->
                            BehaviorChip(b, snapshot.lastResult?.behavior == b, { vm.injectBehavior(b) }, Modifier.weight(1f))
                        }
                    }
                    ColumnSpacer(12)
                    Button(
                        onClick = { vm.toggleDemo() },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6C5CE7).copy(alpha = 0.15f), contentColor = Color(0xFF5344C4)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (vm.isDemoRunning) "停止自动演示" else "▶ 播放自动演示（完整流程）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    ColumnSpacer(8)
                    Button(
                        onClick = { vm.testReminder() },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623).copy(alpha = 0.18f), contentColor = Color(0xFFB97500)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("🔔 测试提醒（验证语音 / 振动弹窗）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            ColumnSpacer(16)

            // 操作按钮
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { if (paused) vm.resumeFocus() else vm.pauseFocus() },
                    modifier = Modifier.weight(1f).height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6C5CE7).copy(alpha = 0.12f), contentColor = Color(0xFF5344C4)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, modifier = Modifier.size(18.dp))
                    SpacerW(6)
                    Text(if (paused) "恢复" else "暂停", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { vm.finishNow() },
                    modifier = Modifier.weight(1f).height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE5484D).copy(alpha = 0.12f), contentColor = Color(0xFFC5383D)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(18.dp))
                    SpacerW(6)
                    Text("结束", fontWeight = FontWeight.SemiBold)
                }
            }

            ColumnSpacer(20)
        }

        // 静音/振动模式下的提醒弹窗：振动已在 ReminderManager 中触发。
        vm.reminderDialog?.let { message ->
            AlertDialog(
                onDismissRequest = { vm.dismissReminderDialog() },
                icon = { Text("📳", fontSize = 28.sp) },
                title = { Text("别分心啦", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(message, fontSize = 16.sp)
                        ColumnSpacer(8)
                        Text(
                            "当前设备静音或已关闭声音，已改用振动提醒你。",
                            fontSize = 13.sp,
                            color = InkSecondary
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { vm.dismissReminderDialog() }) {
                        Text("知道了，继续专注")
                    }
                },
                containerColor = Color.White
            )
        }
    }
}
