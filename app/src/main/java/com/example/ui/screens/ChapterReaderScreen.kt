package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.remote.ChapterStatus
import com.example.data.sync.ReaderHtmlStyler
import com.example.ui.components.OfflineReadyChip
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.ChapterWithProgress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterReaderScreen(
    chapterItem: ChapterWithProgress,
    previousChapter: ChapterWithProgress?,
    nextChapter: ChapterWithProgress?,
    themeMode: ThemeMode,
    fontScalePercent: Int,
    onBack: () -> Unit,
    onToggleMastered: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onAdjustFontScale: (Int) -> Unit,
    onNavigateChapter: (ChapterWithProgress) -> Unit,
    onMarkOpened: () -> Unit,
    onPosition: (Int) -> Unit = {},
    onStudySeconds: (Long) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(chapterItem.chapter.chapterId) {
        onMarkOpened()
    }

    val systemDark = isSystemInDarkTheme()
    val isDarkEffective = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.HIGH_CONTRAST_DARK -> true
        else -> false
    }

    val context = LocalContext.current
    val bundledHtml by produceState(initialValue = "", chapterItem.chapter.chapterId, chapterItem.chapter.assetPath, chapterItem.chapter.htmlContent) {
        value = withContext(Dispatchers.IO) {
            if (chapterItem.chapter.assetPath.isBlank()) chapterItem.chapter.htmlContent
            else runCatching { context.assets.open(chapterItem.chapter.assetPath).bufferedReader().use { it.readText() } }
                .getOrElse { "<p>Bundled chapter could not be opened. Please install the verified Academy build.</p>" }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val recordTime by rememberUpdatedState(onStudySeconds)
    LaunchedEffect(chapterItem.chapter.chapterId, bundledHtml.isNotBlank(), lifecycle) {
        if (bundledHtml.isNotBlank() && chapterItem.chapter.assetPath.isNotBlank()) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { delay(15000L); recordTime(15L) }
        }
    }
    val styledHtml = remember(
        chapterItem.chapter.chapterId,
        bundledHtml,
        isDarkEffective,
        fontScalePercent
    ) {
        ReaderHtmlStyler.wrapWithTheme(
            rawHtml = bundledHtml.ifBlank { "<p>Opening offline chapter…</p>" },
            isDark = isDarkEffective,
            fontScalePercent = fontScalePercent
        )
    }

    val isMastered = chapterItem.status == ChapterStatus.MASTERED

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("reader_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = chapterItem.chapter.chapterId.replace('_', '.'),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            OfflineReadyChip()
                        }
                        Text(
                            text = chapterItem.chapter.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onCycleThemeMode,
                        modifier = Modifier.testTag("reader_theme_toggle")
                    ) {
                        Icon(
                            imageVector = if (isDarkEffective) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = "Toggle reader theme"
                        )
                    }
                    IconButton(
                        onClick = onToggleBookmark,
                        modifier = Modifier.testTag("reader_bookmark_toggle")
                    ) {
                        Icon(
                            imageVector = if (chapterItem.bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = if (chapterItem.bookmarked) "Remove bookmark" else "Bookmark chapter",
                            tint = if (chapterItem.bookmarked) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Font size controls
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                onClick = { onAdjustFontScale(-10) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(width = 48.dp, height = 40.dp)
                                    .testTag("reader_font_decrease")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("A-", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            Text(
                                text = "${fontScalePercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Surface(
                                onClick = { onAdjustFontScale(10) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(width = 48.dp, height = 40.dp)
                                    .testTag("reader_font_increase")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("A+", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        // Primary Mark Mastered button
                        Button(
                            enabled = chapterItem.chapter.assetPath.isNotBlank(),
                            onClick = onToggleMastered,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isMastered) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = if (isMastered) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                }
                            ),
                            modifier = Modifier.testTag("reader_mark_mastered_button")
                        ) {
                            Icon(
                                imageVector = if (isMastered) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isMastered) "Mastered" else "Mark Mastered",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    // Prev / Next Chapter navigation strip
                    if (previousChapter != null || nextChapter != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (previousChapter != null) {
                                Surface(
                                    onClick = { onNavigateChapter(previousChapter) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.testTag("reader_prev_chapter")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Previous chapter",
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Prev: ${previousChapter.chapter.subunitCode}",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            if (nextChapter != null) {
                                Surface(
                                    onClick = { onNavigateChapter(nextChapter) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.testTag("reader_next_chapter")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (nextChapter.isLocked) {
                                                "Next (Pro): ${nextChapter.chapter.subunitCode}"
                                            } else {
                                                "Next: ${nextChapter.chapter.subunitCode}"
                                            },
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Next chapter",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            OfflineHtmlWebView(
                styledHtml = styledHtml,
                isDark = isDarkEffective,
                initialPercent = chapterItem.scrollPercent,
                contentReady = bundledHtml.isNotBlank() && chapterItem.chapter.assetPath.isNotBlank(),
                onPosition = onPosition,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reader_webview")
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OfflineHtmlWebView(
    styledHtml: String,
    isDark: Boolean,
    initialPercent: Int,
    contentReady: Boolean,
    onPosition: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val positionCallback by rememberUpdatedState(onPosition)
    val savedPercent by rememberUpdatedState(initialPercent)
    val ready by rememberUpdatedState(contentReady)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(if (isDark) Color.parseColor("#101311") else Color.parseColor("#FAF6EE"))
                settings.javaScriptEnabled = false
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                var restored = false
                var last = -1
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) { restored = false }
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.postDelayed({
                            if (ready) {
                                val range = (view.contentHeight * view.scale - view.height).toInt().coerceAtLeast(0)
                                view.scrollTo(0, range * savedPercent / 100)
                                last = savedPercent
                                restored = true
                            }
                        }, 250L)
                    }
                }
                setOnScrollChangeListener { _, _, y, _, _ ->
                    val range = (contentHeight * scale - height).toInt()
                    if (restored && ready && range > 0) {
                        val percent = (y.toLong() * 100 / range).toInt().coerceIn(0,100)
                        if (percent != last) { last = percent; positionCallback(percent) }
                    }
                }
            }
        },
        update = { webView ->
            webView.setBackgroundColor(if (isDark) Color.parseColor("#101311") else Color.parseColor("#FAF6EE"))
            if (webView.tag != styledHtml) {
                webView.tag = styledHtml
                webView.loadDataWithBaseURL(
                    "https://local.lifescienceacademy/",
                    styledHtml,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }
    )
}
