package com.razdeli.app.sync

import android.content.Context
import android.os.Build
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.razdeli.app.data.RazdeliRepository
import com.razdeli.domain.crdt.GroupEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray

enum class NearbyMode {
    IDLE,
    HOSTING,
    DISCOVERING,
    CONNECTING,
    CONNECTED_AS_GUEST,
}

data class DiscoveredRoom(
    val endpointId: String,
    val hostName: String,
    val groupName: String,
)

data class ConnectedPeer(
    val endpointId: String,
    val displayName: String,
    val syncedEventsCount: Int = 0,
)

data class NearbyRoomState(
    val mode: NearbyMode = NearbyMode.IDLE,
    val activeGroupId: String? = null,
    val discoveredRooms: List<DiscoveredRoom> = emptyList(),
    val connectedPeers: List<ConnectedPeer> = emptyList(),
    val lastMessage: String? = null,
    val errorMessage: String? = null,
)

@Serializable
private sealed interface WirePacket {
    @Serializable
    @SerialName("offer")
    data class GroupOffer(
        val groupId: String,
        val groupKey: ByteArray,
    ) : WirePacket

    @Serializable
    @SerialName("hello")
    data class Hello(
        val groupId: String,
        val displayName: String,
        val knownPrefixes: List<String>,
    ) : WirePacket

    @Serializable
    @SerialName("delta")
    data class SyncDelta(
        val bundleBytes: ByteArray,
    ) : WirePacket
}

/**
 * Управление локальной комнатой обмена через Google Nearby Connections (P2P_STAR).
 * Плательщик становится временным хостом (startAdvertising), друзья подключаются (startDiscovery).
 * Интернет и общий Wi-Fi роутер не требуются (используются BLE и Wi-Fi Direct).
 */
@OptIn(ExperimentalSerializationApi::class)
class NearbyRoomManager(
    context: Context,
    private val repository: RazdeliRepository,
) {
    private val client: ConnectionsClient = Nearby.getConnectionsClient(context.applicationContext)

    private val _state = MutableStateFlow(NearbyRoomState())
    val state: StateFlow<NearbyRoomState> = _state.asStateFlow()

    private val pendingPeerNames = LinkedHashMap<String, String>()
    private val connectedEndpoints = LinkedHashMap<String, ConnectedPeer>()
    private var hostEndpointId: String? = null

    init {
        repository.onLocalEventsAppended = { groupId, newEvents ->
            onLocalEventsCreated(groupId, newEvents)
        }
    }

    fun startHosting(groupId: String, hostName: String, groupName: String) {
        stop()
        val endpointLabel = "$hostName|$groupName"
        _state.value = NearbyRoomState(
            mode = NearbyMode.HOSTING,
            activeGroupId = groupId,
            lastMessage = "Комната открыта, ждём друзей рядом",
        )
        val options = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_STAR)
            .build()
        client.startAdvertising(endpointLabel, SERVICE_ID, connectionLifecycleCallback, options)
            .addOnFailureListener { e ->
                _state.value = _state.value.copy(
                    mode = NearbyMode.IDLE,
                    errorMessage = "Не удалось открыть комнату: ${e.localizedMessage ?: "проверьте Bluetooth и Wi-Fi"}",
                )
            }
    }

    fun startDiscovery() {
        stop()
        _state.value = NearbyRoomState(
            mode = NearbyMode.DISCOVERING,
            lastMessage = "Ищем открытую комнату рядом",
        )
        val options = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_STAR)
            .build()
        client.startDiscovery(SERVICE_ID, endpointDiscoveryCallback, options)
            .addOnFailureListener { e ->
                _state.value = _state.value.copy(
                    mode = NearbyMode.IDLE,
                    errorMessage = "Не удалось начать поиск: ${e.localizedMessage ?: "проверьте Bluetooth и Wi-Fi"}",
                )
            }
    }

    fun connectToRoom(endpointId: String, myName: String) {
        _state.value = _state.value.copy(
            mode = NearbyMode.CONNECTING,
            errorMessage = null,
            lastMessage = "Подключаемся к комнате",
        )
        client.requestConnection(myName, endpointId, connectionLifecycleCallback)
            .addOnFailureListener { e ->
                _state.value = _state.value.copy(
                    mode = NearbyMode.DISCOVERING,
                    errorMessage = "Не удалось подключиться: ${e.localizedMessage ?: "попробуйте ещё раз"}",
                )
            }
    }

    fun stop() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        pendingPeerNames.clear()
        connectedEndpoints.clear()
        hostEndpointId = null
        _state.value = NearbyRoomState()
    }

    private fun onLocalEventsCreated(groupId: String, events: List<GroupEvent>) {
        val current = _state.value
        if (current.activeGroupId != groupId || connectedEndpoints.isEmpty()) return
        val bundle = repository.encodeDeltaBundle(groupId, events) ?: return
        val packetBytes = Cbor.Default.encodeToByteArray<WirePacket>(WirePacket.SyncDelta(bundle))
        val payload = Payload.fromBytes(packetBytes)
        val targets = connectedEndpoints.keys.toList()
        if (targets.isNotEmpty()) {
            client.sendPayload(targets, payload)
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val parts = info.endpointName.split("|", limit = 2)
            val hostName = parts.getOrNull(0).orEmpty().ifEmpty { "Хост" }
            val groupName = parts.getOrNull(1).orEmpty().ifEmpty { "Весёлый перекус" }
            val room = DiscoveredRoom(endpointId, hostName, groupName)
            val updated = _state.value.discoveredRooms.filterNot { it.endpointId == endpointId } + room
            _state.value = _state.value.copy(discoveredRooms = updated)
        }

        override fun onEndpointLost(endpointId: String) {
            val updated = _state.value.discoveredRooms.filterNot { it.endpointId == endpointId }
            _state.value = _state.value.copy(discoveredRooms = updated)
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            pendingPeerNames[endpointId] = info.endpointName.substringBefore("|")
            client.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            val peerName = pendingPeerNames.remove(endpointId) ?: "Друг"
            if (result.status.statusCode != ConnectionsStatusCodes.STATUS_OK) {
                if (_state.value.mode == NearbyMode.CONNECTING) {
                    _state.value = _state.value.copy(
                        mode = NearbyMode.DISCOVERING,
                        errorMessage = "Соединение отклонено или прервано",
                    )
                }
                return
            }

            connectedEndpoints[endpointId] = ConnectedPeer(endpointId, peerName)
            if (_state.value.mode == NearbyMode.HOSTING) {
                val gid = _state.value.activeGroupId ?: return
                val groupKey = repository.getGroupKey(gid) ?: return
                sendPacket(endpointId, WirePacket.GroupOffer(gid, groupKey))
                sendHello(endpointId, gid)
                _state.value = _state.value.copy(
                    connectedPeers = connectedEndpoints.values.toList(),
                    lastMessage = "$peerName подключился к комнате",
                )
            } else {
                client.stopDiscovery()
                hostEndpointId = endpointId
                _state.value = _state.value.copy(
                    mode = NearbyMode.CONNECTED_AS_GUEST,
                    connectedPeers = connectedEndpoints.values.toList(),
                    lastMessage = "Подключено к комнате ($peerName)",
                )
            }
        }

        override fun onDisconnected(endpointId: String) {
            val removed = connectedEndpoints.remove(endpointId)
            if (endpointId == hostEndpointId) {
                hostEndpointId = null
                _state.value = _state.value.copy(
                    mode = NearbyMode.IDLE,
                    connectedPeers = emptyList(),
                    lastMessage = "Комната закрыта хостом",
                )
            } else {
                _state.value = _state.value.copy(
                    connectedPeers = connectedEndpoints.values.toList(),
                    lastMessage = removed?.let { "${it.displayName} отключился" },
                )
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val packet = runCatching { Cbor.Default.decodeFromByteArray<WirePacket>(bytes) }.getOrNull() ?: return
            handlePacket(endpointId, packet)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private fun handlePacket(fromEndpointId: String, packet: WirePacket) {
        when (packet) {
            is WirePacket.GroupOffer -> {
                repository.registerJoinedGroup(packet.groupId, packet.groupKey)
                repository.selectGroup(packet.groupId)
                _state.value = _state.value.copy(activeGroupId = packet.groupId)
                sendHello(fromEndpointId, packet.groupId)
            }

            is WirePacket.Hello -> {
                val existing = connectedEndpoints[fromEndpointId]
                if (existing != null) {
                    connectedEndpoints[fromEndpointId] = existing.copy(displayName = packet.displayName)
                }
                val missingBundle = repository.encodeMissingBundle(packet.groupId, packet.knownPrefixes.toSet())
                if (missingBundle != null) {
                    sendPacket(fromEndpointId, WirePacket.SyncDelta(missingBundle))
                }
                _state.value = _state.value.copy(connectedPeers = connectedEndpoints.values.toList())
            }

            is WirePacket.SyncDelta -> {
                val added = repository.applyRemoteBundle(packet.bundleBytes)
                if (added.isNotEmpty()) {
                    val peer = connectedEndpoints[fromEndpointId]
                    if (peer != null) {
                        connectedEndpoints[fromEndpointId] = peer.copy(
                            syncedEventsCount = peer.syncedEventsCount + added.size
                        )
                    }
                    // Если мы хост — ретранслируем новые события всем остальным друзьям за столом
                    if (_state.value.mode == NearbyMode.HOSTING) {
                        val otherTargets = connectedEndpoints.keys.filter { it != fromEndpointId }
                        if (otherTargets.isNotEmpty()) {
                            val relayBytes = Cbor.Default.encodeToByteArray<WirePacket>(packet)
                            client.sendPayload(otherTargets, Payload.fromBytes(relayBytes))
                        }
                    }
                    _state.value = _state.value.copy(
                        connectedPeers = connectedEndpoints.values.toList(),
                        lastMessage = "Синхронизировано событий: +${added.size}",
                    )
                }
            }
        }
    }

    private fun sendHello(endpointId: String, groupId: String) {
        val myName = repository.profile.value?.displayName ?: "Участник"
        val prefixes = repository.getKnownEventPrefixes(groupId).toList()
        sendPacket(endpointId, WirePacket.Hello(groupId, myName, prefixes))
    }

    private fun sendPacket(endpointId: String, packet: WirePacket) {
        val bytes = Cbor.Default.encodeToByteArray<WirePacket>(packet)
        client.sendPayload(endpointId, Payload.fromBytes(bytes))
    }

    companion object {
        private const val SERVICE_ID = "com.razdeli.sync.v1"

        fun requiredPermissions(): Array<String> = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(android.Manifest.permission.NEARBY_WIFI_DEVICES)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(android.Manifest.permission.BLUETOOTH_ADVERTISE)
                add(android.Manifest.permission.BLUETOOTH_CONNECT)
                add(android.Manifest.permission.BLUETOOTH_SCAN)
            } else {
                add(android.Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }.toTypedArray()
    }
}
