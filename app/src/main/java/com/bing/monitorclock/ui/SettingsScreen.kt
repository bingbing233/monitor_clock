package com.bing.monitorclock.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bing.monitorclock.ui.components.AppBackground
import com.bing.monitorclock.ui.components.ColumnSpacer
import com.bing.monitorclock.ui.components.GlassCard
import com.bing.monitorclock.ui.components.SectionTitle
import com.bing.monitorclock.ui.components.SpacerW
import com.bing.monitorclock.ui.components.TopBar
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.viewmodel.FocusViewModel

@Composable
fun SettingsScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    val s = vm.settings
    AppBackground {
        Column(modifier = modifier.fillMaxSize()) {
            TopBar("设置", onBack = { vm.navigate(com.bing.monitorclock.model.Screen.Home) })
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        SectionTitle("默认专注时长")
                        ColumnSpacer(4)
                        Text("新建专注任务时的默认时长：${s.focusDurationMin} 分钟", color = InkSecondary, fontSize = 13.sp)
                    }
                }
                ColumnSpacer(16)
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SectionTitle("语音提醒")
                            Text("持续玩手机时播放提醒", color = InkSecondary, fontSize = 12.sp)
                        }
                        Switch(
                            checked = s.voiceEnabled,
                            onCheckedChange = { enabled -> vm.updateSettings { st -> st.copy(voiceEnabled = enabled) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF6C5CE7), checkedThumbColor = Color.White)
                        )
                    }
                }
                ColumnSpacer(16)
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SectionTitle("端侧模型功能")
                            Text(
                                "默认关闭。开启后才可使用 Gemma 语义 / 融合识别与模型管理；关闭时不下载、不加载、不轮询模型。",
                                color = InkSecondary, fontSize = 12.sp, lineHeight = 17.sp
                            )
                        }
                        SpacerW(12)
                        Switch(
                            checked = s.gemmaEnabled,
                            onCheckedChange = { vm.setGemmaEnabled(it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF6C5CE7), checkedThumbColor = Color.White)
                        )
                    }
                }
                if (s.gemmaEnabled) {
                    ColumnSpacer(16)
                    GlassCard(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.navigate(com.bing.monitorclock.model.Screen.ModelManager) }
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            SectionTitle("端侧模型（Gemma）")
                            ColumnSpacer(4)
                            Text(
                                "下载/管理本地 Gemma 模型，查看设备兼容性与推理状态",
                                color = InkSecondary, fontSize = 13.sp
                            )
                        }
                    }
                }
                ColumnSpacer(16)
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        SectionTitle("隐私说明")
                        ColumnSpacer(8)
                        listOf(
                            "· 摄像头画面仅在设备本地处理",
                            "· 不上传图片和视频到任何服务器",
                            "· 不默认保存摄像头画面",
                            "• 暂停后立即停止采集与推理"
                        ).forEach {
                            Text(it, color = InkSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                }
                ColumnSpacer(16)
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        SectionTitle("关于本 Demo")
                        ColumnSpacer(8)
                        Text(
                            "这是「盯盯」的 Android UI 演示版：页面、状态机与提醒流程完整实现。默认使用 ML Kit 姿态识别，端侧模型（Gemma）功能默认关闭，需在此页手动开启后才可下载模型、使用 Gemma 语义 / 融合识别。摄像头画面仅在本地处理。",
                            color = InkSecondary, fontSize = 13.sp, lineHeight = 20.sp
                        )
                    }
                }
                ColumnSpacer(20)
            }
        }
    }
}
