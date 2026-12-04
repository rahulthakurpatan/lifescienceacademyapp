package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.billing.PayuSandboxApi
import com.example.data.billing.PayuSandboxCheckout
import com.google.firebase.auth.FirebaseAuth

private tailrec fun Context.findActivity(): Activity? = when(this) {
    is Activity -> this
    is ContextWrapper -> if (baseContext === this) null else baseContext.findActivity()
    else -> null
}

@Composable
internal fun PayuSandboxButton(signedIn: Boolean) {
    if (!signedIn) return
    val activity = LocalContext.current.findActivity() ?: return
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val api = remember(uid) { PayuSandboxApi(uid) }
    var dialog by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var firstName by remember(uid) { mutableStateOf(FirebaseAuth.getInstance().currentUser?.displayName?.substringBefore(" ") ?: "") }
    var phone by remember(uid) { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    DisposableEffect(uid) { onDispose { active = false } }
    Button(
        onClick = { dialog = true },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().testTag("subscribe_payu_sandbox_button")
    ) { Text(if (busy) "Opening test checkout…" else "Subscribe · ₹299 (PayU TEST)") }
    Text("Sandbox only. Use test payment details. Verified test access is separate from paid membership.")
    fun refresh(verifyPayment: Boolean) {
        busy = true
        api.refreshAccess(verifyPayment) { _, result ->
            activity.runOnUiThread {
                if (!active || activity.isFinishing || activity.isDestroyed || FirebaseAuth.getInstance().currentUser?.uid != uid) return@runOnUiThread
                busy = false
                message = result
            }
        }
    }
    TextButton(onClick = { refresh(true) }, enabled = !busy) { Text("Verify test payment") }
    TextButton(onClick = { refresh(false) }, enabled = !busy) { Text("Restore test access") }
    if (message.isNotEmpty()) Text(message)
    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text("PayU sandbox checkout") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Test payment ₹299 · 12-month plan preview. No real payment or membership grant.")
                OutlinedTextField(firstName, { firstName = it.take(60) }, label = { Text("First name") }, singleLine = true)
                OutlinedTextField(phone, { phone = it.filter(Char::isDigit).take(10) }, label = { Text("Test phone number") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = firstName.isNotBlank() && phone.matches(Regex("[0-9]{10}")), onClick = {
                dialog = false; busy = true; message = ""
                api.session(firstName.trim(), phone) { session, error ->
                    activity.runOnUiThread {
                        if (!active || activity.isFinishing || activity.isDestroyed || FirebaseAuth.getInstance().currentUser?.uid != uid) return@runOnUiThread
                        if (session == null) { busy = false; message = error }
                        else try {
                            PayuSandboxCheckout().open(activity, session, api) { outcome ->
                                activity.runOnUiThread {
                                    if (!active || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                                    busy = false
                                    message = when(outcome) {
                                        PayuSandboxCheckout.Outcome.CHECKOUT_REPORTED_SUCCESS -> {
                                            refresh(true)
                                            "Checking test payment with server…"
                                        }
                                        PayuSandboxCheckout.Outcome.CHECKOUT_REPORTED_FAILURE -> "Test checkout failed."
                                        PayuSandboxCheckout.Outcome.CANCELLED -> "Test checkout cancelled."
                                        PayuSandboxCheckout.Outcome.SDK_ERROR -> "PayU SDK returned an error."
                                        PayuSandboxCheckout.Outcome.HASH_UNAVAILABLE -> "Required hash unavailable. Test checkout cannot proceed."
                                    }
                                }
                            }
                        } catch (_: Exception) { busy = false; message = "Unable to open test checkout." }
                    }
                }
            }) { Text("Open test checkout") }
        },
        dismissButton = { TextButton(onClick = { dialog = false }) { Text("Cancel") } }
    )
}
