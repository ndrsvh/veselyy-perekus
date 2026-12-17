package com.razdeli.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.razdeli.app.ocr.ReceiptScanCoordinator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toArgb
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.razdeli.app.data.AppPreferences
import com.razdeli.app.data.AvatarPhotoStore
import com.razdeli.app.data.LocalAvatarPhotoStore
import com.razdeli.app.data.RazdeliDatabaseHelper
import com.razdeli.app.data.RazdeliRepository
import com.razdeli.app.data.ReceiptPhotoStore
import com.razdeli.app.data.ThemeMode
import com.razdeli.app.ocr.LocalModelManager
import com.razdeli.app.ocr.LocalVlmReceiptEngine
import com.razdeli.app.sync.BackgroundSyncWorker
import com.razdeli.app.sync.LanMdnsSyncManager
import com.razdeli.app.sync.NearbyRoomManager
import com.razdeli.app.sync.NostrRelaySyncManager
import com.razdeli.app.sync.RazdeliFileShare
import com.razdeli.app.sync.RelayAppUpdater
import com.razdeli.app.ui.AppScreen
import com.razdeli.app.ui.RazdeliAppViewModel
import com.razdeli.app.ui.SyncSheetRole
import com.razdeli.app.ui.SyncSheetTab
import com.razdeli.app.ui.components.DynamicIslandToast
import com.razdeli.app.ui.components.ReceiptCameraDialog
import com.razdeli.app.ui.screens.AddReceiptScreen
import com.razdeli.app.ui.screens.HomeScreen
import com.razdeli.app.ui.screens.LocalAiModelSheet
import com.razdeli.app.ui.screens.OnboardingScreen
import com.razdeli.app.ui.screens.ReceiptDetailScreen
import com.razdeli.app.ui.screens.SettingsScreen
import com.razdeli.app.ui.screens.SettleScreen
import com.razdeli.app.ui.screens.SyncBottomSheet
import com.razdeli.app.ui.theme.RazdeliTheme

class MainActivity : ComponentActivity() {

    private val databaseHelper by lazy { RazdeliDatabaseHelper(applicationContext) }
    private val repository by lazy { RazdeliRepository(databaseHelper) }
    private val preferences by lazy { AppPreferences(applicationContext) }
    private val nearbyManager by lazy { NearbyRoomManager(applicationContext, repository) }
    private val relaySyncManager by lazy { NostrRelaySyncManager(repository, preferences) }
    private val lanSyncManager by lazy { LanMdnsSyncManager(applicationContext, repository, preferences) }
    private val appUpdater by lazy { RelayAppUpdater(applicationContext, preferences) }
    private val modelManager by lazy { LocalModelManager(applicationContext) }
    private val vlmEngine by lazy { LocalVlmReceiptEngine(applicationContext) }
    private val photoStore by lazy { ReceiptPhotoStore(applicationContext) }
    private val avatarStore by lazy { AvatarPhotoStore(applicationContext) }
    private val viewModel: RazdeliAppViewModel by viewModels {
        RazdeliAppViewModel.Factory(
            repository,
            nearbyManager,
            relaySyncManager,
            lanSyncManager,
            appUpdater,
            modelManager,
            vlmEngine,
            photoStore,
            avatarStore,
            preferences,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        handleIncomingIntent(intent)
        if (preferences.settings.value.relaySyncEnabled) {
            BackgroundSyncWorker.schedule(applicationContext)
        }

        setContent {
            val settings by viewModel.settings.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            CompositionLocalProvider(LocalAvatarPhotoStore provides avatarStore) {
                RazdeliTheme(
                    darkTheme = isDark,
                    accentPreset = settings.heroAccent,
                    skin = settings.appSkin,
                ) {
                    val surfaceArgb = MaterialTheme.colorScheme.surface.toArgb()
                    LaunchedEffect(surfaceArgb) {
                        window.setBackgroundDrawable(ColorDrawable(surfaceArgb))
                    }
                    RazdeliRoot(viewModel = viewModel)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForeground()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == com.razdeli.app.sync.SyncNotificationHelper.ACTION_QUICK_SCAN) {
            viewModel.requestQuickScanFromShortcut()
            return
        }
        val notifGroupId = intent.getStringExtra(com.razdeli.app.sync.SyncNotificationHelper.EXTRA_OPEN_GROUP_ID)
        val notifReceiptId = intent.getStringExtra(com.razdeli.app.sync.SyncNotificationHelper.EXTRA_OPEN_RECEIPT_ID)
        val notifOpenSettle = intent.getBooleanExtra(com.razdeli.app.sync.SyncNotificationHelper.EXTRA_OPEN_SETTLE, false)
        if (notifGroupId != null || notifReceiptId != null || notifOpenSettle) {
            viewModel.openFromNotification(notifGroupId, notifReceiptId, notifOpenSettle)
            return
        }
        if (intent.action == Intent.ACTION_SEND_MULTIPLE && intent.type.orEmpty().startsWith("image/")) {
            val uris: List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            }
            if (uris.isNotEmpty()) {
                viewModel.openSharedReceiptImages(uris)
            }
            return
        }
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            if (uri.scheme.equals("perekus", ignoreCase = true)) {
                viewModel.joinRoomByInviteCode(uri.toString())
                return
            }
            val mime = intent.type.orEmpty()
            if (mime.startsWith("image/")) {
                viewModel.openSharedReceiptImage(uri)
            } else {
                RazdeliFileShare.readBytesFromUri(this, uri)?.let { bytes ->
                    viewModel.importShareFileBytes(bytes)
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun RazdeliRoot(viewModel: RazdeliAppViewModel) {
    val context = LocalContext.current
    val screen by viewModel.screen.collectAsState()
    val isBack by viewModel.isBackNavigation.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val profile by viewModel.profile.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val groupState by viewModel.activeGroupState.collectAsState()
    val balanceSummary by viewModel.balanceSummary.collectAsState()
    val presentIds by viewModel.presentMemberIds.collectAsState()
    val nearbyState by viewModel.nearbyState.collectAsState()
    val relaySyncState by viewModel.relaySyncState.collectAsState()
    val lanSyncState by viewModel.lanSyncState.collectAsState()
    val appUpdateState by viewModel.appUpdateState.collectAsState()
    val localModelState by viewModel.localModelState.collectAsState()
    val showAiSheet by viewModel.showAiSheet.collectAsState()
    val syncSheet by viewModel.syncSheet.collectAsState()
    val toast by viewModel.toast.collectAsState()
    val pendingReceiptImageUris by viewModel.pendingReceiptImageUris.collectAsState()
    val pendingQuickScan by viewModel.pendingQuickScan.collectAsState()
    var showHomeCameraDialog by remember { mutableStateOf(false) }

    // Автообновление виджета рабочего стола при любом изменении группы или баланса
    LaunchedEffect(groupState?.groupId, balanceSummary) {
        com.razdeli.app.widget.RazdeliWidgetProvider.requestUpdate(context)
    }

    val homeDocScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(res.data)
            val uris = scanResult?.pages?.map { it.imageUri }.orEmpty()
            if (uris.isNotEmpty()) {
                viewModel.openSharedReceiptImages(uris)
            }
        }
    }

    fun launchSmartQuickScanner() {
        val activity = context as? Activity
        if (activity == null) {
            showHomeCameraDialog = true
        } else {
            val opts = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(5)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(opts)
                .getStartScanIntent(activity)
                .addOnSuccessListener { sender ->
                    homeDocScannerLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }
                .addOnFailureListener {
                    showHomeCameraDialog = true
                }
        }
    }

    LaunchedEffect(pendingQuickScan) {
        if (pendingQuickScan) {
            viewModel.consumePendingQuickScan()
            launchSmartQuickScanner()
        }
    }

    val modelFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.modelManager.importLocalModel(uri)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            RazdeliFileShare.readBytesFromUri(context, uri)?.let { bytes ->
                viewModel.importShareFileBytes(bytes)
                viewModel.closeSyncSheet()
            }
        }
    }

    val scanCoordinator = remember(context, viewModel) {
        ReceiptScanCoordinator(
            context = context,
            modelManager = viewModel.modelManager,
            vlmEngine = viewModel.vlmEngine,
        )
    }
    var quickCaptureUri by remember { mutableStateOf<Uri?>(null) }
    val quickCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = quickCaptureUri
        if (ok && uri != null) {
            viewModel.openSharedReceiptImage(uri)
        }
    }
    val quickGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.openSharedReceiptImage(uri)
        }
    }

    BackHandler(enabled = screen !is AppScreen.Home && screen !is AppScreen.Onboarding) {
        viewModel.navigateTo(AppScreen.Home, back = true)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        SharedTransitionLayout {
            val sharedScope = this
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    val springSpec = spring<IntOffset>(
                        dampingRatio = 0.90f,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                    if (isBack) {
                        (slideInHorizontally(springSpec) { -it / 5 } +
                            scaleIn(initialScale = 0.97f, animationSpec = tween(220)) +
                            fadeIn(animationSpec = tween(180))) togetherWith
                            (slideOutHorizontally(springSpec) { it / 3 } +
                                fadeOut(animationSpec = tween(160)))
                    } else {
                        (slideInHorizontally(springSpec) { it / 3 } +
                            fadeIn(animationSpec = tween(200))) togetherWith
                            (slideOutHorizontally(springSpec) { -it / 5 } +
                                scaleOut(targetScale = 0.97f, animationSpec = tween(220)) +
                                fadeOut(animationSpec = tween(180)))
                    }
                },
                label = "screenTransition",
            ) { current ->
                when (current) {
                    AppScreen.Onboarding -> OnboardingScreen(
                        onStart = { name, colorHex, groupName, withDemo ->
                            viewModel.completeOnboarding(name, colorHex, groupName, withDemo)
                        },
                        onJoinFriendRoom = { name, colorHex ->
                            viewModel.joinFriendRoomFromOnboarding(name, colorHex)
                        },
                    )

                    AppScreen.Home -> HomeScreen(
                        profile = profile,
                        groups = groups,
                        groupState = groupState,
                        balanceSummary = balanceSummary,
                        presentMemberIds = presentIds,
                        nearbyPeersCount = nearbyState.connectedPeers.size,
                        relaySyncState = relaySyncState,
                        lanPeersCount = lanSyncState.peers.size,
                        appUpdateState = appUpdateState,
                        onInstallUpdate = viewModel::installAppUpdate,
                        localAiReady = localModelState.isReadyAndEnabled,
                        homeHeroStyle = settings.homeHeroStyle,
                        sharedTransitionScope = sharedScope,
                        animatedVisibilityScope = this@AnimatedContent,
                        onOpenSettings = { viewModel.navigateTo(AppScreen.Settings, back = false) },
                        onOpenAiSheet = viewModel::openAiSheet,
                        onTogglePresence = viewModel::togglePresence,
                        onSelectGroup = viewModel::selectGroup,
                        onCreateGroup = viewModel::createNewGroup,
                        onRenameGroup = viewModel::renameGroup,
                        onDeleteGroup = viewModel::deleteGroup,
                        archivedGroupIds = settings.archivedGroupIds,
                        onToggleGroupArchived = viewModel::toggleGroupArchived,
                        onSyncNow = { viewModel.syncNow(forceFullPull = true) },
                        onJoinFriendRoom = { viewModel.openSyncSheet(SyncSheetTab.NEARBY, SyncSheetRole.GUEST) },
                        onOpenReceipt = { id -> viewModel.navigateTo(AppScreen.ReceiptDetail(id), back = false) },
                        onQuickScanCamera = ::launchSmartQuickScanner,
                        onQuickPickGallery = {
                            quickGalleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onOpenManualReceipt = { viewModel.navigateTo(AppScreen.AddReceipt(startManual = true), back = false) },
                        onOpenManualReceiptForPayer = { winnerId ->
                            viewModel.navigateTo(AppScreen.AddReceipt(startManual = false, initialPaidByMemberId = winnerId), back = false)
                        },
                        onOpenSettle = { viewModel.navigateTo(AppScreen.Settle, back = false) },
                        onOpenSync = { viewModel.openSyncSheet(SyncSheetTab.AUTO, SyncSheetRole.HOST) },
                        onAddMember = viewModel::addManualMember,
                        onUpdateMember = viewModel::updateMember,
                        onMergeMembers = viewModel::mergeMembers,
                        onUpdateMemberSbp = viewModel::updateMemberSbp,
                        onCopyToast = viewModel::showToast,
                        onPickMemberPhoto = viewModel::setMemberAvatarPhoto,
                        onDeleteMemberPhoto = viewModel::deleteMemberAvatarPhoto,
                    )

                    is AppScreen.ReceiptDetail -> ReceiptDetailScreen(
                        receiptId = current.receiptId,
                        myMemberId = profile?.memberId,
                        myDisplayName = profile?.displayName ?: "вы",
                        groupState = groupState,
                        balanceSummary = balanceSummary,
                        presentMemberIds = presentIds,
                        smartHabitsEnabled = settings.smartHabitsEnabled,
                        hasSavedPhoto = viewModel.photoStore.hasPhoto(current.receiptId),
                        onLoadPhoto = { viewModel.photoStore.loadBitmap(current.receiptId) },
                        sharedTransitionScope = sharedScope,
                        animatedVisibilityScope = this@AnimatedContent,
                        onBack = { viewModel.navigateTo(AppScreen.Home, back = true) },
                        onEditReceipt = {
                            viewModel.navigateTo(
                                AppScreen.AddReceipt(startManual = true, editReceiptId = current.receiptId),
                                back = false,
                            )
                        },
                        onDeleteReceipt = { viewModel.deleteReceipt(current.receiptId) },
                        onApplySmartHabits = { viewModel.applySmartHabits(current.receiptId) },
                        onToggleShareForMember = { itemId, memberId ->
                            viewModel.toggleShareForMember(current.receiptId, itemId, memberId)
                        },
                        onSplitSingleItemEvenly = { itemId ->
                            viewModel.splitSingleItemEvenly(current.receiptId, itemId)
                        },
                        onClearItemShares = { itemId ->
                            viewModel.clearItemShares(current.receiptId, itemId)
                        },
                        onAdjustShare = { itemId, memberId, delta ->
                            viewModel.adjustShare(current.receiptId, itemId, memberId, delta)
                        },
                        onSplitUnassigned = { viewModel.splitUnassigned(current.receiptId) },
                        onUpdateReceiptMeta = { merchant, paidBy ->
                            viewModel.updateReceiptMeta(current.receiptId, merchant, paidBy)
                        },
                        onUpsertItem = { itemId, name, qtyMillis, totalMinor ->
                            viewModel.upsertReceiptItem(current.receiptId, itemId, name, qtyMillis, totalMinor)
                        },
                        onDeleteItem = { itemId ->
                            viewModel.deleteReceiptItem(current.receiptId, itemId)
                        },
                        onExplodeItem = { itemId ->
                            viewModel.explodeReceiptItem(current.receiptId, itemId)
                        },
                        onUpsertAdjustment = { adjId, title, kind, amountMinor ->
                            viewModel.upsertReceiptAdjustment(current.receiptId, adjId, title, kind, amountMinor)
                        },
                        onDeleteAdjustment = { adjId ->
                            viewModel.deleteReceiptAdjustment(current.receiptId, adjId)
                        },
                        onToggleAdjustmentMode = { adjId -> viewModel.toggleAdjustmentMode(current.receiptId, adjId) },
                        onOpenSyncHost = { viewModel.openSyncSheet(SyncSheetTab.NEARBY, SyncSheetRole.HOST) },
                        onOpenSyncGuest = { viewModel.openSyncSheet(SyncSheetTab.NEARBY, SyncSheetRole.GUEST) },
                        onOpenSettle = { viewModel.navigateTo(AppScreen.Settle, back = false) },
                    )

                    is AppScreen.AddReceipt -> AddReceiptScreen(
                        myMemberId = profile?.memberId,
                        groupState = groupState,
                        presentMemberIds = presentIds,
                        coordinator = scanCoordinator,
                        localModelState = localModelState,
                        startManual = current.startManual,
                        editReceiptId = current.editReceiptId,
                        initialPaidByMemberId = current.initialPaidByMemberId,
                        initialImageUris = pendingReceiptImageUris,
                        onConsumeInitialImages = viewModel::consumePendingReceiptImages,
                        onOpenAiSheet = viewModel::openAiSheet,
                        onBack = {
                            if (current.editReceiptId != null) {
                                viewModel.navigateTo(AppScreen.ReceiptDetail(current.editReceiptId), back = true)
                            } else {
                                viewModel.navigateTo(AppScreen.Home, back = true)
                            }
                        },
                        onSave = { paidBy, merchant, items, adjustments, editId, photoUri ->
                            viewModel.saveReceipt(paidBy, merchant, items, adjustments, editId, photoUri)
                        },
                        onSaveQuickExpense = { paidBy, title, totalMinor, splitIds ->
                            viewModel.saveQuickExpense(paidBy, title, totalMinor, splitIds)
                        },
                    )

                    AppScreen.Settle -> SettleScreen(
                        myMemberId = profile?.memberId,
                        groupState = groupState,
                        balanceSummary = balanceSummary,
                        initialRoundTo10 = settings.roundTransfersTo10,
                        onBack = { viewModel.navigateTo(AppScreen.Home, back = true) },
                        onOpenReceipt = { rid -> viewModel.navigateTo(AppScreen.ReceiptDetail(rid), back = false) },
                        onRecordTransfer = viewModel::recordSettlement,
                        onUpdateMemberSbp = viewModel::updateMemberSbp,
                        onCopyToast = viewModel::showToast,
                    )

                    AppScreen.Settings -> SettingsScreen(
                        profile = profile,
                        settings = settings,
                        localModelState = localModelState,
                        relaySyncState = relaySyncState,
                        lanSyncState = lanSyncState,
                        appUpdateState = appUpdateState,
                        onBack = { viewModel.navigateTo(AppScreen.Home, back = true) },
                        onUpdateProfile = viewModel::updateMyProfile,
                        onUpdateSbp = { phone, bank ->
                            profile?.memberId?.let { id -> viewModel.updateMemberSbp(id, phone, bank) }
                        },
                        onCopyToast = viewModel::showToast,
                        onPickProfilePhoto = { uri ->
                            profile?.memberId?.let { id -> viewModel.setMemberAvatarPhoto(id, uri) }
                        },
                        onDeleteProfilePhoto = {
                            profile?.memberId?.let { id -> viewModel.deleteMemberAvatarPhoto(id) }
                        },
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetAppSkin = viewModel::setAppSkin,
                        onSetHomeHeroStyle = viewModel::setHomeHeroStyle,
                        onSetHeroAccent = viewModel::setHeroAccent,
                        onSetRoundTo10 = viewModel::setRoundTransfersTo10,
                        onSetSmartHabits = viewModel::setSmartHabitsEnabled,
                        onSetRelaySyncEnabled = { enabled -> viewModel.setRelaySyncEnabled(context, enabled) },
                        onSetLanSyncEnabled = viewModel::setLanSyncEnabled,
                        onSetNotificationsEnabled = viewModel::setNotificationsEnabled,
                        onUpdateRelayUrls = viewModel::updateRelayUrls,
                        onResetRelayUrls = viewModel::resetRelayUrls,
                        onSyncNow = { viewModel.syncNow(forceFullPull = true) },
                        onCheckForUpdates = viewModel::checkForAppUpdates,
                        onInstallUpdate = viewModel::installAppUpdate,
                        onOpenAiSheet = viewModel::openAiSheet,
                        onExportFile = {
                            viewModel.exportActiveGroupBytes()?.let { (name, bytes) ->
                                RazdeliFileShare.shareBundleFile(context, name, bytes)
                            }
                        },
                        onImportFile = {
                            filePicker.launch(arrayOf("application/octet-stream", "*/*"))
                        },
                    )
                }
            }
        }

        val activeToast = toast
        DynamicIslandToast(
            message = activeToast?.message ?: nearbyState.lastMessage?.takeIf { syncSheet == null && nearbyState.connectedPeers.isNotEmpty() },
            actionLabel = activeToast?.actionLabel,
            onAction = activeToast?.onAction,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 10.dp, start = 16.dp, end = 16.dp),
        )

        if (showHomeCameraDialog) {
            ReceiptCameraDialog(
                coordinator = scanCoordinator,
                onDismiss = { showHomeCameraDialog = false },
                onPickFromGallery = {
                    quickGalleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onCapturedUris = { uris ->
                    showHomeCameraDialog = false
                    viewModel.openSharedReceiptImages(uris)
                },
            )
        }
    }

    val currentSheet = syncSheet
    if (currentSheet != null) {
        val inviteLink = remember(groupState?.groupId, groupState?.name) {
            viewModel.buildActiveRoomInviteLink()
        }
        SyncBottomSheet(
            sheetState = currentSheet,
            groupName = groupState?.name.orEmpty(),
            myDisplayName = profile?.displayName ?: "вы",
            inviteLink = inviteLink,
            nearbyState = nearbyState,
            relaySyncState = relaySyncState,
            lanSyncState = lanSyncState,
            onDismiss = viewModel::closeSyncSheet,
            onSelectTab = { viewModel.updateSyncSheet(tab = it) },
            onSelectRole = { viewModel.updateSyncSheet(role = it) },
            onStartHost = viewModel::startHostingNearby,
            onStartDiscover = viewModel::startDiscoveringNearby,
            onConnectRoom = viewModel::connectToNearbyRoom,
            onStopNearby = viewModel::stopNearby,
            onToggleRelaySync = { enabled -> viewModel.setRelaySyncEnabled(context, enabled) },
            onToggleLanSync = viewModel::setLanSyncEnabled,
            onSyncNow = { viewModel.syncNow(forceFullPull = true) },
            onJoinByInviteCode = { code -> viewModel.joinRoomByInviteCode(code) },
            onShowToast = viewModel::showToast,
            onExportFile = {
                viewModel.exportActiveGroupBytes()?.let { (name, bytes) ->
                    RazdeliFileShare.shareBundleFile(context, name, bytes)
                }
            },
            onImportFileRequested = {
                filePicker.launch(arrayOf("application/octet-stream", "*/*"))
            },
        )
    }

    if (showAiSheet) {
        LocalAiModelSheet(
            modelState = localModelState,
            onDismiss = viewModel::closeAiSheet,
            onDownloadDefault = viewModel.modelManager::startDownloadDefaultModel,
            onCancelDownload = viewModel.modelManager::cancelDownload,
            onImportFile = { modelFilePicker.launch(arrayOf("application/octet-stream", "*/*")) },
            onToggleEnabled = viewModel.modelManager::setEnabled,
            onDeleteModel = viewModel::deleteLocalModel,
        )
    }
}
