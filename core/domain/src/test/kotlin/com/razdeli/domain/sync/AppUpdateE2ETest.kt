package com.razdeli.domain.sync

import com.razdeli.domain.sync.Bip340Schnorr.toHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.time.Duration
import java.util.Collections
import java.util.UUID
import java.util.concurrent.CompletionStage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AppUpdateE2ETest {

    @Test
    fun `E2E LIVE Nostr signed OTA release verifies developer key, rejects spoofed publisher, and checks APK SHA-256`() {
        // Генерируем тестовую пару ключей разработчика и чужого злоумышленника
        val devSec = Bip340Schnorr.generatePrivateKey()
        val devPub = Bip340Schnorr.publicKey(devSec).toHex()
        val attackerSec = Bip340Schnorr.generatePrivateKey()

        val fakeApkBytes = "PK\u0003\u0004RAZDELI_RELEASE_BINARY_v2".toByteArray()
        val expectedSha = AppUpdateProtocol.sha256Hex(fakeApkBytes)
        val manifest = AppReleaseManifest(
            versionCode = 2,
            versionName = "1.1.0-heroui",
            changelog = "Дизайн-система HeroUI и децентрализованные обновления по релею",
            apkSha256 = expectedSha,
            apkSizeBytes = fakeApkBytes.size.toLong(),
            downloadUrls = listOf("https://example.org/Veselyy_Perekus_1.1.0.apk"),
        )

        val devEvent = AppUpdateProtocol.createSignedReleaseEvent(manifest, devSec)
        val spoofedEvent = AppUpdateProtocol.createSignedReleaseEvent(
            manifest.copy(versionCode = 999, downloadUrls = listOf("https://evil.example/malware.apk")),
            attackerSec,
        )

        // Локально: злоумышленник отбрасывается даже с валидной BIP-340 подписью
        assertNull(AppUpdateProtocol.verifyAndDecodeManifest(spoofedEvent, setOf(devPub)))
        assertNotNull(AppUpdateProtocol.verifyAndDecodeManifest(devEvent, setOf(devPub)))

        // Живой E2E через реальные публичные Nostr-релеи
        val relays = listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net")
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
        val pubFrame = NostrSyncProtocol.buildPublishFrame(devEvent)
        var accepted = 0
        for (url in relays) {
            runCatching {
                val okLatch = CountDownLatch(1)
                var okTrue = false
                val buf = StringBuilder()
                val ws = http.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(4))
                    .buildAsync(
                        URI.create(url),
                        object : WebSocket.Listener {
                            override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                                buf.append(data)
                                if (last) {
                                    val msg = NostrSyncProtocol.parseRelayMessage(buf.toString())
                                    buf.setLength(0)
                                    if (msg is NostrSyncProtocol.RelayMessage.Ok && msg.eventId == devEvent.id) {
                                        okTrue = msg.accepted
                                        okLatch.countDown()
                                    }
                                }
                                webSocket.request(1)
                                return null
                            }
                        }
                    ).get(5, TimeUnit.SECONDS)
                ws.sendText(pubFrame, true).get(3, TimeUnit.SECONDS)
                okLatch.await(4, TimeUnit.SECONDS)
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "done")
                if (okTrue) accepted++
            }
        }
        assertTrue("Expected >= 2 relays to accept signed OTA release manifest, got $accepted", accepted >= 2)

        // Тянем релиз с релеев по публичному ключу разработчика
        val received = Collections.synchronizedList(mutableListOf<NostrEvent>())
        for (url in relays) {
            runCatching {
                val subId = "ota-" + UUID.randomUUID().toString().take(6)
                val reqFrame = AppUpdateProtocol.buildReleaseQueryFrame(subId, devPub)
                val eoseLatch = CountDownLatch(1)
                val buf = StringBuilder()
                val ws = http.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(4))
                    .buildAsync(
                        URI.create(url),
                        object : WebSocket.Listener {
                            override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                                buf.append(data)
                                if (last) {
                                    val msg = NostrSyncProtocol.parseRelayMessage(buf.toString())
                                    buf.setLength(0)
                                    when (msg) {
                                        is NostrSyncProtocol.RelayMessage.Event -> received.add(msg.event)
                                        is NostrSyncProtocol.RelayMessage.Eose -> eoseLatch.countDown()
                                        else -> Unit
                                    }
                                }
                                webSocket.request(1)
                                return null
                            }
                        }
                    ).get(5, TimeUnit.SECONDS)
                ws.sendText(reqFrame, true).get(3, TimeUnit.SECONDS)
                eoseLatch.await(4, TimeUnit.SECONDS)
                ws.sendText(NostrSyncProtocol.buildCloseFrame(subId), true)
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "done")
            }
        }

        val decoded = received.mapNotNull { AppUpdateProtocol.verifyAndDecodeManifest(it, setOf(devPub)) }.firstOrNull()
        assertNotNull("Client must fetch and verify developer-signed OTA manifest from live relays", decoded)
        assertEquals(2, decoded!!.versionCode)
        assertEquals("1.1.0-heroui", decoded.versionName)
        assertTrue(AppUpdateProtocol.verifyApkIntegrity(AppUpdateProtocol.sha256Hex(fakeApkBytes), decoded.apkSha256))
        assertFalse(AppUpdateProtocol.verifyApkIntegrity(AppUpdateProtocol.sha256Hex(fakeApkBytes + byteArrayOf(1)), decoded.apkSha256))
    }
}
