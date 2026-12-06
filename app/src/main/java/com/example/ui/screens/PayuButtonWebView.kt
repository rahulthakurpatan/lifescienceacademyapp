package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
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
    val view = remember(url) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                private var failedReturn = false
                override fun onPageStarted(v: WebView, u: String, icon: Bitmap?) {
                    loading = true
                    failedReturn = false
                }
                override fun onPageFinished(v: WebView, u: String) {
                    loading = false
                    if (ended || v.url != u || failedReturn) return
                    val outcome = returnStatus(u)
                    if (outcome != null) { finish(outcome); return }
                    val host = Uri.parse(u).host.orEmpty()
                    if (host == "payu.in" || host.endsWith(".payu.in") || host.matches(Regex("pp[0-9]+[.]pmny[.]in"))) {
                        v.evaluateJavascript("sessionStorage.setItem('payuHandleIntent','true');sessionStorage.setItem('payuCBVersion','1.0.0');", null)
                    }
                }
                override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
                    h.cancel(); failedReturn = true; loading = false
                    problem = "Secure connection failed. Do not pay again if debited."
                }
                override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                    if (r.isForMainFrame) { failedReturn = true; loading = false; problem = "Connection interrupted. Do not pay again if debited." }
                }
                override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
                    if (r.isForMainFrame) { failedReturn = true; loading = false; problem = "Checkout returned an error. Do not pay again if debited." }
                }
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val uri = r.url
                    if (uri.scheme == "https") return false
                    if (!r.isForMainFrame) return true
                    val data = when (uri.scheme) {
                        "upi" -> uri
                        "intent" -> runCatching { Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).data }.getOrNull()
                        else -> null
                    }
                    if (data?.scheme == "upi" && data.host == "pay") {
                        try { context.startActivity(Intent(Intent.ACTION_VIEW, data).addCategory(Intent.CATEGORY_BROWSABLE)) }
                        catch (_: Exception) { problem = "No compatible UPI app found. Choose another payment method." }
                    }
                    return true
                }
            }
            loadUrl(url)
        }
    }
    DisposableEffect(view) { onDispose { view.stopLoading(); view.webViewClient = WebViewClient(); view.destroy() } }
    Dialog(onDismissRequest = { askClose = true }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PayU Checkout", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { askClose = true }) { Text("Close") }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                problem?.let { Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }
                AndroidView(factory = { view }, modifier = Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
    if (askClose) AlertDialog(onDismissRequest = { askClose = false }, title = { Text("Close checkout?") },
        text = { Text("If money was debited, do not pay again until your payment has been checked.") },
        confirmButton = { TextButton(onClick = { askClose = false; finish(PayuReturn.CANCEL) }) { Text("Close checkout") } },
        dismissButton = { TextButton(onClick = { askClose = false }) { Text("Continue") } })
}
