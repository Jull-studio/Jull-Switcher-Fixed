package com.example.ui.screens

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountSessionItem
import com.example.data.UrlValidator
import com.example.data.WebAppEntity
import com.example.muse.MuseUsageParser
import com.example.ui.MainUiState
import com.example.ui.MuseGuideState
import com.example.ui.components.MultiProfileWarningCard
import com.example.ui.components.NeuPressable
import com.example.ui.components.neuRaisedSurface
import com.example.ui.components.neuSunkenSurface
import com.example.ui.components.neuTextFieldColors
import com.example.ui.components.parseAccountColor
import com.example.ui.theme.MonoCaptionStyle
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuAccentContainer
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuHighlight
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuOutline
import com.example.ui.theme.NeuShadow
import com.example.ui.theme.NeuSurface
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.NeuSurfaceSunken
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import com.example.webview.FindInPageState
import com.example.webview.WebViewPageState

@Composable
fun SessionsScreen(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    isSessionFullscreen: Boolean,
    onSetSessionFullscreen: (Boolean) -> Unit,
    onSelectAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    onOpenManageApps: () -> Unit,
    onAcquireWebView: (AccountSessionItem) -> WebView?,
    onBack: (AccountSessionItem) -> Boolean,
    onForward: (AccountSessionItem) -> Unit,
    onReload: (AccountSessionItem) -> Unit,
    onHome: (AccountSessionItem) -> Unit,
    onLogoutRequest: (AccountSessionItem) -> Unit,
    onOpenLoginLink: (AccountSessionItem, String) -> Int?,
    onToggleDualMode: () -> Unit,
    onSelectSecondaryAccount: (Long) -> Unit,
    onUpdateDualSplitRatio: (Float) -> Unit,
    onHibernateAccount: (AccountSessionItem) -> Unit,
    onWakeAccount: (AccountSessionItem) -> Unit,
    onDismissShareBanner: () -> Unit,
    onCheckMuseUsage: (AccountSessionItem) -> Unit,
    onReadMuseUsage: (AccountSessionItem) -> Unit,
    onDismissMuseGuide: () -> Unit,
    onGetPopupWebView: (Long) -> WebView?,
    onPopupBack: () -> Boolean,
    onClosePopup: () -> Unit,
    onToggleDesktopMode: (AccountSessionItem) -> Unit,
    onCopyCleanUrl: (String) -> Unit,
    onShareCleanUrl: (String) -> Unit,
    onFindInPage: (Long, String) -> Unit,
    onFindNext: (Long, Boolean) -> Unit,
    onClearFind: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeSession = uiState.activeSession
    val activePageState = activeSession?.let { uiState.poolSnapshot.pageStates[it.account.id] }
    val popupState = uiState.poolSnapshot.popupState
    val findState = uiState.poolSnapshot.findState
    var showLoginLinkBar by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var showAccountFilterStrip by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var accountSearchQuery by remember { mutableStateOf("") }
    var selectedFilterAppId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(activeSession?.account?.id) {
        if (showFindBar || findQuery.isNotEmpty()) {
            showFindBar = false
            findQuery = ""
            onClearFind()
        }
    }

    val canFilterAccounts = uiState.sessionItems.size > 4
    LaunchedEffect(canFilterAccounts) {
        if (!canFilterAccounts) {
            showAccountFilterStrip = false
            accountSearchQuery = ""
            selectedFilterAppId = null
        }
    }

    val filteredSessions = remember(
        uiState.sessionItems,
        canFilterAccounts,
        accountSearchQuery,
        selectedFilterAppId,
    ) {
        if (!canFilterAccounts) {
            uiState.sessionItems
        } else {
            val q = accountSearchQuery.trim().lowercase()
            uiState.sessionItems.filter { item ->
                val matchesApp = selectedFilterAppId == null || item.app.id == selectedFilterAppId
                val matchesQuery = q.isEmpty() ||
                    item.account.displayName.lowercase().contains(q) ||
                    item.account.label.lowercase().contains(q) ||
                    item.app.name.lowercase().contains(q)
                matchesApp && matchesQuery
            }
        }
    }

    val isPrimaryHibernated = activeSession != null &&
        uiState.runtimeState.hibernatedAccountIds.contains(activeSession.account.id)
    val primaryPageState = activeSession?.let {
        activePageState ?: WebViewPageState(currentUrl = it.account.lastUrl ?: it.app.url)
    }
    val rawCurrentUrl = primaryPageState?.currentUrl?.ifBlank { activeSession?.app?.url.orEmpty() }.orEmpty()
    val cleanShareableUrl = if (rawCurrentUrl.isBlank() || UrlValidator.isLikelyLoginUrl(rawCurrentUrl)) {
        null
    } else {
        UrlValidator.stripQueryAndFragment(rawCurrentUrl)
    }
    val activeAccountColor = activeSession?.let { parseAccountColor(it.account.colorHex) } ?: NeuAccent

    // Android Back order: popup -> find bar -> WebView back -> exit fullscreen.
    BackHandler(enabled = popupState != null) {
        if (!onPopupBack()) onClosePopup()
    }
    BackHandler(enabled = popupState == null && showFindBar) {
        showFindBar = false
        findQuery = ""
        onClearFind()
    }
    BackHandler(enabled = popupState == null && !showFindBar && activeSession != null && activePageState?.canGoBack == true) {
        activeSession?.let(onBack)
    }
    BackHandler(enabled = popupState == null && !showFindBar && isSessionFullscreen && activePageState?.canGoBack != true) {
        onSetSessionFullscreen(false)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NeuBase),
        ) {
            if (!isSessionFullscreen) {
                UnifiedSessionTopBar(
                    sessions = filteredSessions,
                    activeSession = activeSession,
                    activePageState = primaryPageState,
                    activeAccountColor = activeAccountColor,
                    activeInMemoryIds = uiState.poolSnapshot.activeAccountIds,
                    hibernatedIds = uiState.runtimeState.hibernatedAccountIds,
                    isMultiProfileSupported = uiState.poolSnapshot.isMultiProfileSupported,
                    isDualMode = uiState.runtimeState.isDualMode,
                    isPrimaryHibernated = isPrimaryHibernated,
                    canShareOrCopyUrl = cleanShareableUrl != null,
                    canFilterAccounts = canFilterAccounts,
                    isAccountFilterOpen = showAccountFilterStrip,
                    onSelectAccount = onSelectAccount,
                    onAddAccount = onAddAccount,
                    onEnterFullscreen = { onSetSessionFullscreen(true) },
                    onToggleDualMode = onToggleDualMode,
                    onBack = { activeSession?.let(onBack) },
                    onForward = { activeSession?.let(onForward) },
                    onReload = { activeSession?.let(onReload) },
                    onToggleLoginLink = { showLoginLinkBar = !showLoginLinkBar },
                    onCheckMuseUsage = { activeSession?.let(onCheckMuseUsage) },
                    onReadMuseUsage = { activeSession?.let(onReadMuseUsage) },
                    onToggleDesktopMode = { activeSession?.let(onToggleDesktopMode) },
                    onOpenFind = {
                        if (activeSession != null) {
                            showFindBar = true
                            if (findQuery.isNotBlank()) {
                                onFindInPage(activeSession.account.id, findQuery)
                            }
                        }
                    },
                    onCopyUrl = {
                        if (cleanShareableUrl != null) onCopyCleanUrl(cleanShareableUrl)
                    },
                    onShareUrl = {
                        if (cleanShareableUrl != null) onShareCleanUrl(cleanShareableUrl)
                    },
                    onToggleAccountFilter = { showAccountFilterStrip = !showAccountFilterStrip },
                    onHome = { activeSession?.let(onHome) },
                    onHibernate = { activeSession?.let(onHibernateAccount) },
                    onLogout = { activeSession?.let(onLogoutRequest) },
                )

                // Thin account color stripe with overlaid loading progress bar (no vertical jump).
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (activeSession != null) 3.dp else 1.dp)
                        .background(if (activeSession != null) activeAccountColor else NeuShadow),
                ) {
                    if (activeSession != null && !isPrimaryHibernated && primaryPageState?.isLoading == true) {
                        LinearProgressIndicator(
                            progress = { (primaryPageState.progress.coerceIn(5, 100)) / 100f },
                            color = NeuTextPrimary,
                            trackColor = activeAccountColor.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Always-visible compact navigation strip: Back, active domain, Reload.
                if (activeSession != null) {
                    val activeHostText = UrlValidator.extractHost(
                        primaryPageState?.currentUrl?.ifBlank { activeSession.app.url } ?: activeSession.app.url,
                    ).ifBlank { activeSession.app.name }
                    val domainDesc = stringResource(R.string.active_domain_desc, activeHostText)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .background(NeuSurfaceSunken)
                            .padding(horizontal = 4.dp)
                            .testTag("compact_domain_nav_bar"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = { onBack(activeSession) },
                            enabled = primaryPageState?.canGoBack == true && !isPrimaryHibernated,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("nav_bar_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = if (primaryPageState?.canGoBack == true && !isPrimaryHibernated) NeuTextPrimary else NeuTextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = domainDesc }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = activeAccountColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = activeHostText,
                                style = MonoCaptionStyle.copy(fontWeight = FontWeight.Medium),
                                color = NeuTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("nav_bar_active_domain"),
                            )
                        }
                        IconButton(
                            onClick = { onReload(activeSession) },
                            enabled = !isPrimaryHibernated,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("nav_bar_reload_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_reload),
                                tint = if (!isPrimaryHibernated) NeuTextPrimary else NeuTextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = canFilterAccounts && showAccountFilterStrip,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    AccountSearchAndFilterStrip(
                        searchQuery = accountSearchQuery,
                        onSearchQueryChange = { accountSearchQuery = it },
                        apps = uiState.apps,
                        selectedAppId = selectedFilterAppId,
                        onSelectAppFilter = { selectedFilterAppId = it },
                    )
                }
            }

            when {
                !uiState.isReady -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(NeuBase),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(color = NeuAccent)
                            Text(
                                text = stringResource(R.string.loading_state_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeuTextSecondary,
                            )
                        }
                    }
                }

                !uiState.poolSnapshot.isMultiProfileSupported -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = bottomDockPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        MultiProfileWarningCard(modifier = Modifier.widthIn(max = 560.dp))
                    }
                }

                activeSession == null || primaryPageState == null -> {
                    EmptySessionsView(
                        bottomDockPadding = bottomDockPadding,
                        onAddAccount = onAddAccount,
                        onOpenManageApps = onOpenManageApps,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }

                else -> {
                    if (!isSessionFullscreen) {
                        AnimatedVisibility(
                            visible = showFindBar && !isPrimaryHibernated,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            FindInPageBar(
                                query = findQuery,
                                findState = findState?.takeIf { it.accountId == activeSession.account.id },
                                onQueryChange = { q ->
                                    findQuery = q
                                    onFindInPage(activeSession.account.id, q)
                                },
                                onPrev = { onFindNext(activeSession.account.id, false) },
                                onNext = { onFindNext(activeSession.account.id, true) },
                                onClose = {
                                    showFindBar = false
                                    findQuery = ""
                                    onClearFind()
                                },
                            )
                        }

                        AnimatedVisibility(
                            visible = showLoginLinkBar,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            LoginLinkPasteBar(
                                accountColor = activeAccountColor,
                                onOpen = { raw ->
                                    val errorRes = onOpenLoginLink(activeSession, raw)
                                    if (errorRes == null) showLoginLinkBar = false
                                    errorRes
                                },
                                onClose = { showLoginLinkBar = false },
                                onNotify = onNotify,
                            )
                        }

                        val shareBanner = uiState.runtimeState.activeShareBanner
                        if (shareBanner != null && shareBanner.accountId == activeSession.account.id) {
                            SharedContentBanner(
                                banner = shareBanner,
                                onOpenUrl = { url ->
                                    onOpenLoginLink(activeSession, url)
                                    onDismissShareBanner()
                                },
                                onDismiss = onDismissShareBanner,
                                onNotify = onNotify,
                            )
                        }

                        val activeGuide = uiState.runtimeState.museGuideState
                            ?.takeIf { it.accountId == activeSession.account.id }
                        if (activeGuide != null && !isPrimaryHibernated) {
                            MuseGuideOverlayCard(
                                guideState = activeGuide,
                                onReadNow = { onReadMuseUsage(activeSession) },
                                onDismiss = onDismissMuseGuide,
                            )
                        }
                    }

                    if (uiState.runtimeState.isDualMode) {
                        val secondarySession = uiState.secondarySession
                        val density = LocalDensity.current
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(bottom = bottomDockPadding),
                        ) {
                            val totalHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                            val ratio = uiState.runtimeState.dualSplitRatio.coerceIn(0.25f, 0.75f)
                            val secondaryOptions = uiState.sessionItems.filter { it.account.id != activeSession.account.id }

                            Column(modifier = Modifier.fillMaxSize()) {
                                AccountWebViewPane(
                                    session = activeSession,
                                    pageState = primaryPageState,
                                    isHibernated = isPrimaryHibernated,
                                    showCompactHeader = !isSessionFullscreen,
                                    onAcquireWebView = onAcquireWebView,
                                    onWake = onWakeAccount,
                                    onReload = onReload,
                                    showTopIndicators = !isSessionFullscreen,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(ratio),
                                )

                                DualModeDragDivider(
                                    secondarySession = secondarySession,
                                    availableSecondaryOptions = secondaryOptions,
                                    onSelectSecondary = onSelectSecondaryAccount,
                                    onDragDeltaPx = { delta ->
                                        onUpdateDualSplitRatio(ratio + (delta / totalHeightPx))
                                    },
                                )

                                if (secondarySession == null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f - ratio)
                                            .background(NeuBase)
                                            .padding(20.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .widthIn(max = 360.dp)
                                                .neuRaisedSurface(cornerRadius = 18.dp)
                                                .padding(18.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.dual_mode_need_second_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = NeuTextPrimary,
                                            )
                                            Text(
                                                text = stringResource(R.string.dual_mode_need_second_body),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = NeuTextSecondary,
                                                textAlign = TextAlign.Center,
                                            )
                                            Button(
                                                onClick = onAddAccount,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = NeuAccent,
                                                    contentColor = NeuOnAccent,
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text(stringResource(R.string.sessions_add_account))
                                            }
                                        }
                                    }
                                } else {
                                    val secPageState = uiState.poolSnapshot.pageStates[secondarySession.account.id]
                                        ?: WebViewPageState(
                                            currentUrl = secondarySession.account.lastUrl ?: secondarySession.app.url,
                                        )
                                    AccountWebViewPane(
                                        session = secondarySession,
                                        pageState = secPageState,
                                        isHibernated = uiState.runtimeState.hibernatedAccountIds.contains(secondarySession.account.id),
                                        showCompactHeader = !isSessionFullscreen,
                                        onAcquireWebView = onAcquireWebView,
                                        onWake = onWakeAccount,
                                        onReload = onReload,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f - ratio),
                                    )
                                }
                            }
                        }
                    } else {
                        AccountWebViewPane(
                            session = activeSession,
                            pageState = primaryPageState,
                            isHibernated = isPrimaryHibernated,
                            showCompactHeader = false,
                            onAcquireWebView = onAcquireWebView,
                            onWake = onWakeAccount,
                            onReload = onReload,
                            showTopIndicators = false,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(bottom = bottomDockPadding),
                        )
                    }
                }
            }
        }

        // Small exit-fullscreen button placed at top-right so it never covers bottom chat inputs.
        if (isSessionFullscreen) {
            IconButton(
                onClick = { onSetSessionFullscreen(false) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 6.dp, end = 6.dp)
                    .testTag("session_exit_fullscreen_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(NeuBase.copy(alpha = 0.72f))
                        .border(width = 1.dp, color = NeuHighlight.copy(alpha = 0.65f), shape = CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = stringResource(R.string.fullscreen_exit_desc),
                        tint = NeuTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (popupState != null) {
            val ownerSession = uiState.sessionItems.firstOrNull { it.account.id == popupState.accountId }
            val popupColor = ownerSession?.let { parseAccountColor(it.account.colorHex) } ?: NeuAccent
            PopupLoginOverlay(
                popupState = popupState,
                accountColor = popupColor,
                webView = onGetPopupWebView(popupState.accountId),
                onBack = onPopupBack,
                onClose = onClosePopup,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomDockPadding),
            )
        }
    }
}

@Composable
private fun UnifiedSessionTopBar(
    sessions: List<AccountSessionItem>,
    activeSession: AccountSessionItem?,
    activePageState: WebViewPageState?,
    activeAccountColor: Color,
    activeInMemoryIds: Set<Long>,
    hibernatedIds: Set<Long>,
    isMultiProfileSupported: Boolean,
    isDualMode: Boolean,
    isPrimaryHibernated: Boolean,
    canShareOrCopyUrl: Boolean,
    canFilterAccounts: Boolean,
    isAccountFilterOpen: Boolean,
    onSelectAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onToggleDualMode: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onToggleLoginLink: () -> Unit,
    onCheckMuseUsage: () -> Unit,
    onReadMuseUsage: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenFind: () -> Unit,
    onCopyUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onToggleAccountFilter: () -> Unit,
    onHome: () -> Unit,
    onHibernate: () -> Unit,
    onLogout: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val activeHost = activeSession?.let { session ->
        val url = activePageState?.currentUrl?.ifBlank { session.app.url } ?: session.app.url
        UrlValidator.extractHost(url).ifBlank { session.app.name }
    }.orEmpty()
    val isMuseAccount = activeSession != null && MuseUsageParser.isMuseApp(activeSession.app)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(NeuSurface)
            .padding(start = 6.dp, end = 2.dp)
            .testTag("unified_session_top_bar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val duplicateNames = remember(sessions) {
            sessions.groupingBy { it.account.displayName.trim().lowercase() }
                .eachCount()
                .filterValues { it > 1 }
                .keys
        }
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(sessions, key = { it.account.id }) { item ->
                val isSelected = item.account.id == activeSession?.account?.id
                val isInMemory = activeInMemoryIds.contains(item.account.id)
                val isHibernated = hibernatedIds.contains(item.account.id)
                val color = parseAccountColor(item.account.colorHex)
                val isDuplicate = duplicateNames.contains(item.account.displayName.trim().lowercase())
                val suffix = item.account.label.trim().ifBlank { item.app.name }
                val tabLabel = if (isDuplicate) "${item.account.displayName} · $suffix" else item.account.displayName
                val tabA11y = buildString {
                    append(item.account.displayName)
                    append(", ")
                    append(item.app.name)
                    if (item.account.label.isNotBlank()) {
                        append(", ")
                        append(item.account.label)
                    }
                    if (isHibernated) {
                        append(", ")
                        append("dihibernasi")
                    }
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Tab, onClick = { onSelectAccount(item.account.id) })
                        .semantics {
                            selected = isSelected
                            contentDescription = tabA11y
                        }
                        .testTag("account_tab_${item.account.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .widthIn(max = 180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) NeuSurfaceElevated else NeuBase.copy(alpha = 0.6f))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) color.copy(alpha = 0.85f) else NeuOutline,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isHibernated) {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = stringResource(R.string.status_hibernated),
                                tint = NeuTextMuted,
                                modifier = Modifier.size(12.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isInMemory) color else color.copy(alpha = 0.45f)),
                            )
                        }
                        Text(
                            text = tabLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (isSelected) NeuTextPrimary else NeuTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = onAddAccount,
            modifier = Modifier.testTag("tab_add_account_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.tab_add_account),
                tint = NeuAccent,
                modifier = Modifier.size(21.dp),
            )
        }

        IconButton(
            onClick = onEnterFullscreen,
            enabled = activeSession != null && isMultiProfileSupported,
            modifier = Modifier.testTag("session_fullscreen_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Fullscreen,
                contentDescription = stringResource(R.string.fullscreen_enter_desc),
                tint = if (activeSession != null && isMultiProfileSupported) NeuTextPrimary else NeuTextMuted,
                modifier = Modifier.size(21.dp),
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("toolbar_more_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.session_menu_desc),
                    tint = NeuTextPrimary,
                    modifier = Modifier.size(21.dp),
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = NeuSurfaceElevated,
                modifier = Modifier.widthIn(min = 240.dp),
            ) {
                // Header summary: active domain, usage percent (if Muse), and active tab count.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (activeSession != null) {
                        Text(
                            text = activeHost,
                            style = MonoCaptionStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = activeAccountColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("menu_active_domain"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.sessions_open_limit_info, activeInMemoryIds.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = NeuTextSecondary,
                            modifier = Modifier.testTag("menu_active_tab_count"),
                        )
                        if (isMuseAccount && activeSession != null) {
                            val pct = activeSession.account.usagePercent
                            val usageText = when {
                                pct != null -> stringResource(R.string.muse_used_format, pct)
                                activeSession.account.usageLastCheckedAt > 0L -> stringResource(R.string.muse_unreadable)
                                else -> stringResource(R.string.muse_never_checked)
                            }
                            Text(
                                text = usageText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = usageThresholdColor(pct, activeAccountColor),
                                modifier = Modifier.testTag("menu_usage_percent"),
                            )
                        }
                    }
                }
                HorizontalDivider(color = NeuOutline)

                if (activeSession != null && isMultiProfileSupported) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.dual_mode_toggle), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Splitscreen,
                                contentDescription = null,
                                tint = if (isDualMode) NeuAccent else NeuTextSecondary,
                            )
                        },
                        trailingIcon = if (isDualMode) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = NeuAccent,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleDualMode()
                        },
                        modifier = Modifier.testTag("toggle_dual_mode_button"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_back),
                                color = if (activePageState?.canGoBack == true && !isPrimaryHibernated) NeuTextPrimary else NeuTextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                tint = if (activePageState?.canGoBack == true && !isPrimaryHibernated) NeuTextSecondary else NeuTextMuted,
                            )
                        },
                        enabled = activePageState?.canGoBack == true && !isPrimaryHibernated,
                        onClick = {
                            menuExpanded = false
                            onBack()
                        },
                        modifier = Modifier.testTag("toolbar_back_button"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_forward),
                                color = if (activePageState?.canGoForward == true && !isPrimaryHibernated) NeuTextPrimary else NeuTextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = if (activePageState?.canGoForward == true && !isPrimaryHibernated) NeuTextSecondary else NeuTextMuted,
                            )
                        },
                        enabled = activePageState?.canGoForward == true && !isPrimaryHibernated,
                        onClick = {
                            menuExpanded = false
                            onForward()
                        },
                        modifier = Modifier.testTag("toolbar_forward_button"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_reload), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = NeuTextSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onReload()
                        },
                        modifier = Modifier.testTag("toolbar_reload_button"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.login_link_action), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = NeuTextSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleLoginLink()
                        },
                        modifier = Modifier.testTag("toolbar_login_link_button"),
                    )

                    if (isMuseAccount && !isPrimaryHibernated) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.muse_check_usage), color = NeuTextPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Analytics,
                                    contentDescription = null,
                                    tint = NeuAccent,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onCheckMuseUsage()
                            },
                            modifier = Modifier.testTag("menu_check_usage"),
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.muse_read_now), color = NeuTextPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DocumentScanner,
                                    contentDescription = null,
                                    tint = NeuAccent,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onReadMuseUsage()
                            },
                            modifier = Modifier.testTag("menu_read_usage"),
                        )
                    }

                    HorizontalDivider(color = NeuOutline)

                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_desktop_mode), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DesktopWindows,
                                contentDescription = null,
                                tint = if (activeSession.account.desktopMode) NeuAccent else NeuTextSecondary,
                            )
                        },
                        trailingIcon = if (activeSession.account.desktopMode) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = NeuAccent,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleDesktopMode()
                        },
                        modifier = Modifier.testTag("toolbar_desktop_mode"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.menu_find_in_page),
                                color = if (!isPrimaryHibernated) NeuTextPrimary else NeuTextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = if (!isPrimaryHibernated) NeuTextSecondary else NeuTextMuted,
                            )
                        },
                        enabled = !isPrimaryHibernated,
                        onClick = {
                            menuExpanded = false
                            onOpenFind()
                        },
                        modifier = Modifier.testTag("toolbar_find_in_page"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.menu_copy_url),
                                color = if (canShareOrCopyUrl) NeuTextPrimary else NeuTextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = if (canShareOrCopyUrl) NeuTextSecondary else NeuTextMuted,
                            )
                        },
                        enabled = canShareOrCopyUrl,
                        onClick = {
                            menuExpanded = false
                            onCopyUrl()
                        },
                        modifier = Modifier.testTag("toolbar_copy_url"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.menu_share_url),
                                color = if (canShareOrCopyUrl) NeuTextPrimary else NeuTextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = if (canShareOrCopyUrl) NeuTextSecondary else NeuTextMuted,
                            )
                        },
                        enabled = canShareOrCopyUrl,
                        onClick = {
                            menuExpanded = false
                            onShareUrl()
                        },
                        modifier = Modifier.testTag("toolbar_share_url"),
                    )
                }

                if (canFilterAccounts) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_search_accounts), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = if (isAccountFilterOpen) NeuAccent else NeuTextSecondary,
                            )
                        },
                        trailingIcon = if (isAccountFilterOpen) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = NeuAccent,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleAccountFilter()
                        },
                        modifier = Modifier.testTag("menu_toggle_account_filter"),
                    )
                }

                if (activeSession != null && isMultiProfileSupported) {
                    HorizontalDivider(color = NeuOutline)
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_home), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Home,
                                contentDescription = null,
                                tint = NeuTextSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onHome()
                        },
                        modifier = Modifier.testTag("toolbar_home_button"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_hibernate),
                                color = if (!isPrimaryHibernated) NeuTextPrimary else NeuTextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = null,
                                tint = if (!isPrimaryHibernated) NeuTextSecondary else NeuTextMuted,
                            )
                        },
                        enabled = !isPrimaryHibernated,
                        onClick = {
                            menuExpanded = false
                            onHibernate()
                        },
                        modifier = Modifier.testTag("toolbar_hibernate_button"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_logout), color = NeuDanger) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = NeuDanger,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onLogout()
                        },
                        modifier = Modifier.testTag("toolbar_logout_button"),
                    )
                }
            }
        }
    }
}

@Composable
private fun MuseGuideOverlayCard(
    guideState: MuseGuideState,
    onReadNow: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuSurfaceElevated)
            .border(width = 1.dp, color = NeuOutline)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("muse_guide_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (guideState.isChecking) {
                Text(
                    text = stringResource(R.string.muse_guide_checking),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeuAccent,
                )
            } else if (guideState.needsManualOpen) {
                Text(
                    text = stringResource(R.string.muse_guide_manual_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeuAccent,
                )
                Text(
                    text = stringResource(R.string.muse_guide_manual_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeuTextSecondary,
                )
            }
        }
        if (guideState.needsManualOpen) {
            NeuPressable(
                onClick = onReadNow,
                cornerRadius = 10.dp,
                fillColor = NeuAccent,
                borderColor = NeuAccent,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("muse_guide_read_button"),
            ) {
                Text(
                    text = stringResource(R.string.muse_read_now),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuOnAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("muse_guide_dismiss_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = NeuTextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun AccountSearchAndFilterStrip(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    apps: List<WebAppEntity>,
    selectedAppId: Long?,
    onSelectAppFilter: (Long?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuBase)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_accounts_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = NeuTextMuted,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = NeuTextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                null
            },
            singleLine = true,
            colors = neuTextFieldColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_accounts_input"),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "filter_all") {
                FilterChip(
                    selected = selectedAppId == null,
                    onClick = { onSelectAppFilter(null) },
                    label = {
                        Text(
                            text = stringResource(R.string.filter_all_apps),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeuAccentContainer,
                        selectedLabelColor = NeuAccent,
                        containerColor = NeuSurface,
                        labelColor = NeuTextSecondary,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("filter_app_all"),
                )
            }
            items(apps, key = { it.id }) { appEntity ->
                val isSelected = selectedAppId == appEntity.id
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectAppFilter(if (isSelected) null else appEntity.id) },
                    label = {
                        Text(
                            text = appEntity.name,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeuAccentContainer,
                        selectedLabelColor = NeuAccent,
                        containerColor = NeuSurface,
                        labelColor = NeuTextSecondary,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("filter_app_${appEntity.id}"),
                )
            }
        }
    }
}

@Composable
private fun FindInPageBar(
    query: String,
    findState: FindInPageState?,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuSurfaceElevated)
            .border(width = 1.dp, color = NeuOutline)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("find_in_page_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.find_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
            },
            singleLine = true,
            colors = neuTextFieldColors(),
            shape = RoundedCornerShape(10.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onNext() }),
            modifier = Modifier
                .weight(1f)
                .testTag("find_in_page_input"),
        )
        if (findState != null && findState.query.isNotEmpty()) {
            val displayIdx = if (findState.totalMatches > 0) findState.activeMatchOrdinal + 1 else 0
            Text(
                text = stringResource(R.string.find_count_format, displayIdx, findState.totalMatches),
                style = MonoCaptionStyle,
                color = NeuTextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        IconButton(
            onClick = onPrev,
            enabled = (findState?.totalMatches ?: 0) > 0,
            modifier = Modifier.testTag("find_prev_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(R.string.find_prev_desc),
                tint = if ((findState?.totalMatches ?: 0) > 0) NeuTextPrimary else NeuTextMuted,
            )
        }
        IconButton(
            onClick = onNext,
            enabled = (findState?.totalMatches ?: 0) > 0,
            modifier = Modifier.testTag("find_next_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.find_next_desc),
                tint = if ((findState?.totalMatches ?: 0) > 0) NeuTextPrimary else NeuTextMuted,
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("find_close_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = NeuTextSecondary,
            )
        }
    }
}

@Composable
private fun LoginLinkPasteBar(
    accountColor: Color,
    onOpen: (String) -> Int?,
    onClose: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val clipboardEmptyMessage = stringResource(R.string.login_link_clipboard_empty)
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var linkText by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuSurfaceElevated)
            .border(width = 1.dp, color = accountColor.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("login_link_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = linkText,
                onValueChange = {
                    linkText = it
                    errorRes = null
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.login_link_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                isError = errorRes != null,
                colors = neuTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        val err = onOpen(linkText)
                        if (err != null) errorRes = err else linkText = ""
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("login_link_input"),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("login_link_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = NeuTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (errorRes != null) {
            Text(
                text = stringResource(errorRes!!),
                style = MaterialTheme.typography.bodyMedium,
                color = NeuDanger,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NeuPressable(
                onClick = {
                    val clip = clipboard.getText()?.text?.trim().orEmpty()
                    if (clip.isNotEmpty()) {
                        linkText = clip
                        errorRes = null
                    } else {
                        onNotify(clipboardEmptyMessage)
                    }
                },
                cornerRadius = 12.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("login_link_paste_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentPaste,
                        contentDescription = null,
                        tint = NeuTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.login_link_paste),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeuTextPrimary,
                    )
                }
            }

            Button(
                onClick = {
                    val err = onOpen(linkText)
                    if (err != null) errorRes = err else linkText = ""
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("login_link_open_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.login_link_open))
            }
        }
    }
}

@Composable
private fun EmptySessionsView(
    bottomDockPadding: Dp,
    onAddAccount: () -> Unit,
    onOpenManageApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .padding(bottom = bottomDockPadding),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .neuRaisedSurface(cornerRadius = 24.dp)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .neuSunkenSurface(cornerRadius = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tab,
                    contentDescription = null,
                    tint = NeuAccent,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = stringResource(R.string.sessions_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = NeuTextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.sessions_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = NeuTextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onAddAccount,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeuAccent,
                        contentColor = NeuOnAccent,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("empty_add_account_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.sessions_add_account))
                }
                NeuPressable(
                    onClick = onOpenManageApps,
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("empty_manage_apps_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = NeuTextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.sessions_manage_apps),
                            style = MaterialTheme.typography.labelLarge,
                            color = NeuTextPrimary,
                        )
                    }
                }
            }
        }
    }
}
