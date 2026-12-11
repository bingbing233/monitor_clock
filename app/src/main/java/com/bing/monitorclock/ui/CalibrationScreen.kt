package com.bing.monitorclock.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bing.monitorclock.model.VisionMode
import com.bing.monitorclock.ui.components.AppBackground
import com.bing.monitorclock.ui.components.ColumnSpacer
import com.bing.monitorclock.ui.components.GlassCard
import com.bing.monitorclock.ui.components.PrimaryButton
import com.bing.monitorclock.ui.components.SpacerW
import com.bing.monitorclock.ui.components.TopBar
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.viewmodel.FocusViewModel

@Composable
fun CalibrationScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    // 进入校准页启动取景自检，离开时停止分析、回到纯预览。
    LaunchedEffect(vm.cameraPermissionGranted, vm.visionMode) {
        // POSE 与 HYBRID 都依赖姿态关键点，均需启动取景自检。
        if (vm.usesPose && vm.cameraPermissionGranted) {
            vm.startCalibration()
        }
    }
    DisposableEffect(Unit) {
        onDispose { vm.stopCalibration() }
    }

    AppBackground {
        Column(modifier = modifier.fillMaxSize()) {
            TopBar("摄像头校准", onBack = { vm.navigate(com.bing.monitorclock.model.Screen.Setup) })

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                // 摄像头预览（POSE 模式为真实 CameraX 画面；MOCK 模式为模拟占位）
                com.bing.monitorclock.ui.components.CameraPreview(
                    vm = vm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    overlay = {
                        // 取景框（仅作为构图参考）
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                            val stroke = Stroke(width = 3.dp.toPx())
                            val w = size.width
                            val h = size.height
                            val radius = CornerRadius(8.dp.toPx())
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.7f),
                                topLeft = Offset(w * 0.18f, h * 0.12f),
                                size = androidx.compose.ui.geometry.Size(w * 0.64f, h * 0.76f),
                                cornerRadius = radius,
                                style = stroke
                            )
                        }
                        Row(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                when (vm.visionMode) {
                                    VisionMode.MOCK -> "模拟预览 · Demo 模式"
                                    VisionMode.GEMMA -> "前置摄像头 · Gemma 语义"
                                    VisionMode.POSE, VisionMode.HYBRID -> "前置摄像头 · 姿态识别"
                                },
                                color = Color.White,
                                fontSize = 11.sp
                            )
                        }
                    }
                )

                ColumnSpacer(16)

                // 实时取景自检（POSE / HYBRID 依赖姿态关键点）
                if (vm.usesPose) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CheckCircle, null,
                                    tint = if (vm.framing.ready) Color(0xFF17A673) else Color(0xFFE08A2E),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    if (vm.framing.ready) "取景自检通过" else "取景自检未通过",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color(0xFF1F2430)
                                )
                            }
                            ColumnSpacer(12)
                            Row(Modifier.fillMaxWidth()) {
                                vm.framing.items().forEachIndexed { index, (label, visible) ->
                                    val tint = if (visible) Color(0xFF17A673) else Color(0xFFB8BCC8)
                                    Column(
                                        Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            if (visible) Icons.Rounded.CheckCircle else Icons.Rounded.VisibilityOff,
                                            null,
                                            tint = tint,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        ColumnSpacer(4)
                                        Text(label, fontSize = 12.sp, color = if (visible) Color(0xFF2E7D5B) else InkSecondary)
                                    }
                                    if (index < vm.framing.items().size - 1) {
                                        Spacer(Modifier.size(4.dp))
                                    }
                                }
                            }
                            ColumnSpacer(12)
                            Text(vm.framing.tip, fontSize = 13.sp, color = Color(0xFF5A5F73), lineHeight = 19.sp)
                        }
                    }
                    ColumnSpacer(12)
                }

                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lightbulb, null, tint = Color(0xFF6C5CE7))
                            Spacer(Modifier.size(8.dp))
                            Text("摆放建议", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1F2430))
                        }
                        ColumnSpacer(10)
                        listOf(
                            "把手机放高/放远一点，让上半身和双手一起入镜",
                            "仅需看到脸部、双肩和任意一只手腕即可开始",
                            "桌面坐姿常见问题是只拍到脸——此时请抬高或后移手机",
                            "光线充足、背景简洁可提升识别稳定度"
                        ).forEach {
                            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    null,
                                    tint = Color(0xFF17A673),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(it, fontSize = 13.sp, color = InkSecondary)
                            }
                        }
                    }
                }

                ColumnSpacer(24)
                PrimaryButton(
                    "开始监督",
                    enabled = vm.calibrationPassed,
                    onClick = { vm.startFocus() }
                )
                if (vm.usesPose && !vm.framing.ready) {
                    ColumnSpacer(8)
                    TextButton(onClick = { vm.startFocus(force = true) }) {
                        Text("取景未达标仍要开始（识别可能失效）", fontSize = 13.sp, color = Color(0xFFB0542E))
                    }
                }
                ColumnSpacer(20)
            }
        }
    }
}