package com.bing.monitorclock.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bing.monitorclock.model.Screen
import com.bing.monitorclock.ui.components.AppBackground
import com.bing.monitorclock.ui.components.ColumnSpacer
import com.bing.monitorclock.ui.components.GlassCard
import com.bing.monitorclock.ui.components.PrimaryButton
import com.bing.monitorclock.ui.components.SpacerW
import com.bing.monitorclock.ui.components.TopBar
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.viewmodel.FocusViewModel

/** 端侧模型管理页：查看/下载/删除 Gemma 模型，显示设备兼容性。 */
@Composable
fun ModelManagerScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    val modelState by vm.gemmaModelManager.state.collectAsStateWithLifecycle()
    val gemmaStatus = vm.gemmaStatus
    val ramMb = vm.gemmaModelManager.deviceTotalRamMb()
    val meetsRam = vm.gemmaModelManager.deviceMeetsRequirement()

    // 模型功能默认关闭：即使被深层导航进入，也不展示下载/管理入口。
    if (!vm.gemmaEnabled) {
        AppBackground {
            Column(modifier = modifier.fillMaxSize()) {
                TopBar("端侧模型", onBack = { vm.navigate(Screen.Settings) })
                GlassCard(Modifier.fillMaxWidth().padding(20.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Text("端侧模型功能未开启", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF1F2430))
                        ColumnSpacer(10)
                        Text(
                            "为节省资源，端侧模型功能默认关闭。请先在「设置 → 端侧模型功能」开启后，再下载与管理 Gemma 模型。",
                            fontSize = 13.sp, color = InkSecondary, lineHeight = 19.sp
                        )
                    }
                }
            }
        }
        return
    }

    AppBackground {
        Column(modifier = modifier.fillMaxSize()) {
            TopBar("端侧模型", onBack = { vm.navigate(Screen.Settings) })

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                // 设备兼容性
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (meetsRam) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                                null,
                                tint = if (meetsRam) Color(0xFF17A673) else Color(0xFFE08A2E),
                                modifier = Modifier.size(20.dp)
                            )
                            SpacerW(8)
                            Text("设备兼容性", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1F2430))
                        }
                        ColumnSpacer(10)
                        Text("当前内存：${ramMb / 1024} GB（Gemma 3n E2B 建议 8GB+）", fontSize = 13.sp, color = InkSecondary)
                        ColumnSpacer(4)
                        Text(
                            if (meetsRam) "设备满足真实推理门槛，可下载模型体验本地多模态识别。"
                            else "内存低于推荐门槛：仍可下载，但真实推理可能无法加载，届时自动降级为模拟推理。",
                            fontSize = 13.sp, color = InkSecondary, lineHeight = 19.sp
                        )
                    }
                }

                ColumnSpacer(16)

                // 模型卡片
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("Gemma 3n E2B (int4)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF1F2430))
                        ColumnSpacer(6)
                        Text("多模态视觉语言模型 · 约 3.66 GB · 需接受 HuggingFace 使用条款", fontSize = 12.sp, color = InkSecondary)
                        ColumnSpacer(14)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when {
                                    modelState.installed -> "状态：已下载"
                                    modelState.downloading -> "状态：${modelState.lastAction}"
                                    else -> "状态：未下载"
                                },
                                fontSize = 13.sp,
                                color = if (modelState.installed) Color(0xFF17A673) else Color(0xFF5A5F73),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        ColumnSpacer(8)

                        if (modelState.downloading) {
                            LinearProgressIndicator(
                                progress = { modelState.progress / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFF6C5CE7)
                            )
                            ColumnSpacer(6)
                            Text("${modelState.progress}% · 约 ${modelState.downloadedBytes / 1024 / 1024} MB", fontSize = 12.sp, color = InkSecondary)
                        }

                        modelState.error?.let {
                            ColumnSpacer(6)
                            Text(it, fontSize = 12.sp, color = Color(0xFFC0392B))
                        }

                        ColumnSpacer(14)
                        when {
                            modelState.installed -> {
                                Row {
                                    TextButton(onClick = {
                                        vm.gemmaModelManager.deleteModel()
                                        vm.switchVisionMode(com.bing.monitorclock.model.VisionMode.POSE)
                                    }) {
                                        Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp))
                                        SpacerW(4)
                                        Text("删除模型", fontSize = 13.sp, color = Color(0xFFC0392B))
                                    }
                                }
                            }
                            modelState.downloading -> {
                                TextButton(onClick = { vm.gemmaModelManager.cancelDownload() }) {
                                    Text("取消下载", fontSize = 13.sp, color = Color(0xFFC0392B))
                                }
                            }
                            else -> {
                                PrimaryButton(
                                    text = "下载模型",
                                    icon = Icons.Rounded.Download,
                                    onClick = { vm.downloadGemmaModel() }
                                )
                            }
                        }
                    }
                }

                ColumnSpacer(16)

                // 引擎状态
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("推理引擎状态", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1F2430))
                        ColumnSpacer(10)
                        Text("当前后端：${gemmaStatus.backend.name}", fontSize = 13.sp, color = InkSecondary)
                        Text("是否就绪：${if (gemmaStatus.ready) "是" else "否"}", fontSize = 13.sp, color = InkSecondary)
                        Text("已推理次数：${gemmaStatus.inferenceCount}", fontSize = 13.sp, color = InkSecondary)
                        gemmaStatus.lastError?.let {
                            ColumnSpacer(6)
                            Text(it, fontSize = 12.sp, color = Color(0xFFC0392B))
                        }
                        if (gemmaStatus.backend.name == "SIMULATED") {
                            ColumnSpacer(6)
                            Text(
                                "当前为模拟推理：模型缺失或设备不支持时，Gemma 会输出模拟结果以便体验完整流程。",
                                fontSize = 12.sp, color = InkSecondary, lineHeight = 18.sp
                            )
                        }
                    }
                }

                ColumnSpacer(20)
            }
        }
    }
}
