package com.razdeli.domain.sync

import com.razdeli.domain.balance.BalanceCalculator
import com.razdeli.domain.balance.OptimalSettlementSolver
import com.razdeli.domain.crdt.EventPayload
import com.razdeli.domain.crdt.GroupEvent
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.GroupStateReducer
import com.razdeli.domain.crdt.Hlc
import com.razdeli.domain.crdt.ReceiptItemData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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

class HybridSyncE2ETest {

    /** Простое in-memory хранилище устройства для E2E тестов синка между несколькими телефонами. */
    private class SimulatedDevice(
        override val localDeviceId: String,
        override val localDisplayName: String,
    ) : LanSyncStore {
        private val groupKeys = LinkedHashMap<String, ByteArray>()
        private val eventsByGroup = LinkedHashMap<String, MutableMap<String, GroupEvent>>()

        fun joinGroup(groupId: String, groupKey: ByteArray) {
            groupKeys[groupId] = groupKey
            eventsByGroup.getOrPut(groupId) { LinkedHashMap() }
        }

        fun appendLocal(event: GroupEvent) {
            eventsByGroup.getOrPut(event.groupId) { LinkedHashMap() }[event.eventId] = event
        }

        fun state(groupId: String): GroupState =
            GroupStateReducer.reduce(groupId, eventsByGroup[groupId]?.values.orEmpty())

        fun events(groupId: String): List<GroupEvent> =
            eventsByGroup[groupId]?.values?.toList().orEmpty()

        override fun snapshotGroupPrefixesByDigest(): Map<String, List<String>> = synchronized(this) {
            val out = LinkedHashMap<String, List<String>>()
            for ((gid, key) in groupKeys) {
                val digest = NostrSyncProtocol.deriveLanDigest(key)
                out[digest] = eventsByGroup[gid]?.keys?.map { it.take(16) }.orEmpty()
            }
            out
        }

        override fun encodeMissingBundleForDigest(digest: String, remotePrefixes: Set<String>): ByteArray? =
            synchronized(this) {
                for ((gid, key) in groupKeys) {
                    if (NostrSyncProtocol.deriveLanDigest(key) == digest) {
                        val missing = SyncBundleCodec.diffMissingEvents(events(gid), remotePrefixes)
                        if (missing.isEmpty()) return null
                        return SyncBundleCodec.encode(gid, missing, key)
                    }
                }
                null
            }

        override fun applyRemoteBundle(bundleBytes: ByteArray): Int = synchronized(this) {
            val gid = SyncBundleCodec.peekGroupId(bundleBytes)
            val key = groupKeys[gid] ?: return 0
            val decoded = SyncBundleCodec.decode(bundleBytes, key)
            val map = eventsByGroup.getOrPut(gid) { LinkedHashMap() }
            var added = 0
            for (ev in decoded.events) {
                if (ev.groupId == gid && ev.hasValidEventId() && ev.eventId !in map) {
                    map[ev.eventId] = ev
                    added++
                }
            }
            added
        }
    }

    @Test
    fun `E2E LAN TCP two-peer sync merges receipts bidirectionally and isolates stranger peer`() {
        val groupId = "room-${UUID.randomUUID()}"
        val sharedKey = AesGcmGroupCipher.generateGroupKey()
        val strangerKey = AesGcmGroupCipher.generateGroupKey()

        val peerA = SimulatedDevice("dev-andrey", "Андрей")
        val peerB = SimulatedDevice("dev-dima", "Дима")
        val peerC = SimulatedDevice("dev-stranger", "Незнакомец")

        peerA.joinGroup(groupId, sharedKey)
        peerB.joinGroup(groupId, sharedKey)
        peerC.joinGroup("stranger-room", strangerKey)

        // Андрей создаёт группу, участников и Чек 1 (1 000 ₽)
        val t0 = 1_750_000_000_000L
        peerA.appendLocal(GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0, 0, "andrey"), EventPayload.GroupCreated("Обед")))
        peerA.appendLocal(GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0 + 1, 0, "andrey"), EventPayload.MemberUpserted("andrey", "Андрей", "#4A82F5")))
        peerA.appendLocal(GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0 + 2, 0, "andrey"), EventPayload.MemberUpserted("dima", "Дима", "#E67E35")))
        peerA.appendLocal(
            GroupEvent.createUnsigned(
                groupId,
                "andrey",
                Hlc(t0 + 3, 0, "andrey"),
                EventPayload.ReceiptUpserted(
                    receiptId = "r1",
                    paidByMemberId = "andrey",
                    merchantName = "Ростикс",
                    purchasedAtMs = t0,
                    items = listOf(ReceiptItemData("i1", "Стрипсы", 1000, 100_000)),
                ),
            )
        )
        peerA.appendLocal(GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0 + 4, 0, "andrey"), EventPayload.ItemShareSet("r1", "i1", "andrey", 1)))
        peerA.appendLocal(GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0 + 5, 0, "andrey"), EventPayload.ItemShareSet("r1", "i1", "dima", 1)))

        // Дима параллельно офлайн добавляет Чек 2 (Кофе 400 ₽, оплатил Дима, пили оба)
        peerB.appendLocal(
            GroupEvent.createUnsigned(
                groupId,
                "dima",
                Hlc(t0 + 100, 0, "dima"),
                EventPayload.ReceiptUpserted(
                    receiptId = "r2",
                    paidByMemberId = "dima",
                    merchantName = "Кофейня",
                    purchasedAtMs = t0 + 100,
                    items = listOf(ReceiptItemData("i2", "Два латте", 1000, 40_000)),
                ),
            )
        )
        peerB.appendLocal(GroupEvent.createUnsigned(groupId, "dima", Hlc(t0 + 101, 0, "dima"), EventPayload.ItemShareSet("r2", "i2", "andrey", 1)))
        peerB.appendLocal(GroupEvent.createUnsigned(groupId, "dima", Hlc(t0 + 102, 0, "dima"), EventPayload.ItemShareSet("r2", "i2", "dima", 1)))

        // Незнакомец в том же Wi-Fi имеет свою комнату
        peerC.appendLocal(GroupEvent.createUnsigned("stranger-room", "stranger", Hlc(t0, 0, "stranger"), EventPayload.GroupCreated("Секретная")))

        val serverSyncedLatch = CountDownLatch(1)
        val server = LanSyncTransport.createServer(peerA) { res ->
            if (res.remoteDeviceId == "dev-dima") serverSyncedLatch.countDown()
        }
        val port = server.start()
        try {
            // 1. Дима и Андрей встречаются в одном Wi-Fi -> один TCP handshake
            val resB = LanSyncTransport.syncWithPeer("127.0.0.1", port, peerB)
            assertTrue("Server did not finish handling Peer B", serverSyncedLatch.await(3, TimeUnit.SECONDS))
            assertEquals("Андрей", resB.remoteDisplayName)
            assertEquals(6, resB.importedEvents)
            assertEquals(1, resB.sentBundles)

            // Оба устройства сходятся к абсолютно одинаковым чекам и балансам:
            // Андрей заплатил 1000, съел 500 + 200 = 700 -> +300 ₽ (+30_000 коп)
            // Дима заплатил 400, съел 500 + 200 = 700 -> -300 ₽ (-30_000 коп)
            val stateA = peerA.state(groupId)
            val stateB = peerB.state(groupId)
            assertEquals(2, stateA.receipts.size)
            assertEquals(2, stateB.receipts.size)

            val balA = BalanceCalculator.calculateGroupBalances(stateA, setOf("andrey", "dima"))
            val balB = BalanceCalculator.calculateGroupBalances(stateB, setOf("andrey", "dima"))
            assertEquals(30_000L, balA.memberBalancesMinor["andrey"])
            assertEquals(-30_000L, balA.memberBalancesMinor["dima"])
            assertEquals(balA.memberBalancesMinor, balB.memberBalancesMinor)

            // 2. Повторный синк не пересылает ничего лишнего (идемпотентность дельт)
            val resB2 = LanSyncTransport.syncWithPeer("127.0.0.1", port, peerB)
            assertEquals(0, resB2.importedEvents)
            assertEquals(0, resB2.sentBundles)

            // 3. Незнакомец в том же Wi-Fi ничего не получает и ничего не портит
            val resC = LanSyncTransport.syncWithPeer("127.0.0.1", port, peerC)
            assertEquals(0, resC.importedEvents)
            assertEquals(0, resC.sentBundles)
            assertEquals(2, peerA.state(groupId).receipts.size)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `E2E LIVE Nostr relays asynchronous delayed check-in between two offline-interleaved devices`() {
        val groupId = "e2e-nostr-${UUID.randomUUID()}"
        val groupKey = AesGcmGroupCipher.generateGroupKey()
        val wrongKey = AesGcmGroupCipher.generateGroupKey()
        val channelTag = NostrSyncProtocol.deriveChannelTag(groupKey)

        val deviceA = SimulatedDevice("phone-andrey", "Андрей")
        val deviceB = SimulatedDevice("phone-dima", "Дима")
        deviceA.joinGroup(groupId, groupKey)
        deviceB.joinGroup(groupId, groupKey)

        val relays = listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net")
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

        // ШАГ 1: Андрей на месте создаёт чек (Пицца 1 000 ₽ + Бургер 500 ₽) и отмечает только себя на Пицце
        val t0 = System.currentTimeMillis()
        val initialEvents = listOf(
            GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0, 0, "andrey"), EventPayload.GroupCreated("Пятничный перекус")),
            GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0 + 1, 0, "andrey"), EventPayload.MemberUpserted("andrey", "Андрей", "#4A82F5")),
            GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0 + 2, 0, "andrey"), EventPayload.MemberUpserted("dima", "Дима", "#E67E35")),
            GroupEvent.createUnsigned(
                groupId,
                "andrey",
                Hlc(t0 + 3, 0, "andrey"),
                EventPayload.ReceiptUpserted(
                    receiptId = "r-pizza",
                    paidByMemberId = "andrey",
                    merchantName = "Пицца и Бар",
                    purchasedAtMs = t0,
                    items = listOf(
                        ReceiptItemData("pizza", "Пицца Пепперони", 1000, 100_000),
                        ReceiptItemData("burger", "Бургер", 1000, 50_000),
                    ),
                ),
            ),
            GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0 + 4, 0, "andrey"), EventPayload.ItemShareSet("r-pizza", "pizza", "andrey", 1)),
        )
        initialEvents.forEach(deviceA::appendLocal)

        val bundleA = SyncBundleCodec.encode(groupId, initialEvents, groupKey)
        val nostrEvA = NostrSyncProtocol.createSignedSyncEvent(groupKey, bundleA)

        // Публикуем на реальные живые релеи (Дима в этот момент полностью офлайн!)
        val acceptedA = publishToRelays(http, relays, nostrEvA)
        assertTrue("Expected at least 2 public relays to accept initial E2EE event, got $acceptedA", acceptedA >= 2)

        // ШАГ 2: Спустя время Дима открывает приложение (Андрей уже офлайн), тянет с релеев
        val pulledByB = pullFromRelays(http, relays, channelTag)
        assertTrue("Device B should receive Device A's Nostr event", pulledByB.any { it.id == nostrEvA.id })

        // Проверяем, что злоумышленник с чужим ключом НЕ может расшифровать сырой пакет с релея
        val rawBundleFromRelay = NostrSyncProtocol.extractBundleBytes(pulledByB.first { it.id == nostrEvA.id })!!
        try {
            SyncBundleCodec.decode(rawBundleFromRelay, wrongKey)
            fail("Wrong key must NOT decrypt AES-256-GCM SyncBundle")
        } catch (_: Exception) {
            // Expected AEADBadTagException
        }

        // Дима расшифровывает своим groupKey и мержит
        for (ev in pulledByB) {
            NostrSyncProtocol.extractBundleBytes(ev)?.let { deviceB.applyRemoteBundle(it) }
        }
        assertEquals(1, deviceB.state(groupId).receipts.size)
        assertEquals("Пицца и Бар", deviceB.state(groupId).receipts["r-pizza"]?.merchantName)

        // ШАГ 3: «Спустя 2 дня» Дима доотмечает свои позиции (половина Пиццы + весь Бургер)
        val twoDaysLater = t0 + 2L * 24L * 3600L * 1000L
        val dimaDelayedEvents = listOf(
            GroupEvent.createUnsigned(groupId, "dima", Hlc(twoDaysLater, 0, "dima"), EventPayload.ItemShareSet("r-pizza", "pizza", "dima", 1)),
            GroupEvent.createUnsigned(groupId, "dima", Hlc(twoDaysLater + 1, 0, "dima"), EventPayload.ItemShareSet("r-pizza", "burger", "dima", 1)),
        )
        dimaDelayedEvents.forEach(deviceB::appendLocal)

        val bundleB = SyncBundleCodec.encode(groupId, dimaDelayedEvents, groupKey)
        val nostrEvB = NostrSyncProtocol.createSignedSyncEvent(groupKey, bundleB)
        val acceptedB = publishToRelays(http, relays, nostrEvB)
        assertTrue("Expected at least 2 public relays to accept Dima's delayed check-in, got $acceptedB", acceptedB >= 2)

        // ШАГ 4: Андрей открывает приложение, подтягивает отложенную отметку Димы и получает точный расчёт!
        val pulledByA = pullFromRelays(http, relays, channelTag)
        assertTrue("Device A should receive Dima's delayed check-in event", pulledByA.any { it.id == nostrEvB.id })
        for (ev in pulledByA) {
            NostrSyncProtocol.extractBundleBytes(ev)?.let { deviceA.applyRemoteBundle(it) }
        }

        val finalBalA = BalanceCalculator.calculateGroupBalances(deviceA.state(groupId), setOf("andrey", "dima"))
        val finalBalB = BalanceCalculator.calculateGroupBalances(deviceB.state(groupId), setOf("andrey", "dima"))
        // Андрей заплатил 1 500 ₽, съел полпиццы (500 ₽) -> +1 000 ₽ (+100_000 коп)
        // Дима заплатил 0 ₽, съел полпиццы (500 ₽) + бургер (500 ₽) -> -1 000 ₽ (-100_000 коп)
        assertEquals(100_000L, finalBalA.memberBalancesMinor["andrey"])
        assertEquals(-100_000L, finalBalA.memberBalancesMinor["dima"])
        assertEquals(finalBalA.memberBalancesMinor, finalBalB.memberBalancesMinor)

        val transfers = OptimalSettlementSolver.solve(finalBalA.memberBalancesMinor)
        assertEquals(1, transfers.size)
        assertEquals("dima", transfers.first().fromMemberId)
        assertEquals("andrey", transfers.first().toMemberId)
        assertEquals(100_000L, transfers.first().amountMinor)
    }

    @Test
    fun `E2E LIVE Remote Room Invite link lets a brand new device join and pull full history from Nostr relays`() {
        val groupId = "remote-invite-${UUID.randomUUID()}"
        val groupKey = AesGcmGroupCipher.generateGroupKey()
        val relays = listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net")
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

        // Хост создаёт комнату и отправляет историю в релеи
        val host = SimulatedDevice("host-phone", "Андрей")
        host.joinGroup(groupId, groupKey)
        val t0 = System.currentTimeMillis()
        val hostEvents = listOf(
            GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0, 0, "andrey"), EventPayload.GroupCreated("Дача на выходные")),
            GroupEvent.createUnsigned(groupId, "andrey", Hlc(t0 + 1, 0, "andrey"), EventPayload.MemberUpserted("andrey", "Андрей", "#2962FF")),
            GroupEvent.createUnsigned(
                groupId,
                "andrey",
                Hlc(t0 + 2, 0, "andrey"),
                EventPayload.ReceiptUpserted(
                    receiptId = "r-shashlik",
                    paidByMemberId = "andrey",
                    merchantName = "Мясная лавка",
                    purchasedAtMs = t0,
                    items = listOf(ReceiptItemData("meat", "Шашлык 3 кг", 1000, 240_000)),
                ),
            ),
        )
        hostEvents.forEach(host::appendLocal)

        val nostrEv = NostrSyncProtocol.createSignedSyncEvent(
            groupKey = groupKey,
            bundleBytes = SyncBundleCodec.encode(groupId, hostEvents, groupKey),
        )
        assertTrue(publishToRelays(http, relays, nostrEv) >= 2)

        // Хост копирует короткую ссылку-приглашение и кидает в Telegram вместе с обычным текстом
        val inviteLink = RoomInviteCodec.encodeLink(groupId, groupKey, "Дача на выходные")
        val chatMessage = "Привет! Заходи в нашу комнату «Весёлого перекуса»: $inviteLink — отметь свой шашлык!"

        // Новый друг в другом городе вставляет сообщение -> декодирует приглашение -> тянет историю с релеев
        val decoded = RoomInviteCodec.decode(chatMessage)
        assertTrue(decoded != null)
        assertEquals(groupId, decoded!!.groupId)
        assertEquals("Дача на выходные", decoded.groupName)

        val remoteFriend = SimulatedDevice("friend-phone", "Катя")
        remoteFriend.joinGroup(decoded.groupId, decoded.groupKey)

        val channelTag = NostrSyncProtocol.deriveChannelTag(decoded.groupKey)
        val pulled = pullFromRelays(http, relays, channelTag)
        for (ev in pulled) {
            NostrSyncProtocol.extractBundleBytes(ev)?.let { remoteFriend.applyRemoteBundle(it) }
        }

        val friendState = remoteFriend.state(decoded.groupId)
        assertEquals("Дача на выходные", friendState.name)
        assertEquals(1, friendState.receipts.size)
        assertEquals("Мясная лавка", friendState.receipts["r-shashlik"]?.merchantName)
        assertEquals(240_000L, friendState.receipts["r-shashlik"]?.totalMinor)
    }

    private fun publishToRelays(http: HttpClient, relays: List<String>, event: NostrEvent): Int {
        val frame = NostrSyncProtocol.buildPublishFrame(event)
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
                                    if (msg is NostrSyncProtocol.RelayMessage.Ok && msg.eventId == event.id) {
                                        okTrue = msg.accepted
                                        okLatch.countDown()
                                    }
                                }
                                webSocket.request(1)
                                return null
                            }
                        }
                    ).get(5, TimeUnit.SECONDS)
                ws.sendText(frame, true).get(3, TimeUnit.SECONDS)
                okLatch.await(4, TimeUnit.SECONDS)
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "done")
                if (okTrue) accepted++
            }
        }
        return accepted
    }

    private fun pullFromRelays(http: HttpClient, relays: List<String>, channelTag: String): List<NostrEvent> {
        val byId = Collections.synchronizedMap(LinkedHashMap<String, NostrEvent>())
        for (url in relays) {
            runCatching {
                val subId = "e2e-" + UUID.randomUUID().toString().take(6)
                val reqFrame = NostrSyncProtocol.buildReqFrame(subId, listOf(channelTag), sinceEpochSec = 0L, limit = 50)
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
                                        is NostrSyncProtocol.RelayMessage.Event -> byId.putIfAbsent(msg.event.id, msg.event)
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
        return byId.values.toList()
    }
}
