package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.example.PremiumPricing
import com.example.data.billing.PayuLinksClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PayuLinksPaywallSheet(uid: String, active: Boolean, total: Int, published: Int,
    onDismiss: () -> Unit, onSignIn: () -> Unit, onRestore: () -> Unit) {
    val api = remember(uid) { PayuLinksClient(uid) }
    val displayedPrice by PremiumPricing.priceRupees.collectAsState()
    val scope = rememberCoroutineScope()
    var ready by remember(uid) { mutableStateOf(false) }
    var busy by remember(uid) { mutableStateOf(false) }
    var preparingCheckout by remember(uid) { mutableStateOf(false) }
    var message by remember(uid) { mutableStateOf("Checking payment service…") }
    var checkout by remember(uid) { mutableStateOf<PayuLinksClient.Checkout?>(null) }
    var pendingCompletion by remember(uid) { mutableStateOf<String?>(null) }
    fun activate(session: String) {
        busy = true
        pendingCompletion = session
        message = "Activating access…"
        scope.launch {
            try {
                api.complete(session)
                pendingCompletion = null
                onRestore()
                message = "Access activation accepted. Refreshing your membership."
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { message = "Activation could not finish. Tap Restore / Verify to retry. Do not pay again if debited." }
            finally { busy = false }
        }
    }
    LaunchedEffect(uid, displayedPrice) {
        val serviceReady = if (uid.isNotBlank() && api.configured) try { api.available() }
        catch(e: CancellationException) { throw e } catch(_: Exception) { false } else false
        val priceMatches = api.expectedPricePaise == displayedPrice * 100
        ready = serviceReady && priceMatches
        message = when {
            uid.isBlank() -> "Sign in with Google to purchase or restore."
            ready -> "PayU hosted checkout. Use your registered Google account."
            serviceReady && !priceMatches -> "Displayed price and PayU checkout configuration do not match. Please try later."
            else -> "Checkout is temporarily unavailable. Please try again later or contact Support."
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Life Science Academy Premium", style = MaterialTheme.typography.headlineSmall)
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("₹$displayedPrice", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text("365 days • One payment • No auto-renewal", color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            listOf("Free DNA Replication sample without login; Premium unlocks all 14 units",
                "$published detailed study chapters and ${total-published} syllabus summaries",
                "CSIR NET and All State SETs", "Scientific diagrams, tables and explanations",
                "Part B and Part C practice with explanations", "Misconceptions, active recall and revision",
                "Progress tracking, bookmarks, themes and offline study", "Restore access with your original Google account",
                "Online membership verification at least every 30 days").forEach { Text("✓ $it") }
            Text("₹$displayedPrice total • 365 days • No auto-renewal. By choosing Pay Now you agree to the Terms & Conditions and Privacy Policy. No voluntary refunds after successful delivery; statutory remedies remain available.", style = MaterialTheme.typography.bodySmall)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Button(enabled = !busy && checkout == null && pendingCompletion == null && !active && (uid.isBlank() || ready), modifier = Modifier.fillMaxWidth(), onClick = {
                if (uid.isBlank()) onSignIn() else if (!busy && !preparingCheckout) {
                    busy = true
                    preparingCheckout = true
                    message = "Connecting to PayU… Preparing your checkout."
                    scope.launch {
                        try {
                            checkout = api.checkout()
                            message = "Complete payment in PayU checkout."
                        } catch(e: CancellationException) { throw e }
                        catch(e: Exception) { message = e.message?.takeIf { it in setOf("Checkout is temporarily unavailable.", "Access already active. Restore your membership.", "Order requires verification. Restore or contact support; do not pay again if debited.", "Sign in again with your verified Google account.", "Too many requests. Try again shortly.", "Payment service unavailable. If debited, do not pay again.") } ?: "Checkout unavailable. If debited, do not pay again; contact support." }
                        finally {
                            preparingCheckout = false
                            busy = false
                        }
                    }
                }
            }) {
                if (preparingCheckout) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        )
                        Text("Connecting to PayU…", color = MaterialTheme.colorScheme.onSurface)
                    }
                } else {
                    Text(if (active) "Premium active" else if (uid.isBlank()) "Sign in to subscribe" else "Pay Now")
                }
            }
            if (preparingCheckout) {
                Text("Please keep this screen open. You have not been charged yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                if (uid.isBlank()) onSignIn() else { val pending = pendingCompletion; if (pending != null) activate(pending) else { onRestore(); message = "Checking access. See Profile for membership status." } }
            }) { Text("Restore / Verify purchase") }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Continue learning") }
        }
    }
    checkout?.let { order ->
        PayuButtonWebView(order.url) { outcome ->
            checkout = null
            if (outcome == PayuReturn.SUCCESS) activate(order.session)
            else message = if (outcome == PayuReturn.FAILURE) "Payment not completed. If debited, contact support before paying again." else "Checkout closed. If debited, do not pay again until reviewed."
        }
    }

}
