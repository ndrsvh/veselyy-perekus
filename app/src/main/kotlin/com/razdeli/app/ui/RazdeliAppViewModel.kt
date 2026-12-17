package com.razdeli.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import android.content.Context
import android.net.Uri
import com.razdeli.app.data.AppPreferences
import com.razdeli.app.data.AppSettings
import com.razdeli.app.data.AppSkin
import com.razdeli.app.data.AvatarPhotoStore
import com.razdeli.app.data.AvatarSpec
import com.razdeli.app.data.GroupListItem
import com.razdeli.app.data.HomeHeroStyle
import com.razdeli.app.data.LocalProfile
import com.razdeli.app.data.RazdeliRepository
import com.razdeli.app.data.ReceiptPhotoStore
import com.razdeli.app.data.ThemeMode
import com.razdeli.app.ocr.LocalModelManager
import com.razdeli.app.ocr.LocalModelUiState
import com.razdeli.app.ocr.LocalVlmReceiptEngine
import com.razdeli.app.sync.AppUpdateState
import com.razdeli.app.sync.BackgroundSyncWorker
import com.razdeli.app.sync.LanMdnsSyncManager
import com.razdeli.app.sync.LanSyncState
import com.razdeli.app.sync.NearbyMode
import com.razdeli.app.sync.NearbyRoomManager
import com.razdeli.app.sync.NearbyRoomState
import com.razdeli.app.sync.NostrRelaySyncManager
import com.razdeli.app.sync.RelayAppUpdater
import com.razdeli.app.sync.RelaySyncState
import com.razdeli.app.ui.heroui.HeroAccentPreset
import com.razdeli.domain.balance.BalanceSummary
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.money.MoneyMath
import com.razdeli.domain.sync.RoomInviteCodec
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object Onboarding : AppScreen
    data object Home : AppScreen
    data class ReceiptDetail(val receiptId: String) : AppScreen
    data class AddReceipt(
        val startManual: Boolean = false,
        val editReceiptId: String? = null,
        val initialPaidByMemberId: String? = null,
    ) : AppScreen
    data object Settle : AppScreen
    data object Settings : AppScreen
}

enum class SyncSheetTab { AUTO, NEARBY, FILE }
enum class SyncSheetRole { HOST, GUEST }

data class SyncSheetState(
    val tab: SyncSheetTab = SyncSheetTab.AUTO,
    val role: SyncSheetRole = SyncSheetRole.HOST,
)

data class ToastBanner(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

class RazdeliAppViewModel(
    val repository: RazdeliRepository,
    val nearby: NearbyRoomManager,
    val relaySync: NostrRelaySyncManager,
    val lanSync: LanMdnsSyncManager,
    val appUpdater: RelayAppUpdater,
    val modelManager: LocalModelManager,
    val vlmEngine: LocalVlmReceiptEngine,
    val photoStore: ReceiptPhotoStore,
    val avatarStore: AvatarPhotoStore,
    val preferences: AppPreferences,
) : ViewModel() {

    val profile: StateFlow<LocalProfile?> = repository.profile
    val groups: StateFlow<List<GroupListItem>> = repository.groups
    val activeGroupState: StateFlow<GroupState?> = repository.activeGroupState
    val presentMemberIds: StateFlow<Set<String>> = repository.presentMemberIds
    val balanceSummary: StateFlow<BalanceSummary?> = repository.activeBalanceSummary
    val nearbyState: StateFlow<NearbyRoomState> = nearby.state
    val relaySyncState: StateFlow<RelaySyncState> = relaySync.state
    val lanSyncState: StateFlow<LanSyncState> = lanSync.state
    val appUpdateState: StateFlow<AppUpdateState> = appUpdater.state
    val localModelState: StateFlow<LocalModelUiState> = modelManager.state
    val settings: StateFlow<AppSettings> = preferences.settings

    private val _showAiSheet = MutableStateFlow(false)
    val showAiSheet: StateFlow<Boolean> = _showAiSheet.asStateFlow()

    fun openAiSheet() {
        modelManager.refresh()
        _showAiSheet.value = true
    }

    fun closeAiSheet() {
        _showAiSheet.value = false
    }

    fun deleteLocalModel() {
        viewModelScope.launch {
            modelManager.deleteModel { vlmEngine.close() }
            showToast("Локальная модель удалена")
        }
    }

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _screen = MutableStateFlow<AppScreen>(
        if (repository.profile.value == null || repository.groups.value.isEmpty()) {
            AppScreen.Onboarding
        } else {
            AppScreen.Home
        }
    )
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _isBackNavigation = MutableStateFlow(false)
    val isBackNavigation: StateFlow<Boolean> = _isBackNavigation.asStateFlow()

    private val _syncSheet = MutableStateFlow<SyncSheetState?>(null)
    val syncSheet: StateFlow<SyncSheetState?> = _syncSheet.asStateFlow()

    private val _toast = MutableStateFlow<ToastBanner?>(null)
    val toast: StateFlow<ToastBanner?> = _toast.asStateFlow()
    private var toastJob: Job? = null

    private val _pendingReceiptImageUris = MutableStateFlow<List<android.net.Uri>>(emptyList())
    val pendingReceiptImageUris: StateFlow<List<android.net.Uri>> = _pendingReceiptImageUris.asStateFlow()

    private val _pendingQuickScan = MutableStateFlow(false)
    val pendingQuickScan: StateFlow<Boolean> = _pendingQuickScan.asStateFlow()

    fun requestQuickScanFromShortcut() {
        if (repository.profile.value != null && repository.activeGroupState.value != null) {
            _pendingQuickScan.value = true
        }
    }

    fun consumePendingQuickScan() {
        _pendingQuickScan.value = false
    }

    fun openFromNotification(groupId: String?, receiptId: String?, openSettle: Boolean) {
        if (groupId != null) {
            repository.selectGroup(groupId)
        }
        if (repository.profile.value == null || repository.activeGroupState.value == null) return
        when {
            !receiptId.isNullOrBlank() -> navigateTo(AppScreen.ReceiptDetail(receiptId), back = false)
            openSettle -> navigateTo(AppScreen.Settle, back = false)
            else -> navigateTo(AppScreen.Home, back = false)
        }
    }

    fun openSharedReceiptImage(uri: android.net.Uri) {
        openSharedReceiptImages(listOf(uri))
    }

    fun openSharedReceiptImages(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        _pendingReceiptImageUris.value = uris
        if (repository.profile.value != null && repository.activeGroupState.value != null) {
            navigateTo(AppScreen.AddReceipt(startManual = false), back = false)
        }
    }

    fun consumePendingReceiptImages() {
        _pendingReceiptImageUris.value = emptyList()
    }

    init {
        viewModelScope.launch {
            repository.activeGroupState.collect { st ->
                if (st != null && _screen.value is AppScreen.Onboarding) {
                    navigateTo(AppScreen.Home, back = false)
                }
            }
        }
        viewModelScope.launch {
            var lastGroupIds: Set<String> = emptySet()
            repository.groups.collect { list ->
                val currentIds = list.map { it.groupId }.toSet()
                if (currentIds != lastGroupIds) {
                    lastGroupIds = currentIds
                    if (currentIds.isNotEmpty() && preferences.settings.value.relaySyncEnabled) {
                        relaySync.refreshLiveSubscriptions(forceFullPull = true)
                        lanSync.syncWithAllKnownPeersNow()
                    }
                }
            }
        }
        relaySync.onRemoteEventsImported = { _, added ->
            if (added > 0) {
                showToast("Прилетело обновление по сети (+$added)")
            }
        }
        lanSync.onRemoteEventsImported = { added, peerName ->
            if (added > 0) {
                showToast("Обновлено по Wi-Fi от $peerName (+$added)")
            }
        }
        // Однократная миграция локального фото профиля в синхронизируемый AvatarSpec
        repository.profile.value?.let { me ->
            val spec = AvatarSpec.parse(me.avatarColorHex)
            if (!spec.hasSyncedPhoto && avatarStore.hasPhoto(me.memberId)) {
                avatarStore.loadSyncThumbnailBase64(me.memberId)?.let { thumb ->
                    repository.updateMemberPhotoBase64(activeGroupState.value?.groupId, me.memberId, thumb)
                }
            }
        }
    }

    fun onAppForeground() {
        lanSync.startIfEnabled()
        if (preferences.settings.value.relaySyncEnabled) {
            relaySync.startLive()
            appUpdater.checkForUpdatesAsync(silent = true)
        }
    }

    fun onAppBackground() {
        lanSync.stop()
        relaySync.stopLive()
    }

    fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)
    fun setAppSkin(skin: AppSkin) = preferences.setAppSkin(skin)
    fun setHomeHeroStyle(style: HomeHeroStyle) = preferences.setHomeHeroStyle(style)
    fun setDynamicColor(enabled: Boolean) = preferences.setDynamicColor(enabled)
    fun setHeroAccent(accent: HeroAccentPreset) = preferences.setHeroAccent(accent)
    fun setRoundTransfersTo10(enabled: Boolean) = preferences.setRoundTransfersTo10(enabled)
    fun setSmartHabitsEnabled(enabled: Boolean) = preferences.setSmartHabitsEnabled(enabled)
    fun setNotificationsEnabled(enabled: Boolean) {
        preferences.setNotificationsEnabled(enabled)
        showToast(if (enabled) "Уведомления о чеках включены" else "Уведомления выключены")
    }

    fun toggleGroupArchived(groupId: String, archived: Boolean) {
        preferences.toggleGroupArchived(groupId, archived)
        if (archived && activeGroupState.value?.groupId == groupId) {
            val nextActive = repository.groups.value.firstOrNull {
                it.groupId != groupId && it.groupId !in preferences.settings.value.archivedGroupIds
            }
            if (nextActive != null) {
                repository.selectGroup(nextActive.groupId)
            }
        }
        showToast(if (archived) "Комната перенесена в архив" else "Комната возвращена из архива")
    }

    fun checkForAppUpdates() {
        viewModelScope.launch {
            val found = appUpdater.checkForUpdates(silent = false)
            showToast(
                if (found != null) "Доступна версия ${found.versionName}" else "У вас последняя версия"
            )
        }
    }

    fun installAppUpdate() {
        if (appUpdater.state.value.verifiedApkFile?.exists() == true) {
            appUpdater.installVerifiedApk()
        } else {
            appUpdater.downloadAndInstallUpdate { _, msg -> showToast(msg) }
        }
    }

    fun setRelaySyncEnabled(context: Context, enabled: Boolean) {
        preferences.setRelaySyncEnabled(enabled)
        relaySync.refreshConfigState()
        if (enabled) {
            BackgroundSyncWorker.schedule(context)
            relaySync.startLive()
            syncNow(forceFullPull = true)
        } else {
            relaySync.stopLive()
            BackgroundSyncWorker.cancel(context)
        }
    }

    fun setLanSyncEnabled(enabled: Boolean) {
        preferences.setLanSyncEnabled(enabled)
        if (enabled) {
            lanSync.startIfEnabled()
        } else {
            lanSync.stop()
        }
    }

    fun updateRelayUrls(urls: List<String>) {
        preferences.setRelayUrls(urls)
        relaySync.refreshConfigState()
        if (preferences.settings.value.relaySyncEnabled) {
            relaySync.startLive()
            syncNow(forceFullPull = true)
        }
    }

    fun resetRelayUrls() {
        preferences.resetRelayUrls()
        relaySync.refreshConfigState()
        if (preferences.settings.value.relaySyncEnabled) {
            relaySync.startLive()
            syncNow(forceFullPull = true)
        }
    }

    fun syncNow(forceFullPull: Boolean = false) {
        lanSync.syncWithAllKnownPeersNow()
        viewModelScope.launch {
            val outcome = relaySync.syncAllNow(forceFullPull = forceFullPull)
            val msg = when {
                !preferences.settings.value.relaySyncEnabled -> "Авто-синк через релеи выключен"
                outcome.error != null -> outcome.error
                outcome.importedEvents > 0 -> "Подтянуто обновлений: +${outcome.importedEvents} (${outcome.reachableRelays}/${outcome.totalRelays} релеев)"
                outcome.pushedEvents > 0 -> "Отправлено в релеи: ${outcome.pushedEvents} (${outcome.reachableRelays}/${outcome.totalRelays})"
                else -> "Всё актуально (${outcome.reachableRelays} из ${outcome.totalRelays} релеев)"
            }
            showToast(msg)
        }
    }

    fun updateMyProfile(displayName: String, avatarSpecEncoded: String) {
        val me = profile.value ?: return
        val incoming = AvatarSpec.parse(avatarSpecEncoded)
        val current = AvatarSpec.parse(me.avatarColorHex)
        val merged = if (incoming.photoBase64 == null && current.hasSyncedPhoto && avatarStore.hasPhoto(me.memberId)) {
            incoming.copy(photoBase64 = current.photoBase64)
        } else {
            incoming
        }
        repository.updateMyProfileAcrossAllGroups(displayName, merged.encode())
        showToast("Профиль обновлён и синхронизируется")
    }

    fun updateMemberSbp(memberId: String, phone: String?, bank: String?) {
        val gid = activeGroupState.value?.groupId
        repository.updateMemberSbp(gid, memberId, phone, bank)
        val hasAny = !phone.isNullOrBlank() || !bank.isNullOrBlank()
        showToast(if (hasAny) "Реквизиты СБП сохранены и синхронизируются" else "Реквизиты СБП очищены")
    }

    fun setMemberAvatarPhoto(memberId: String, uri: Uri) {
        val thumbB64 = avatarStore.saveFromUriWithSyncBase64(memberId, uri)
        if (thumbB64 != null) {
            repository.updateMemberPhotoBase64(activeGroupState.value?.groupId, memberId, thumbB64)
            showToast("Фото аватарки сохранено и синхронизируется")
        } else {
            showToast("Не удалось загрузить фото")
        }
    }

    fun deleteMemberAvatarPhoto(memberId: String) {
        avatarStore.deletePhoto(memberId)
        repository.updateMemberPhotoBase64(activeGroupState.value?.groupId, memberId, null)
        showToast("Фото аватарки удалено")
    }

    fun showToast(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        _toast.value = ToastBanner(
            message = message,
            actionLabel = actionLabel,
            onAction = if (onAction != null) {
                {
                    _toast.value = null
                    toastJob?.cancel()
                    onAction()
                }
            } else null,
        )
        toastJob?.cancel()
        val durationMs = if (onAction != null) 4600L else 2600L
        toastJob = viewModelScope.launch {
            delay(durationMs)
            _toast.value = null
        }
    }

    fun completeOnboarding(displayName: String, colorHex: String, groupName: String, withDemo: Boolean) {
        val cleanName = displayName.trim().ifEmpty { "Участник" }
        repository.createOrUpdateProfile(cleanName, colorHex)
        repository.createGroup(
            name = groupName.trim().ifEmpty { if (withDemo) "Пятничная тусовка" else "Наша компания" },
            seedDemoData = withDemo,
        )
        navigateTo(AppScreen.Home, back = false)
    }

    fun joinFriendRoomFromOnboarding(displayName: String, colorHex: String) {
        val cleanName = displayName.trim().ifEmpty { "Участник" }
        repository.createOrUpdateProfile(cleanName, colorHex)
        openSyncSheet(SyncSheetTab.AUTO, SyncSheetRole.GUEST)
    }

    fun navigateTo(target: AppScreen, back: Boolean = false) {
        _isBackNavigation.value = back
        _screen.value = target
    }

    fun openSyncSheet(tab: SyncSheetTab = SyncSheetTab.AUTO, role: SyncSheetRole = SyncSheetRole.HOST) {
        _syncSheet.value = SyncSheetState(tab, role)
    }

    fun updateSyncSheet(tab: SyncSheetTab? = null, role: SyncSheetRole? = null) {
        val cur = _syncSheet.value ?: SyncSheetState()
        _syncSheet.value = cur.copy(
            tab = tab ?: cur.tab,
            role = role ?: cur.role,
        )
    }

    fun closeSyncSheet() {
        _syncSheet.value = null
    }

    fun selectGroup(groupId: String) {
        repository.selectGroup(groupId)
    }

    fun createNewGroup(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        repository.createGroup(clean, seedDemoData = false)
        showToast("Группа «$clean» создана")
    }

    fun addManualMember(displayName: String, colorHex: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.addManualMember(gid, displayName, colorHex)
        showToast("Добавили участника: ${displayName.trim()}")
    }

    fun togglePresence(memberId: String) {
        repository.togglePresence(memberId)
    }

    fun saveReceipt(
        paidByMemberId: String,
        merchantName: String,
        items: List<ReceiptItemData>,
        adjustments: List<ReceiptAdjustmentData>,
        editingReceiptId: String? = null,
        sourcePhotoUri: Uri? = null,
    ) {
        val gid = activeGroupState.value?.groupId ?: return
        if (editingReceiptId != null) {
            repository.updateReceipt(gid, editingReceiptId, paidByMemberId, merchantName, items, adjustments)
            if (sourcePhotoUri != null) {
                photoStore.saveFromUri(editingReceiptId, sourcePhotoUri)
            }
            navigateTo(AppScreen.ReceiptDetail(editingReceiptId), back = true)
            showToast("Чек обновлён")
        } else {
            val receiptId = repository.addReceipt(gid, paidByMemberId, merchantName, items, adjustments)
            if (sourcePhotoUri != null) {
                photoStore.saveFromUri(receiptId, sourcePhotoUri)
            }
            navigateTo(AppScreen.ReceiptDetail(receiptId), back = false)
            val nearbyMode = nearbyState.value.mode
            if (nearbyMode == NearbyMode.HOSTING || nearbyMode == NearbyMode.CONNECTED_AS_GUEST) {
                showToast("Чек сохранён и отправлен в комнату")
            } else if (preferences.settings.value.relaySyncEnabled) {
                showToast("Чек сохранён, синхронизируется с друзьями")
            } else {
                openSyncSheet(SyncSheetTab.NEARBY, SyncSheetRole.HOST)
                showToast("Чек сохранён, можно раздать рядом")
            }
        }
    }

    fun deleteReceipt(receiptId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.deleteReceipt(gid, receiptId)
        photoStore.deletePhoto(receiptId)
        navigateTo(AppScreen.Home, back = true)
        showToast("Чек удалён")
    }

    fun renameGroup(groupId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        repository.renameGroup(groupId, clean)
        showToast("Комната переименована в «$clean»")
    }

    fun deleteGroup(groupId: String) {
        val removedReceipts = repository.deleteGroup(groupId)
        removedReceipts.forEach { photoStore.deletePhoto(it) }
        preferences.clearGroupSyncMetadata(groupId)
        if (repository.groups.value.isEmpty()) {
            navigateTo(AppScreen.Onboarding, back = true)
        }
        showToast("Комната удалена")
    }

    fun updateMember(memberId: String, displayName: String, colorHex: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.updateMember(gid, memberId, displayName, colorHex)
        showToast("Участник обновлён")
    }

    fun mergeMembers(sourceMemberId: String, targetMemberId: String) {
        val state = activeGroupState.value ?: return
        val srcName = state.members[sourceMemberId]?.displayName ?: "Участник"
        val dstName = state.members[targetMemberId]?.displayName ?: "Участник"
        if (repository.mergeMembers(state.groupId, sourceMemberId, targetMemberId)) {
            avatarStore.deletePhoto(sourceMemberId)
            showToast("Объединили «$srcName» в «$dstName»")
        }
    }

    fun applySmartHabits(receiptId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        val count = repository.applyHabitPredictions(gid, receiptId)
        showToast(if (count > 0) "Умно разметили $count поз. по истории" else "Пока нет уверенных совпадений")
    }

    fun toggleMyShare(receiptId: String, itemId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        val myId = profile.value?.memberId ?: return
        repository.toggleItemShare(gid, receiptId, itemId, myId)
    }

    fun toggleShareForMember(receiptId: String, itemId: String, memberId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.toggleItemShare(gid, receiptId, itemId, memberId)
    }

    fun splitSingleItemEvenly(receiptId: String, itemId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.splitSingleItemEvenly(gid, receiptId, itemId)
        showToast("Разделили на всех за столом")
    }

    fun clearItemShares(receiptId: String, itemId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.clearItemShares(gid, receiptId, itemId)
    }

    fun updateReceiptMeta(receiptId: String, merchantName: String, paidByMemberId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.updateReceiptMeta(gid, receiptId, merchantName, paidByMemberId)
        showToast("Чек обновлён")
    }

    fun upsertReceiptItem(
        receiptId: String,
        itemId: String?,
        name: String,
        quantityMillis: Int,
        totalMinor: Long,
    ) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.upsertReceiptItem(gid, receiptId, itemId, name, quantityMillis, totalMinor)
        showToast(if (itemId == null) "Позиция добавлена" else "Позиция обновлена")
    }

    fun saveQuickExpense(
        paidByMemberId: String,
        title: String,
        totalMinor: Long,
        splitMemberIds: Set<String>,
    ) {
        val gid = activeGroupState.value?.groupId ?: return
        val receiptId = repository.addQuickSplitExpense(gid, paidByMemberId, title, totalMinor, splitMemberIds)
        if (receiptId != null) {
            navigateTo(AppScreen.Home, back = true)
            showToast("Расход «${title.trim().ifEmpty { "Общий расход" }}» добавлен")
        }
    }

    fun deleteReceiptItem(receiptId: String, itemId: String) {
        val state = activeGroupState.value ?: return
        val receipt = state.receipts[receiptId] ?: return
        val snapshotItems = receipt.items.toList()
        val snapshotShares = receipt.sharesByItemId.mapValues { it.value.toMap() }
        repository.deleteReceiptItem(state.groupId, receiptId, itemId)
        showToast(
            message = "Позиция удалена",
            actionLabel = "Отменить",
            onAction = {
                repository.restoreReceiptItemsAndShares(state.groupId, receiptId, snapshotItems, snapshotShares)
                showToast("Позиция восстановлена")
            },
        )
    }

    fun explodeReceiptItem(receiptId: String, itemId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        val count = repository.explodeReceiptItem(gid, receiptId, itemId)
        if (count > 1) {
            showToast("Разбили на $count отдельные строки")
        }
    }

    fun upsertReceiptAdjustment(
        receiptId: String,
        adjustmentId: String?,
        title: String,
        kind: com.razdeli.domain.crdt.AdjustmentKind,
        amountMinor: Long,
    ) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.upsertReceiptAdjustment(gid, receiptId, adjustmentId, title, kind, amountMinor)
        showToast("Сохранено")
    }

    fun deleteReceiptAdjustment(receiptId: String, adjustmentId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.deleteReceiptAdjustment(gid, receiptId, adjustmentId)
        showToast("Удалено")
    }

    fun adjustShare(receiptId: String, itemId: String, memberId: String, delta: Int) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.adjustItemShare(gid, receiptId, itemId, memberId, delta)
    }

    fun splitUnassigned(receiptId: String) {
        val state = activeGroupState.value ?: return
        val receipt = state.receipts[receiptId] ?: return
        val snapshotItems = receipt.items.toList()
        val snapshotShares = receipt.sharesByItemId.mapValues { it.value.toMap() }
        val count = repository.splitUnassignedEvenly(state.groupId, receiptId)
        if (count > 0) {
            showToast(
                message = "Разделили $count поз. поровну",
                actionLabel = "Отменить",
                onAction = {
                    repository.restoreReceiptItemsAndShares(state.groupId, receiptId, snapshotItems, snapshotShares)
                    showToast("Отменили распределение")
                },
            )
        } else {
            showToast("Все позиции уже отмечены")
        }
    }

    fun toggleAdjustmentMode(receiptId: String, adjustmentId: String) {
        val gid = activeGroupState.value?.groupId ?: return
        repository.toggleAdjustmentMode(gid, receiptId, adjustmentId)
    }

    fun recordSettlement(fromMemberId: String, toMemberId: String, amountMinor: Long) {
        val gid = activeGroupState.value?.groupId ?: return
        val settlementId = repository.recordSettlement(gid, fromMemberId, toMemberId, amountMinor)
        if (settlementId != null) {
            showToast(
                message = "Записали перевод ${MoneyMath.formatRubles(amountMinor)}",
                actionLabel = "Отменить",
                onAction = {
                    repository.voidSettlement(gid, settlementId)
                    showToast("Перевод отменён")
                },
            )
        }
    }

    fun startHostingNearby() {
        val group = activeGroupState.value ?: return
        val me = profile.value ?: return
        nearby.startHosting(group.groupId, me.displayName, group.name.ifEmpty { "Весёлый перекус" })
    }

    fun startDiscoveringNearby() {
        nearby.startDiscovery()
    }

    fun connectToNearbyRoom(endpointId: String) {
        val me = profile.value ?: return
        nearby.connectToRoom(endpointId, me.displayName)
    }

    fun stopNearby() {
        nearby.stop()
    }

    fun exportActiveGroupBytes(): Pair<String, ByteArray>? {
        val group = activeGroupState.value ?: return null
        val bytes = repository.exportShareFileBytes(group.groupId)
        return (group.name.ifEmpty { "razdeli" }) to bytes
    }

    /** Формирует короткую ссылку-приглашение `perekus://join?d=...` и гарантирует выгрузку истории в E2EE-релеи. */
    fun buildActiveRoomInviteLink(): String? {
        val group = activeGroupState.value ?: return null
        val key = repository.getGroupKey(group.groupId) ?: return null
        if (preferences.settings.value.relaySyncEnabled) {
            relaySync.triggerSyncAsync()
        }
        return RoomInviteCodec.encodeLink(group.groupId, key, group.name.ifEmpty { "Весёлый перекус" })
    }

    /** Вход в комнату удалённо по коду, ссылке `perekus://join?d=...` или QR-коду с автозагрузкой чеков. */
    fun joinRoomByInviteCode(rawInput: String): Boolean {
        val decoded = RoomInviteCodec.decode(rawInput)
        if (decoded == null) {
            showToast("Код приглашения не распознан")
            return false
        }
        if (repository.profile.value == null) {
            repository.createOrUpdateProfile("Участник", "#2962FF")
        }
        repository.registerJoinedGroup(decoded.groupId, decoded.groupKey)
        repository.selectGroup(decoded.groupId)
        if (_screen.value is AppScreen.Onboarding) {
            navigateTo(AppScreen.Home, back = false)
        }
        closeSyncSheet()
        showToast("Вошли в «${decoded.groupName}», загружаем чеки…")
        lanSync.syncWithAllKnownPeersNow()
        viewModelScope.launch {
            val outcome = relaySync.syncAllNow(forceFullPull = true)
            if (outcome.importedEvents > 0) {
                showToast("Комната «${decoded.groupName}» синхронизирована (+${outcome.importedEvents})")
            } else if (outcome.error != null) {
                showToast("Комната добавлена, ждём интернет для загрузки чеков")
            }
        }
        return true
    }

    fun importShareFileBytes(rawBytes: ByteArray) {
        runCatching { repository.importShareFileBytes(rawBytes) }
            .onSuccess { outcome ->
                if (_screen.value is AppScreen.Onboarding && repository.profile.value != null) {
                    navigateTo(AppScreen.Home, back = false)
                }
                val msg = when {
                    outcome.joinedNewGroup -> "Вы в группе «${outcome.groupName}»"
                    outcome.addedEventsCount > 0 -> "Обновлено событий: +${outcome.addedEventsCount}"
                    else -> "История уже актуальна"
                }
                showToast(msg)
            }
            .onFailure {
                showToast("Не удалось прочитать файл .razdeli")
            }
    }

    override fun onCleared() {
        super.onCleared()
        nearby.stop()
        lanSync.stop()
        vlmEngine.close()
    }

    class Factory(
        private val repository: RazdeliRepository,
        private val nearby: NearbyRoomManager,
        private val relaySync: NostrRelaySyncManager,
        private val lanSync: LanMdnsSyncManager,
        private val appUpdater: RelayAppUpdater,
        private val modelManager: LocalModelManager,
        private val vlmEngine: LocalVlmReceiptEngine,
        private val photoStore: ReceiptPhotoStore,
        private val avatarStore: AvatarPhotoStore,
        private val preferences: AppPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            RazdeliAppViewModel(
                repository,
                nearby,
                relaySync,
                lanSync,
                appUpdater,
                modelManager,
                vlmEngine,
                photoStore,
                avatarStore,
                preferences,
            ) as T
    }
}
