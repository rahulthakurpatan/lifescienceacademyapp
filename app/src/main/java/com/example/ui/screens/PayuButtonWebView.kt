package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import com.example.BuildConfig

internal enum class PayuReturn { SUCCESS, FAILURE, CANCEL }
private fun returnStatus(url: String): PayuReturn? {
    val u = runCatching { Uri.parse(url) }.getOrNull() ?: return null
    val origin = Uri.parse(BuildConfig.PAYU_LINKS_ORIGIN)
    if (u.scheme != "https" || u.host != origin.host || u.userInfo != null ||
        u.port !in listOf(-1,443) || u.encodedPath != "/payu/return" || u.fragment != null) return null
    return when (u.getQueryParameters("status").singleOrNull()) {
        "success" -> PayuReturn.SUCCESS
        "failed" -> PayuReturn.FAILURE
        "cancelled" -> PayuReturn.CANCEL
        else -> null
    }
}
@Composable
internal fun PayuButtonWebView(url: String, onResult: (PayuReturn) -> Unit) {
    val context = LocalContext.current
    val result by rememberUpdatedState(onResult)
    var ended by remember { mutableStateOf(false) }
    var askClose by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun finish(outcome: PayuReturn) { if (!ended) { ended = true; result(outcome) } }
    val container = remember(url) {
        FrameLayout(context).apply {
            val stack = mutableListOf<WebView>()
            fun isPayu(uri: Uri): Boolean {
                val host = uri.host.orEmpty()
                return uri.scheme == "https" && uri.userInfo == null && uri.port in listOf(-1, 443) &&
                    (host == "payu.in" || host.endsWith(".payu.in") || host == "pmny.in" || host.endsWith(".pmny.in"))
            }
            fun showTop() {
                stack.forEachIndexed { index, view ->
                    view.visibility = if (index == stack.lastIndex) View.VISIBLE else View.GONE
                }
                stack.lastOrNull()?.requestFocus()
            }
            fun closeChild(window: WebView) {
                if (stack.size <= 1 || stack.lastOrNull() !== window) return
                stack.removeAt(stack.lastIndex)
                removeView(window)
                window.stopLoading()
                window.webChromeClient = null
                window.webViewClient = WebViewClient()
                window.destroy()
                loading = false
                showTop()
            }
            fun createCheckoutWindow(): WebView {
                val w = WebView(context)
                w.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    setSupportMultipleWindows(true)
                    javaScriptCanOpenWindowsAutomatically = true
                }
                // Checkout can move across PayU origins. Scope third-party cookies to these checkout views.
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
                w.webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(parent: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                        if (ended || stack.lastOrNull() !== parent || stack.size >= 4) return false
                        // Automatic windows are supported for PayU checkout only; require a user gesture elsewhere.
                        if (!isUserGesture && !isPayu(Uri.parse(parent.url.orEmpty()))) return false
                        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                        val child = createCheckoutWindow()
                        stack.add(child)
                        addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        loading = true
                        problem = null
                        showTop()
                        transport.webView = child
                        resultMsg.sendToTarget()
                        return true
                    }
                    override fun onCloseWindow(window: WebView) { closeChild(window) }
                }
                w.webViewClient = object : WebViewClient() {
                    private var failedReturn = false
                    // Negative outcomes never grant access. Close immediately even for a POST return.
                    private fun closeNegativeReturn(v: WebView, url: String): Boolean {
                        val outcome = returnStatus(url) ?: return false
                        if (ended || v !in stack || (outcome != PayuReturn.FAILURE && outcome != PayuReturn.CANCEL)) return false
                        v.post { if (!ended) finish(outcome) }
                        return true
                    }
                    override fun onPageStarted(v: WebView, u: String, icon: Bitmap?) {
                        if (closeNegativeReturn(v, u)) return
                        if (stack.lastOrNull() === v) { loading = true; problem = null }
                        failedReturn = false
                    }
                    // A PayU POST can return in a parent window while a child is still visible.
                    // Check committed main-frame callbacks on all owned checkout windows.
                    override fun onPageCommitVisible(v: WebView, u: String) {
                        if (!ended && !failedReturn && v in stack && v.url == u) {
                            returnStatus(u)?.let { outcome -> v.post { if (!ended) finish(outcome) } }
                        }
                    }
                    override fun onPageFinished(v: WebView, u: String) {
                        if (ended || v !in stack || v.url != u || failedReturn) return
                        returnStatus(u)?.let { outcome -> v.post { if (!ended) finish(outcome) }; return }
                        if (stack.lastOrNull() !== v) return
                        loading = false
                        if (isPayu(Uri.parse(u))) {
                            v.evaluateJavascript("sessionStorage.setItem('payuHandleIntent','true');sessionStorage.setItem('payuCBVersion','1.0.0');", null)
                        }
                    }
                    override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
                        h.cancel(); failedReturn = true
                        if (stack.lastOrNull() === v) {
                            loading = false
                            problem = "Secure connection failed. Do not pay again if debited."
                        }
                    }
                    override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                        if (r.isForMainFrame) {
                            failedReturn = true
                            if (stack.lastOrNull() === v) { loading = false; problem = "Checkout connection interrupted (" + e.errorCode + "). Do not pay again if debited." }
                        }
                    }
                    override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
                        if (r.isForMainFrame) {
                            failedReturn = true
                            if (stack.lastOrNull() === v) { loading = false; problem = "Checkout returned HTTP " + e.statusCode + ". Do not pay again if debited." }
                        }
                    }
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                        val uri = r.url
                        if (r.isForMainFrame && closeNegativeReturn(v, uri.toString())) return true
                        if (uri.scheme == "https" || uri.toString() == "about:blank") return false
                        if (!r.isForMainFrame || stack.lastOrNull() !== v) return true
                        val parsed = if (uri.scheme == "intent") runCatching { Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME) }.getOrNull() else null
                        val data = if (uri.scheme == "upi") uri else parsed?.data
                        if (data?.scheme == "upi" && data.host == "pay") {
                            // Never execute arbitrary components or extras from a web page.
                            val safe = Intent(Intent.ACTION_VIEW, data).addCategory(Intent.CATEGORY_BROWSABLE)
                            val packages = setOf("com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp")
                            parsed?.`package`?.takeIf { it in packages }?.let { safe.setPackage(it) }
                            try { context.startActivity(safe); return true } catch (_: Exception) { }
                        }
                        val fallback = parsed?.getStringExtra("browser_fallback_url")?.let { Uri.parse(it) }
                        if (fallback != null && isPayu(fallback)) {
                            v.loadUrl(fallback.toString())
                        } else {
                            loading = false
                            problem = "Checkout could not open the requested payment app. Choose another payment method."
                        }
                        return true
                    }
                }
                return w
            }
            val main = createCheckoutWindow()
            stack.add(main)
            addView(main, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            main.loadUrl(url)
        }
    }
    DisposableEffect(container) {
        onDispose {
            val children = (0 until container.childCount).mapNotNull { container.getChildAt(it) as? WebView }
            container.removeAllViews()
            children.forEach {
                it.stopLoading()
                it.webChromeClient = null
                it.webViewClient = WebViewClient()
                it.destroy()
            }
        }
    }
    Dialog(onDismissRequest = { askClose = true }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PayU Checkout", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { askClose = true }) { Text("Close") }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                problem?.let { Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }
                AndroidView(factory = { container }, modifier = Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
    if (askClose) AlertDialog(onDismissRequest = { askClose = false }, title = { Text("Close checkout?") },
        text = { Text("If money was debited, do not pay again until your payment has been checked.") },
        confirmButton = { TextButton(onClick = { askClose = false; finish(PayuReturn.CANCEL) }) { Text("Close checkout") } },
        dismissButton = { TextButton(onClick = { askClose = false }) { Text("Continue") } })
}
