package com.bing.monitorclock.camera

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.YuvImage
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * CameraManager：CameraX 生命周期与用例管理（PRD 12 / 20）。
 * - 前置摄像头 CameraSelector.DEFAULT_FRONT_CAMERA
 * - Preview：通过 SurfaceRequest 提供给 Compose 的 [CameraXViewfinder]
 * - ImageAnalysis：STRATEGY_KEEP_ONLY_LATEST，只保留最新帧，Analysis 在后台线程执行
 *
 * 暂停 / 结束时解绑摄像头，真正停止采集（PRD 24.8）。
 */
class CameraManager(private val context: Context) {

    private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
    val surfaceRequest: StateFlow<SurfaceRequest?> = _surfaceRequest.asStateFlow()

    private val _analysisEnabled = MutableStateFlow(false)
    val analysisEnabled: StateFlow<Boolean> = _analysisEnabled.asStateFlow()

    private var cameraProvider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var imageAnalysis: ImageAnalysis? = null
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    private var frameListener: ((ImageProxy) -> Unit)? = null

    /** 最新一帧的 JPEG 快照，供 Gemma 低频语义复核按需取用（不占用 frameListener）。 */
    private val _snapshot = MutableStateFlow<ByteArray?>(null)
    val snapshot: StateFlow<ByteArray?> = _snapshot.asStateFlow()
    @Volatile
    private var snapshotEnabled = false

    /** 设置图像帧监听器（由 PoseVisionEngine 提供）。 */
    fun setFrameListener(listener: ((ImageProxy) -> Unit)?) {
        frameListener = listener
    }

    /** 开启/关闭帧快照采集（Gemma 复核时开启，复制 JPEG 供模型输入）。 */
    fun setSnapshotEnabled(enabled: Boolean) {
        snapshotEnabled = enabled
        if (!enabled) _snapshot.value = null
    }

    /**
     * 绑定摄像头到生命周期。调用前必须已获得 CAMERA 权限。
     * @param enableAnalysis 是否同时启用图像分析（监督页需要，校准页仅预览）。
     */
    fun bind(lifecycleOwner: LifecycleOwner, enableAnalysis: Boolean) {
        val provider = ProcessCameraProvider.getInstance(context).get()
        cameraProvider = provider

        preview = Preview.Builder().build().apply {
            setSurfaceProvider { request -> _surfaceRequest.value = request }
        }

        imageAnalysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply {
                setAnalyzer(executor) { imageProxy ->
                    // Gemma 低频复核：在帧关闭前抓取一份 JPEG 快照（独立于 Pose 监听器）。
                    if (snapshotEnabled && _analysisEnabled.value) {
                        runCatching { imageProxyToJpeg(imageProxy) }.getOrNull()?.let {
                            _snapshot.value = it
                        }
                    }
                    val listener = frameListener
                    if (_analysisEnabled.value && listener != null) {
                        // 交由 listener（PoseVisionEngine）异步推理，推理完成后由它 close()。
                        listener(imageProxy)
                    } else {
                        // 无推理任务时必须立即 close()，否则摄像头缓冲区被占满（PRD 24.7）。
                        imageProxy.close()
                    }
                }
            }

        provider.unbindAll()
        val selector = CameraSelector.DEFAULT_FRONT_CAMERA
        if (enableAnalysis) {
            provider.bindToLifecycle(lifecycleOwner, selector, preview, imageAnalysis)
            _analysisEnabled.value = true
        } else {
            provider.bindToLifecycle(lifecycleOwner, selector, preview)
            _analysisEnabled.value = false
        }
    }

    /** 暂停图像分析（预览保留），避免暂停时仍进行推理（PRD 24.8）。 */
    fun pauseAnalysis() {
        _analysisEnabled.value = false
    }

    fun resumeAnalysis() {
        _analysisEnabled.value = true
    }

    /** 完全解绑摄像头并释放资源（PRD 20：结束监督时释放）。 */
    fun unbind() {
        _analysisEnabled.value = false
        _surfaceRequest.value = null
        cameraProvider?.unbindAll()
        cameraProvider = null
        preview = null
        imageAnalysis = null
        frameListener = null
    }

    /** 将 ImageProxy 的 YUV_420_888 帧转换为 JPEG 字节（供 Gemma 图像输入）。 */
    private fun imageProxyToJpeg(proxy: ImageProxy): ByteArray? {
        val image = proxy.image ?: return null
        if (image.format != ImageFormat.YUV_420_888) return null
        val y = image.planes[0]
        val u = image.planes[1]
        val v = image.planes[2]
        val yBuf = y.buffer
        val uBuf = u.buffer
        val vBuf = v.buffer
        val ySize = yBuf.remaining()
        val width = image.width
        val height = image.height
        val uvPixelStride = u.pixelStride
        val uvRowStride = u.rowStride
        // NV21 = 完整 Y 平面 + 交错 VU（每像素 2 字节，共 width*height/2）。
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)
        yBuf.get(nv21, 0, ySize)
        // 逐行拷贝 UV 交错数据（考虑 stride 与 pixelStride，避免边缘错位）。
        var uvIndex = ySize
        for (row in 0 until height / 2) {
            for (col in 0 until width / 2) {
                val srcIndex = row * uvRowStride + col * uvPixelStride
                nv21[uvIndex++] = vBuf.get(srcIndex)
                nv21[uvIndex++] = uBuf.get(srcIndex)
            }
        }
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(android.graphics.Rect(0, 0, width, height), 80, out)
        return out.toByteArray()
    }

    fun release() {
        unbind()
        executor.shutdown()
    }
}
