package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.billing.SparkConfig
import com.example.data.billing.SparkOrder
import com.example.data.billing.SparkManualRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SparkPaymentSheet(uid: String, hasActiveAccess: Boolean, onDismiss: () -> Unit, onSignIn: () -> Unit, onRestore: () -> Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val repo=remember(uid) { if(uid.isBlank()) null else SparkManualRepository(context.applicationContext,uid) }
    var cfg by remember { mutableStateOf<SparkConfig?>(null) }
    var current by remember { mutableStateOf<SparkOrder?>(null) }
    var admin by remember { mutableStateOf(false) }
    var adminOrders by remember { mutableStateOf<List<SparkOrder>>(emptyList()) }
    var reference by remember { mutableStateOf("") }
    var confirmedOrder by remember { mutableStateOf<String?>(null) }
    var showAdmin by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    suspend fun load() {
        val r=repo ?: return
        current=r.current()
        reference=current?.reference.orEmpty()
        admin=r.isAdmin()
        cfg=r.config()
        if(admin && showAdmin) adminOrders=r.listOrders()
    }
    fun launchTask(task: suspend () -> Unit) {
        if(busy) return
        busy=true; message=""
        scope.launch {
            try { task() }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { message=e.message?.take(220) ?: "Request unavailable. Try again online." }
            finally { busy=false }
        }
    }
    LaunchedEffect(repo) {
        if(repo!=null) launchTask { load() }
    }
    ModalBottomSheet(onDismissRequest=onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("Life Science Academy Premium",style=MaterialTheme.typography.headlineSmall)
            Text("₹299 • 12 months • No automatic renewal",style=MaterialTheme.typography.titleMedium)
            Text("Unit 1 free. Unlock published chapters in Units 2–14 after verified activation. Offline access requires periodic online verification.")
            if(BuildConfig.DEBUG) Text("TEST PREVIEW — real UPI checkout disabled.",color=MaterialTheme.colorScheme.error)
            if(repo==null) {
                Button(onClick=onSignIn,modifier=Modifier.fillMaxWidth()){Text("Sign in with Google")}
            } else {
                val r=repo
                val c=cfg
                val o=current
                if(o!=null) {
                    Text("Order: "+o.orderId,style=MaterialTheme.typography.bodySmall)
                    Text("Status: "+o.status.uppercase())
                }
                if(o==null || o.status in listOf("created","rejected","revoked","approved")) {
                    Button(enabled=!busy && !BuildConfig.DEBUG && c?.enabled==true && c.valid && !hasActiveAccess,
                        onClick={launchTask {
                            val fresh=r.config()
                            val created=r.create()
                            current=created
                            if(created.status=="created") r.pay(context,fresh,created)
                            else message="Existing payment request is pending. Do not pay again."
                        }},modifier=Modifier.fillMaxWidth()){Text(if(o?.status=="created") "Open UPI for existing order — ₹299" else "Subscribe now — ₹299")}
                }
                if(o?.status=="created") {
                    Text("If you already paid, do not pay again. Enter your bank's 12-digit UPI reference.")
                    OutlinedTextField(value=reference,onValueChange={reference=it.filter(Char::isDigit).take(12)},label={Text("UPI reference")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    Button(enabled=!busy && reference.length==12 && !BuildConfig.DEBUG,onClick={launchTask {
                        r.report(o.orderId,reference); load()
                        val reported=current
                        if(reported!=null && cfg!=null) r.whatsapp(context,cfg!!,reported)
                    }},modifier=Modifier.fillMaxWidth()){Text("Submit payment details")}
                }
                if(o?.status=="reported") {
                    Text("Awaiting manual bank verification. Do not pay again.")
                    OutlinedButton(enabled=!busy && c!=null,onClick={launchTask { r.whatsapp(context,c!!,o) }},modifier=Modifier.fillMaxWidth()){Text("Send details on WhatsApp")}
                    Text("WhatsApp opens a draft. Press Send yourself; your request is already saved in the app.")
                }
                if(o?.status=="approved") Text(if(hasActiveAccess) "Premium active." else "Payment approved previously. Restore access online before renewing; expired memberships may renew.")
                if(c?.enabled!=true) Text("New payments are currently disabled.")
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled=!busy,onClick={launchTask { load(); onRestore() }}){Text("Refresh / Restore")}
                    TextButton(onClick=onDismiss){Text("Close")}
                }
                if(admin) {
                    HorizontalDivider()
                    Text("Admin payment dashboard",style=MaterialTheme.typography.titleLarge)
                    OutlinedButton(enabled=!busy,onClick={launchTask {showAdmin=true;adminOrders=r.listOrders()}},modifier=Modifier.fillMaxWidth()){Text("Load payment requests")}
                    if(showAdmin) {
                        Text("Latest 100 current requests. Verify the actual ₹299 bank credit before approval. Revoke only after a confirmed refund or authorized correction.")
                        adminOrders.forEach { a ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Text(a.email);Text(a.orderId,style=MaterialTheme.typography.bodySmall)
                                    Text("₹299 | "+a.status+" | "+(a.reference ?: "No reference"))
                                    if(a.status=="reported") {
                                        Row { Checkbox(checked=confirmedOrder==a.orderId,onCheckedChange={confirmedOrder=if(it)a.orderId else null});Text("I verified the actual bank credit and reference.") }
                                        Button(enabled=!busy && confirmedOrder==a.orderId,onClick={launchTask { r.review(a,"approve",true);confirmedOrder=null;adminOrders=r.listOrders() }}){Text("Verify & activate")}
                                    }
                                    if(a.status in listOf("created","reported")) TextButton(enabled=!busy,onClick={launchTask { r.review(a,"reject",false);adminOrders=r.listOrders() }}){Text("Reject")}
                                    if(a.status=="approved") {
                                        Row {Checkbox(checked=confirmedOrder==a.orderId,onCheckedChange={confirmedOrder=if(it)a.orderId else null});Text("Confirm revocation / refund reviewed")}
                                        TextButton(enabled=!busy && confirmedOrder==a.orderId,onClick={launchTask {r.review(a,"revoke",true);confirmedOrder=null;adminOrders=r.listOrders()}}){Text("Revoke access")}
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(message.isNotBlank()) Text(message,color=MaterialTheme.colorScheme.error)
            Text("Never share UPI PIN, OTP or passwords. Payment confirmation is not proof of access until verified.",style=MaterialTheme.typography.bodySmall)
        }
    }
}
