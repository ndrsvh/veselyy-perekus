package com.razdeli.domain.sync

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

@Serializable
sealed interface LanWirePacket {
    @Serializable
    @SerialName("hello")
    data class Hello(
        val deviceId: String,
        val displayName: String,
        /** Анонимный 12-символьный хеш ключа комнаты -> 16-символьные префиксы известных eventId. */
        val groupPrefixesByDigest: Map<String, List<String>>,
    ) : LanWirePacket

    @Serializable
    @SerialName("delta")
    data class Delta(
        val bundleBytes: ByteArray,
    ) : LanWirePacket

    @Serializable
    @SerialName("done")
    data object Done : LanWirePacket
}

/**
 * Адаптер локального хранилища для двустороннего LAN-обмена (Syncthing Local Discovery style).
 */
interface LanSyncStore {
    val localDeviceId: String
    val localDisplayName: String
    fun snapshotGroupPrefixesByDigest(): Map<String, List<String>>
    fun encodeMissingBundleForDigest(digest: String, remotePrefixes: Set<String>): ByteArray?
    fun applyRemoteBundle(bundleBytes: ByteArray): Int
}

data class LanHandshakeResult(
    val remoteDeviceId: String,
    val remoteDisplayName: String,
    val importedEvents: Int,
    val sentBundles: Int,
)

/**
 * Короткоживущий двусторонний TCP-транспорт для авто-синка устройств в одном Wi-Fi.
 * Все передаваемые события шифруются `AES-256-GCM` ключом комнаты (`SyncBundleCodec`);
 * чужие устройства в той же Wi-Fi сети не видят ни названий комнат, ни содержимого чеков.
 */
@OptIn(ExperimentalSerializationApi::class)
object LanSyncTransport {
    private const val MAX_PACKET_BYTES = 4 * 1024 * 1024 // 4 MB safety guard
    private const val SOCKET_TIMEOUT_MS = 5_000

    fun createServer(
        store: LanSyncStore,
        onPeerSynced: (LanHandshakeResult) -> Unit = {},
    ): LanSyncServer = LanSyncServer(store, onPeerSynced)

    /** Подключается к найденному по mDNS пиру в локальной сети и выполняет двусторонний обмен дельтами. */
    fun syncWithPeer(
        host: String,
        port: Int,
        store: LanSyncStore,
    ): LanHandshakeResult {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), SOCKET_TIMEOUT_MS)
            socket.soTimeout = SOCKET_TIMEOUT_MS
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

            // 1. Клиент отправляет свой Hello
            val myHello = LanWirePacket.Hello(
                deviceId = store.localDeviceId,
                displayName = store.localDisplayName,
                groupPrefixesByDigest = store.snapshotGroupPrefixesByDigest(),
            )
            writePacket(output, myHello)

            // 2. Читаем Hello сервера
            val serverHello = readPacket(input) as? LanWirePacket.Hello
                ?: error("Expected Hello from LAN peer")

            // 3. Сначала принимаем встречные дельты от сервера до Done (строгий half-duplex без deadlock)
            var importedEvents = 0
            while (true) {
                when (val pkt = readPacket(input)) {
                    is LanWirePacket.Delta -> {
                        importedEvents += runCatching { store.applyRemoteBundle(pkt.bundleBytes) }.getOrDefault(0)
                    }
                    is LanWirePacket.Done -> break
                    else -> break
                }
            }

            // 4. Теперь отправляем серверу недостающие у него дельты по общим комнатам
            var sentBundles = 0
            for ((digest, remotePrefixes) in serverHello.groupPrefixesByDigest) {
                val bundle = store.encodeMissingBundleForDigest(digest, remotePrefixes.toSet())
                if (bundle != null) {
                    writePacket(output, LanWirePacket.Delta(bundle))
                    sentBundles++
                }
            }
            writePacket(output, LanWirePacket.Done)

            return LanHandshakeResult(
                remoteDeviceId = serverHello.deviceId,
                remoteDisplayName = serverHello.displayName,
                importedEvents = importedEvents,
                sentBundles = sentBundles,
            )
        }
    }

    internal fun handleIncomingClient(
        socket: Socket,
        store: LanSyncStore,
    ): LanHandshakeResult {
        socket.use { s ->
            s.soTimeout = SOCKET_TIMEOUT_MS
            val input = DataInputStream(BufferedInputStream(s.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(s.getOutputStream()))

            // 1. Читаем Hello клиента
            val clientHello = readPacket(input) as? LanWirePacket.Hello
                ?: error("Expected Hello from LAN client")

            // 2. Отправляем свой Hello
            val myHello = LanWirePacket.Hello(
                deviceId = store.localDeviceId,
                displayName = store.localDisplayName,
                groupPrefixesByDigest = store.snapshotGroupPrefixesByDigest(),
            )
            writePacket(output, myHello)

            // 3. Отправляем клиенту недостающие события по общим комнатам
            var sentBundles = 0
            for ((digest, remotePrefixes) in clientHello.groupPrefixesByDigest) {
                val bundle = store.encodeMissingBundleForDigest(digest, remotePrefixes.toSet())
                if (bundle != null) {
                    writePacket(output, LanWirePacket.Delta(bundle))
                    sentBundles++
                }
            }
            writePacket(output, LanWirePacket.Done)

            // 4. Принимаем дельты от клиента до Done
            var importedEvents = 0
            while (true) {
                when (val pkt = readPacket(input)) {
                    is LanWirePacket.Delta -> {
                        importedEvents += runCatching { store.applyRemoteBundle(pkt.bundleBytes) }.getOrDefault(0)
                    }
                    is LanWirePacket.Done -> break
                    else -> break
                }
            }

            return LanHandshakeResult(
                remoteDeviceId = clientHello.deviceId,
                remoteDisplayName = clientHello.displayName,
                importedEvents = importedEvents,
                sentBundles = sentBundles,
            )
        }
    }

    private fun writePacket(output: DataOutputStream, packet: LanWirePacket) {
        val bytes = Cbor.Default.encodeToByteArray<LanWirePacket>(packet)
        require(bytes.size <= MAX_PACKET_BYTES) { "LAN packet too large: ${bytes.size}" }
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    private fun readPacket(input: DataInputStream): LanWirePacket {
        val len = input.readInt()
        require(len in 1..MAX_PACKET_BYTES) { "Invalid LAN packet length: $len" }
        val bytes = ByteArray(len)
        input.readFully(bytes)
        return Cbor.Default.decodeFromByteArray<LanWirePacket>(bytes)
    }
}

class LanSyncServer internal constructor(
    private val store: LanSyncStore,
    private val onPeerSynced: (LanHandshakeResult) -> Unit,
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    val localPort: Int
        get() = serverSocket?.localPort ?: -1

    fun start(): Int {
        if (!running.compareAndSet(false, true)) return localPort
        val ss = ServerSocket(0)
        serverSocket = ss
        val thread = Thread({
            while (running.get() && !ss.isClosed) {
                try {
                    val client = ss.accept()
                    Thread({
                        runCatching {
                            val result = LanSyncTransport.handleIncomingClient(client, store)
                            onPeerSynced(result)
                        }
                    }, "razdeli-lan-peer").apply { isDaemon = true; start() }
                } catch (_: Exception) {
                    if (!running.get()) break
                }
            }
        }, "razdeli-lan-accept").apply { isDaemon = true }
        acceptThread = thread
        thread.start()
        return ss.localPort
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
    }
}
