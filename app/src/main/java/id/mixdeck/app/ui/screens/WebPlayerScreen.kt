package id.mixdeck.app.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import id.mixdeck.app.model.MixerUiState
import id.mixdeck.app.model.WebBookmark
import id.mixdeck.app.ui.components.TactileToggleButton
import id.mixdeck.app.ui.theme.MixDeckColors

class WebViewHolder {
    var webView: WebView? = null
    var lastLoadedUrl: String? = null
    var lastDesktopMode: Boolean? = null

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
        lastLoadedUrl = null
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
    onDismissCaptureError: () -> Unit
) {
    val cfg = LocalConfiguration.current
    val isShortLandscape = cfg.screenHeightDp < 500
    val clipboard = LocalClipboardManager.current
    var urlInput by remember(state.webUrl) { mutableStateOf(state.webUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MixDeckColors.ConsoleGround)
            .padding(horizontal = 8.dp, vertical = if (isShortLandscape) 4.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 4.dp else 6.dp)
    ) {
        // Browser Toolbar
        Surface(
            color = MixDeckColors.ChassisSurface,
            border = BorderStroke(1.dp, MixDeckColors.ControlBorder),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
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

        // Bookmarks Strip (YouTube, YT Music, Saweria, Sociabuzz + Custom)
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
private fun BookmarkChip(
    bookmark: WebBookmark,
    selected: Boolean,
    canRemove: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbeddedWebPlayer(
    url: String,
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
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                if (!loadedUrl.isNullOrBlank()) {
                                    webViewHolder.lastLoadedUrl = loadedUrl
                                    onUrlChanged(loadedUrl)
                                }
                            }
                        }
                        webViewHolder.webView = this
                    }
                }
                wv
            },
            update = { wv ->
                if (webViewHolder.lastDesktopMode != desktopMode) {
                    wv.settings.userAgentString = if (desktopMode) DESKTOP_UA else MOBILE_UA
                    wv.settings.useWideViewPort = true
                    webViewHolder.lastDesktopMode = desktopMode
                    if (webViewHolder.lastLoadedUrl != null) {
                        wv.reload()
                    }
                }
                if (webViewHolder.lastLoadedUrl != url) {
                    webViewHolder.lastLoadedUrl = url
                    wv.loadUrl(url)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
