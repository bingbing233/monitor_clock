package com.bing.monitorclock.engine

import android.app.ActivityManager
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Gemma 端侧模型下载与管理（PRD 11.4）。
 *
 * - 模型文件不打包进 APK，按需下载到 App 私有目录 files/models/。
 * - 支持：检查本地、下载进度、取消、失败重试、大小 + SHA-256 校验、磁盘检查、删除。
 * - 真实模型来自 HuggingFace 官方仓库，需用户自行接受 Gemma 使用条款。
 *
 * 注意：本 demo 的默认识别链路不依赖模型存在；模型缺失或设备内存不足时，
 * [GemmaVisionEngine] 会退化为模拟推理，保证全链路可演示。
 */
class GemmaModelManager(private val context: Context) {

    /** 模型规格。sizeBytes 与 sha256 为可选项，用于完整性校验。 */
    data class Spec(
        val id: String,
        val label: String,
        val url: String,
        val fileName: String,
        val sizeBytes: Long,
        val sha256: String? = null,
        val minRamMb: Int = 8 * 1024,
        val note: String = ""
    )

    data class State(
        val installed: Boolean = false,
        val path: String? = null,
        val downloading: Boolean = false,
        val progress: Int = 0,            // 0..100
        val downloadedBytes: Long = 0L,
        val error: String? = null,
        val lastAction: String = ""
    )

    companion object {
        // Gemma 3n E2B int4（官方仓库，需接受许可）：约 3.66 GB。
        const val GEMMA_3N_E2B_URL =
            "https://huggingface.co/google/gemma-3n-E2B-it-litert-lm/resolve/main/gemma-3n-E2B-it-int4.litertlm"
        const val GEMMA_3N_E2B_FILE = "gemma-3n-E2B-it-int4.litertlm"
        const val GEMMA_3N_E2B_SIZE = 3_932_563_456L // 3.66 GiB 近似，仅作粗校验

        val DEFAULT_SPEC = Spec(
            id = "gemma-3n-e2b-int4",
            label = "Gemma 3n E2B (int4)",
            url = GEMMA_3N_E2B_URL,
            fileName = GEMMA_3N_E2B_FILE,
            sizeBytes = GEMMA_3N_E2B_SIZE,
            minRamMb = 8 * 1024,
            note = "需接受 HuggingFace 上的 Gemma 使用条款；建议 8GB+ 内存设备"
        )
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val cancelFlag = AtomicBoolean(false)
    val spec: Spec = DEFAULT_SPEC

    private val modelDir: File
        get() = File(context.filesDir, "models").apply { if (!exists()) mkdirs() }

    private val modelFile: File get() = File(modelDir, spec.fileName)
    private val tmpFile: File get() = File(modelDir, spec.fileName + ".part")

    init {
        refresh()
    }

    /** 刷新本地模型状态。 */
    fun refresh() {
        val exists = modelFile.exists() && modelFile.length() > 0
        _state.value = _state.value.copy(
            installed = exists,
            path = if (exists) modelFile.absolutePath else null,
            downloadedBytes = if (exists) modelFile.length() else 0L,
            progress = if (exists) 100 else 0,
            error = null,
            lastAction = if (exists) "模型已就绪" else "模型未下载"
        )
    }

    /** 设备是否满足最低内存门槛。 */
    fun deviceMeetsRequirement(): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem >= spec.minRamMb * 1024L * 1024L
    }

    fun deviceTotalRamMb(): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem / (1024L * 1024L)
    }

    /** 可用存储空间（字节），不足则返回提示。 */
    fun freeStorageBytes(): Long = context.filesDir.usableSpace

    /** 取消进行中的下载。 */
    fun cancelDownload() {
        cancelFlag.set(true)
        _state.value = _state.value.copy(lastAction = "正在取消下载…")
    }

    /** 删除已下载模型。 */
    fun deleteModel() {
        if (tmpFile.exists()) tmpFile.delete()
        if (modelFile.exists()) modelFile.delete()
        refresh()
        _state.value = _state.value.copy(lastAction = "模型已删除", installed = false, path = null)
    }

    /**
     * 下载模型（挂起，应在 viewModelScope / IO 调度器中调用）。
     * 完成后做大小 + 可选 SHA-256 校验，校验失败删除临时文件并报错。
     */
    suspend fun downloadModel(): Boolean = withContext(Dispatchers.IO) {
        if (_state.value.downloading) return@withContext false
        cancelFlag.set(false)
        if (!deviceMeetsRequirement()) {
            _state.value = _state.value.copy(
                error = "设备内存不足（需 ${spec.minRamMb / 1024}GB），可继续下载但无法真实推理",
                lastAction = "内存低于门槛"
            )
            // 内存不足不阻断下载（用户可能用于其他设备/调试），仅警告。
        }
        if (freeStorageBytes() < spec.sizeBytes) {
            _state.value = _state.value.copy(
                error = "存储空间不足，需要约 ${spec.sizeBytes / 1024 / 1024} MB",
                lastAction = "下载失败"
            )
            return@withContext false
        }

        _state.value = _state.value.copy(
            downloading = true, progress = 0, downloadedBytes = 0L,
            error = null, lastAction = "准备下载…"
        )

        var connection: HttpURLConnection? = null
        var input: InputStream? = null
        var output: FileOutputStream? = null
        val ok = try {
            val url = URL(spec.url)
            connection = url.openConnection() as HttpURLConnection
            connection.apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "monitorclock-demo/1.0")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                throw java.io.IOException("HTTP $code（可能需要先在 HuggingFace 接受 Gemma 许可）")
            }
            val total: Long = if (connection.contentLength > 0) connection.contentLength.toLong() else spec.sizeBytes
            input = connection.inputStream
            if (tmpFile.exists()) tmpFile.delete()
            output = FileOutputStream(tmpFile)

            val buffer = ByteArray(64 * 1024)
            var read: Int
            var downloaded = 0L
            var lastReported = -1
            while (input!!.read(buffer).also { read = it } != -1) {
                if (cancelFlag.get()) {
                    throw InterruptedException("用户取消")
                }
                output!!.write(buffer, 0, read)
                downloaded += read
                val pct = (downloaded * 100L / total).toInt().coerceIn(0, 100)
                // 进度每变化 >=1% 才刷新，避免频繁重组。
                if (pct != lastReported) {
                    lastReported = pct
                    _state.value = _state.value.copy(
                        progress = pct, downloadedBytes = downloaded,
                        lastAction = "下载中 $pct%"
                    )
                }
            }
            output!!.flush()
            true
        } catch (e: InterruptedException) {
            _state.value = _state.value.copy(error = null, lastAction = "已取消下载")
            false
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                error = e.message ?: "下载异常", lastAction = "下载失败"
            )
            false
        } finally {
            runCatching { output?.close() }
            runCatching { input?.close() }
            connection?.disconnect()
        }

        if (ok) {
            // 完整性校验：文件大小粗校验 + 可选 SHA-256。
            val sizeOk = spec.sizeBytes <= 0 || tmpFile.length() >= spec.sizeBytes * 0.98
            val hashOk = spec.sha256.isNullOrBlank() || sha256(tmpFile) == spec.sha256
            if (!sizeOk || !hashOk) {
                tmpFile.delete()
                _state.value = _state.value.copy(
                    downloading = false, progress = 0,
                    error = "文件校验失败（size=$sizeOk, hash=$hashOk）", lastAction = "下载失败"
                )
                return@withContext false
            }
            if (modelFile.exists()) modelFile.delete()
            tmpFile.renameTo(modelFile)
            refresh()
            _state.value = _state.value.copy(downloading = false, lastAction = "模型已就绪")
            true
        } else {
            if (tmpFile.exists()) tmpFile.delete()
            _state.value = _state.value.copy(downloading = false, progress = 0, downloadedBytes = 0L)
            false
        }
    }

    /** 计算文件 SHA-256（十六进制）。 */
    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStreamCompat(file).use { fis ->
            val buf = ByteArray(64 * 1024)
            var n: Int
            while (fis.read(buf).also { n = it } != -1) md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** 轻量别名，避免与 java.io.FileInputStream 命名冲突。 */
    private class FileInputStreamCompat(file: File) : java.io.FileInputStream(file)
}
