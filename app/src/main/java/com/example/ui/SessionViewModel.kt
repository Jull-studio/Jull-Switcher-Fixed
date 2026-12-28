package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.webkit.WebView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.SessionSwitcherApp
import com.example.data.AccountBackupManager
import com.example.data.AccountEntity
import com.example.data.AccountSessionItem
import com.example.data.AppWithAccounts
import com.example.data.SharedFileCache
import com.example.data.UrlValidator
import com.example.data.WebAppEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import com.example.muse.MuseResetReminderWorker
import com.example.muse.MuseUsageParser
import com.example.security.AppLockHelper
import com.example.security.DeviceAuthStatus
import com.example.service.SessionKeepAliveService
import com.example.ui.theme.AccountColorPalette
import com.example.webview.DownloadEvent
import com.example.webview.ProfileCleanupResult
import com.example.webview.SessionPoolSnapshot
import com.example.webview.WebViewErrorKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class DockTab {
    SESSIONS,
    MUSE_USAGE,
    ACCOUNTS,
    STATUS,
}

data class MuseGuideState(
    val accountId: Long,
    val isChecking: Boolean = false,
    val needsManualOpen: Boolean = false,
)

data class PendingSharePayload(
    val text: String? = null,
    val fileUris: List<Uri> = emptyList(),
)

data class ActiveShareBanner(
    val accountId: Long,
    val text: String? = null,
    val fileUris: List<Uri> = emptyList(),
)

data class SnackbarMessage(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

sealed interface AppDialogState {
    data object None : AppDialogState
    data class EditApp(val existing: WebAppEntity? = null) : AppDialogState
    data class EditAccount(val preselectedAppId: Long? = null, val existing: AccountEntity? = null) : AppDialogState
    data class ConfirmLogout(val item: AccountSessionItem) : AppDialogState
    data class ConfirmDeleteAccount(val item: AccountSessionItem) : AppDialogState
    data class ConfirmDeleteApp(val group: AppWithAccounts) : AppDialogState
    data class SharePicker(val payload: PendingSharePayload) : AppDialogState
    data class ConfirmExternalLink(val url: String, val scheme: String) : AppDialogState
}

data class SecurityUiState(
    val appLockEnabled: Boolean = false,
    val isLocked: Boolean = false,
    val isAuthLoaded: Boolean = false,
    val authStatus: DeviceAuthStatus = DeviceAuthStatus.AVAILABLE,
    val flagSecureEnabled: Boolean = false,
    val webDarkModeEnabled: Boolean = true,
    val thirdPartyCookiesEnabled: Boolean = true,
)

data class SessionRuntimeState(
    val isDualMode: Boolean = false,
    val secondaryAccountId: Long? = null,
    val dualSplitRatio: Float = 0.5f,
    val hibernatedAccountIds: Set<Long> = emptySet(),
    val keepAliveEnabled: Boolean = false,
    val isServiceRunning: Boolean = false,
    val activeShareBanner: ActiveShareBanner? = null,
    val museGuideState: MuseGuideState? = null,
    val failedUsageCheckAccountIds: Set<Long> = emptySet(),
)

data class MainUiState(
    val selectedTab: DockTab = DockTab.SESSIONS,
    val appsWithAccounts: List<AppWithAccounts> = emptyList(),
    val apps: List<WebAppEntity> = emptyList(),
    val sessionItems: List<AccountSessionItem> = emptyList(),
    val activeAccountId: Long? = null,
    val dialogState: AppDialogState = AppDialogState.None,
    val poolSnapshot: SessionPoolSnapshot = SessionPoolSnapshot(),
    val securityState: SecurityUiState = SecurityUiState(),
    val runtimeState: SessionRuntimeState = SessionRuntimeState(),
    val isReady: Boolean = false,
) {
    val activeSession: AccountSessionItem?
        get() = sessionItems.firstOrNull { it.account.id == activeAccountId }
            ?: sessionItems.firstOrNull()

    val secondarySession: AccountSessionItem?
        get() {
            if (!runtimeState.isDualMode) return null
            val primaryId = activeSession?.account?.id ?: return null
            val candidate = sessionItems.firstOrNull {
                it.account.id == runtimeState.secondaryAccountId && it.account.id != primaryId
            }
            return candidate ?: sessionItems.firstOrNull { it.account.id != primaryId }
        }

    val museSessionsSortedByReset: List<AccountSessionItem>
        get() = sessionItems
            .filter { MuseUsageParser.isMuseApp(it.app) }
            .sortedWith(
                compareBy<AccountSessionItem>(
                    { it.account.usageResetEpochMs == null },
                    { it.account.usageResetEpochMs ?: Long.MAX_VALUE },
                    { it.account.displayName.lowercase() },
                ),
            )
}

class SessionViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SessionSwitcherApp
    private val repository = app.repository
    private val preferences = app.preferences
    val webViewManager = app.webViewSessionManager
    val customFullscreenView = webViewManager.customFullscreenView

    private val _selectedTab = MutableStateFlow(DockTab.SESSIONS)
    private val _activeAccountId = MutableStateFlow<Long?>(null)
    private val _dialogState = MutableStateFlow<AppDialogState>(AppDialogState.None)
    private val _isReady = MutableStateFlow(false)

    private val _isDualMode = MutableStateFlow(false)
    private val _secondaryAccountId = MutableStateFlow<Long?>(null)
    private val _dualSplitRatio = MutableStateFlow(0.5f)
    private val _hibernatedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _keepAliveEnabled = MutableStateFlow(false)
    private val _activeShareBanner = MutableStateFlow<ActiveShareBanner?>(null)
    private val _museGuideState = MutableStateFlow<MuseGuideState?>(null)
    private val _failedUsageCheckIds = MutableStateFlow<Set<Long>>(emptySet())
    private var isSavingApp = false
    private var isSavingAccount = false
    private var keepAliveToggleJob: Job? = null
    private var museCheckGeneration: Long = 0L
    private var museCheckJob: Job? = null

    private data class StagedUpload(
        val accountId: Long,
        val uris: List<Uri>,
    )

    private var stagedUpload: StagedUpload? = null
    private val pendingLastUrlJobs = mutableMapOf<Long, Job>()
    private val accountUrlGeneration = mutableMapOf<Long, Long>()

    private val _securityState = MutableStateFlow(
        SecurityUiState(authStatus = AppLockHelper.checkStatus(application)),
    )

    private val _snackbarEvents = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarMessage> = _snackbarEvents.asSharedFlow()

    private val runtimeFlow = combine(
        combine(_isDualMode, _secondaryAccountId, _dualSplitRatio) { dual, secId, ratio ->
            Triple(dual, secId, ratio)
        },
        combine(_hibernatedIds, _keepAliveEnabled, SessionKeepAliveService.isRunning) { hib, keep, running ->
            Triple(hib, keep, running)
        },
        combine(_activeShareBanner, _museGuideState, _failedUsageCheckIds) { banner, guide, failedIds ->
            Triple(banner, guide, failedIds)
        },
    ) { dualState, svcState, extra ->
        SessionRuntimeState(
            isDualMode = dualState.first,
            secondaryAccountId = dualState.second,
            dualSplitRatio = dualState.third,
            hibernatedAccountIds = svcState.first,
            keepAliveEnabled = svcState.second,
            isServiceRunning = svcState.third,
            activeShareBanner = extra.first,
            museGuideState = extra.second,
            failedUsageCheckAccountIds = extra.third,
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        combine(_selectedTab, _activeAccountId, _dialogState) { tab, activeId, dialog ->
            Triple(tab, activeId, dialog)
        },
        combine(
            repository.appsWithAccounts,
            repository.apps,
            repository.sessionItems,
        ) { groups, apps, sessions ->
            Triple(groups, apps, sessions)
        },
        combine(webViewManager.snapshot, _isReady, _securityState) { snapshot, ready, security ->
            Triple(snapshot, ready, security)
        },
        runtimeFlow,
    ) { navState, dataState, webState, runtime ->
        val (tab, activeId, dialog) = navState
        val (groups, apps, sessions) = dataState
        val (snapshot, ready, security) = webState

        val resolvedActiveId = when {
            activeId != null && sessions.any { it.account.id == activeId } -> activeId
            sessions.isNotEmpty() -> sessions.first().account.id
            else -> null
        }

        MainUiState(
            selectedTab = tab,
            appsWithAccounts = groups,
            apps = apps,
            sessionItems = sessions,
            activeAccountId = resolvedActiveId,
            dialogState = dialog,
            poolSnapshot = snapshot,
            securityState = security,
            runtimeState = runtime,
            isReady = ready,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(
            poolSnapshot = webViewManager.snapshot.value,
            securityState = _securityState.value,
        ),
    )

    init {
        webViewManager.onUrlChanged = { accountId, url ->
            val sanitized = UrlValidator.sanitizeLastUrl(url)
            if (sanitized != null) {
                val expectedGen = accountUrlGeneration[accountId] ?: 0L
                pendingLastUrlJobs[accountId]?.cancel()
                pendingLastUrlJobs[accountId] = viewModelScope.launch {
                    if ((accountUrlGeneration[accountId] ?: 0L) == expectedGen) {
                        repository.updateAccountLastUrl(accountId, sanitized)
                    }
                }
            }
        }

        webViewManager.isAccountActive = { accountId ->
            uiState.value.activeSession?.account?.id == accountId ||
                uiState.value.secondarySession?.account?.id == accountId
        }

        webViewManager.onExternalLinkRequested = { url, scheme ->
            _dialogState.value = AppDialogState.ConfirmExternalLink(url = url, scheme = scheme)
        }

        webViewManager.onDownloadEvent = { event ->
            val msg = when (event) {
                is DownloadEvent.Started -> app.getString(R.string.msg_download_started, event.fileName)
                is DownloadEvent.Saved -> app.getString(R.string.msg_download_saved, event.fileName)
                DownloadEvent.BlobTooLarge -> app.getString(R.string.msg_download_blob_too_large)
                DownloadEvent.Unsupported -> app.getString(R.string.msg_download_unsupported)
                is DownloadEvent.Failed -> app.getString(R.string.msg_download_failed, event.fileName)
            }
            emitMessage(msg)
        }

        // Keep toggle synced with DataStore so pressing "Hentikan" in the notification turns it OFF.
        viewModelScope.launch {
            preferences.keepAliveEnabled.collect { enabled ->
                _keepAliveEnabled.value = enabled
            }
        }

        // Keep ongoing foreground notification updated whenever active WebView count changes.
        viewModelScope.launch {
            webViewManager.snapshot
                .map { it.activeAccountIds.size }
                .distinctUntilChanged()
                .collect { activeCount ->
                    if (_keepAliveEnabled.value && SessionKeepAliveService.isRunning.value) {
                        SessionKeepAliveService.startOrUpdate(app, activeCount)
                    }
                }
        }

        // Keep privacy toggles synced with DataStore and live WebViews.
        viewModelScope.launch {
            combine(
                preferences.flagSecureEnabled,
                preferences.webDarkModeEnabled,
                preferences.thirdPartyCookiesEnabled,
            ) { flagSecure, darkMode, thirdPartyCookies ->
                Triple(flagSecure, darkMode, thirdPartyCookies)
            }.collect { (flagSecure, darkMode, thirdPartyCookies) ->
                _securityState.value = _securityState.value.copy(
                    flagSecureEnabled = flagSecure,
                    webDarkModeEnabled = darkMode,
                    thirdPartyCookiesEnabled = thirdPartyCookies,
                )
                webViewManager.updatePrivacySettings(darkMode, thirdPartyCookies)
            }
        }

        viewModelScope.launch {
            repository.ensureStarterApps()
            val lockEnabled = preferences.appLockEnabled.first()
            val keepAlive = preferences.keepAliveEnabled.first()
            val flagSecure = preferences.flagSecureEnabled.first()
            val darkMode = preferences.webDarkModeEnabled.first()
            val thirdPartyCookies = preferences.thirdPartyCookiesEnabled.first()
            val status = AppLockHelper.checkStatus(app)
            // Fail-closed: if App Lock is enabled, remain locked even when device auth is unavailable.
            val shouldLockInitially = lockEnabled
            if (shouldLockInitially) {
                webViewManager.exitFullscreen()
                webViewManager.pauseAllWebViews()
            }
            val hasNotificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    app,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            val effectiveKeepAlive = keepAlive && hasNotificationPermission
            if (keepAlive && !hasNotificationPermission) {
                preferences.setKeepAliveEnabled(false)
            }
            _keepAliveEnabled.value = effectiveKeepAlive
            webViewManager.updatePrivacySettings(darkMode, thirdPartyCookies)
            _securityState.value = SecurityUiState(
                appLockEnabled = lockEnabled,
                isLocked = shouldLockInitially,
                isAuthLoaded = true,
                authStatus = status,
                flagSecureEnabled = flagSecure,
                webDarkModeEnabled = darkMode,
                thirdPartyCookiesEnabled = thirdPartyCookies,
            )
            webViewManager.refreshCapabilityStatus()
            _isReady.value = true
            if (effectiveKeepAlive) {
                val dispatched = SessionKeepAliveService.startOrUpdate(
                    app,
                    webViewManager.snapshot.value.activeAccountIds.size,
                )
                if (!dispatched) {
                    preferences.setKeepAliveEnabled(false)
                    _keepAliveEnabled.value = false
                }
            }
        }
    }

    fun selectDockTab(tab: DockTab) {
        _selectedTab.value = tab
    }

    fun selectAccountTab(accountId: Long) {
        if (_activeAccountId.value != accountId) {
            invalidateMuseCheck()
        }
        _activeAccountId.value = accountId
        _selectedTab.value = DockTab.SESSIONS
        viewModelScope.launch {
            repository.touchAccountOpened(accountId)
        }
    }

    fun toggleDualMode() {
        val next = !_isDualMode.value
        _isDualMode.value = next
        if (next) {
            val primaryId = uiState.value.activeSession?.account?.id
            val currentSec = _secondaryAccountId.value
            if (currentSec == null || currentSec == primaryId) {
                _secondaryAccountId.value = uiState.value.sessionItems
                    .firstOrNull { it.account.id != primaryId }
                    ?.account?.id
            }
        }
    }

    fun selectSecondaryAccount(accountId: Long) {
        _secondaryAccountId.value = accountId
    }

    fun updateDualSplitRatio(ratio: Float) {
        _dualSplitRatio.value = ratio.coerceIn(0.25f, 0.75f)
    }

    fun hibernateAccount(item: AccountSessionItem) {
        webViewManager.hibernateAccount(item.account.id)
        _hibernatedIds.value = _hibernatedIds.value + item.account.id
        emitMessage(app.getString(R.string.msg_account_hibernated, item.account.displayName))
    }

    fun wakeAccount(item: AccountSessionItem) {
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        emitMessage(app.getString(R.string.msg_account_woken, item.account.displayName))
    }

    fun setKeepAliveEnabled(enabled: Boolean, silent: Boolean = false) {
        // Serialize rapid ON/OFF taps: a pending start must never overwrite a newer stop.
        keepAliveToggleJob?.cancel()
        keepAliveToggleJob = viewModelScope.launch {
            if (!enabled) {
                preferences.setKeepAliveEnabled(false)
                _keepAliveEnabled.value = false
                SessionKeepAliveService.stop(app)
                if (!silent) {
                    emitMessage(app.getString(R.string.msg_fgs_stopped))
                }
                return@launch
            }

            val dispatched = SessionKeepAliveService.startOrUpdate(
                app,
                webViewManager.snapshot.value.activeAccountIds.size,
            )
            if (!dispatched) {
                preferences.setKeepAliveEnabled(false)
                _keepAliveEnabled.value = false
                emitMessage(app.getString(R.string.msg_fgs_start_failed))
                return@launch
            }

            val actuallyRunning = withTimeoutOrNull(1_500L) {
                SessionKeepAliveService.isRunning.first { it }
            } == true

            if (!isActive) return@launch
            if (actuallyRunning) {
                preferences.setKeepAliveEnabled(true)
                _keepAliveEnabled.value = true
                if (!silent) {
                    emitMessage(app.getString(R.string.msg_fgs_started))
                }
            } else {
                preferences.setKeepAliveEnabled(false)
                _keepAliveEnabled.value = false
                emitMessage(app.getString(R.string.msg_fgs_start_failed))
            }
        }
    }

    fun onIncomingShare(payload: PendingSharePayload) {
        if (payload.text.isNullOrBlank() && payload.fileUris.isEmpty()) return
        if (payload.fileUris.isEmpty()) {
            _dialogState.value = AppDialogState.SharePicker(payload)
            return
        }
        viewModelScope.launch {
            val copyResult = withContext(Dispatchers.IO) {
                SharedFileCache.copyIncomingUris(app, payload.fileUris)
            }
            if (copyResult.tooLargeCount > 0) {
                emitMessage(app.getString(R.string.msg_share_file_too_large, copyResult.tooLargeCount))
            }
            if (copyResult.skippedCount > 0) {
                emitMessage(app.getString(R.string.msg_share_file_copy_failed, copyResult.skippedCount))
            }
            if (!payload.text.isNullOrBlank() || copyResult.uris.isNotEmpty()) {
                _dialogState.value = AppDialogState.SharePicker(
                    payload.copy(fileUris = copyResult.uris),
                )
            }
        }
    }

    fun selectShareTarget(payload: PendingSharePayload, target: AccountSessionItem) {
        _dialogState.value = AppDialogState.None
        _hibernatedIds.value = _hibernatedIds.value - target.account.id
        _activeAccountId.value = target.account.id
        _selectedTab.value = DockTab.SESSIONS
        _activeShareBanner.value = ActiveShareBanner(
            accountId = target.account.id,
            text = payload.text,
            fileUris = payload.fileUris,
        )
        stagedUpload = if (payload.fileUris.isNotEmpty()) {
            emitMessage(app.getString(R.string.msg_share_files_attached))
            StagedUpload(accountId = target.account.id, uris = payload.fileUris)
        } else {
            null
        }
    }

    fun dismissShareBanner() {
        _activeShareBanner.value = null
        stagedUpload = null
    }

    /**
     * Returns staged share-intent files ONLY if the calling WebView belongs to the exact
     * target account chosen by the user. Leaves staged files intact for the target account
     * if another account's WebView triggers onShowFileChooser.
     */
    fun consumeStagedUploadUris(callerAccountId: Long): Array<Uri>? {
        val current = stagedUpload ?: return null
        if (current.accountId != callerAccountId) return null
        stagedUpload = null
        if (current.uris.isEmpty()) return null
        // Never delete files once handed off to a WebView in this session.
        SharedFileCache.markHandedToWebView(current.uris)
        return current.uris.toTypedArray()
    }

    fun exportBackupToUri(contentResolver: android.content.ContentResolver, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val groups = uiState.value.appsWithAccounts
                    val totalAccounts = groups.sumOf { it.accounts.size }
                    val json = AccountBackupManager.exportToJson(groups)
                    contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: error("Output stream null")
                    groups.size to totalAccounts
                }
            }
            result.onSuccess { (appCount, accountCount) ->
                emitMessage(app.getString(R.string.msg_backup_exported, appCount, accountCount))
            }.onFailure {
                emitMessage(app.getString(R.string.msg_backup_export_failed))
            }
        }
    }

    fun importBackupFromUri(contentResolver: android.content.ContentResolver, uri: Uri) {
        viewModelScope.launch {
            val rawResult = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        val buffer = ByteArray(8192)
                        val out = java.io.ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = stream.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_BACKUP_BYTES) {
                                return@use null
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toString(Charsets.UTF_8.name())
                    } ?: error("Input stream null")
                }
            }
            rawResult.onFailure {
                emitMessage(app.getString(R.string.msg_backup_import_failed))
                return@launch
            }
            val content = rawResult.getOrNull()
            if (content == null) {
                emitMessage(app.getString(R.string.msg_backup_too_large))
                return@launch
            }
            importBackupJson(content)
        }
    }

    fun importBackupJson(rawJson: String) {
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            emitMessage(app.getString(R.string.msg_backup_too_large))
            return
        }
        viewModelScope.launch {
            val doc = withContext(Dispatchers.Default) {
                AccountBackupManager.parseFromJson(rawJson)
            }
            if (doc == null) {
                emitMessage(app.getString(R.string.msg_backup_import_invalid))
                return@launch
            }
            val summary = withContext(Dispatchers.IO) { repository.importBackup(doc) }
            val msg = if (summary.skippedCount > 0) {
                app.getString(
                    R.string.msg_backup_imported_skipped,
                    summary.addedApps,
                    summary.addedAccounts,
                    summary.skippedCount,
                )
            } else {
                app.getString(
                    R.string.msg_backup_imported,
                    summary.addedApps,
                    summary.addedAccounts,
                )
            }
            emitMessage(msg)
        }
    }

    fun openAddAppDialog() {
        _dialogState.value = AppDialogState.EditApp(existing = null)
    }

    fun openEditAppDialog(appEntity: WebAppEntity) {
        _dialogState.value = AppDialogState.EditApp(existing = appEntity)
    }

    fun openAddAccountDialog(preselectedAppId: Long? = null) {
        val defaultAppId = preselectedAppId ?: uiState.value.apps.firstOrNull()?.id
        _dialogState.value = AppDialogState.EditAccount(
            preselectedAppId = defaultAppId,
            existing = null,
        )
    }

    fun openEditAccountDialog(account: AccountEntity) {
        _dialogState.value = AppDialogState.EditAccount(
            preselectedAppId = account.appId,
            existing = account,
        )
    }

    fun requestLogoutConfirmation(item: AccountSessionItem) {
        _dialogState.value = AppDialogState.ConfirmLogout(item)
    }

    fun requestDeleteAccountConfirmation(item: AccountSessionItem) {
        _dialogState.value = AppDialogState.ConfirmDeleteAccount(item)
    }

    fun requestDeleteAppConfirmation(group: AppWithAccounts) {
        _dialogState.value = AppDialogState.ConfirmDeleteApp(group)
    }

    fun dismissDialog() {
        _dialogState.value = AppDialogState.None
    }

    fun saveApp(existing: WebAppEntity?, name: String, normalizedUrl: String) {
        if (isSavingApp) return
        isSavingApp = true
        viewModelScope.launch {
            try {
                if (existing == null) {
                    repository.addApp(name, normalizedUrl)
                    emitMessage(app.getString(R.string.msg_app_added, name.trim()))
                } else {
                    repository.updateApp(existing, name, normalizedUrl)
                    emitMessage(app.getString(R.string.msg_app_updated, name.trim()))
                }
                _dialogState.value = AppDialogState.None
            } finally {
                isSavingApp = false
            }
        }
    }

    fun saveAccount(
        existing: AccountEntity?,
        appId: Long,
        displayName: String,
        label: String,
        colorHex: String,
    ) {
        if (isSavingAccount) return
        isSavingAccount = true
        viewModelScope.launch {
            try {
                if (existing == null) {
                    val created = repository.addAccount(
                        appId = appId,
                        displayName = displayName,
                        label = label,
                        colorHex = colorHex,
                    )
                    _hibernatedIds.value = _hibernatedIds.value - created.id
                    _activeAccountId.value = created.id
                    _selectedTab.value = DockTab.SESSIONS
                    repository.touchAccountOpened(created.id)
                    emitMessage(app.getString(R.string.msg_account_added, created.displayName))
                } else {
                    repository.updateAccountDetails(
                        account = existing,
                        newName = displayName,
                        newLabel = label,
                        newColorHex = colorHex,
                    )
                    emitMessage(app.getString(R.string.msg_account_updated, displayName.trim()))
                }
                _dialogState.value = AppDialogState.None
            } finally {
                isSavingAccount = false
            }
        }
    }

    fun defaultColorHexForNewAccount(): String {
        val colorIndex = uiState.value.sessionItems.size % AccountColorPalette.size
        return colorToHex(AccountColorPalette[colorIndex])
    }

    private fun cancelQueuedLastUrlWrite(accountId: Long) {
        accountUrlGeneration[accountId] = (accountUrlGeneration[accountId] ?: 0L) + 1L
        pendingLastUrlJobs.remove(accountId)?.cancel()
    }

    fun confirmLogout(item: AccountSessionItem) {
        _dialogState.value = AppDialogState.None
        if (_museGuideState.value?.accountId == item.account.id) invalidateMuseCheck()
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        clearStagedShareIfMatches(item.account.id)
        cancelQueuedLastUrlWrite(item.account.id)
        MuseResetReminderWorker.cancel(app, item.account.id)
        viewModelScope.launch {
            repository.updateAccountLastUrl(item.account.id, null)
            repository.updateAccountUsage(
                accountId = item.account.id,
                usedPercent = null,
                resetText = null,
                resetEpochMs = null,
                remainingTokens = null,
                checkedAtMs = 0L,
                reminderScheduled = false,
            )
            val isDisplayed = _selectedTab.value == DockTab.SESSIONS && (
                uiState.value.activeSession?.account?.id == item.account.id ||
                    uiState.value.secondarySession?.account?.id == item.account.id
                )
            val protected = buildSet {
                uiState.value.activeSession?.account?.id?.let(::add)
                uiState.value.secondarySession?.account?.id?.let(::add)
            }
            val result = webViewManager.clearAndDeleteProfile(
                accountId = item.account.id,
                profileName = item.account.profileName,
                reloadAfterUrl = if (isDisplayed) item.app.url else null,
                protectedAccountIds = protected,
                desktopMode = item.account.desktopMode,
            )
            when (result) {
                ProfileCleanupResult.FAILED -> emitMessage(
                    message = app.getString(R.string.msg_profile_cleanup_failed, item.account.displayName),
                    actionLabel = app.getString(R.string.action_retry),
                    onAction = { confirmLogout(item) },
                )
                ProfileCleanupResult.DATA_CLEARED_ONLY -> {
                    emitMessage(app.getString(R.string.msg_account_logged_out, item.account.displayName))
                    emitMessage(app.getString(R.string.msg_profile_cleanup_partial))
                }
                else -> emitMessage(app.getString(R.string.msg_account_logged_out, item.account.displayName))
            }
        }
    }

    fun confirmDeleteAccount(item: AccountSessionItem) {
        _dialogState.value = AppDialogState.None
        if (_museGuideState.value?.accountId == item.account.id || _activeAccountId.value == item.account.id) {
            invalidateMuseCheck()
        }
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        clearStagedShareIfMatches(item.account.id)
        cancelQueuedLastUrlWrite(item.account.id)
        MuseResetReminderWorker.cancel(app, item.account.id)
        viewModelScope.launch {
            val result = webViewManager.clearAndDeleteProfile(
                accountId = item.account.id,
                profileName = item.account.profileName,
                reloadAfterUrl = null,
            )
            if (result == ProfileCleanupResult.FAILED) {
                emitMessage(
                    message = app.getString(R.string.msg_profile_cleanup_failed, item.account.displayName),
                    actionLabel = app.getString(R.string.action_retry),
                    onAction = { confirmDeleteAccount(item) },
                )
                return@launch
            }
            repository.deleteAccount(item.account.id)
            if (_activeAccountId.value == item.account.id) {
                _activeAccountId.value = null
            }
            if (_secondaryAccountId.value == item.account.id) {
                _secondaryAccountId.value = null
            }
            emitMessage(app.getString(R.string.msg_account_deleted, item.account.displayName))
            if (result == ProfileCleanupResult.DATA_CLEARED_ONLY) {
                emitMessage(app.getString(R.string.msg_profile_cleanup_partial))
            }
        }
    }

    fun confirmDeleteApp(group: AppWithAccounts) {
        _dialogState.value = AppDialogState.None
        viewModelScope.launch {
            val accounts = repository.getAccountsForApp(group.app.id)
            var anyFailed = false
            for (account in accounts) {
                _hibernatedIds.value = _hibernatedIds.value - account.id
                clearStagedShareIfMatches(account.id)
                cancelQueuedLastUrlWrite(account.id)
                MuseResetReminderWorker.cancel(app, account.id)
                val result = webViewManager.clearAndDeleteProfile(
                    accountId = account.id,
                    profileName = account.profileName,
                    reloadAfterUrl = null,
                )
                if (result == ProfileCleanupResult.FAILED) {
                    anyFailed = true
                    continue
                }
                repository.deleteAccount(account.id)
                if (_activeAccountId.value == account.id) _activeAccountId.value = null
                if (_secondaryAccountId.value == account.id) _secondaryAccountId.value = null
            }
            if (anyFailed) {
                emitMessage(
                    message = app.getString(R.string.msg_profile_cleanup_failed, group.app.name),
                    actionLabel = app.getString(R.string.action_retry),
                    onAction = { confirmDeleteApp(group) },
                )
                return@launch
            }
            repository.deleteApp(group.app.id)
            emitMessage(app.getString(R.string.msg_app_deleted, group.app.name))
        }
    }

    private fun invalidateMuseCheck() {
        museCheckGeneration += 1L
        museCheckJob?.cancel()
        museCheckJob = null
    }

    private fun isMuseCheckCurrent(generation: Long, accountId: Long): Boolean {
        return generation == museCheckGeneration && _activeAccountId.value == accountId
    }

    fun startCheckMuseUsage(item: AccountSessionItem) {
        invalidateMuseCheck()
        val generation = museCheckGeneration
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        _activeAccountId.value = item.account.id
        _selectedTab.value = DockTab.SESSIONS
        _museGuideState.value = MuseGuideState(accountId = item.account.id, isChecking = true, needsManualOpen = false)

        museCheckJob = viewModelScope.launch {
            // Give the WebView a moment to attach if we just switched from the Muse summary tab.
            delay(500L)
            if (!isMuseCheckCurrent(generation, item.account.id)) return@launch
            attemptMuseUsageStep(item, remainingSteps = 3, generation = generation)
        }
    }

    private fun attemptMuseUsageStep(item: AccountSessionItem, remainingSteps: Int, generation: Long) {
        if (!isMuseCheckCurrent(generation, item.account.id)) return
        webViewManager.tryNavigateMuseUsage(item.account.id) { isMuseDomain, foundUsageView ->
            // Ignore late JS callbacks from an older account/check.
            if (!isMuseCheckCurrent(generation, item.account.id)) return@tryNavigateMuseUsage
            if (!isMuseDomain) {
                _museGuideState.value = MuseGuideState(
                    accountId = item.account.id,
                    isChecking = false,
                    needsManualOpen = true,
                )
                return@tryNavigateMuseUsage
            }
            if (foundUsageView) {
                museCheckJob = viewModelScope.launch {
                    delay(900L)
                    if (!isMuseCheckCurrent(generation, item.account.id)) return@launch
                    readMuseUsageNowInternal(item, generation)
                }
            } else if (remainingSteps > 1) {
                museCheckJob = viewModelScope.launch {
                    delay(850L)
                    if (!isMuseCheckCurrent(generation, item.account.id)) return@launch
                    attemptMuseUsageStep(item, remainingSteps - 1, generation)
                }
            } else {
                _museGuideState.value = MuseGuideState(
                    accountId = item.account.id,
                    isChecking = false,
                    needsManualOpen = true,
                )
            }
        }
    }

    fun readMuseUsageNow(item: AccountSessionItem) {
        readMuseUsageNowInternal(item, museCheckGeneration)
    }

    private fun readMuseUsageNowInternal(item: AccountSessionItem, generation: Long) {
        if (!isMuseCheckCurrent(generation, item.account.id)) return
        webViewManager.readMusePageText(item.account.id) { isMuseDomain, rawText ->
            // A stale callback must not clear the guide or overwrite usage for the account now on screen.
            if (!isMuseCheckCurrent(generation, item.account.id)) return@readMusePageText
            if (!isMuseDomain) {
                _museGuideState.value = null
                _failedUsageCheckIds.value = _failedUsageCheckIds.value + item.account.id
                emitMessage(app.getString(R.string.muse_msg_wrong_domain))
                return@readMusePageText
            }
            val parsed = MuseUsageParser.parsePanelText(rawText)
            val nothingRead = parsed.usedPercent == null &&
                parsed.resetText == null &&
                parsed.remainingTokens == null

            _museGuideState.value = null
            if (nothingRead) {
                // Keep old usage data and reminder intact; mark account as failed check.
                _failedUsageCheckIds.value = _failedUsageCheckIds.value + item.account.id
                emitMessage(app.getString(R.string.muse_msg_read_empty))
                return@readMusePageText
            }

            _failedUsageCheckIds.value = _failedUsageCheckIds.value - item.account.id
            val reminderScheduled = if (parsed.resetEpochMs != null) {
                MuseResetReminderWorker.schedule(
                    context = app,
                    accountId = item.account.id,
                    accountName = item.account.displayName,
                    resetEpochMs = parsed.resetEpochMs,
                )
            } else {
                MuseResetReminderWorker.cancel(app, item.account.id)
                false
            }

            viewModelScope.launch {
                if (!isMuseCheckCurrent(generation, item.account.id)) return@launch
                repository.updateAccountUsage(
                    accountId = item.account.id,
                    usedPercent = parsed.usedPercent,
                    resetText = parsed.resetText,
                    resetEpochMs = parsed.resetEpochMs,
                    remainingTokens = parsed.remainingTokens,
                    checkedAtMs = parsed.checkedAtMs,
                    reminderScheduled = reminderScheduled,
                )
                val summary = parsed.usedPercent?.let {
                    app.getString(R.string.muse_used_format, it)
                } ?: app.getString(R.string.muse_unreadable)
                emitMessage(app.getString(R.string.muse_msg_read_ok, item.account.displayName, summary))
                if (reminderScheduled) {
                    emitMessage(app.getString(R.string.muse_msg_reminder_set, item.account.displayName))
                }
            }
        }
    }

    fun dismissMuseGuide() {
        invalidateMuseCheck()
        _museGuideState.value = null
    }

    fun openAddMuseAccount() {
        val museAppId = uiState.value.apps.firstOrNull { MuseUsageParser.isMuseApp(it) }?.id
        if (museAppId != null) {
            openAddAccountDialog(museAppId)
        } else {
            openAddAppDialog()
        }
    }

    fun acquireWebViewForSession(item: AccountSessionItem): WebView? {
        if (_hibernatedIds.value.contains(item.account.id)) return null
        val targetUrl = item.account.lastUrl?.takeIf { UrlValidator.isSafeWebUrl(it) } ?: item.app.url
        val protected = buildSet {
            uiState.value.activeSession?.account?.id?.let(::add)
            uiState.value.secondarySession?.account?.id?.let(::add)
        }
        val pageState = webViewManager.snapshot.value.pageStates[item.account.id]
        val result = if (pageState?.errorKind == WebViewErrorKind.RENDERER_GONE) {
            webViewManager.recreateAfterRendererCrash(
                accountId = item.account.id,
                profileName = item.account.profileName,
                targetUrl = targetUrl,
                protectedAccountIds = protected,
                desktopMode = item.account.desktopMode,
            )
        } else {
            webViewManager.getOrCreateWebView(
                accountId = item.account.id,
                profileName = item.account.profileName,
                initialUrl = targetUrl,
                protectedAccountIds = protected,
                desktopMode = item.account.desktopMode,
            )
        }
        if (result.evictedAccountId != null) {
            emitMessage(app.getString(R.string.msg_account_evicted))
        }
        return result.webView
    }

    fun openLoginLink(item: AccountSessionItem, rawLink: String): Int? {
        val normalized = UrlValidator.extractFirstHttpsUrl(rawLink)
            ?: UrlValidator.normalizeAndValidate(rawLink)
            ?: return R.string.login_link_error_invalid
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        val protected = buildSet {
            uiState.value.activeSession?.account?.id?.let(::add)
            uiState.value.secondarySession?.account?.id?.let(::add)
        }
        webViewManager.loadUrlInAccount(
            accountId = item.account.id,
            profileName = item.account.profileName,
            url = normalized,
            protectedAccountIds = protected,
            desktopMode = item.account.desktopMode,
        )
        emitMessage(app.getString(R.string.msg_login_link_opened, item.account.displayName))
        return null
    }

    fun reloadSession(item: AccountSessionItem) {
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        val pageState = webViewManager.snapshot.value.pageStates[item.account.id]
        if (pageState?.errorKind == WebViewErrorKind.RENDERER_GONE) {
            val targetUrl = item.account.lastUrl?.takeIf { UrlValidator.isSafeWebUrl(it) } ?: item.app.url
            val protected = buildSet {
                uiState.value.activeSession?.account?.id?.let(::add)
                uiState.value.secondarySession?.account?.id?.let(::add)
            }
            webViewManager.recreateAfterRendererCrash(
                accountId = item.account.id,
                profileName = item.account.profileName,
                targetUrl = targetUrl,
                protectedAccountIds = protected,
                desktopMode = item.account.desktopMode,
            )
        } else {
            webViewManager.reload(item.account.id, item.app.url)
        }
    }

    fun goBack(item: AccountSessionItem): Boolean = webViewManager.goBack(item.account.id)

    fun goForward(item: AccountSessionItem) = webViewManager.goForward(item.account.id)

    fun goHome(item: AccountSessionItem) {
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        webViewManager.goHome(item.account.id, item.app.url)
    }

    fun refreshAuthStatus() {
        val status = AppLockHelper.checkStatus(app)
        _securityState.value = _securityState.value.copy(authStatus = status)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        val status = AppLockHelper.checkStatus(app)
        if (enabled && status != DeviceAuthStatus.AVAILABLE) {
            _securityState.value = _securityState.value.copy(authStatus = status)
            emitMessage(app.getString(R.string.msg_lock_cannot_enable))
            return
        }
        viewModelScope.launch {
            preferences.setAppLockEnabled(enabled)
            _securityState.value = _securityState.value.copy(
                appLockEnabled = enabled,
                isLocked = false,
                authStatus = status,
            )
            emitMessage(
                app.getString(if (enabled) R.string.msg_lock_enabled else R.string.msg_lock_disabled),
            )
        }
    }

    fun lockNowIfEnabled() {
        val current = _securityState.value
        val status = AppLockHelper.checkStatus(app)
        if (current.appLockEnabled) {
            webViewManager.exitFullscreen()
            webViewManager.pauseAllWebViews()
            _securityState.value = current.copy(isLocked = true, authStatus = status)
        }
    }

    fun pauseWebViews() = webViewManager.pauseAllWebViews()

    fun resumeWebViews() {
        if (!_securityState.value.isLocked) {
            webViewManager.resumeAllWebViews()
        }
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setFlagSecureEnabled(enabled)
        }
    }

    fun setWebDarkModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setWebDarkModeEnabled(enabled)
        }
    }

    fun setThirdPartyCookiesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setThirdPartyCookiesEnabled(enabled)
        }
    }

    fun toggleDesktopMode(item: AccountSessionItem) {
        val next = !item.account.desktopMode
        viewModelScope.launch {
            repository.updateAccountDesktopMode(item.account.id, next)
            webViewManager.setDesktopMode(item.account.id, next)
            emitMessage(
                app.getString(
                    if (next) R.string.msg_desktop_mode_on else R.string.msg_desktop_mode_off,
                    item.account.displayName,
                ),
            )
        }
    }

    fun findInPage(accountId: Long, query: String) = webViewManager.findInPage(accountId, query)

    fun findNext(accountId: Long, forward: Boolean) = webViewManager.findNext(accountId, forward)

    fun clearFind(accountId: Long? = null) = webViewManager.clearFind(accountId)

    fun exitFullscreen() = webViewManager.exitFullscreen()

    fun triggerTestResetNotification() {
        val targetName = uiState.value.museSessionsSortedByReset.firstOrNull()?.account?.displayName
            ?: "Muse"
        val sent = MuseResetReminderWorker.showTestNotification(app, targetName)
        emitMessage(
            app.getString(if (sent) R.string.muse_test_notif_sent else R.string.muse_test_notif_denied),
        )
    }

    fun getPopupWebView(accountId: Long): WebView? = webViewManager.getPopupWebView(accountId)

    fun goBackInPopup(): Boolean = webViewManager.goBackInPopup()

    fun closePopup() = webViewManager.closePopup()

    fun flushCookies() = webViewManager.flushAllProfileCookies()

    private fun clearStagedShareIfMatches(accountId: Long) {
        if (stagedUpload?.accountId == accountId) {
            stagedUpload = null
        }
        if (_activeShareBanner.value?.accountId == accountId) {
            _activeShareBanner.value = null
        }
    }

    fun onAppBackgrounded() {
        val current = _securityState.value
        val status = AppLockHelper.checkStatus(app)
        webViewManager.exitFullscreen()
        webViewManager.pauseAllWebViews()
        if (current.appLockEnabled) {
            _securityState.value = current.copy(isLocked = true, authStatus = status)
        }
    }

    fun onUnlocked() {
        _securityState.value = _securityState.value.copy(isLocked = false)
        webViewManager.resumeAllWebViews()
    }

    fun notifyMessage(message: String) {
        emitMessage(message)
    }

    private fun emitMessage(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        _snackbarEvents.tryEmit(
            SnackbarMessage(
                message = message,
                actionLabel = actionLabel,
                onAction = onAction,
            ),
        )
    }

    private fun colorToHex(color: Color): String {
        val rgb = color.toArgb() and 0xFFFFFF
        return String.format("#%06X", rgb)
    }

    companion object {
        private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024
    }

    override fun onCleared() {
        webViewManager.onUrlChanged = null
        webViewManager.onDownloadEvent = null
        webViewManager.isAccountActive = null
        webViewManager.onExternalLinkRequested = null
        webViewManager.onStoragePermissionNeeded = null
        super.onCleared()
    }
}
