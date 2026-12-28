package com.example.webview

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.Message
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.SharedFileCache
import com.example.data.UrlValidator
import com.example.muse.MuseUsageParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

data class WebViewPageState(
    val currentUrl: String = "",
    val pageTitle: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val errorKind: WebViewErrorKind? = null,
    val errorDetail: String? = null,
)

data class PopupSessionState(
    val accountId: Long,
    val currentUrl: String = "",
    val pageTitle: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
)

enum class WebViewErrorKind {
    LOAD_FAILED,
    SSL_BLOCKED,
    RENDERER_GONE,
}

enum class ProfileCleanupResult {
    FULLY_DELETED,
    DATA_CLEARED_ONLY,
    UNSUPPORTED,
    FAILED,
}

sealed interface DownloadEvent {
    data class Started(val fileName: String) : DownloadEvent
    data class Saved(val fileName: String) : DownloadEvent
    data object BlobTooLarge : DownloadEvent
    data object Unsupported : DownloadEvent
    data class Failed(val fileName: String) : DownloadEvent
}

data class FindInPageState(
    val accountId: Long,
    val query: String = "",
    val activeMatchOrdinal: Int = 0,
    val totalMatches: Int = 0,
)

data class SessionPoolSnapshot(
    val isMultiProfileSupported: Boolean = false,
    val webViewVersion: String? = null,
    val webViewPackageName: String? = null,
    val activeAccountIds: Set<Long> = emptySet(),
    val pageStates: Map<Long, WebViewPageState> = emptyMap(),
    val popupState: PopupSessionState? = null,
    val findState: FindInPageState? = null,
)

data class WebViewAcquireResult(
    val webView: WebView?,
    val evictedAccountId: Long? = null,
)

/**
 * Manages strictly isolated WebView instances backed by androidx.webkit ProfileStore.
 *
 * Guarantees:
 * - When WebViewFeature.MULTI_PROFILE is unsupported, zero WebViews are created so cookies
 *   can never be shared across accounts.
 * - Up to [MAX_ACTIVE_WEBVIEWS] instances stay alive in memory (LRU) while switching tabs.
 * - WebViewCompat.setProfile is always called BEFORE loadUrl or cookie/storage access.
 * - Login popups reuse the exact same isolated profile as their opener account and can be closed.
 * - Blob downloads are strictly scoped to the active account with matching HTTPS origin,
 *   single-use expiring nonce, and hard size cap.
 */
class WebViewSessionManager(private val appContext: Context) {

    // accessOrder = true implements LRU ordering naturally.
    private val pool = LinkedHashMap<Long, ManagedWebView>(MAX_ACTIVE_WEBVIEWS, 0.75f, true)
    private var activePopup: ManagedPopup? = null
    private val pendingBlobTokens = ConcurrentHashMap<String, PendingBlobRequest>()

    private var activityContext: Context? = null

    private var webDarkModeEnabled: Boolean = true
    private var thirdPartyCookiesEnabled: Boolean = true

    private val _snapshot = MutableStateFlow(SessionPoolSnapshot())
    val snapshot: StateFlow<SessionPoolSnapshot> = _snapshot.asStateFlow()

    private val _customFullscreenView = MutableStateFlow<View?>(null)
    val customFullscreenView: StateFlow<View?> = _customFullscreenView.asStateFlow()
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var fullscreenAccountId: Long? = null

    var onUrlChanged: ((accountId: Long, url: String) -> Unit)? = null
    var onFileChooserRequested: ((accountId: Long, ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean)? = null
    var onDownloadEvent: ((DownloadEvent) -> Unit)? = null
    var isAccountActive: ((accountId: Long) -> Boolean)? = null
    var onExternalLinkRequested: ((url: String, scheme: String) -> Unit)? = null
    var onStoragePermissionNeeded: ((onGranted: () -> Unit) -> Unit)? = null

    private fun checkMultiProfileSupported(): Boolean {
        return runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.getOrDefault(false)
    }

    fun attachActivity(context: Context) {
        activityContext = context
        pool.values.forEach { it.contextWrapper.baseContext = context }
        activePopup?.contextWrapper?.baseContext = context
    }

    fun detachActivity() {
        activityContext = null
        pool.values.forEach { it.contextWrapper.baseContext = appContext }
        activePopup?.contextWrapper?.baseContext = appContext
    }

    fun refreshCapabilityStatus() {
        val supported = checkMultiProfileSupported()
        val pkg = runCatching {
            WebViewCompat.getCurrentWebViewPackage(appContext)
        }.getOrNull()
        _snapshot.update {
            it.copy(
                isMultiProfileSupported = supported,
                webViewVersion = pkg?.versionName,
                webViewPackageName = pkg?.packageName,
            )
        }
    }

    /**
     * Flushes persisted cookies for every active/known isolated profile (called on app onStop).
     */
    fun flushAllProfileCookies() {
        if (!checkMultiProfileSupported()) return
        val store = runCatching { ProfileStore.getInstance() }.getOrNull() ?: return
        val names = buildSet {
            pool.values.forEach { add(it.profileName) }
            activePopup?.let { add(it.profileName) }
            runCatching { addAll(store.allProfileNames) }
        }
        for (profileName in names) {
            runCatching {
                store.getOrCreateProfile(profileName).cookieManager.flush()
            }.onFailure { err ->
                Log.w(TAG, "Gagal flush cookie profil $profileName", err)
            }
        }
    }

    fun updatePrivacySettings(darkMode: Boolean, thirdPartyCookies: Boolean) {
        val changed = webDarkModeEnabled != darkMode || thirdPartyCookiesEnabled != thirdPartyCookies
        webDarkModeEnabled = darkMode
        thirdPartyCookiesEnabled = thirdPartyCookies
        if (!changed && pool.isEmpty() && activePopup == null) return
        val store = if (checkMultiProfileSupported()) {
            runCatching { ProfileStore.getInstance() }.getOrNull()
        } else {
            null
        }
        pool.values.forEach { managed ->
            applyDarkModeSetting(managed.webView.settings)
            runCatching {
                store?.getOrCreateProfile(managed.profileName)
                    ?.cookieManager
                    ?.setAcceptThirdPartyCookies(managed.webView, thirdPartyCookiesEnabled)
            }
        }
        activePopup?.let { popup ->
            applyDarkModeSetting(popup.webView.settings)
            runCatching {
                store?.getOrCreateProfile(popup.profileName)
                    ?.cookieManager
                    ?.setAcceptThirdPartyCookies(popup.webView, thirdPartyCookiesEnabled)
            }
        }
    }

    fun getOrCreateWebView(
        accountId: Long,
        profileName: String,
        initialUrl: String,
        protectedAccountIds: Set<Long> = emptySet(),
        desktopMode: Boolean = false,
    ): WebViewAcquireResult {
        if (!checkMultiProfileSupported()) {
            return WebViewAcquireResult(webView = null, evictedAccountId = null)
        }

        pool[accountId]?.let { existing ->
            if (existing.desktopMode != desktopMode) {
                applyDesktopModeInternal(existing, desktopMode, reload = false)
            }
            publishActiveIds()
            return WebViewAcquireResult(webView = existing.webView, evictedAccountId = null)
        }

        // Never evict a protected (currently visible) account. If every pooled account is
        // protected, fail gracefully and keep the existing sessions alive.
        val needsEviction = pool.size >= MAX_ACTIVE_WEBVIEWS
        val evictCandidate = if (needsEviction) {
            pool.entries.firstOrNull { !protectedAccountIds.contains(it.key) }
                ?: return WebViewAcquireResult(webView = null, evictedAccountId = null)
        } else {
            null
        }

        val wrapper = MutableContextWrapper(activityContext ?: appContext)
        val created = createIsolatedWebView(
            contextWrapper = wrapper,
            accountId = accountId,
            profileName = profileName,
            initialUrl = initialUrl,
            desktopMode = desktopMode,
        ) ?: return WebViewAcquireResult(webView = null, evictedAccountId = null)

        // Only tear down the evicted WebView after the replacement was created successfully.
        val evictedId = evictCandidate?.key
        if (evictCandidate != null && evictedId != null) {
            if (activePopup?.accountId == evictedId) closePopup()
            if (_snapshot.value.findState?.accountId == evictedId) clearFind(evictedId)
            if (fullscreenAccountId == evictedId) exitFullscreen()
            destroyWebViewInstance(evictCandidate.value.webView)
            pool.remove(evictedId)
            removePageState(evictedId)
        }

        pool[accountId] = ManagedWebView(
            accountId = accountId,
            profileName = profileName,
            contextWrapper = wrapper,
            webView = created.first,
            mobileUserAgent = created.second,
            desktopMode = desktopMode,
        )

        updatePageState(accountId) {
            it.copy(
                currentUrl = initialUrl,
                isLoading = true,
                progress = 10,
                errorKind = null,
                errorDetail = null,
            )
        }
        publishActiveIds()

        created.first.loadUrl(initialUrl)
        return WebViewAcquireResult(webView = created.first, evictedAccountId = evictedId)
    }

    fun setDesktopMode(accountId: Long, enabled: Boolean) {
        val managed = pool[accountId] ?: return
        applyDesktopModeInternal(managed, enabled, reload = true)
    }

    private fun applyDesktopModeInternal(managed: ManagedWebView, enabled: Boolean, reload: Boolean) {
        managed.desktopMode = enabled
        managed.webView.settings.apply {
            userAgentString = if (enabled) DESKTOP_USER_AGENT else managed.mobileUserAgent
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        if (reload) {
            updatePageState(managed.accountId) { it.copy(errorKind = null, errorDetail = null, isLoading = true) }
            managed.webView.reload()
        }
    }

    fun findInPage(accountId: Long, query: String) {
        val wv = pool[accountId]?.webView ?: return
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            wv.clearMatches()
            _snapshot.update { it.copy(findState = FindInPageState(accountId = accountId, query = "")) }
            return
        }
        _snapshot.update {
            it.copy(findState = FindInPageState(accountId = accountId, query = trimmed, activeMatchOrdinal = 0, totalMatches = 0))
        }
        wv.findAllAsync(trimmed)
    }

    fun findNext(accountId: Long, forward: Boolean) {
        val wv = pool[accountId]?.webView ?: return
        wv.findNext(forward)
    }

    fun clearFind(accountId: Long? = null) {
        val targetId = accountId ?: _snapshot.value.findState?.accountId
        if (targetId != null) {
            pool[targetId]?.webView?.clearMatches()
        }
        _snapshot.update { it.copy(findState = null) }
    }

    fun exitFullscreen() {
        val cb = customViewCallback
        customViewCallback = null
        fullscreenAccountId = null
        _customFullscreenView.value = null
        runCatching { cb?.onCustomViewHidden() }
    }

    fun getPopupWebView(accountId: Long): WebView? {
        val popup = activePopup ?: return null
        return if (popup.accountId == accountId) popup.webView else null
    }

    fun goBackInPopup(): Boolean {
        val wv = activePopup?.webView ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun closePopup() {
        val current = activePopup ?: return
        activePopup = null
        pendingBlobTokens.entries.removeIf { it.value.accountId == current.accountId && it.value.fromPopup }
        destroyWebViewInstance(current.webView)
        _snapshot.update { it.copy(popupState = null) }
    }

    fun reload(accountId: Long, fallbackUrl: String) {
        val managed = pool[accountId]
        if (managed != null) {
            updatePageState(accountId) { it.copy(errorKind = null, errorDetail = null, isLoading = true) }
            val current = managed.webView.url
            if (current.isNullOrBlank()) {
                managed.webView.loadUrl(fallbackUrl)
            } else {
                managed.webView.reload()
            }
        }
    }

    fun recreateAfterRendererCrash(
        accountId: Long,
        profileName: String,
        targetUrl: String,
        protectedAccountIds: Set<Long> = emptySet(),
        desktopMode: Boolean = false,
    ): WebViewAcquireResult {
        if (activePopup?.accountId == accountId) closePopup()
        if (_snapshot.value.findState?.accountId == accountId) clearFind(accountId)
        if (fullscreenAccountId == accountId) exitFullscreen()
        pool.remove(accountId)?.let { destroyWebViewInstance(it.webView) }
        publishActiveIds()
        return getOrCreateWebView(accountId, profileName, targetUrl, protectedAccountIds, desktopMode)
    }

    fun goBack(accountId: Long): Boolean {
        val wv = pool[accountId]?.webView ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun goForward(accountId: Long) {
        val wv = pool[accountId]?.webView ?: return
        if (wv.canGoForward()) {
            wv.goForward()
        }
    }

    fun goHome(accountId: Long, homeUrl: String) {
        val wv = pool[accountId]?.webView ?: return
        updatePageState(accountId) { it.copy(errorKind = null, errorDetail = null, isLoading = true) }
        wv.loadUrl(homeUrl)
    }

    /**
     * Loads a validated login/magic link directly inside the given account's isolated profile.
     */
    fun loadUrlInAccount(
        accountId: Long,
        profileName: String,
        url: String,
        protectedAccountIds: Set<Long> = emptySet(),
        desktopMode: Boolean = false,
    ): Boolean {
        val managed = pool[accountId]
        if (managed != null) {
            updatePageState(accountId) {
                it.copy(
                    currentUrl = url,
                    errorKind = null,
                    errorDetail = null,
                    isLoading = true,
                    progress = 10,
                )
            }
            managed.webView.loadUrl(url)
            return true
        }
        return getOrCreateWebView(accountId, profileName, url, protectedAccountIds, desktopMode).webView != null
    }

    /**
     * Hibernates an account by closing and destroying its in-memory WebView instance while
     * leaving its ProfileStore cookies, storage, and login session completely intact.
     */
    fun hibernateAccount(accountId: Long) {
        if (activePopup?.accountId == accountId) closePopup()
        if (_snapshot.value.findState?.accountId == accountId) clearFind(accountId)
        if (fullscreenAccountId == accountId) exitFullscreen()
        pendingBlobTokens.entries.removeIf { it.value.accountId == accountId }
        pool.remove(accountId)?.let { managed ->
            destroyWebViewInstance(managed.webView)
        }
        publishActiveIds()
    }

    /**
     * Reads text EXCLUSIVELY from an open Usage panel/dialog via evaluateJavascript strictly when
     * the WebView is currently on muse.ai. Never falls back to document.body and never sends data
     * anywhere. Passes null if no Usage panel/dialog is found so the UI shows "Tidak terbaca".
     */
    fun readMusePageText(accountId: Long, onResult: (isMuseDomain: Boolean, text: String?) -> Unit) {
        val wv = pool[accountId]?.webView
        if (wv == null) {
            onResult(false, null)
            return
        }
        val currentUrl = wv.url
        if (!MuseUsageParser.isMusePageUrl(currentUrl)) {
            onResult(false, null)
            return
        }
        val script = """
            (function() {
              $JS_FIND_USAGE_PANEL_FN
              return findUsagePanelText();
            })();
        """.trimIndent()
        wv.evaluateJavascript(script) { rawJson ->
            val decoded = runCatching {
                if (rawJson.isNullOrBlank() || rawJson == "null") null
                else (JSONTokener(rawJson).nextValue() as? String)?.trim()?.takeIf { it.isNotEmpty() }
            }.getOrNull()
            onResult(true, decoded)
        }
    }

    /**
     * Best-effort local JS navigation trying to open Settings > General > Usage on muse.ai.
     * Reports foundUsageView=true ONLY when an actual Usage panel/dialog is detected (never just
     * because document.body happens to contain "usage" and "%").
     */
    fun tryNavigateMuseUsage(accountId: Long, onResult: (isMuseDomain: Boolean, foundUsageView: Boolean) -> Unit) {
        val wv = pool[accountId]?.webView
        if (wv == null) {
            onResult(false, false)
            return
        }
        if (!MuseUsageParser.isMusePageUrl(wv.url)) {
            onResult(false, false)
            return
        }

        val script = """
            (function() {
              $JS_FIND_USAGE_PANEL_FN
              function clickByLabels(labels) {
                var nodes = document.querySelectorAll('a, button, [role="tab"], [role="menuitem"], [role="button"], li');
                for (var i = 0; i < nodes.length; i++) {
                  var el = nodes[i];
                  var txt = (el.innerText || el.textContent || el.getAttribute('aria-label') || '').trim().toLowerCase();
                  if (!txt || txt.length > 40) continue;
                  for (var j = 0; j < labels.length; j++) {
                    if (txt === labels[j]) {
                      el.click();
                      return true;
                    }
                  }
                }
                return false;
              }
              if (findUsagePanelText() !== null) return 'ALREADY_VISIBLE';
              if (clickByLabels(['usage', 'penggunaan'])) return 'CLICKED_USAGE';
              if (clickByLabels(['general', 'umum'])) return 'CLICKED_STEP';
              if (clickByLabels(['settings', 'pengaturan', 'account settings'])) return 'CLICKED_STEP';
              return 'NOT_FOUND';
            })();
        """.trimIndent()

        wv.evaluateJavascript(script) { raw ->
            val status = runCatching {
                if (raw.isNullOrBlank() || raw == "null") "NOT_FOUND"
                else JSONTokener(raw).nextValue() as? String ?: "NOT_FOUND"
            }.getOrDefault("NOT_FOUND")
            val found = status == "ALREADY_VISIBLE" || status == "CLICKED_USAGE"
            onResult(true, found)
        }
    }

    /**
     * Wipes cookies, web storage, cache, and history for the given account profile,
     * destroys its active WebView (and any popup), and deletes the ProfileStore profile.
     */
    suspend fun clearAndDeleteProfile(
        accountId: Long,
        profileName: String,
        reloadAfterUrl: String? = null,
        protectedAccountIds: Set<Long> = emptySet(),
        desktopMode: Boolean = false,
    ): ProfileCleanupResult {
        if (activePopup?.accountId == accountId) closePopup()
        if (_snapshot.value.findState?.accountId == accountId) clearFind(accountId)
        if (fullscreenAccountId == accountId) exitFullscreen()
        pendingBlobTokens.entries.removeIf { it.value.accountId == accountId }

        if (!checkMultiProfileSupported()) {
            pool.remove(accountId)?.let { destroyWebViewInstance(it.webView) }
            removePageState(accountId)
            publishActiveIds()
            return ProfileCleanupResult.UNSUPPORTED
        }

        // Destroy the active WebView first (UI thread) so the profile is no longer in use.
        pool.remove(accountId)?.let { managed ->
            runCatching {
                managed.webView.stopLoading()
                managed.webView.clearCache(true)
                managed.webView.clearHistory()
                managed.webView.clearFormData()
            }
            destroyWebViewInstance(managed.webView)
        }
        removePageState(accountId)
        publishActiveIds()

        // Wipe cookies & storage inside the target profile only. The cookie callback must run on
        // the main looper; the potentially blocking storage/profile work runs on Dispatchers.IO.
        val dataCleared = runCatching {
            val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
            suspendCancellableCoroutine<Unit> { continuation ->
                profile.cookieManager.removeAllCookies {
                    profile.cookieManager.flush()
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
            withContext(Dispatchers.IO) {
                profile.webStorage.deleteAllData()
            }
            true
        }.onFailure { err ->
            Log.w(TAG, "Gagal membersihkan cookie/storage profil $profileName", err)
        }.getOrDefault(false)

        val deleted = withContext(Dispatchers.IO) {
            runCatching {
                ProfileStore.getInstance().deleteProfile(profileName)
            }.onFailure { err ->
                Log.w(TAG, "deleteProfile gagal untuk $profileName", err)
            }.getOrDefault(false)
        }
        if (!deleted) {
            // Do not silently log the user out with the old cookies still intact.
            return ProfileCleanupResult.FAILED
        }

        if (reloadAfterUrl != null) {
            // Re-open fresh isolated profile on the app login page after logout.
            getOrCreateWebView(accountId, profileName, reloadAfterUrl, protectedAccountIds, desktopMode)
        }

        return if (dataCleared) ProfileCleanupResult.FULLY_DELETED else ProfileCleanupResult.DATA_CLEARED_ONLY
    }

    fun pauseAllWebViews() {
        var pausedAny = false
        pool.values.forEach { managed ->
            runCatching {
                managed.webView.onPause()
                if (!pausedAny) {
                    managed.webView.pauseTimers()
                    pausedAny = true
                }
            }
        }
        activePopup?.let { popup ->
            runCatching {
                popup.webView.onPause()
                if (!pausedAny) {
                    popup.webView.pauseTimers()
                }
            }
        }
    }

    fun resumeAllWebViews() {
        var resumedTimers = false
        pool.values.forEach { managed ->
            runCatching {
                if (!resumedTimers) {
                    managed.webView.resumeTimers()
                    resumedTimers = true
                }
                managed.webView.onResume()
            }
        }
        activePopup?.let { popup ->
            runCatching {
                if (!resumedTimers) {
                    popup.webView.resumeTimers()
                }
                popup.webView.onResume()
            }
        }
    }

    fun destroyAll() {
        exitFullscreen()
        clearFind()
        closePopup()
        pendingBlobTokens.clear()
        pool.values.forEach { destroyWebViewInstance(it.webView) }
        pool.clear()
        publishActiveIds()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createIsolatedWebView(
        contextWrapper: MutableContextWrapper,
        accountId: Long,
        profileName: String,
        initialUrl: String,
        desktopMode: Boolean = false,
    ): Pair<WebView, String>? {
        return runCatching {
            val webView = WebView(contextWrapper)
            // CRITICAL: assign the isolated profile BEFORE any navigation or storage access.
            val profileStore = ProfileStore.getInstance()
            val profile = profileStore.getOrCreateProfile(profileName)
            WebViewCompat.setProfile(webView, profile.name)

            profile.cookieManager.setAcceptCookie(true)
            profile.cookieManager.setAcceptThirdPartyCookies(webView, thirdPartyCookiesEnabled)

            val mobileUa = configureSecureSettings(webView, allowMultipleWindows = true, desktopMode = desktopMode)
            webView.addJavascriptInterface(
                BlobDownloadBridge(accountId = accountId, fromPopup = false),
                BLOB_BRIDGE_NAME,
            )

            webView.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                _snapshot.update { state ->
                    val current = state.findState
                    if (current?.accountId == accountId) {
                        state.copy(
                            findState = current.copy(
                                activeMatchOrdinal = activeMatchOrdinal,
                                totalMatches = numberOfMatches,
                            ),
                        )
                    } else {
                        state
                    }
                }
            }

            webView.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    updatePageState(accountId) {
                        it.copy(
                            progress = newProgress,
                            isLoading = newProgress < 100,
                            canGoBack = view?.canGoBack() ?: it.canGoBack,
                            canGoForward = view?.canGoForward() ?: it.canGoForward,
                        )
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    updatePageState(accountId) {
                        it.copy(pageTitle = title.orEmpty())
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    if (filePathCallback == null) return false
                    if (isAccountActive?.invoke(accountId) != true) {
                        filePathCallback.onReceiveValue(null)
                        return false
                    }
                    val handler = onFileChooserRequested
                    if (handler == null) {
                        filePathCallback.onReceiveValue(null)
                        return false
                    }
                    return handler.invoke(accountId, filePathCallback, fileChooserParams)
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?,
                ): Boolean {
                    if (resultMsg == null || (!isUserGesture && !isDialog)) return false
                    return createPopupWindow(
                        accountId = accountId,
                        profileName = profileName,
                        resultMsg = resultMsg,
                    )
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    if (_customFullscreenView.value != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customViewCallback = callback
                    fullscreenAccountId = accountId
                    _customFullscreenView.value = view
                }

                override fun onHideCustomView() {
                    exitFullscreen()
                }
            }

            attachDownloadListener(
                webView = webView,
                accountId = accountId,
                fromPopup = false,
            )

            webView.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri: Uri = request?.url ?: return true
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    // Permit HTTPS navigation strictly inside the same isolated profile.
                    if (scheme == "https") return false
                    // Confirm mailto/tel/sms/http only for the active account and user tap.
                    if (UrlValidator.isConfirmableExternalScheme(scheme) &&
                        isAccountActive?.invoke(accountId) == true &&
                        request.hasGesture()
                    ) {
                        onExternalLinkRequested?.invoke(uri.toString(), scheme)
                    }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    val safeUrl = url ?: initialUrl
                    updatePageState(accountId) {
                        it.copy(
                            currentUrl = safeUrl,
                            isLoading = true,
                            errorKind = null,
                            errorDetail = null,
                            canGoBack = view?.canGoBack() ?: false,
                            canGoForward = view?.canGoForward() ?: false,
                        )
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val resolvedUrl = url ?: initialUrl
                    updatePageState(accountId) {
                        it.copy(
                            currentUrl = resolvedUrl,
                            isLoading = false,
                            progress = 100,
                            canGoBack = view?.canGoBack() ?: false,
                            canGoForward = view?.canGoForward() ?: false,
                        )
                    }
                    onUrlChanged?.invoke(accountId, resolvedUrl)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        val desc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            error?.description?.toString()
                        } else {
                            null
                        }
                        updatePageState(accountId) {
                            it.copy(
                                isLoading = false,
                                errorKind = WebViewErrorKind.LOAD_FAILED,
                                errorDetail = desc,
                            )
                        }
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    // Never bypass TLS certificate errors.
                    handler?.cancel()
                    updatePageState(accountId) {
                        it.copy(
                            isLoading = false,
                            errorKind = WebViewErrorKind.SSL_BLOCKED,
                            errorDetail = error?.url,
                        )
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    Log.w(TAG, "Render process gone for accountId=$accountId")
                    if (activePopup?.accountId == accountId) closePopup()
                    if (_snapshot.value.findState?.accountId == accountId) clearFind(accountId)
                    if (fullscreenAccountId == accountId) exitFullscreen()
                    pool.remove(accountId)
                    runCatching {
                        (view?.parent as? ViewGroup)?.removeView(view)
                        view?.destroy()
                    }
                    updatePageState(accountId) {
                        it.copy(
                            isLoading = false,
                            errorKind = WebViewErrorKind.RENDERER_GONE,
                            errorDetail = null,
                        )
                    }
                    publishActiveIds()
                    return true
                }
            }

            Pair(webView, mobileUa)
        }.onFailure { err ->
            Log.e(TAG, "Gagal membuat WebView terisolasi untuk profil $profileName", err)
        }.getOrNull()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createPopupWindow(
        accountId: Long,
        profileName: String,
        resultMsg: Message,
    ): Boolean {
        if (!checkMultiProfileSupported()) return false
        closePopup()

        return runCatching {
            val wrapper = MutableContextWrapper(activityContext ?: appContext)
            val popupWebView = WebView(wrapper)
            // CRITICAL: assign the exact same isolated profile BEFORE attaching transport or loading.
            val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
            WebViewCompat.setProfile(popupWebView, profile.name)

            profile.cookieManager.setAcceptCookie(true)
            profile.cookieManager.setAcceptThirdPartyCookies(popupWebView, thirdPartyCookiesEnabled)

            configureSecureSettings(popupWebView, allowMultipleWindows = false, desktopMode = false)
            popupWebView.addJavascriptInterface(
                BlobDownloadBridge(accountId = accountId, fromPopup = true),
                BLOB_BRIDGE_NAME,
            )

            popupWebView.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    _snapshot.update { state ->
                        val current = state.popupState
                        if (current?.accountId == accountId) {
                            state.copy(
                                popupState = current.copy(
                                    progress = newProgress,
                                    isLoading = newProgress < 100,
                                    canGoBack = view?.canGoBack() ?: current.canGoBack,
                                ),
                            )
                        } else {
                            state
                        }
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    _snapshot.update { state ->
                        val current = state.popupState
                        if (current?.accountId == accountId) {
                            state.copy(popupState = current.copy(pageTitle = title.orEmpty()))
                        } else {
                            state
                        }
                    }
                }

                override fun onCloseWindow(window: WebView?) {
                    if (activePopup?.webView === window) {
                        closePopup()
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    if (filePathCallback == null) return false
                    if (isAccountActive?.invoke(accountId) != true) {
                        filePathCallback.onReceiveValue(null)
                        return false
                    }
                    val handler = onFileChooserRequested
                    if (handler == null) {
                        filePathCallback.onReceiveValue(null)
                        return false
                    }
                    return handler.invoke(accountId, filePathCallback, fileChooserParams)
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    if (_customFullscreenView.value != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customViewCallback = callback
                    fullscreenAccountId = accountId
                    _customFullscreenView.value = view
                }

                override fun onHideCustomView() {
                    exitFullscreen()
                }
            }

            attachDownloadListener(
                webView = popupWebView,
                accountId = accountId,
                fromPopup = true,
            )

            popupWebView.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri: Uri = request?.url ?: return true
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme == "https") return false
                    if (UrlValidator.isConfirmableExternalScheme(scheme) &&
                        isAccountActive?.invoke(accountId) == true &&
                        request.hasGesture()
                    ) {
                        onExternalLinkRequested?.invoke(uri.toString(), scheme)
                    }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    _snapshot.update { state ->
                        val current = state.popupState
                        if (current?.accountId == accountId) {
                            state.copy(
                                popupState = current.copy(
                                    currentUrl = url.orEmpty(),
                                    isLoading = true,
                                    canGoBack = view?.canGoBack() ?: false,
                                ),
                            )
                        } else {
                            state
                        }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    _snapshot.update { state ->
                        val current = state.popupState
                        if (current?.accountId == accountId) {
                            state.copy(
                                popupState = current.copy(
                                    currentUrl = url.orEmpty(),
                                    isLoading = false,
                                    progress = 100,
                                    canGoBack = view?.canGoBack() ?: false,
                                ),
                            )
                        } else {
                            state
                        }
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    handler?.cancel()
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    if (activePopup?.webView === view) {
                        closePopup()
                    }
                    return true
                }
            }

            val transport = resultMsg.obj as? WebView.WebViewTransport ?: run {
                destroyWebViewInstance(popupWebView)
                return false
            }

            activePopup = ManagedPopup(
                accountId = accountId,
                profileName = profileName,
                contextWrapper = wrapper,
                webView = popupWebView,
            )
            _snapshot.update {
                it.copy(
                    popupState = PopupSessionState(
                        accountId = accountId,
                        isLoading = true,
                        progress = 10,
                    ),
                )
            }

            transport.webView = popupWebView
            resultMsg.sendToTarget()
            true
        }.onFailure { err ->
            Log.e(TAG, "Gagal membuka popup login untuk profil $profileName", err)
            closePopup()
        }.getOrDefault(false)
    }

    private fun applyDarkModeSetting(settings: WebSettings) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, webDarkModeEnabled)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureSecureSettings(
        webView: WebView,
        allowMultipleWindows: Boolean,
        desktopMode: Boolean,
    ): String {
        webView.setBackgroundColor(Color.parseColor("#262A33"))
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        var mobileUa = ""
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(allowMultipleWindows)
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
            cacheMode = WebSettings.LOAD_DEFAULT
            applyDarkModeSetting(this)
            // Remove "; wv" token so standard web apps render reliably without OAuth user-agent quirks.
            mobileUa = userAgentString.orEmpty().replace("; wv", "")
            userAgentString = if (desktopMode) DESKTOP_USER_AGENT else mobileUa
        }
        return mobileUa
    }

    private fun attachDownloadListener(
        webView: WebView,
        accountId: Long,
        fromPopup: Boolean,
    ) {
        // Route HTTPS downloads via DownloadManager without forwarding session cookies,
        // and route same-origin blob: downloads securely for the active account.
        webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            if (isAccountActive?.invoke(accountId) != true) {
                return@setDownloadListener
            }
            val safeUrl = url?.trim().orEmpty()
            when {
                safeUrl.startsWith("https://", ignoreCase = true) -> {
                    startHttpsDownload(
                        safeUrl = safeUrl,
                        userAgent = userAgent,
                        contentDisposition = contentDisposition,
                        mimetype = mimetype,
                    )
                }
                safeUrl.startsWith("blob:", ignoreCase = true) -> {
                    startBlobDownload(
                        webView = webView,
                        blobUrl = safeUrl,
                        contentDisposition = contentDisposition,
                        mimetype = mimetype,
                        accountId = accountId,
                        fromPopup = fromPopup,
                    )
                }
                else -> onDownloadEvent?.invoke(DownloadEvent.Unsupported)
            }
        }
    }

    private fun needsLegacyStoragePermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return false
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) != PackageManager.PERMISSION_GRANTED
    }

    private fun startHttpsDownload(
        safeUrl: String,
        userAgent: String?,
        contentDisposition: String?,
        mimetype: String?,
    ) {
        if (needsLegacyStoragePermission()) {
            val requester = onStoragePermissionNeeded
            if (requester != null) {
                requester.invoke {
                    startHttpsDownload(safeUrl, userAgent, contentDisposition, mimetype)
                }
            } else {
                onDownloadEvent?.invoke(DownloadEvent.Failed(sanitizeFileName(URLUtil.guessFileName(safeUrl, contentDisposition, mimetype))))
            }
            return
        }

        val fileName = sanitizeFileName(URLUtil.guessFileName(safeUrl, contentDisposition, mimetype))
        runCatching {
            val request = DownloadManager.Request(Uri.parse(safeUrl)).apply {
                if (!mimetype.isNullOrBlank()) {
                    setMimeType(mimetype)
                }
                // SECURITY: never attach profile cookies to a DownloadManager request. The system
                // downloader follows redirects and may forward custom headers to another host.
                // Authenticated downloads should go through the page's blob/fetch flow instead.
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                setTitle(fileName)
                setDescription(appContext.getString(R.string.app_name))
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = appContext.getSystemService(DownloadManager::class.java)
            if (dm != null) {
                dm.enqueue(request)
                onDownloadEvent?.invoke(DownloadEvent.Started(fileName))
            } else {
                onDownloadEvent?.invoke(DownloadEvent.Failed(fileName))
            }
        }.onFailure { err ->
            Log.e(TAG, "Gagal memulai unduhan untuk $fileName", err)
            onDownloadEvent?.invoke(DownloadEvent.Failed(fileName))
        }
    }

    private fun startBlobDownload(
        webView: WebView,
        blobUrl: String,
        contentDisposition: String?,
        mimetype: String?,
        accountId: Long,
        fromPopup: Boolean,
    ) {
        if (needsLegacyStoragePermission()) {
            val requester = onStoragePermissionNeeded
            if (requester != null) {
                requester.invoke {
                    startBlobDownload(webView, blobUrl, contentDisposition, mimetype, accountId, fromPopup)
                }
            } else {
                onDownloadEvent?.invoke(DownloadEvent.Failed(sanitizeFileName(URLUtil.guessFileName(blobUrl, contentDisposition, mimetype))))
            }
            return
        }

        // Strictly allow blob: downloads only from the currently active account.
        if (isAccountActive?.invoke(accountId) != true) {
            onDownloadEvent?.invoke(DownloadEvent.Unsupported)
            return
        }

        val pageOrigin = extractHttpsOrigin(webView.url)
        val innerBlobUrl = blobUrl.substringAfter("blob:", missingDelimiterValue = "")
        val blobOrigin = extractHttpsOrigin(innerBlobUrl)
        if (pageOrigin == null || blobOrigin == null || !pageOrigin.equals(blobOrigin, ignoreCase = true)) {
            onDownloadEvent?.invoke(DownloadEvent.Unsupported)
            return
        }

        purgeExpiredBlobTokens()
        val guessed = URLUtil.guessFileName(blobUrl, contentDisposition, mimetype)
        val fileName = sanitizeFileName(ensureExtension(guessed, mimetype))
        val nonce = UUID.randomUUID().toString()
        pendingBlobTokens[nonce] = PendingBlobRequest(
            accountId = accountId,
            fromPopup = fromPopup,
            expectedFileName = fileName,
            expectedMimeType = mimetype?.takeIf { it.isNotBlank() },
            createdAtMs = System.currentTimeMillis(),
        )

        val quotedBlobUrl = JSONObject.quote(blobUrl)
        val quotedNonce = JSONObject.quote(nonce)
        val quotedFileName = JSONObject.quote(fileName)
        val js = """
            (function() {
              try {
                var targetUrl = $quotedBlobUrl;
                var token = $quotedNonce;
                var fallbackName = $quotedFileName;
                var maxBytes = $MAX_BLOB_BYTES;
                if (typeof $BLOB_BRIDGE_NAME === 'undefined') return;
                fetch(targetUrl)
                  .then(function(res) {
                    if (!res.ok) throw new Error('HTTP_' + res.status);
                    return res.blob();
                  })
                  .then(function(blob) {
                    if (!blob || blob.size <= 0) {
                      $BLOB_BRIDGE_NAME.onError(token, 'EMPTY');
                      return;
                    }
                    if (blob.size > maxBytes) {
                      $BLOB_BRIDGE_NAME.onError(token, 'TOO_LARGE');
                      return;
                    }
                    var reader = new FileReader();
                    reader.onloadend = function() {
                      var dataUrl = reader.result || '';
                      var commaIdx = dataUrl.indexOf(',');
                      if (commaIdx < 0) {
                        $BLOB_BRIDGE_NAME.onError(token, 'ENCODE');
                        return;
                      }
                      var base64 = dataUrl.slice(commaIdx + 1);
                      $BLOB_BRIDGE_NAME.save(token, base64, blob.type || '', fallbackName);
                    };
                    reader.onerror = function() {
                      $BLOB_BRIDGE_NAME.onError(token, 'READ');
                    };
                    reader.readAsDataURL(blob);
                  })
                  .catch(function() {
                    $BLOB_BRIDGE_NAME.onError(token, 'FETCH');
                  });
              } catch (e) {
                $BLOB_BRIDGE_NAME.onError($quotedNonce, 'EXCEPTION');
              }
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun saveBlobBytesToDownloads(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = appContext.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                try {
                    resolver.openOutputStream(uri)?.use { stream ->
                        stream.write(bytes)
                        stream.flush()
                    } ?: run {
                        resolver.delete(uri, null, null)
                        return false
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    true
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                var target = File(dir, fileName)
                var counter = 1
                val baseName = fileName.substringBeforeLast('.', fileName)
                val ext = fileName.substringAfterLast('.', "")
                while (target.exists() && counter < 1000) {
                    val numbered = if (ext.isNotEmpty()) "${baseName}_$counter.$ext" else "${baseName}_$counter"
                    target = File(dir, numbered)
                    counter++
                }
                FileOutputStream(target).use { out ->
                    out.write(bytes)
                    out.flush()
                }
                true
            }
        }.onFailure { err ->
            Log.e(TAG, "Gagal menyimpan blob download $fileName", err)
        }.getOrDefault(false)
    }

    private inner class BlobDownloadBridge(
        private val accountId: Long,
        private val fromPopup: Boolean,
    ) {
        @JavascriptInterface
        fun save(token: String?, base64Data: String?, blobMime: String?, suggestedName: String?) {
            if (token.isNullOrBlank() || base64Data.isNullOrBlank()) return
            val pending = pendingBlobTokens[token] ?: return
            val expired = System.currentTimeMillis() - pending.createdAtMs > BLOB_TOKEN_TTL_MS
            if (expired) {
                pendingBlobTokens.remove(token, pending)
                return
            }
            if (pending.accountId != accountId || pending.fromPopup != fromPopup) return
            if (isAccountActive?.invoke(accountId) != true) return
            pendingBlobTokens.remove(token, pending)

            if (base64Data.length > MAX_BLOB_BASE64_LENGTH) {
                onDownloadEvent?.invoke(DownloadEvent.BlobTooLarge)
                return
            }

            val bytes = runCatching { Base64.decode(base64Data, Base64.DEFAULT) }.getOrNull()
            if (bytes == null || bytes.isEmpty()) {
                onDownloadEvent?.invoke(DownloadEvent.Failed(pending.expectedFileName))
                return
            }
            if (bytes.size > MAX_BLOB_BYTES) {
                onDownloadEvent?.invoke(DownloadEvent.BlobTooLarge)
                return
            }

            // Never trust the page-supplied filename or MIME blindly: keep the server-derived
            // filename and only accept a well-formed, non-active MIME type.
            val pendingMimeSafe = sanitizeDownloadMime(pending.expectedMimeType)
            val blobMimeSafe = sanitizeDownloadMime(blobMime)
            val resolvedMime = pendingMimeSafe ?: blobMimeSafe ?: "application/octet-stream"
            val mimeRejected = (pending.expectedMimeType?.isNotBlank() == true && pendingMimeSafe == null) ||
                (blobMime?.isNotBlank() == true && blobMimeSafe == null)
            val baseName = sanitizeFileName(ensureExtension(pending.expectedFileName, resolvedMime))
            val finalFileName = if (mimeRejected && resolvedMime == "application/octet-stream") {
                baseName.substringBeforeLast('.', baseName) + ".bin"
            } else {
                baseName
            }

            val saved = saveBlobBytesToDownloads(finalFileName, resolvedMime, bytes)
            if (saved) {
                onDownloadEvent?.invoke(DownloadEvent.Saved(finalFileName))
            } else {
                onDownloadEvent?.invoke(DownloadEvent.Failed(finalFileName))
            }
        }

        @JavascriptInterface
        fun onError(token: String?, code: String?) {
            if (token.isNullOrBlank()) return
            val pending = pendingBlobTokens[token] ?: return
            if (pending.accountId != accountId || pending.fromPopup != fromPopup) return
            pendingBlobTokens.remove(token, pending)
            if (code == "TOO_LARGE") {
                onDownloadEvent?.invoke(DownloadEvent.BlobTooLarge)
            } else {
                onDownloadEvent?.invoke(DownloadEvent.Failed(pending.expectedFileName))
            }
        }
    }

    private fun sanitizeDownloadMime(raw: String?): String? {
        val mime = raw?.substringBefore(';')?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        if (!DOWNLOAD_MIME_REGEX.matches(mime)) return null
        if (mime in BLOCKED_DOWNLOAD_MIMES) return null
        return mime
    }

    private fun purgeExpiredBlobTokens() {
        val now = System.currentTimeMillis()
        pendingBlobTokens.entries.removeIf { now - it.value.createdAtMs > BLOB_TOKEN_TTL_MS }
    }

    private fun extractHttpsOrigin(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val portPart = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
        return "https://$host$portPart"
    }

    private fun ensureExtension(fileName: String, mimeType: String?): String {
        if (fileName.contains('.') && fileName.substringAfterLast('.').length in 1..10) {
            return fileName
        }
        val ext = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it.lowercase()) }
        return if (!ext.isNullOrBlank()) "$fileName.$ext" else fileName
    }

    private fun destroyWebViewInstance(webView: WebView) {
        runCatching {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.removeJavascriptInterface(BLOB_BRIDGE_NAME)
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.onPause()
            webView.removeAllViews()
            webView.destroy()
        }
    }

    private fun updatePageState(
        accountId: Long,
        transform: (WebViewPageState) -> WebViewPageState,
    ) {
        _snapshot.update { state ->
            val current = state.pageStates[accountId] ?: WebViewPageState()
            val updated = state.pageStates.toMutableMap().apply {
                put(accountId, transform(current))
            }
            state.copy(pageStates = updated)
        }
    }

    private fun removePageState(accountId: Long) {
        _snapshot.update { state ->
            val updated = state.pageStates.toMutableMap().apply { remove(accountId) }
            state.copy(pageStates = updated)
        }
    }

    private fun publishActiveIds() {
        _snapshot.update { state ->
            state.copy(activeAccountIds = pool.keys.toSet())
        }
    }

    private fun sanitizeFileName(raw: String): String = SharedFileCache.sanitizeFileName(raw)

    private data class ManagedWebView(
        val accountId: Long,
        val profileName: String,
        val contextWrapper: MutableContextWrapper,
        val webView: WebView,
        val mobileUserAgent: String,
        var desktopMode: Boolean = false,
    )

    private data class ManagedPopup(
        val accountId: Long,
        val profileName: String,
        val contextWrapper: MutableContextWrapper,
        val webView: WebView,
    )

    private data class PendingBlobRequest(
        val accountId: Long,
        val fromPopup: Boolean,
        val expectedFileName: String,
        val expectedMimeType: String?,
        val createdAtMs: Long,
    )

    companion object {
        const val MAX_ACTIVE_WEBVIEWS = 4
        private const val TAG = "WebViewSessionManager"
        private const val BLOB_BRIDGE_NAME = "SessionSwitcherBlob"
        private const val MAX_BLOB_BYTES = 25 * 1024 * 1024 // 25 MB
        private const val MAX_BLOB_BASE64_LENGTH = 36 * 1024 * 1024
        private const val BLOB_TOKEN_TTL_MS = 30_000L
        private val DOWNLOAD_MIME_REGEX = Regex("^[a-z0-9][a-z0-9.+-]*/[a-z0-9][a-z0-9.+-]*$")
        private val BLOCKED_DOWNLOAD_MIMES = setOf(
            "text/html",
            "application/xhtml+xml",
            "image/svg+xml",
            "text/xml",
            "application/xml",
            "text/javascript",
            "application/javascript",
            "application/ecmascript",
            "text/ecmascript",
            "application/x-msdownload",
            "application/x-msdos-program",
            "application/x-executable",
            "application/x-sh",
            "application/java-archive",
            "application/vnd.android.package-archive",
        )
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        /**
         * Shared JS function that returns innerText ONLY from an explicit, visible Usage
         * panel/dialog/section (never document.body or root shell). Returns null if absent.
         */
        private val JS_FIND_USAGE_PANEL_FN = """
            function findUsagePanelText() {
              function isVisible(el) {
                if (!el) return false;
                var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
                if (style && (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0')) return false;
                return el.offsetParent !== null || (el.getClientRects && el.getClientRects().length > 0);
              }
              function hasUsageMarker(el) {
                var attrText = [
                  el.getAttribute('aria-label') || '',
                  el.getAttribute('data-testid') || '',
                  el.getAttribute('id') || '',
                  typeof el.className === 'string' ? el.className : ''
                ].join(' ').toLowerCase();
                if (/\b(usage|penggunaan)\b/.test(attrText)) return true;
                var headings = el.querySelectorAll('h1, h2, h3, h4, [role="heading"], legend, header');
                for (var h = 0; h < headings.length; h++) {
                  var ht = (headings[h].innerText || headings[h].textContent || '').trim().toLowerCase();
                  if (ht.length <= 48 && /\b(usage|penggunaan|plan usage|token usage|pemakaian)\b/.test(ht)) {
                    return true;
                  }
                }
                return false;
              }
              var selectors = [
                '[role="dialog"]',
                '[aria-modal="true"]',
                'dialog',
                '[role="tabpanel"]',
                '[data-testid*="usage" i]',
                '[id*="usage" i]',
                'main section',
                'section'
              ];
              var bestText = null;
              var bestLen = Infinity;
              for (var s = 0; s < selectors.length; s++) {
                var nodes = document.querySelectorAll(selectors[s]);
                for (var i = 0; i < nodes.length; i++) {
                  var el = nodes[i];
                  if (!el || el === document.body || el === document.documentElement) continue;
                  var tag = (el.tagName || '').toLowerCase();
                  if (tag === 'body' || tag === 'html') continue;
                  if (!isVisible(el)) continue;
                  if (!hasUsageMarker(el)) continue;
                  var txt = (el.innerText || '').trim();
                  if (txt.length < 10 || txt.length > 4000) continue;
                  if (txt.length < bestLen) {
                    bestLen = txt.length;
                    bestText = txt;
                  }
                }
              }
              return bestText;
            }
        """.trimIndent()
    }
}
