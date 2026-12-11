package com.bing.monitorclock.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bing.monitorclock.model.Behavior
import com.bing.monitorclock.model.BehaviorState
import com.bing.monitorclock.ui.theme.BrandPrimary
import com.bing.monitorclock.ui.theme.GradientCoolEnd
import com.bing.monitorclock.ui.theme.GradientCoolStart
import com.bing.monitorclock.ui.theme.GradientEnd
import com.bing.monitorclock.ui.theme.GradientStart
import com.bing.monitorclock.ui.theme.InkSecondary
import com.bing.monitorclock.ui.theme.StatusAbsent
import com.bing.monitorclock.ui.theme.StatusConfirmed
import com.bing.monitorclock.ui.theme.StatusNormal
import com.bing.monitorclock.ui.theme.StatusPaused
import com.bing.monitorclock.ui.theme.StatusSuspected
import com.bing.monitorclock.ui.theme.StatusUncertain

/**
 * 页面统一渐变背景。
 * 外层铺满整个窗口（含状态栏与导航栏区域），实现沉浸式延伸；
 * 内层内容统一加系统栏 insets，所有页面的标题自动留出状态栏高度、底部内容不被手势条遮挡。
 */
@Composable
fun AppBackground(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(GradientStart, GradientEnd, GradientCoolStart, Color(0xFFF3F1FB)),
                    startY = 0f
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) { content() }
    }
}

/** 玻璃拟态卡片：半透明白 + 细边框。 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    alpha: Float = 0.92f,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = alpha)
        ),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.75f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) { content() }
}

/** 主行动按钮（渐变填充）。 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(listOf(BrandPrimary, GradientEnd)),
                shape = RoundedCornerShape(16.dp)
            ),
        enabled = enabled,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.LightGray.copy(alpha = 0.6f)
        )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                SpacerW(8)
            }
            Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SpacerW(dp: Int) {
    androidx.compose.foundation.layout.Spacer(Modifier.size(dp.dp))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/** 行为 → 图标。 */
@Composable
fun behaviorIcon(behavior: Behavior): ImageVector = when (behavior) {
    Behavior.PHONE_USE -> Icons.Rounded.Smartphone
    Behavior.READING -> Icons.AutoMirrored.Rounded.MenuBook
    Behavior.WRITING -> Icons.Rounded.Edit
    Behavior.COMPUTER_WORK -> Icons.Rounded.Computer
    Behavior.ABSENT -> Icons.Rounded.VisibilityOff
    Behavior.OTHER -> Icons.Rounded.CheckCircle
    Behavior.UNCERTAIN -> Icons.Rounded.QuestionMark
}

/** 行为 → 展示色。 */
fun behaviorColor(behavior: Behavior): Color = when (behavior) {
    Behavior.PHONE_USE -> StatusConfirmed
    Behavior.READING, Behavior.WRITING, Behavior.COMPUTER_WORK, Behavior.OTHER -> StatusNormal
    Behavior.ABSENT -> StatusAbsent
    Behavior.UNCERTAIN -> StatusUncertain
}

/** 状态 → 展示色。 */
fun stateColor(state: BehaviorState): Color = when (state) {
    BehaviorState.NORMAL -> StatusNormal
    BehaviorState.PHONE_SUSPECTED -> StatusSuspected
    BehaviorState.PHONE_CONFIRMED -> StatusConfirmed
    BehaviorState.ABSENT -> StatusAbsent
    BehaviorState.UNCERTAIN -> StatusUncertain
}

/** 状态徽章。 */
@Composable
fun StatusBadge(state: BehaviorState, modifier: Modifier = Modifier) {
    val color = stateColor(state)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        SpacerW(8)
        Text(state.label, color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

/** 胶囊形小标签，用于行为按钮。 */
@Composable
fun BehaviorChip(
    behavior: Behavior,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = behaviorColor(behavior)
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
            selectedContainerColor = color.copy(alpha = 0.18f),
            selectedLabelColor = color
        ),
        leadingIcon = {
            Icon(behaviorIcon(behavior), contentDescription = null, modifier = Modifier.size(16.dp), tint = color)
        },
        label = { Text(behavior.label, fontSize = 13.sp) }
    )
}

/** 大号计时文本。 */
@Composable
fun CountdownText(seconds: Long, modifier: Modifier = Modifier, paused: Boolean = false) {
    val m = seconds / 60
    val s = seconds % 60
    Text(
        text = "%02d:%02d".format(m, s),
        modifier = modifier,
        fontSize = 72.sp,
        fontWeight = FontWeight.Bold,
        color = if (paused) StatusPaused else MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        letterSpacing = 2.sp
    )
}

/** 顶部标题栏（渐变背景上的白色文字）。 */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            androidx.compose.material3.IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = Color.White
                )
            }
        }
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        action?.invoke()
    }
}

/** 说明性小字。 */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = InkSecondary,
        fontSize = 12.sp,
        lineHeight = 18.sp
    )
}

/** 空白占位列（用于内部间距）。 */
@Composable
fun ColumnSpacer(height: Int) {
    androidx.compose.foundation.layout.Spacer(Modifier.height(height.dp))
}
