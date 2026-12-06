package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.billing.PayuLinksClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PayuLinksPaywallSheet(uid: String, active: Boolean, total: Int, published: Int,
    onDismiss: () -> Unit, onSignIn: () -> Unit, onRestore: () -> Unit) {
    val context = LocalContext.current
    val api = remember(uid) { PayuLinksClient(uid) }
    val scope = rememberCoroutineScope()
    var ready by remember(uid) { mutableStateOf(false) }
    var busy by remember(uid) { mutableStateOf(false) }
    var message by remember(uid) { mutableStateOf("Checking payment service…") }
    var returnedFromCheckout by remember(uid) { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (returnedFromCheckout) {
            returnedFromCheckout = false
            onRestore()
            message = "Checking your payment. If debited, do not pay again."
            scope.launch { ready = try { api.available() } catch(e: CancellationException) { throw e } catch(_: Exception) { false } }
        }
    }
    LaunchedEffect(uid) {
        ready = if (uid.isNotBlank() && api.configured) try { api.available() }
        catch(e: CancellationException) { throw e } catch(_: Exception) { false } else false
        message = when { uid.isBlank() -> "Sign in with Google to purchase or restore."
            ready -> "Secure hosted checkout. Access begins after server verification."
            else -> "Payment service is not available yet. No payment will be collected." }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Life Science Academy Premium", style = MaterialTheme.typography.headlineSmall)
            Surface(color = MaterialTheme.colorScheme.inverseSurface, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("₹1", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.inverseOnSurface)
                    Text("365 days • One payment • No auto-renewal", color = MaterialTheme.colorScheme.inverseOnSurface)
                }
            }
            listOf("Unit 1 free without login; Premium unlocks Units 2–14",
                "$published published offline chapters of $total syllabus topics",
                "CSIR NET and All State SETs", "Scientific diagrams, tables and explanations",
                "Part B and Part C practice with explanations", "Misconceptions, active recall and revision",
                "Progress tracking, bookmarks, themes and offline study", "Restore access with your original Google account",
                "Online membership verification at least every 30 days").forEach { Text("✓ $it") }
            Text("No voluntary refunds or cancellations after verified activation. Try free Unit 1 before buying. Statutory and mandatory payment-provider remedies remain available. See Privacy Policy and Terms in Profile.", style = MaterialTheme.typography.bodySmall)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Button(enabled = !busy && !active && (uid.isBlank() || ready), modifier = Modifier.fillMaxWidth(), onClick = {
                if (uid.isBlank()) onSignIn() else {
                    busy = true
                    scope.launch {
                        try {
                            val link = api.checkout()
                            returnedFromCheckout = true
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                            message = "After payment, return here and tap Restore / Verify. Do not pay again if debited."
                            ready = false
                        } catch(e: CancellationException) { throw e }
                        catch(e: Exception) { message = e.message?.takeIf { it in setOf("PayU has not enabled this operation for the merchant.", "Access already active. Restore your membership.", "Order requires verification. Restore or contact support; do not pay again if debited.", "Sign in again with your verified Google account.", "Too many requests. Try again shortly.", "Payment service unavailable. If debited, do not pay again.") } ?: "Checkout unavailable. If debited, do not pay again; contact support." }
                        finally { busy = false }
                    }
                }
            }) { Text(if (active) "Premium active" else if (uid.isBlank()) "Sign in to subscribe" else "Pay ₹1 with PayU") }
            OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                if (uid.isBlank()) onSignIn() else { onRestore(); message = "Checking verified access. See Profile for membership status." }
            }) { Text("Restore / Verify purchase") }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Continue learning") }
        }
    }
}
