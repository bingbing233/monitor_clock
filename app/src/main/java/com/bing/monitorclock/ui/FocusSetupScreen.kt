package com.bing.monitorclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import com.bing.monitorclock.model.AppSettings
import com.bing.monitorclock.ui.components.AppBackground
import com.bing.monitorclock.ui.components.ColumnSpacer
import com.bing.monitorclock.ui.components.GlassCard
import com.bing.monitorclock.ui.components.PrimaryButton
import com.bing.monitorclock.ui.components.SectionTitle
import com.bing.monitorclock.ui.components.SpacerW
import com.bing.monitorclock.ui.components.TopBar
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.viewmodel.FocusViewModel

@Composable
fun FocusSetupScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    val s = vm.settings

    AppBackground {
        Column(modifier = modifier.fillMaxSize()) {
            TopBar("专注设置", onBack = { vm.navigate(com.bing.monitorclock.model.Screen.Home) })

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        SectionTitle("专注时长")
                        ColumnSpacer(4)
                        Text("选择本次要专注的时间", color = InkSecondary, fontSize = 13.sp)
                        ColumnSpacer(14)
                        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                            listOf(5, 15, 25, 45, 60).forEach { min ->
                                val selected = s.focusDurationMin == min
                                FilterChip(
                                    selected = selected,
                                    onClick = { vm.updateSettings { it.copy(focusDurationMin = min) } },
                                    label = { Text("$min 分钟", fontSize = 13.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF6C5CE7).copy(alpha = 0.15f),
                                        selectedLabelColor = Color(0xFF5344C4)
                                    )
                                )
                            }
                        }
                    }
                }

                ColumnSpacer(16)

                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        SectionTitle("提醒规则")
                        ColumnSpacer(12)
                        NumberRow("连续玩手机提醒", s.phoneReminderSec, "秒", 5..30) {
                            vm.updateSettings { st -> st.copy(phoneReminderSec = it) }
                        }
                        NumberRow("提醒冷却时间", s.cooldownSec, "秒", 10..180) {
                            vm.updateSettings { st -> st.copy(cooldownSec = it) }
                        }
                        NumberRow("离开判定时间", s.absentSec, "秒", 3..15) {
                            vm.updateSettings { st -> st.copy(absentSec = it) }
                        }
                        NumberRow("正常行为恢复", s.recoverSec, "秒", 1..10) {
                            vm.updateSettings { st -> st.copy(recoverSec = it) }
                        }
                    }
                }

                ColumnSpacer(16)

                GlassCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            SectionTitle("语音提醒")
                            Text("检测到持续玩手机时朗读提醒", color = InkSecondary, fontSize = 12.sp)
                        }
                        SpacerW(12)
                        Switch(
                            checked = s.voiceEnabled,
                            onCheckedChange = { vm.updateSettings { st -> st.copy(voiceEnabled = it) } },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF6C5CE7)
                            )
                        )
                    }
                }

                ColumnSpacer(24)
                PrimaryButton(
                    text = "下一步：摄像头校准",
                    onClick = { vm.prepareFocus() },
                    icon = Icons.Rounded.Check
                )
                ColumnSpacer(20)
            }
        }
    }
}

@Composable
private fun NumberRow(
    label: String,
    value: Int,
    unit: String,
    range: IntRange,
    onChange: (Int) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = Color(0xFF1F2430))
        androidx.compose.material3.IconButton(
            onClick = { if (value > range.first) onChange(value - 1) },
            modifier = Modifier.size(32.dp)
        ) { Text("−", fontSize = 20.sp, color = Color(0xFF6C5CE7)) }
        Text("$value $unit", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
        androidx.compose.material3.IconButton(
            onClick = { if (value < range.last) onChange(value + 1) },
            modifier = Modifier.size(32.dp)
        ) { Text("+", fontSize = 20.sp, color = Color(0xFF6C5CE7)) }
    }
}
