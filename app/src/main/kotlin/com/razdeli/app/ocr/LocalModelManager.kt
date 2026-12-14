package com.razdeli.app.ocr

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

enum class LocalModelStatus {
    NOT_INSTALLED,
    DOWNLOADING,
    IMPORTING,
    READY,
    ERROR,
}

data class LocalModelUiState(
    val status: LocalModelStatus = LocalModelStatus.NOT_INSTALLED,
    val modelName: String = LocalModelManager.DEFAULT_MODEL_LABEL,
    val installedFilePath: String? = null,
    val installedSizeBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = LocalModelManager.DEFAULT_MODEL_BYTES,
    val enabled: Boolean = true,
    val errorMessage: String? = null,
    val availableStorageBytes: Long = 0L,
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val isReadyAndEnabled: Boolean
        get() = status == LocalModelStatus.READY && enabled && !installedFilePath.isNullOrBlank()
}

/**
 * Управляет локальной офлайн-моделью Vision LLM (Gemma 4 E2B в формате .litertlm):
 * - докачка с Hugging Face (публичный Apache 2.0 без токена) с прогрессом и паузой;
 * - импорт уже скачанного .litertlm файла с устройства;
 * - удаление модели для освобождения памяти.
 */
class LocalModelManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("razdeli_vlm", Context.MODE_PRIVATE)
    private val modelsDir = File(context.filesDir, "vlm_models").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<LocalModelUiState> = _state.asStateFlow()

    private var activeJob: Job? = null

    fun refresh() {
        if (_state.value.status == LocalModelStatus.DOWNLOADING || _state.value.status == LocalModelStatus.IMPORTING) {
            return
        }
        _state.value = buildInitialState()
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.value = _state.value.copy(enabled = enabled)
    }

    fun startDownloadDefaultModel() {
        if (activeJob?.isActive == true) return
        val targetFile = File(modelsDir, DEFAULT_MODEL_FILENAME)
        val partFile = File(modelsDir, "$DEFAULT_MODEL_FILENAME.part")

        val freeBytes = getAvailableStorageBytes()
        val existingPart = if (partFile.exists()) partFile.length() else 0L
        val neededBytes = (DEFAULT_MODEL_BYTES - existingPart).coerceAtLeast(0L) + 300L * 1024 * 1024
        if (freeBytes < neededBytes) {
            _state.value = _state.value.copy(
                status = LocalModelStatus.ERROR,
                errorMessage = "Недостаточно свободного места (нужно ~${formatGb(neededBytes)}, свободно ${formatGb(freeBytes)})",
                availableStorageBytes = freeBytes,
            )
            return
        }

        activeJob = scope.launch {
            try {
                _state.value = _state.value.copy(
                    status = LocalModelStatus.DOWNLOADING,
                    modelName = DEFAULT_MODEL_LABEL,
                    downloadedBytes = existingPart,
                    totalBytes = DEFAULT_MODEL_BYTES,
                    errorMessage = null,
                    availableStorageBytes = freeBytes,
                )

                var currentUrl = DEFAULT_MODEL_URL
                var resumedFrom = if (partFile.exists()) partFile.length() else 0L
                var conn = openConnectionWithRedirects(currentUrl, resumedFrom)

                val responseCode = conn.responseCode
                if (responseCode == HttpURLConnection.HTTP_OK && resumedFrom > 0L) {
                    // Сервер не поддержал Range — качаем заново
                    resumedFrom = 0L
                    partFile.delete()
                } else if (responseCode != HttpURLConnection.HTTP_OK && responseCode != HttpURLConnection.HTTP_PARTIAL) {
                    conn.disconnect()
                    throw IllegalStateException("Сервер вернул HTTP $responseCode")
                }

                val contentLen = conn.contentLengthLong
                val totalExpected = when {
                    responseCode == HttpURLConnection.HTTP_PARTIAL && contentLen > 0L -> resumedFrom + contentLen
                    contentLen > 0L -> contentLen
                    else -> DEFAULT_MODEL_BYTES
                }

                var downloaded = resumedFrom
                var lastEmitTime = 0L
                _state.value = _state.value.copy(downloadedBytes = downloaded, totalBytes = totalExpected)

                BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                    FileOutputStream(partFile, resumedFrom > 0L).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 250L) {
                                lastEmitTime = now
                                _state.value = _state.value.copy(
                                    downloadedBytes = downloaded,
                                    totalBytes = totalExpected,
                                )
                            }
                        }
                    }
                }
                conn.disconnect()

                if (!isActive) return@launch

                if (partFile.length() < 50L * 1024 * 1024) {
                    partFile.delete()
                    throw IllegalStateException("Файл модели скачался не полностью")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    throw IllegalStateException("Не удалось сохранить файл модели")
                }

                prefs.edit()
                    .putString(KEY_ACTIVE_FILE, targetFile.absolutePath)
                    .putString(KEY_MODEL_LABEL, DEFAULT_MODEL_LABEL)
                    .putBoolean(KEY_ENABLED, true)
                    .apply()

                _state.value = buildInitialState()
            } catch (e: CancellationException) {
                // Пауза — оставляем .part для докачки
                _state.value = buildInitialState()
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    status = LocalModelStatus.ERROR,
                    errorMessage = e.message ?: "Ошибка загрузки модели",
                    availableStorageBytes = getAvailableStorageBytes(),
                )
            }
        }
    }

    fun cancelDownload() {
        activeJob?.cancel()
        activeJob = null
        _state.value = buildInitialState()
    }

    fun importLocalModel(uri: Uri) {
        if (activeJob?.isActive == true) return
        activeJob = scope.launch {
            try {
                val (displayName, sizeBytes) = resolveUriMeta(uri)
                val safeName = (displayName ?: "custom_model.litertlm")
                    .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
                    .let { if (it.endsWith(".litertlm", ignoreCase = true) || it.endsWith(".task", ignoreCase = true)) it else "$it.litertlm" }

                val label = safeName.removeSuffix(".litertlm").removeSuffix(".task")
                val targetFile = File(modelsDir, safeName)
                val tempFile = File(modelsDir, "$safeName.import")

                _state.value = _state.value.copy(
                    status = LocalModelStatus.IMPORTING,
                    modelName = label,
                    downloadedBytes = 0L,
                    totalBytes = sizeBytes.coerceAtLeast(1L),
                    errorMessage = null,
                )

                var copied = 0L
                var lastEmit = 0L
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 200L) {
                                lastEmit = now
                                _state.value = _state.value.copy(
                                    downloadedBytes = copied,
                                    totalBytes = if (sizeBytes > 0L) sizeBytes else copied,
                                )
                            }
                        }
                    }
                } ?: throw IllegalStateException("Не удалось открыть выбранный файл")

                if (!isActive) {
                    tempFile.delete()
                    return@launch
                }

                // Удаляем старую модель, чтобы не занимать двойное место
                modelsDir.listFiles()?.forEach { f ->
                    if (f != tempFile) f.delete()
                }
                if (!tempFile.renameTo(targetFile)) {
                    throw IllegalStateException("Не удалось переименовать файл модели")
                }

                prefs.edit()
                    .putString(KEY_ACTIVE_FILE, targetFile.absolutePath)
                    .putString(KEY_MODEL_LABEL, label)
                    .putBoolean(KEY_ENABLED, true)
                    .apply()

                _state.value = buildInitialState()
            } catch (e: CancellationException) {
                _state.value = buildInitialState()
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    status = LocalModelStatus.ERROR,
                    errorMessage = e.message ?: "Не удалось импортировать модель",
                    availableStorageBytes = getAvailableStorageBytes(),
                )
            }
        }
    }

    suspend fun deleteModel(onBeforeDelete: () -> Unit = {}) = withContext(Dispatchers.IO) {
        activeJob?.cancel()
        activeJob = null
        onBeforeDelete()
        modelsDir.listFiles()?.forEach { it.delete() }
        File(context.cacheDir, "litertlm_cache").deleteRecursively()
        prefs.edit().remove(KEY_ACTIVE_FILE).remove(KEY_MODEL_LABEL).apply()
        _state.value = buildInitialState()
    }

    private fun buildInitialState(): LocalModelUiState {
        val savedPath = prefs.getString(KEY_ACTIVE_FILE, null)
        val installedFile = savedPath?.let(::File)?.takeIf { it.exists() && it.length() > 10L * 1024 * 1024 }
            ?: modelsDir.listFiles()?.firstOrNull {
                (it.name.endsWith(".litertlm", ignoreCase = true) || it.name.endsWith(".task", ignoreCase = true)) &&
                    it.length() > 10L * 1024 * 1024
            }

        val partFile = File(modelsDir, "$DEFAULT_MODEL_FILENAME.part")
        val partialBytes = if (partFile.exists()) partFile.length() else 0L
        val enabled = prefs.getBoolean(KEY_ENABLED, true)
        val label = prefs.getString(KEY_MODEL_LABEL, DEFAULT_MODEL_LABEL) ?: DEFAULT_MODEL_LABEL

        return if (installedFile != null) {
            LocalModelUiState(
                status = LocalModelStatus.READY,
                modelName = label,
                installedFilePath = installedFile.absolutePath,
                installedSizeBytes = installedFile.length(),
                downloadedBytes = installedFile.length(),
                totalBytes = installedFile.length(),
                enabled = enabled,
                availableStorageBytes = getAvailableStorageBytes(),
            )
        } else {
            LocalModelUiState(
                status = LocalModelStatus.NOT_INSTALLED,
                modelName = DEFAULT_MODEL_LABEL,
                installedFilePath = null,
                installedSizeBytes = 0L,
                downloadedBytes = partialBytes,
                totalBytes = DEFAULT_MODEL_BYTES,
                enabled = enabled,
                availableStorageBytes = getAvailableStorageBytes(),
            )
        }
    }

    private fun openConnectionWithRedirects(startUrl: String, rangeFrom: Long): HttpURLConnection {
        var urlStr = startUrl
        repeat(6) {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Razdeli-Android/1.0")
                if (rangeFrom > 0L) {
                    setRequestProperty("Range", "bytes=$rangeFrom-")
                }
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Пустой редирект при скачивании")
                urlStr = URL(URL(urlStr), loc).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Слишком много редиректов при скачивании")
    }

    private fun resolveUriMeta(uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun getAvailableStorageBytes(): Long = runCatching {
        val stat = StatFs(modelsDir.absolutePath)
        stat.availableBytes
    }.getOrDefault(0L)

    companion object {
        const val DEFAULT_MODEL_LABEL = "Gemma 4 E2B"
        const val DEFAULT_MODEL_FILENAME = "gemma-4-E2B-it.litertlm"
        const val DEFAULT_MODEL_BYTES = 2_588_147_712L
        const val DEFAULT_MODEL_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"

        private const val KEY_ACTIVE_FILE = "active_model_file"
        private const val KEY_MODEL_LABEL = "active_model_label"
        private const val KEY_ENABLED = "vlm_enabled"

        fun formatGb(bytes: Long): String {
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) {
                String.format(java.util.Locale.US, "%.2f ГБ", gb)
            } else {
                val mb = bytes / (1024.0 * 1024.0)
                String.format(java.util.Locale.US, "%.0f МБ", mb)
            }
        }
    }
}
