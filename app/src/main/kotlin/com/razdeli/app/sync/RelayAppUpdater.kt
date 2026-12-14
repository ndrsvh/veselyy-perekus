package com.razdeli.app.sync

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.razdeli.app.data.AppPreferences
import com.razdeli.domain.sync.AppReleaseManifest
import com.razdeli.domain.sync.AppUpdateProtocol
import com.razdeli.domain.sync.NostrEvent
import com.razdeli.domain.sync.NostrSyncProtocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AppUpdateState(
    val currentVersionCode: Int,
    val currentVersionName: String,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val availableRelease: AppReleaseManifest? = null,
    val verifiedApkFile: File? = null,
    val lastCheckedAtMs: Long = 0L,
    val statusText: String? = null,
    val errorText: String? = null,
) {
    val hasUpdate: Boolean
        get() = availableRelease != null && availableRelease.versionCode > currentVersionCode
}

/**
 * Децентрализованный OTA-клиент обновлений через Nostr-релеи:
 * 1) Ищет подписанный разработчиком манифест `AppReleaseManifest` на релеях.
 * 2) Проверяет BIP-340 Schnorr подпись по зашитому публичному ключу.
 * 3) Скачивает APK по зеркалам, проверяет точный SHA-256 и запускает системную установку.
 */
class RelayAppUpdater(
    context: Context,
    private val preferences: AppPreferences,
    private val trustedPublisherPubkey: String = AppUpdateProtocol.DEFAULT_PUBLISHER_PUBKEY,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wsClient = NostrRelaySyncManager.defaultOkHttpClient()
    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val versionInfo: Pair<Int, String> = runCatching {
        val pkgInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode
        }
        code to (pkgInfo.versionName ?: "1.0")
    }.getOrDefault(1 to "1.0")

    private val _state = MutableStateFlow(
        AppUpdateState(
            currentVersionCode = versionInfo.first,
            currentVersionName = versionInfo.second,
        )
    )
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    fun checkForUpdatesAsync(silent: Boolean = false) {
        if (_state.value.checking || _state.value.downloading) return
        scope.launch {
            checkForUpdates(silent = silent)
        }
    }

    suspend fun checkForUpdates(silent: Boolean = false): AppReleaseManifest? {
        val relays = preferences.settings.value.relayUrls
        if (relays.isEmpty()) return null

        _state.value = _state.value.copy(
            checking = true,
            errorText = null,
            statusText = if (silent) _state.value.statusText else "Проверяем релеи…",
        )

        val events = coroutineScope {
            relays.map { url ->
                async(Dispatchers.IO) { queryReleaseFromRelay(url) }
            }.awaitAll().flatten()
        }

        val validManifests = events.mapNotNull { ev ->
            AppUpdateProtocol.verifyAndDecodeManifest(ev, setOf(trustedPublisherPubkey))
        }
        val latest = validManifests.maxWithOrNull(
            compareBy<AppReleaseManifest> { it.versionCode }.thenBy { it.publishedAtSec }
        )

        val now = System.currentTimeMillis()
        val hasNewer = latest != null && latest.versionCode > versionInfo.first
        _state.value = _state.value.copy(
            checking = false,
            availableRelease = if (hasNewer) latest else null,
            lastCheckedAtMs = now,
            statusText = when {
                hasNewer -> "Доступна версия ${latest!!.versionName}"
                !silent -> "У вас последняя версия (${versionInfo.second})"
                else -> _state.value.statusText
            },
            errorText = null,
        )
        return if (hasNewer) latest else null
    }

    fun downloadAndInstallUpdate(onResult: (ok: Boolean, message: String) -> Unit = { _, _ -> }) {
        val manifest = _state.value.availableRelease ?: return
        if (_state.value.downloading) return

        scope.launch {
            _state.value = _state.value.copy(
                downloading = true,
                downloadProgress = 0f,
                errorText = null,
                statusText = "Скачиваем версию ${manifest.versionName}…",
            )

            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "perekus_${manifest.versionCode}.apk")
            var downloaded = false
            var lastErr = "Не удалось скачать APK ни с одного зеркала"

            for (url in manifest.downloadUrls) {
                val ok = runCatching {
                    downloadToFile(url, targetFile, manifest.apkSizeBytes)
                }.onFailure { e ->
                    lastErr = e.localizedMessage ?: "Ошибка загрузки"
                }.getOrDefault(false)
                if (ok) {
                    downloaded = true
                    break
                }
            }

            if (!downloaded) {
                targetFile.delete()
                _state.value = _state.value.copy(
                    downloading = false,
                    errorText = lastErr,
                    statusText = null,
                )
                withContext(Dispatchers.Main) { onResult(false, lastErr) }
                return@launch
            }

            _state.value = _state.value.copy(statusText = "Проверяем SHA-256 подпись файла…")
            val actualHash = runCatching {
                targetFile.inputStream().use { AppUpdateProtocol.sha256Hex(it) }
            }.getOrDefault("")

            if (!AppUpdateProtocol.verifyApkIntegrity(actualHash, manifest.apkSha256)) {
                targetFile.delete()
                val msg = "SHA-256 не совпал — файл отклонён ради безопасности"
                _state.value = _state.value.copy(
                    downloading = false,
                    verifiedApkFile = null,
                    errorText = msg,
                    statusText = null,
                )
                withContext(Dispatchers.Main) { onResult(false, msg) }
                return@launch
            }

            _state.value = _state.value.copy(
                downloading = false,
                downloadProgress = 1f,
                verifiedApkFile = targetFile,
                statusText = "SHA-256 подтверждён, открываем установщик…",
            )
            withContext(Dispatchers.Main) {
                val launched = launchApkInstaller(targetFile)
                onResult(
                    launched,
                    if (launched) "Запускаем установку версии ${manifest.versionName}" else "Не удалось открыть установщик APK",
                )
            }
        }
    }

    fun installVerifiedApk(): Boolean {
        val file = _state.value.verifiedApkFile ?: return false
        if (!file.exists()) return false
        return launchApkInstaller(file)
    }

    private fun launchApkInstaller(apkFile: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun downloadToFile(url: String, target: File, expectedSize: Long): Boolean {
        val req = Request.Builder().url(url).build()
        downloadClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return false
            val body = resp.body ?: return false
            val total = body.contentLength().takeIf { it > 0L } ?: expectedSize
            var written = 0L
            body.byteStream().use { input ->
                FileOutputStream(target).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        written += read
                        if (total > 0L) {
                            _state.value = _state.value.copy(
                                downloadProgress = (written.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
            }
            return written > 0L
        }
    }

    private suspend fun queryReleaseFromRelay(relayUrl: String): List<NostrEvent> {
        val subId = "upd-" + UUID.randomUUID().toString().take(8)
        val received = Collections.synchronizedList(mutableListOf<NostrEvent>())
        val done = CompletableDeferred<Unit>()
        val req = runCatching { Request.Builder().url(relayUrl).build() }.getOrNull() ?: return emptyList()

        val ws = wsClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send(AppUpdateProtocol.buildReleaseQueryFrame(subId, trustedPublisherPubkey))
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    when (val msg = NostrSyncProtocol.parseRelayMessage(text)) {
                        is NostrSyncProtocol.RelayMessage.Event -> {
                            if (msg.subscriptionId == subId) received.add(msg.event)
                        }
                        is NostrSyncProtocol.RelayMessage.Eose -> {
                            if (msg.subscriptionId == subId && !done.isCompleted) {
                                webSocket.send(NostrSyncProtocol.buildCloseFrame(subId))
                                webSocket.close(1000, "done")
                                done.complete(Unit)
                            }
                        }
                        else -> Unit
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (!done.isCompleted) done.complete(Unit)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (!done.isCompleted) done.complete(Unit)
                }
            },
        )
        withTimeoutOrNull(5_500L) { done.await() }
        if (!done.isCompleted) {
            runCatching {
                ws.send(NostrSyncProtocol.buildCloseFrame(subId))
                ws.close(1000, "timeout")
            }
        }
        return received.toList()
    }
}
