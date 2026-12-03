package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest=onDismiss, sheetState=sheetState) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("Life Science Academy Premium",style=MaterialTheme.typography.headlineSmall)
            Text("₹299 • 12 months • No automatic renewal",style=MaterialTheme.typography.titleMedium)
            SparkPremiumBenefits()
            if(!BuildConfig.SPARK_CHECKOUT_ENABLED || BuildConfig.DEBUG) Text("RELEASE CANDIDATE — real UPI checkout disabled.",color=MaterialTheme.colorScheme.error)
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
                    Button(enabled=!busy && !BuildConfig.DEBUG && BuildConfig.SPARK_CHECKOUT_ENABLED && c?.enabled==true && c.valid && !hasActiveAccess,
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
                    Button(enabled=!busy && reference.length==12 && !BuildConfig.DEBUG && BuildConfig.SPARK_CHECKOUT_ENABLED,onClick={launchTask {
                        r.report(o.orderId,reference); load()
                        message="Payment request saved. You may choose to share the details with support on WhatsApp."
                    }},modifier=Modifier.fillMaxWidth()){Text("Submit payment details")}
                }
                if(o?.status=="reported") {
                    Text("Awaiting manual bank verification. Do not pay again.")
                    OutlinedButton(enabled=!busy && c!=null,onClick={launchTask { r.whatsapp(context,c!!,o) }},modifier=Modifier.fillMaxWidth()){Text("Send details on WhatsApp")}
                    Text("Optional: WhatsApp opens a draft containing your account email, order ID and payment reference. Review it before pressing Send. Your request is already saved in the app.")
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
                                        Button(enabled=!busy && BuildConfig.SPARK_CHECKOUT_ENABLED && confirmedOrder==a.orderId,onClick={launchTask { r.review(a,"approve",true);confirmedOrder=null;adminOrders=r.listOrders() }}){Text("Verify & activate")}
                                    }
                                    if(a.status in listOf("created","reported")) TextButton(enabled=!busy && BuildConfig.SPARK_CHECKOUT_ENABLED,onClick={launchTask { r.review(a,"reject",false);adminOrders=r.listOrders() }}){Text("Reject")}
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

@Composable
private fun SparkPremiumBenefits() {
    OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("spark_premium_benefits")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Everything included in Premium", style = MaterialTheme.typography.titleMedium)
            Text("Complete syllabus & access", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SparkBenefitRow("CSIR NET and All State SETs • 14 units, 97 subunits, 723 syllabus topics")
            SparkBenefitRow("Unit 1 is free without login; unlock Units 2–14 with Premium")
            SparkBenefitRow("654 published offline chapters in the bundled edition; 69 syllabus topics awaiting publication. New chapters require an updated app.")
            HorizontalDivider()
            Text("Exam-focused learning", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SparkBenefitRow("Beginner to advanced scientific explanations and original diagrams")
            SparkBenefitRow("Scientific tables, graphs, equations and conceptual examples")
            SparkBenefitRow("Part B conceptual and Part C analytical questions with explanations")
            SparkBenefitRow("Misconceptions, high-yield revision, active recall and mastery checklists")
            HorizontalDivider()
            Text("Learning experience", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SparkBenefitRow("Device-based progress, bookmarks, resume reading and personalised themes")
            SparkBenefitRow("Ad-free learning and contact support")
            SparkBenefitRow("Offline reading and syllabus search")
            SparkBenefitRow("Content updates during membership when published and included in an app update")
            HorizontalDivider()
            Text("Membership & payment", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SparkBenefitRow("₹299 for 12 months from verified activation, one upfront payment; no automatic renewal")
            SparkBenefitRow("Manual UPI payment and bank credit verification before Premium access is activated")
            SparkBenefitRow("Restore verified access using your original Google account")
            SparkBenefitRow("Offline Premium reading after activation; online recheck at least every 30 days, after a device reboot, and at expiry")
        }
    }
}

@Composable
private fun SparkBenefitRow(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp).size(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
