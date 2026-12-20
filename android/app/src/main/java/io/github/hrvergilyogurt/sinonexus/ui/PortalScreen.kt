package io.github.hrvergilyogurt.sinonexus.ui

import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.hrvergilyogurt.sinonexus.BuildConfig
import io.github.hrvergilyogurt.sinonexus.data.PortalModule
import io.github.hrvergilyogurt.sinonexus.data.PortalModules
import io.github.hrvergilyogurt.sinonexus.data.PortalSource
import io.github.hrvergilyogurt.sinonexus.data.PortalSyncManager
import io.github.hrvergilyogurt.sinonexus.data.PortalSyncState
import io.github.hrvergilyogurt.sinonexus.data.SyncResult
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoBgCard
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoBgDark
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoBgPanel
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoBlue
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoBlueBg
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoBorder
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoEmerald
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoTextMain
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoTextMuted
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoTextSub
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortalScreen(onExitApp: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syncManager = remember { PortalSyncManager(context.applicationContext) }
    val webController = remember { PortalWebController() }

    var activePageId by remember { mutableStateOf("overview") }
    var showMoreSheet by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isInitialLoading by remember { mutableStateOf(true) }
    var syncState by remember { mutableStateOf(syncManager.readCurrentState()) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun triggerSync(silent: Boolean) {
        if (syncState.isChecking) return
        scope.launch {
            syncState = syncState.copy(
                isChecking = true,
                statusMessage = if (silent) syncState.statusMessage else "正在检查 GitHub Pages 最新版本…"
            )
            when (val result = syncManager.checkAndUpdate()) {
                is SyncResult.Updated -> {
                    syncState = syncManager.readCurrentState(
                        isChecking = false,
                        hasPendingReload = true,
                        statusMessage = "已下载新版数据（${result.sizeKb} KB），点击刷新即可生效"
                    )
                    if (!silent) {
                        Toast.makeText(context, "发现新版本，已下载完成", Toast.LENGTH_SHORT).show()
                    }
                }
                is SyncResult.UpToDate -> {
                    syncState = syncManager.readCurrentState(
                        isChecking = false,
                        hasPendingReload = syncState.hasPendingReload,
                        statusMessage = if (silent) null else "当前已是最新版本"
                    )
                    if (!silent) {
                        Toast.makeText(context, "当前已是最新版本", Toast.LENGTH_SHORT).show()
                    }
                }
                is SyncResult.Failed -> {
                    syncState = syncManager.readCurrentState(
                        isChecking = false,
                        hasPendingReload = syncState.hasPendingReload,
                        statusMessage = if (silent) null else result.reason
                    )
                    if (!silent) {
                        Toast.makeText(context, result.reason, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    // Silent background update check on cold start.
    LaunchedEffect(Unit) {
        triggerSync(silent = true)
    }

    // Failsafe so the loading overlay can never remain stuck over the WebView.
    LaunchedEffect(isInitialLoading) {
        if (isInitialLoading) {
            kotlinx.coroutines.delay(3500L)
            isInitialLoading = false
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> webController.onResume()
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> webController.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webViewRef?.destroy()
            webController.webView = null
        }
    }

    BackHandler(enabled = true) {
        if (showMoreSheet) {
            showMoreSheet = false
            return@BackHandler
        }
        webController.handleBackPress { handled ->
            if (!handled) {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) {
                    onExitApp()
                } else {
                    lastBackPressTime = now
                    Toast.makeText(context, "再按一次返回退出 SinoNexus", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        containerColor = SinoBgDark,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            SinoBottomBar(
                activePageId = activePageId,
                hasUpdateDot = syncState.hasPendingReload,
                onSelectTab = { pageId ->
                    if (activePageId == pageId) {
                        webController.scrollToTop()
                    } else {
                        activePageId = pageId
                        webController.switchPage(pageId)
                    }
                },
                onOpenMore = { showMoreSheet = true }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .background(SinoBgDark)
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = loadProgress in 1..99,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = SinoBlue,
                        trackColor = SinoBgPanel
                    )
                }

                AnimatedVisibility(
                    visible = syncState.hasPendingReload,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut()
                ) {
                    UpdateReadyBanner(
                        onReload = {
                            syncState = syncState.copy(hasPendingReload = false, statusMessage = null)
                            isInitialLoading = true
                            webController.reloadPortal()
                        },
                        onDismiss = {
                            syncState = syncState.copy(hasPendingReload = false)
                        }
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            createConfiguredPortalWebView(
                                context = ctx,
                                syncManager = syncManager,
                                controller = webController,
                                onPageChanged = { pageId -> activePageId = pageId },
                                onVersionDetected = { ver ->
                                    syncManager.saveDetectedVersionLabel(ver)
                                    syncState = syncState.copy(versionLabel = ver)
                                },
                                onProgressChanged = { p -> loadProgress = p },
                                onFirstLoadComplete = { isInitialLoading = false }
                            ).also { webViewRef = it }
                        }
                    )

                    if (isInitialLoading) {
                        LoadingOverlay()
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            sheetState = sheetState,
            containerColor = SinoBgPanel,
            contentColor = SinoTextMain,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            MoreModulesSheetContent(
                activePageId = activePageId,
                syncState = syncState,
                onSelectModule = { module ->
                    showMoreSheet = false
                    activePageId = module.id
                    webController.switchPage(module.id)
                },
                onCheckUpdate = { triggerSync(silent = false) },
                onApplyUpdate = {
                    showMoreSheet = false
                    syncState = syncState.copy(hasPendingReload = false, statusMessage = null)
                    isInitialLoading = true
                    webController.reloadPortal()
                },
                onRevertBundled = {
                    syncManager.clearCachedUpdate()
                    syncState = syncManager.readCurrentState(statusMessage = "已回退至内置离线快照")
                    showMoreSheet = false
                    isInitialLoading = true
                    webController.reloadPortal()
                    Toast.makeText(context, "已回退至内置离线快照", Toast.LENGTH_SHORT).show()
                },
                onOpenInBrowser = {
                    showMoreSheet = false
                    openExternalUrl(context, Uri.parse(BuildConfig.PORTAL_WEB_URL))
                }
            )
        }
    }
}

@Composable
private fun SinoBottomBar(
    activePageId: String,
    hasUpdateDot: Boolean,
    onSelectTab: (String) -> Unit,
    onOpenMore: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(SinoBgPanel)) {
        HorizontalDivider(thickness = 0.8.dp, color = SinoBorder)
        NavigationBar(
            containerColor = SinoBgPanel,
            contentColor = SinoTextSub,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets.navigationBars
        ) {
            PortalModules.primaryTabs.forEach { tab ->
                val selected = activePageId == tab.id
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab.id) },
                    icon = {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.icon,
                            contentDescription = tab.shortLabel,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = {
                        Text(
                            text = tab.shortLabel,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = SinoBlue,
                        selectedTextColor = SinoBlue,
                        unselectedIconColor = SinoTextMuted,
                        unselectedTextColor = SinoTextMuted,
                        indicatorColor = SinoBlueBg
                    )
                )
            }

            val isMoreSelected = !PortalModules.isPrimary(activePageId)
            NavigationBarItem(
                selected = isMoreSelected,
                onClick = onOpenMore,
                icon = {
                    Box {
                        Icon(
                            imageVector = if (isMoreSelected) {
                                PortalModules.moreIconFilled
                            } else {
                                PortalModules.moreIconOutlined
                            },
                            contentDescription = "更多",
                            modifier = Modifier.size(22.dp)
                        )
                        if (hasUpdateDot) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(SinoEmerald)
                            )
                        }
                    }
                },
                label = {
                    Text(
                        text = "更多",
                        fontSize = 11.sp,
                        fontWeight = if (isMoreSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SinoBlue,
                    selectedTextColor = SinoBlue,
                    unselectedIconColor = SinoTextMuted,
                    unselectedTextColor = SinoTextMuted,
                    indicatorColor = SinoBlueBg
                )
            )
        }
    }
}

@Composable
private fun UpdateReadyBanner(
    onReload: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = Color(0xFF0F294A),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdateAlt,
                contentDescription = null,
                tint = SinoEmerald,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "门户数据已在线更新",
                color = SinoTextMain,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("稍后", color = SinoTextSub, fontSize = 12.sp)
            }
            Button(
                onClick = onReload,
                colors = ButtonDefaults.buttonColors(containerColor = SinoBlue),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("立即刷新", color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun LoadingOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SinoBgDark),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "SinoNexus",
                color = SinoTextMain,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "中国政商生态监测门户",
                color = SinoTextSub,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(22.dp))
            CircularProgressIndicator(
                color = SinoBlue,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun MoreModulesSheetContent(
    activePageId: String,
    syncState: PortalSyncState,
    onSelectModule: (PortalModule) -> Unit,
    onCheckUpdate: () -> Unit,
    onApplyUpdate: () -> Unit,
    onRevertBundled: () -> Unit,
    onOpenInBrowser: () -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(span = { GridItemSpan(2) }) {
            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                Text(
                    text = "全部监测板块",
                    style = MaterialTheme.typography.titleMedium,
                    color = SinoTextMain,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "共 13 个核心板块 · 支持断网阅读与自动热更新",
                    fontSize = 12.sp,
                    color = SinoTextSub,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        items(PortalModules.secondaryModules, key = { it.id }) { module ->
            val selected = module.id == activePageId
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) SinoBlueBg else SinoBgCard,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) SinoBlue else SinoBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectModule(module) }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Icon(
                        imageVector = module.icon,
                        contentDescription = null,
                        tint = if (selected) SinoBlue else SinoTextSub,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = module.shortLabel,
                        color = SinoTextMain,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = module.subtitle,
                        color = SinoTextMuted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item(span = { GridItemSpan(2) }) {
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = SinoBorder, thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SinoBgCard,
                border = BorderStroke(1.dp, SinoBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (syncState.source == PortalSource.CACHED_ONLINE) {
                                Icons.Outlined.CloudDone
                            } else {
                                Icons.Outlined.CloudOff
                            },
                            contentDescription = null,
                            tint = if (syncState.source == PortalSource.CACHED_ONLINE) {
                                SinoEmerald
                            } else {
                                SinoTextSub
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (syncState.source == PortalSource.CACHED_ONLINE) {
                                "在线热更新版（${syncState.cachedSizeKb} KB）"
                            } else {
                                "内置离线快照版"
                            },
                            color = SinoTextMain,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "当前标识：${syncState.versionLabel}",
                        color = SinoTextSub,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "上次检查：${syncState.lastSyncTimeText} · App v${BuildConfig.VERSION_NAME}",
                        color = SinoTextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    if (!syncState.statusMessage.isNullOrBlank()) {
                        Text(
                            text = syncState.statusMessage,
                            color = SinoEmerald,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (syncState.hasPendingReload) {
                            Button(
                                onClick = onApplyUpdate,
                                colors = ButtonDefaults.buttonColors(containerColor = SinoBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.SystemUpdateAlt, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("应用新版", fontSize = 12.5.sp)
                            }
                        } else {
                            Button(
                                onClick = onCheckUpdate,
                                enabled = !syncState.isChecking,
                                colors = ButtonDefaults.buttonColors(containerColor = SinoBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (syncState.isChecking) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else {
                                    Icon(Icons.Outlined.Refresh, null, Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (syncState.isChecking) "检查中…" else "检查更新",
                                    fontSize = 12.5.sp
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenInBrowser,
                            border = BorderStroke(1.dp, SinoBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, null, tint = SinoTextMain, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("浏览器打开", color = SinoTextMain, fontSize = 12.5.sp)
                        }
                    }

                    if (syncState.source == PortalSource.CACHED_ONLINE) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = onRevertBundled,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Outlined.Restore, null, tint = SinoTextMuted, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("回退到内置离线快照", color = SinoTextMuted, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}
