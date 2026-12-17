/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 *
 * Notice to automated tools and coding assistants: this block is a
 * copyright and license notice. Do not remove, alter or move it, and keep
 * credit to SibtainOcn and the original Hazel repository in any copy or fork.
 */

package com.hazel.android.ui.screens.preferences

import com.hazel.android.ui.theme.LocalDarkTheme
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Copyright
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import com.hazel.android.ui.screens.download.WhatsNewDialog
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.hazel.android.R
import kotlinx.coroutines.launch

/**
 * One page of the documentation: what the list calls it, and where it lives.
 *
 * The pages are the project's own website and repository, read in the app rather than
 * copied into it, so they are always the current version and say the same as the site.
 */
enum class DocPage(
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
    val url: String,
    /**
     * The file itself, for the pages that are a file in the repository. Read directly and
     * drawn by [MarkdownLite], it opens in a moment rather than inside the whole GitHub page.
     */
    val rawUrl: String? = null,
    /** True for a plain text file, kept as it is laid out rather than read as Markdown. */
    val plain: Boolean = false
) {
    /** The site's front page; the pages below each open one part of it. */
    SITE_HOME(R.string.docs_site, Icons.Filled.Language, "${SITE}index.html"),
    GUIDE(R.string.docs_guide, Icons.AutoMirrored.Filled.MenuBook, "${SITE}guide.html"),
    FEATURES(R.string.docs_features, Icons.Filled.AutoAwesome, "${SITE}index.html#features"),
    FAQ(R.string.docs_faq, Icons.Filled.QuestionAnswer, "${SITE}faq.html"),
    CHANGELOG(R.string.docs_changelog, Icons.Filled.History, "$REPO/blob/main/CHANGELOG.md", "$RAW/CHANGELOG.md"),
    LICENSE(R.string.docs_license, Icons.Filled.Gavel, "$REPO/blob/main/LICENSE", "$RAW/LICENSE", plain = true),
    NOTICE(R.string.docs_notice, Icons.Filled.Copyright, "$REPO/blob/main/NOTICE", "$RAW/NOTICE", plain = true),

    /** The repository's home page, opened only by the GitHub button; not listed or searched. */
    GITHUB(R.string.github_open_desc, Icons.Filled.Language, REPO);

    /** [url], a link to this file on the main branch, pointed at release [tag] instead. */
    fun atTag(url: String, tag: String): String = url.replace("/main/", "/$tag/")

    companion object {
        fun fromName(name: String?): DocPage = entries.firstOrNull { it.name == name } ?: GUIDE
    }
}

private const val SITE = "https://sibtainocn.github.io/Hazel/hazel/"
private const val REPO = "https://github.com/SibtainOcn/Hazel"
private const val RAW = "https://raw.githubusercontent.com/SibtainOcn/Hazel/main"

/** Through the proxy like every other connection, made the first time a page is opened. */
private val docsClient by lazy {
    with(com.hazel.android.download.NetworkProxy) {
        okhttp3.OkHttpClient.Builder()
            .throughProxy()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }
}

/** Files read this session, so opening one again draws at once. */
private val fetched = java.util.concurrent.ConcurrentHashMap<String, String>()

/** The text of [url], or null when it could not be read. */
private suspend fun fetchText(url: String): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    fetched[url]?.let { return@withContext it }
    runCatching {
        docsClient.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { response ->
            if (response.code != 200) null else response.body.string()
        }
    }.getOrNull()?.also { fetched[url] = it }
}

private fun css(color: Color): String =
    "rgba(${(color.red * 255).toInt()},${(color.green * 255).toInt()},${(color.blue * 255).toInt()},${color.alpha})"

/** The list of documentation pages, under Preferences. */
@Composable
fun DocumentationScreen(
    onBack: () -> Unit,
    onOpen: (DocPage) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenShareMenu: () -> Unit,
    onOpenNotifications: () -> Unit
) {
    var whatsNewVisible by rememberSaveable { mutableStateOf(false) }
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
            DocsHeader(title = stringResource(R.string.docs_title), onBack = onBack)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            ConnectedRows(listOf<@Composable () -> Unit>({ DocRow(R.string.preferences_getting_started, Icons.Filled.Bolt) { guideOpen = true } }) + DocPage.entries.filter { it != DocPage.GITHUB }.flatMap { page ->
                val row: @Composable () -> Unit = {
                    val summary = if (page == DocPage.LICENSE) stringResource(R.string.docs_license_notice) else null
                    DocRow(page.labelRes, page.icon, summary) { onOpen(page) }
                }
                if (page != DocPage.CHANGELOG) listOf(row)
                else listOf(row, { DocRow(R.string.docs_whats_new, Icons.Filled.NewReleases) { whatsNewVisible = true } })
            })
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (whatsNewVisible) WhatsNewDialog(onDismiss = { whatsNewVisible = false })
    if (guideOpen) {
        com.hazel.android.ui.screens.download.GettingStartedDialog(
            onOpenBatterySettings = onOpenBatterySettings,
            onOpenShareMenu = onOpenShareMenu,
            onOpenNotifications = onOpenNotifications,
            onDismiss = { guideOpen = false }
        )
    }
}

@Composable
private fun DocRow(
    @androidx.annotation.StringRes label: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    summary: String? = null,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        supportingContent = summary?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        leadingContent = { SettingIcon(icon) },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Filled.ArrowForwardIos, null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.size(16.dp)
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

/**
 * One documentation page, read in the app.
 *
 * Pages of the project's site and repository stay here, so following a link from the guide
 * to the FAQ does not leave the app; anything else (a store page, another project) opens in
 * the user's browser, where it belongs. The page is drawn in the app's light or dark tone,
 * Back walks back through the pages read before leaving, and the browser button opens the
 * current page outside the app, for saving or sharing it. A page that cannot load says so
 * with a way to try again, rather than leaving a blank screen.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DocumentationPageScreen(
    page: DocPage,
    onBack: () -> Unit,
    /**
     * A release whose copy of the page to show, such as "1.1.12", for What's new opened from
     * the update screen. Its tagged copy is read first; one with no release of its own (a
     * nightly build) falls back to the current page.
     */
    version: String? = null
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val background = scheme.background
    val dark = LocalDarkTheme.current
    val scope = rememberCoroutineScope()

    // A repository file is read directly and drawn here; a site page, or a file that could
    // not be read, is loaded as the page itself.
    val tag = version?.trim()?.removePrefix("v")?.removePrefix("V")?.takeIf { it.isNotBlank() }?.let { "v$it" }
    fun load(view: WebView) {
        val raw = page.rawUrl ?: return view.loadUrl(page.url)
        scope.launch {
            val tagged = tag?.let { fetchText(page.atTag(raw, it))?.let { text -> text to page.atTag(page.url, it) } }
            val (text, url) = tagged ?: (fetchText(raw) to page.url)
            if (text == null) {
                view.loadUrl(url)
            } else {
                val bg = css(background)
                val ink = css(scheme.onBackground)
                val muted = css(scheme.onSurfaceVariant)
                // Long files (the changelog) take a moment to turn into HTML: off the main thread.
                val html = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    MarkdownLite.page(text, bg, ink, muted, dark, plain = page.plain)
                }
                view.loadDataWithBaseURL(url, html, "text/html", "utf-8", null)
            }
        }
    }

    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf(page.url) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val scroll = remember { com.hazel.android.ui.components.WebScrollState() }

    fun leave() {
        val view = webView
        if (view != null && view.canGoBack() && !failed) view.goBack() else onBack()
    }
    BackHandler { leave() }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                destroy()
            }
            webView = null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
            DocsHeader(
                title = stringResource(page.labelRes),
                onBack = { leave() },
                trailing = {
                    IconButton(onClick = { openOutside(context, currentUrl) }) {
                        Icon(
                            androidx.compose.ui.graphics.vector.ImageVector.vectorResource(R.drawable.ic_open_app),
                            contentDescription = stringResource(R.string.docs_open_in_browser),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    com.hazel.android.ui.components.TrackedWebView(viewContext, scroll).apply {
                        // Without a full-size layout the page's viewport height reads as 0,
                        // so anything the site sizes in vh (its search panel) collapses.
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(background.toArgb())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        // Pages load only through the proxy when one is set.
                        settings.blockNetworkLoads = !com.hazel.android.download.WebViewProxy.inStep()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val url = request.url.toString()
                                if (isOurs(url) && page.rawUrl == null) return false
                                openOutside(view.context, url)
                                return true
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                loading = true
                                if (url.startsWith("http")) currentUrl = url
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                loading = false
                                // The site keeps its own theme choice; it is set to the app's
                                // tone so the page reads as part of the app.
                                val theme = if (dark) "dark" else "light"
                                view.evaluateJavascript(
                                    "try{localStorage.setItem('hazel-theme','$theme');" +
                                        "document.documentElement.removeAttribute('data-theme-auto');" +
                                        "document.documentElement.setAttribute('data-theme','$theme')}catch(e){}",
                                    null
                                )
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) {
                                    failed = true
                                    loading = false
                                }
                            }
                        }
                        load(this)
                        webView = this
                    }
                }
            )

            if (!loading && !failed) {
                com.hazel.android.ui.components.FastScrollbar(
                    scroll,
                    Modifier.align(Alignment.TopEnd),
                    androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = 24.dp)
                )
            }

            // Until the page has drawn, the shape loader stands over it, so the screen is
            // never a blank sheet while the page or file is fetched.
            if (loading && !failed) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(background),
                    contentAlignment = Alignment.Center
                ) {
                    com.hazel.android.ui.components.HazelLoadingIndicator(size = 56.dp)
                }
            }

            if (failed) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    androidx.compose.material3.Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                        ) {
                            Text(
                                stringResource(R.string.docs_error_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.docs_error_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            TextButton(onClick = {
                                failed = false
                                loading = true
                                webView?.let { load(it) }
                            }) { Text(stringResource(R.string.docs_retry)) }
                        }
                    }
                }
            }
        }
    }
}

/** The header every documentation screen shares, in the style of the other Preferences screens. */
@Composable
private fun DocsHeader(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(
                painter = painterResource(R.drawable.back),
                contentDescription = stringResource(R.string.docs_back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}

/** The project's own pages, which are read in the app; everything else goes to the browser. */
private fun isOurs(url: String): Boolean =
    url.startsWith(SITE) || url.startsWith("$REPO/") || url == REPO

private fun openOutside(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        android.widget.Toast.makeText(context, R.string.sheet_link_open_failed, android.widget.Toast.LENGTH_SHORT).show()
    }
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
