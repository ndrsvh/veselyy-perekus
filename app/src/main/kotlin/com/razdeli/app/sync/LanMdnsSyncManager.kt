package com.razdeli.app.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.razdeli.app.data.AppPreferences
import com.razdeli.app.data.RazdeliRepository
import com.razdeli.domain.sync.LanSyncServer
import com.razdeli.domain.sync.LanSyncStore
import com.razdeli.domain.sync.LanSyncTransport
import com.razdeli.domain.sync.NostrSyncProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class LanPeerInfo(
    val serviceName: String,
    val displayName: String,
    val host: String,
    val port: Int,
    val lastSyncedAtMs: Long = 0L,
)

data class LanSyncState(
    val enabled: Boolean = true,
    val running: Boolean = false,
    val peers: List<LanPeerInfo> = emptyList(),
    val importedEventsCount: Int = 0,
    val lastSyncAtMs: Long = 0L,
)

/**
 * Автоматическое обнаружение и обмен в локальной Wi-Fi сети (аналог Syncthing Local Discovery)
 * через нативный Android `NsdManager` (mDNS `_razdeli._tcp.`) и зашифрованный TCP-обмен дельтами.
 *
 * Работает без интернета и без лишних разрешений (только Wi-Fi); включается пока приложение
 * на экране и автоматически останавливается в фоне, чтобы не тратить батарею.
 */
class LanMdnsSyncManager(
    context: Context,
    private val repository: RazdeliRepository,
    private val preferences: AppPreferences,
) {
    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? = runCatching {
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    }.getOrNull()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val knownPeers = ConcurrentHashMap<String, LanPeerInfo>()
    private var debouncedPushJob: Job? = null
    private var periodicLanSyncJob: Job? = null

    private var server: LanSyncServer? = null
    private var registeredServiceName: String? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var isStarted = false

    private val _state = MutableStateFlow(
        LanSyncState(enabled = preferences.settings.value.lanSyncEnabled)
    )
    val state: StateFlow<LanSyncState> = _state.asStateFlow()

    var onRemoteEventsImported: ((addedCount: Int, peerName: String) -> Unit)? = null

    private val lanStore = object : LanSyncStore {
        override val localDeviceId: String
            get() = repository.profile.value?.memberId?.take(12) ?: "anon"

        override val localDisplayName: String
            get() = repository.profile.value?.displayName?.take(24) ?: "Участник"

        override fun snapshotGroupPrefixesByDigest(): Map<String, List<String>> {
            val out = LinkedHashMap<String, List<String>>()
            for (gid in repository.getAllGroupIds()) {
                val key = repository.getGroupKey(gid) ?: continue
                val digest = NostrSyncProtocol.deriveLanDigest(key)
                out[digest] = repository.getKnownEventPrefixes(gid).toList()
            }
            return out
        }

        override fun encodeMissingBundleForDigest(digest: String, remotePrefixes: Set<String>): ByteArray? {
            for (gid in repository.getAllGroupIds()) {
                val key = repository.getGroupKey(gid) ?: continue
                if (NostrSyncProtocol.deriveLanDigest(key) == digest) {
                    return repository.encodeMissingBundle(gid, remotePrefixes)
                }
            }
            return null
        }

        override fun applyRemoteBundle(bundleBytes: ByteArray): Int {
            return repository.applyRemoteBundle(bundleBytes).size
        }
    }

    init {
        repository.addLocalEventsListener { _, _ ->
            if (isStarted && preferences.settings.value.lanSyncEnabled && knownPeers.isNotEmpty()) {
                schedulePushToKnownPeers()
            }
        }
    }

    fun startIfEnabled() {
        val enabled = preferences.settings.value.lanSyncEnabled
        _state.value = _state.value.copy(enabled = enabled)
        if (!enabled) {
            stop()
            return
        }
        val mgr = nsdManager ?: return
        if (isStarted) return
        isStarted = true

        val srv = LanSyncTransport.createServer(lanStore) { result ->
            val now = System.currentTimeMillis()
            _state.value = _state.value.copy(
                importedEventsCount = _state.value.importedEventsCount + result.importedEvents,
                lastSyncAtMs = now,
            )
            if (result.importedEvents > 0) {
                onRemoteEventsImported?.invoke(result.importedEvents, result.remoteDisplayName)
            }
        }
        val port = runCatching { srv.start() }.getOrElse {
            isStarted = false
            return
        }
        server = srv

        val shortId = lanStore.localDeviceId.take(8)
        val serviceName = "razdeli-$shortId"
        val serviceInfo = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = SERVICE_TYPE
            this.port = port
            setAttribute("v", "1")
            setAttribute("n", lanStore.localDisplayName)
        }

        val regListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                registeredServiceName = info.serviceName
                _state.value = _state.value.copy(running = true)
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                registeredServiceName = null
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) {
                registeredServiceName = null
            }

            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = regListener
        runCatching {
            mgr.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, regListener)
        }

        val discListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _state.value = _state.value.copy(running = true)
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType != SERVICE_TYPE && !service.serviceType.contains("_razdeli._tcp")) return
                if (service.serviceName == registeredServiceName || service.serviceName == serviceName) return
                resolveAndSync(service)
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                knownPeers.remove(service.serviceName)
                publishPeersSnapshot()
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { mgr.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discoveryListener = discListener
        runCatching {
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discListener)
        }

        // Лёгкий локальный пульс каждые 12 с, пока приложение открыто и есть пиры в Wi-Fi
        periodicLanSyncJob?.cancel()
        periodicLanSyncJob = scope.launch {
            while (isActive && isStarted) {
                delay(LAN_HEARTBEAT_MS)
                if (isStarted && knownPeers.isNotEmpty()) {
                    syncAllKnownPeersParallel()
                }
            }
        }
    }

    fun stop() {
        if (!isStarted) {
            _state.value = _state.value.copy(
                enabled = preferences.settings.value.lanSyncEnabled,
                running = false,
            )
            return
        }
        isStarted = false
        debouncedPushJob?.cancel()
        periodicLanSyncJob?.cancel()
        periodicLanSyncJob = null
        registrationListener?.let { l -> runCatching { nsdManager?.unregisterService(l) } }
        discoveryListener?.let { l -> runCatching { nsdManager?.stopServiceDiscovery(l) } }
        registrationListener = null
        discoveryListener = null
        registeredServiceName = null
        server?.stop()
        server = null
        knownPeers.clear()
        _state.value = _state.value.copy(
            enabled = preferences.settings.value.lanSyncEnabled,
            running = false,
            peers = emptyList(),
        )
    }

    fun syncWithAllKnownPeersNow() {
        if (!isStarted || knownPeers.isEmpty()) return
        scope.launch {
            syncAllKnownPeersParallel()
        }
    }

    private fun schedulePushToKnownPeers() {
        debouncedPushJob?.cancel()
        debouncedPushJob = scope.launch {
            delay(LAN_PUSH_DEBOUNCE_MS)
            syncAllKnownPeersParallel()
        }
    }

    private suspend fun syncAllKnownPeersParallel() {
        val peers = knownPeers.values.toList()
        if (peers.isEmpty()) return
        coroutineScope {
            peers.map { peer ->
                async(Dispatchers.IO) {
                    syncSinglePeer(peer)
                }
            }.awaitAll()
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveAndSync(service: NsdServiceInfo) {
        val mgr = nsdManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val cb = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit
                override fun onServiceUpdated(info: NsdServiceInfo) {
                    val host = info.hostAddresses.firstOrNull()?.hostAddress ?: return
                    val port = info.port
                    if (port <= 0) return
                    val nameAttr = info.attributes["n"]?.toString(Charsets.UTF_8)?.ifBlank { null }
                        ?: info.serviceName
                    onPeerResolved(info.serviceName, nameAttr, host, port)
                    runCatching { mgr.unregisterServiceInfoCallback(this) }
                }

                override fun onServiceLost() = Unit
                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            runCatching { mgr.registerServiceInfoCallback(service, { r -> scope.launch { r.run() } }, cb) }
        } else {
            runCatching {
                mgr.resolveService(
                    service,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host?.hostAddress ?: return
                            val port = info.port
                            if (port <= 0) return
                            val nameAttr = info.attributes["n"]?.toString(Charsets.UTF_8)?.ifBlank { null }
                                ?: info.serviceName
                            onPeerResolved(info.serviceName, nameAttr, host, port)
                        }
                    },
                )
            }
        }
    }

    private fun onPeerResolved(serviceName: String, displayName: String, host: String, port: Int) {
        if (serviceName == registeredServiceName) return
        val peer = LanPeerInfo(
            serviceName = serviceName,
            displayName = displayName,
            host = host,
            port = port,
            lastSyncedAtMs = knownPeers[serviceName]?.lastSyncedAtMs ?: 0L,
        )
        knownPeers[serviceName] = peer
        publishPeersSnapshot()
        scope.launch {
            syncSinglePeer(peer)
        }
    }

    private fun syncSinglePeer(peer: LanPeerInfo) {
        val res = runCatching {
            LanSyncTransport.syncWithPeer(peer.host, peer.port, lanStore)
        }.getOrNull() ?: return

        val now = System.currentTimeMillis()
        knownPeers[peer.serviceName] = peer.copy(
            displayName = res.remoteDisplayName.ifBlank { peer.displayName },
            lastSyncedAtMs = now,
        )
        _state.value = _state.value.copy(
            peers = knownPeers.values.toList(),
            importedEventsCount = _state.value.importedEventsCount + res.importedEvents,
            lastSyncAtMs = now,
        )
        if (res.importedEvents > 0) {
            onRemoteEventsImported?.invoke(res.importedEvents, res.remoteDisplayName)
        }
    }

    private fun publishPeersSnapshot() {
        _state.value = _state.value.copy(peers = knownPeers.values.toList())
    }

    companion object {
        private const val SERVICE_TYPE = "_razdeli._tcp."
        private const val LAN_PUSH_DEBOUNCE_MS = 120L
        private const val LAN_HEARTBEAT_MS = 12_000L
    }
}
