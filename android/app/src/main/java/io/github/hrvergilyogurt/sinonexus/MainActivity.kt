package io.github.hrvergilyogurt.sinonexus

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import io.github.hrvergilyogurt.sinonexus.data.PortalSyncManager
import io.github.hrvergilyogurt.sinonexus.data.PortalSyncState
import io.github.hrvergilyogurt.sinonexus.data.SyncResult
import io.github.hrvergilyogurt.sinonexus.ui.PortalBottomChrome
import io.github.hrvergilyogurt.sinonexus.ui.PortalTopOverlayBar
import io.github.hrvergilyogurt.sinonexus.ui.PortalWebController
import io.github.hrvergilyogurt.sinonexus.ui.createConfiguredPortalWebView
import io.github.hrvergilyogurt.sinonexus.ui.openExternalUrl
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoNexusTheme
import kotlinx.coroutines.launch

/**
 * Hosts the portal WebView directly inside a native Android LinearLayout (bypassing
 * Compose AndroidView) so touch events, scrolling, and clicks go directly to Chromium
 * without any Compose interop interception, while keeping Material 3 Compose chrome
 * for the top update banner, bottom navigation bar, and "More" bottom sheet.
 */
class MainActivity : ComponentActivity() {

    private lateinit var syncManager: PortalSyncManager
    private val webController = PortalWebController()
    private var webView: WebView? = null

    private var activePageId by mutableStateOf("overview")
    private var showMoreSheet by mutableStateOf(false)
    private var loadProgress by mutableIntStateOf(0)
    private var syncState by mutableStateOf(PortalSyncState())
    private var lastBackPressTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#070B14")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0D1526"))
        )

        syncManager = PortalSyncManager(applicationContext)
        syncState = syncManager.readCurrentState()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#070B14"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Apply only status bar top inset on root; bottom nav bar handles its own navigationBars inset.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val topInset = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            view.setPadding(0, topInset, 0, 0)
            insets
        }

        val topBarView = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setContent {
                SinoNexusTheme {
                    PortalTopOverlayBar(
                        loadProgress = loadProgress,
                        hasPendingReload = syncState.hasPendingReload,
                        onReload = { applyUpdateAndReload() },
                        onDismiss = { syncState = syncState.copy(hasPendingReload = false) }
                    )
                }
            }
        }

        val portalWebView = createConfiguredPortalWebView(
            context = this,
            syncManager = syncManager,
            controller = webController,
            onPageChanged = { pageId -> activePageId = pageId },
            onVersionDetected = { ver ->
                syncManager.saveDetectedVersionLabel(ver)
                syncState = syncState.copy(versionLabel = ver)
            },
            onProgressChanged = { p -> loadProgress = p }
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        webView = portalWebView

        val bottomChromeView = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setContent {
                SinoNexusTheme {
                    PortalBottomChrome(
                        activePageId = activePageId,
                        syncState = syncState,
                        showMoreSheet = showMoreSheet,
                        onSelectTab = { pageId ->
                            if (activePageId == pageId) {
                                webController.scrollToTop()
                            } else {
                                activePageId = pageId
                                webController.switchPage(pageId)
                            }
                        },
                        onOpenMore = { showMoreSheet = true },
                        onDismissMore = { showMoreSheet = false },
                        onSelectModule = { module ->
                            showMoreSheet = false
                            activePageId = module.id
                            webController.switchPage(module.id)
                        },
                        onCheckUpdate = { triggerSync(silent = false) },
                        onApplyUpdate = {
                            showMoreSheet = false
                            applyUpdateAndReload()
                        },
                        onRevertBundled = {
                            syncManager.clearCachedUpdate()
                            syncState = syncManager.readCurrentState(statusMessage = "已回退至内置离线快照")
                            showMoreSheet = false
                            webController.reloadPortal()
                            Toast.makeText(this@MainActivity, "已回退至内置离线快照", Toast.LENGTH_SHORT).show()
                        },
                        onOpenInBrowser = {
                            showMoreSheet = false
                            openExternalUrl(this@MainActivity, Uri.parse(BuildConfig.PORTAL_WEB_URL))
                        }
                    )
                }
            }
        }

        root.addView(topBarView)
        root.addView(portalWebView)
        root.addView(bottomChromeView)
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (showMoreSheet) {
                    showMoreSheet = false
                    return
                }
                webController.handleBackPress { handled ->
                    if (!handled) {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressTime < 2000L) {
                            finish()
                        } else {
                            lastBackPressTime = now
                            Toast.makeText(
                                this@MainActivity,
                                "再按一次返回退出 SinoNexus",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        })

        // Silent background check on cold start — auto-reloads immediately when newer content arrives.
        triggerSync(silent = true, autoApply = true)
    }

    override fun onResume() {
        super.onResume()
        webController.onResume()
        val elapsedMs = System.currentTimeMillis() - syncManager.lastSyncTimestampMs()
        if (elapsedMs > RESUME_SYNC_INTERVAL_MS) {
            triggerSync(silent = true, autoApply = false)
        }
    }

    override fun onPause() {
        webController.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        webController.webView = null
        super.onDestroy()
    }

    private fun applyUpdateAndReload() {
        syncState = syncState.copy(hasPendingReload = false, statusMessage = null)
        webController.reloadPortal()
    }

    private fun triggerSync(silent: Boolean, autoApply: Boolean = false) {
        if (syncState.isChecking) return
        lifecycleScope.launch {
            syncState = syncState.copy(
                isChecking = true,
                statusMessage = if (silent) syncState.statusMessage else "正在检查 GitHub Pages 最新版本…"
            )
            when (val result = syncManager.checkAndUpdate(forceFullCheck = !silent)) {
                is SyncResult.Updated -> {
                    if (autoApply || !silent) {
                        syncState = syncManager.readCurrentState(
                            isChecking = false,
                            hasPendingReload = false,
                            statusMessage = "已更新至最新版本（${result.sizeKb} KB）"
                        )
                        webController.reloadPortal()
                        Toast.makeText(
                            this@MainActivity,
                            "已自动更新至网站最新版本",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        syncState = syncManager.readCurrentState(
                            isChecking = false,
                            hasPendingReload = true,
                            statusMessage = "已下载新版数据（${result.sizeKb} KB），点击刷新即可生效"
                        )
                    }
                }
                is SyncResult.UpToDate -> {
                    syncState = syncManager.readCurrentState(
                        isChecking = false,
                        hasPendingReload = syncState.hasPendingReload,
                        statusMessage = if (silent) null else "当前已是最新版本"
                    )
                    if (!silent) {
                        Toast.makeText(this@MainActivity, "当前已是最新版本", Toast.LENGTH_SHORT).show()
                    }
                }
                is SyncResult.Failed -> {
                    syncState = syncManager.readCurrentState(
                        isChecking = false,
                        hasPendingReload = syncState.hasPendingReload,
                        statusMessage = if (silent) null else result.reason
                    )
                    if (!silent) {
                        Toast.makeText(this@MainActivity, result.reason, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    companion object {
        private const val RESUME_SYNC_INTERVAL_MS = 5 * 60 * 1000L // 5 minutes
    }
}
