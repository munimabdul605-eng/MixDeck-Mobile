package id.mixdeck.app.ui.screens

import android.annotation.SuppressLint
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import id.mixdeck.app.audio.ExternalMusicApp
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.WebBookmark
import id.mixdeck.app.ui.components.TactileToggleButton
import id.mixdeck.app.ui.theme.MixDeckColors

class WebViewHolder {
    var webView: WebView? = null
    var lastRequestedUrl: String? = null
    var lastRequestedSeq: Long = -1L
    var lastDesktopMode: Boolean? = null
    var currentPageUrl: String? = null
    var onPageUrlChanged: ((String) -> Unit)? = null

    fun goBack() {
        val wv = webView ?: return
        if (wv.canGoBack()) wv.goBack()
    }

    fun reload() {
        webView?.reload()
    }

    fun destroy() {
        webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
        webView = null
        lastRequestedUrl = null
        lastRequestedSeq = -1L
        currentPageUrl = null
        onPageUrlChanged = null
    }
}

private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

@Composable
fun WebPlayerScreen(
    state: MixerUiState,
    webViewHolder: WebViewHolder,
    enableWebView: Boolean,
    onNavigate: (String) -> Unit,
    onToggleDesktopMode: () -> Unit,
    onAddBookmark: (String, String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onToggleAppCapture: () -> Unit,
    onDismissCaptureError: () -> Unit,
    onOpenExternalMusicApp: (ExternalMusicApp) -> Unit,
    onSendMediaKey: (Int) -> Unit
) {
    val cfg = LocalConfiguration.current
    val isShortLandscape = cfg.screenHeightDp < 500
    val isCompactToolbar = cfg.screenWidthDp < 420
    val clipboard = LocalClipboardManager.current
    var urlInput by remember(state.webUrl, state.webNavSeq) { mutableStateOf(state.webUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .padding(horizontal = 8.dp, vertical = if (isShortLandscape) 4.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 4.dp else 6.dp)
    ) {
        // Browser Toolbar (2 rows on compact portrait so URL input stays wide & readable)
        Surface(
            color = MixDeckColors.ChassisSurface,
            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isCompactToolbar) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { webViewHolder.goBack() },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MixDeckColors.TextPrimary)
                        }

                        IconButton(
                            onClick = { webViewHolder.reload() },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = MixDeckColors.TextPrimary)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MixDeckColors.ConsoleGround)
                                .border(1.dp, MixDeckColors.ControlBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = TextStyle(color = MixDeckColors.TextPrimary, fontSize = 12.sp),
                                cursorBrush = SolidColor(MixDeckColors.AccentAmber),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { onNavigate(urlInput) }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("web_url_input")
                            )
                        }

                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    urlInput = pasted
                                    onNavigate(pasted)
                                }
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL or token", tint = MixDeckColors.AccentAmber)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TactileToggleButton(
                            label = if (state.webDesktopMode) "Desktop" else "Mobile",
                            active = state.webDesktopMode,
                            activeBg = MixDeckColors.SoloCyan,
                            activeFg = MixDeckColors.ConsoleGround,
                            onClick = onToggleDesktopMode,
                            minHeight = 36.dp,
                            modifier = Modifier.weight(1f)
                        )

                        TactileToggleButton(
                            label = if (state.appCaptureRunning) "CAP ON" else "CAP Audio",
                            active = state.appCaptureRunning,
                            activeBg = MixDeckColors.MeterGreen,
                            activeFg = MixDeckColors.ConsoleGround,
                            onClick = onToggleAppCapture,
                            minHeight = 36.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_web_capture")
                        )
                    }
                }
            } else {
                CompositionLocalProvider(
                    LocalMinimumInteractiveComponentSize provides if (isShortLandscape) Dp.Unspecified else 48.dp
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { webViewHolder.goBack() },
                        modifier = Modifier.size(if (isShortLandscape) 36.dp else 44.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MixDeckColors.TextPrimary)
                    }

                    IconButton(
                        onClick = { webViewHolder.reload() },
                        modifier = Modifier.size(if (isShortLandscape) 36.dp else 44.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = MixDeckColors.TextPrimary)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(if (isShortLandscape) 34.dp else 40.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MixDeckColors.ConsoleGround)
                            .border(1.dp, MixDeckColors.ControlBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = MixDeckColors.TextPrimary, fontSize = 12.sp),
                            cursorBrush = SolidColor(MixDeckColors.AccentAmber),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { onNavigate(urlInput) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("web_url_input")
                        )
                    }

                    IconButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text?.trim().orEmpty()
                            if (pasted.isNotEmpty()) {
                                urlInput = pasted
                                onNavigate(pasted)
                            }
                        },
                        modifier = Modifier.size(if (isShortLandscape) 36.dp else 44.dp)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL or token", tint = MixDeckColors.AccentAmber)
                    }

                    IconButton(
                        onClick = onToggleDesktopMode,
                        modifier = Modifier.size(if (isShortLandscape) 36.dp else 44.dp)
                    ) {
                        Icon(
                            imageVector = if (state.webDesktopMode) Icons.Rounded.DesktopWindows else Icons.Rounded.Smartphone,
                            contentDescription = "Toggle Desktop Mode",
                            tint = if (state.webDesktopMode) MixDeckColors.SoloCyan else MixDeckColors.TextSecondary
                        )
                    }

                    TactileToggleButton(
                        label = if (state.appCaptureRunning) "CAP ON" else "CAP",
                        active = state.appCaptureRunning,
                        activeBg = MixDeckColors.MeterGreen,
                        activeFg = MixDeckColors.ConsoleGround,
                        onClick = onToggleAppCapture,
                        minHeight = if (isShortLandscape) 34.dp else 40.dp,
                        modifier = Modifier.testTag("btn_web_capture")
                    )
                }
                }
            }
        }

        // Bookmarks & Player Bridge Strip
        if (isShortLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExternalRemoteCluster(
                    installedAppIds = state.installedMusicAppIds,
                    compact = true,
                    onSendMediaKey = onSendMediaKey,
                    onOpenExternalMusicApp = onOpenExternalMusicApp
                )
                state.bookmarks.forEach { bm ->
                    BookmarkChip(
                        bookmark = bm,
                        selected = state.webUrl == bm.url,
                        canRemove = state.bookmarks.size > 1,
                        onClick = {
                            urlInput = bm.url
                            onNavigate(bm.url)
                        },
                        onRemove = { onRemoveBookmark(bm.url) }
                    )
                }
                Button(
                    onClick = { onAddBookmark("", urlInput) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.StripSurface,
                        contentColor = MixDeckColors.AccentAmber
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .height(32.dp)
                        .testTag("btn_add_bookmark")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                state.bookmarks.forEach { bm ->
                    BookmarkChip(
                        bookmark = bm,
                        selected = state.webUrl == bm.url,
                        canRemove = state.bookmarks.size > 1,
                        onClick = {
                            urlInput = bm.url
                            onNavigate(bm.url)
                        },
                        onRemove = { onRemoveBookmark(bm.url) }
                    )
                }
                Button(
                    onClick = { onAddBookmark("", urlInput) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MixDeckColors.StripSurface,
                        contentColor = MixDeckColors.AccentAmber
                    ),
                    border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .height(32.dp)
                        .testTag("btn_add_bookmark")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExternalRemoteCluster(
                    installedAppIds = state.installedMusicAppIds,
                    compact = false,
                    onSendMediaKey = onSendMediaKey,
                    onOpenExternalMusicApp = onOpenExternalMusicApp
                )
            }
        }

        state.appCaptureError?.let { err ->
            Surface(
                color = MixDeckColors.MuteRed,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(err, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismissCaptureError, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss capture error", tint = Color.White)
                    }
                }
            }
        }

        if (state.appCaptureRunning) {
            Surface(
                color = MixDeckColors.ChassisSurface,
                border = BorderStroke(1.dp, MixDeckColors.MeterGreen),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "App Audio Capture active: routing player audio into Mixer APP channel.",
                    fontSize = 11.sp,
                    color = MixDeckColors.MeterGreen,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        EmbeddedWebPlayer(
            url = state.webUrl,
            navSeq = state.webNavSeq,
            desktopMode = state.webDesktopMode,
            webViewHolder = webViewHolder,
            enableWebView = enableWebView,
            onUrlChanged = { urlInput = it },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("web_player_surface")
        )
    }
}

@Composable
fun ExternalRemoteCluster(
    installedAppIds: Set<String>,
    compact: Boolean,
    onSendMediaKey: (Int) -> Unit,
    onOpenExternalMusicApp: (ExternalMusicApp) -> Unit,
    useTestTags: Boolean = true
) {
    val iconBtnSize = if (compact) 34.dp else 44.dp
    val chipHeight = if (compact) 32.dp else 40.dp

    CompositionLocalProvider(
        LocalMinimumInteractiveComponentSize provides if (compact) Dp.Unspecified else 48.dp
    ) {
    Surface(
        onClick = { onSendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .size(iconBtnSize)
            .let { if (useTestTags) it.testTag("btn_media_prev") else it }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous track",
                tint = MixDeckColors.TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    Surface(
        onClick = { onSendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
        color = MixDeckColors.StripSurface,
        border = BorderStroke(1.dp, MixDeckColors.AccentAmber),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .size(iconBtnSize)
            .let { if (useTestTags) it.testTag("btn_media_play_pause") else it }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play or Pause music",
                tint = MixDeckColors.AccentAmber,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    Surface(
        onClick = { onSendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) },
        color = MixDeckColors.ChassisSurface,
        border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .size(iconBtnSize)
            .let { if (useTestTags) it.testTag("btn_media_next") else it }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next track",
                tint = MixDeckColors.TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    ExternalMusicApp.entries.forEach { app ->
        val installed = app.id in installedAppIds
        Surface(
            onClick = { onOpenExternalMusicApp(app) },
            color = MixDeckColors.ChassisSurface,
            contentColor = MixDeckColors.TextPrimary,
            border = BorderStroke(
                width = 1.dp,
                color = if (installed) MixDeckColors.MeterGreen else MixDeckColors.ControlBorder
            ),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .height(chipHeight)
                .let { if (useTestTags) it.testTag("btn_launch_${app.id}") else it }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (installed) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MixDeckColors.MeterGreen)
                    )
                }
                Text(
                    text = app.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
    }
}

@Composable
private fun BookmarkChip(
    bookmark: WebBookmark,
    selected: Boolean,
    canRemove: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
        onClick = onClick,
        color = if (selected) MixDeckColors.AccentAmber else MixDeckColors.StripSurface,
        contentColor = if (selected) MixDeckColors.ConsoleGround else MixDeckColors.TextPrimary,
        border = BorderStroke(1.dp, if (selected) MixDeckColors.AccentAmber else MixDeckColors.ControlBorder),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.height(32.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = bookmark.title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            if (canRemove && !selected) {
                IconButton(onClick = onRemove, modifier = Modifier.size(18.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove ${bookmark.title}",
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbeddedWebPlayer(
    url: String,
    navSeq: Long = 0L,
    desktopMode: Boolean,
    webViewHolder: WebViewHolder,
    enableWebView: Boolean,
    onUrlChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!enableWebView) {
        Surface(
            color = MixDeckColors.ChassisSurface,
            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
            shape = RoundedCornerShape(10.dp),
            modifier = modifier
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Built-in Web / Media Player", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$url (${if (desktopMode) "Desktop" else "Mobile"})",
                    fontSize = 12.sp,
                    color = MixDeckColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MixDeckColors.ConsoleGround)
            .border(1.dp, MixDeckColors.ControlBorder, RoundedCornerShape(10.dp))
    ) {
        AndroidView(
            factory = { ctx ->
                val existing = webViewHolder.webView
                val wv = if (existing != null) {
                    (existing.parent as? ViewGroup)?.removeView(existing)
                    existing
                } else {
                    WebView(ctx).apply {
                        val selfWebView = this
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(selfWebView, true)
                        }
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val scheme = request?.url?.scheme?.lowercase() ?: return false
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                if (!loadedUrl.isNullOrBlank()) {
                                    webViewHolder.currentPageUrl = loadedUrl
                                    webViewHolder.onPageUrlChanged?.invoke(loadedUrl)
                                }
                            }
                        }
                        webViewHolder.webView = this
                    }
                }
                wv
            },
            update = { wv ->
                webViewHolder.onPageUrlChanged = onUrlChanged
                if (webViewHolder.lastDesktopMode != desktopMode) {
                    wv.settings.userAgentString = if (desktopMode) DESKTOP_UA else MOBILE_UA
                    wv.settings.useWideViewPort = true
                    webViewHolder.lastDesktopMode = desktopMode
                    if (webViewHolder.lastRequestedUrl != null) {
                        wv.reload()
                    }
                }
                if (webViewHolder.lastRequestedUrl != url || webViewHolder.lastRequestedSeq != navSeq) {
                    webViewHolder.lastRequestedUrl = url
                    webViewHolder.lastRequestedSeq = navSeq
                    wv.loadUrl(url)
                }
            },
            onRelease = { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
