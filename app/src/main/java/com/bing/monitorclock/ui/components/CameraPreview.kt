package com.bing.monitorclock.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bing.monitorclock.model.VisionMode
import com.bing.monitorclock.viewmodel.FocusViewModel

/**
 * 摄像头预览组件：
 * - POSE 模式：申请 CAMERA 权限后显示真实 CameraX 画面（前置摄像头）。
 * - MOCK 模式：显示模拟取景框占位。
 */
@Composable
fun CameraPreview(
    vm: FocusViewModel,
    modifier: Modifier = Modifier,
    overlay: (@Composable BoxScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted -> granted = isGranted }
    val surfaceRequest by vm.cameraManager.surfaceRequest.collectAsStateWithLifecycle()

    // 权限变化后通知 ViewModel 绑定/解绑摄像头。
    LaunchedEffect(granted, vm.visionMode) {
        if (granted) {
            vm.onCameraPermissionGranted(lifecycleOwner)
        } else {
            vm.onCameraPermissionDenied()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF202233)),
        contentAlignment = Alignment.Center
    ) {
        when {
            vm.visionMode == VisionMode.MOCK -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF2B2D42), Color(0xFF3A3C5A), Color(0xFF1F2135))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("模拟预览 · Demo 模式", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                }
            }
            !granted -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        "需要摄像头权限才能进行姿态识别",
                        color = Color.White,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                        Text("授予摄像头权限")
                    }
                }
            }
            surfaceRequest != null -> {
                CameraXViewfinder(
                    surfaceRequest = surfaceRequest!!,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Text("正在启动摄像头…", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            }
        }
        if (overlay != null) overlay.invoke(this)
    }
}
