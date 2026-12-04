package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ui.components.PremiumPriceChip
import com.example.ui.components.PremiumPriceBlack
import com.example.ui.components.PremiumPriceGreen
import com.example.ui.components.LegalDocType
import com.example.ui.components.LegalDocumentDialog
import com.example.BuildConfig
import com.example.data.billing.SparkConfig
import com.example.data.billing.SparkOrder
import com.example.data.billing.SparkManualRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SparkPaymentSheet(uid: String, hasActiveAccess: Boolean, totalTopics: Int, publishedTopics: Int, onDismiss: () -> Unit, onSignIn: () -> Unit, onRestore: () -> Unit) {
    if (BuildConfig.SPARK_CONTACT_ONLY) {
        ContactAccessSheet(uid, hasActiveAccess, totalTopics, publishedTopics, onDismiss, onSignIn, onRestore)
        return
    }
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val repo=remember(uid) { if(uid.isBlank()) null else SparkManualRepository(context.applicationContext,uid) }
    var cfg by remember(uid) { mutableStateOf<SparkConfig?>(null) }
    var pilotAllowed by remember(uid) { mutableStateOf(false) }
    var benefitsPage by rememberSaveable { mutableStateOf(true) }
    var accepted by remember(uid) { mutableStateOf(false) }
    var legalDoc by remember { mutableStateOf<LegalDocType?>(null) }
    var confirmPay by remember { mutableStateOf(false) }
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
        pilotAllowed=cfg?.publicCheckout==true || r.isPilotAllowed()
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
    Dialog(onDismissRequest=onDismiss, properties=DialogProperties(usePlatformDefaultWidth=false)) {
      Surface(Modifier.fillMaxSize(), color=MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=16.dp, vertical=10.dp)) {
          Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            Text("Life Science Academy Premium",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            TextButton(onClick=onDismiss){Text("Close")}
          }
          Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            PremiumPriceChip()
            Text("12 months • One payment\nNo automatic renewal",style=MaterialTheme.typography.bodyMedium)
          }
          Row(Modifier.fillMaxWidth().padding(vertical=8.dp), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=benefitsPage,onClick={benefitsPage=true},label={Text("All benefits")},modifier=Modifier.testTag("all_benefits_tab"))
            FilterChip(selected=!benefitsPage,onClick={benefitsPage=false},label={Text("Payment & access")},modifier=Modifier.testTag("payment_access_tab"))
          }
          if(benefitsPage) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
              SparkPremiumBenefits(totalTopics,publishedTopics)
              Text("End of all benefits",style=MaterialTheme.typography.labelMedium,modifier=Modifier.testTag("benefits_end"))
            }
            Button(onClick={benefitsPage=false},modifier=Modifier.fillMaxWidth().padding(top=8.dp)){Text("Continue to payment & access")}
          } else {
          Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(!BuildConfig.SPARK_CHECKOUT_ENABLED || BuildConfig.DEBUG) Text("RELEASE CANDIDATE — real UPI checkout disabled.",color=MaterialTheme.colorScheme.error)
            else Text(if(cfg?.enabled!=true) "New payments are currently closed." else if(cfg?.publicCheckout==true) "Annual membership • Manual UPI verification" else "Controlled UPI pilot — invited accounts only.",style=MaterialTheme.typography.bodyMedium)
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
                    Text("Payment destination: "+(c?.payee?.takeIf{it.isNotBlank()} ?: "Not configured"))
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(checked=accepted,onCheckedChange={accepted=it})
                        Text("I have read the payment and refund terms. I have not already paid for this order.")
                    }
                    TextButton(onClick={legalDoc=LegalDocType.TERMS}){Text("Read payment & refund terms")}
                    Button(enabled=!busy && !BuildConfig.DEBUG && BuildConfig.SPARK_CHECKOUT_ENABLED && pilotAllowed && c?.enabled==true && c.valid && !hasActiveAccess && accepted,
                        onClick={confirmPay=true},modifier=Modifier.fillMaxWidth(), colors=ButtonDefaults.buttonColors(containerColor=PremiumPriceBlack,contentColor=PremiumPriceGreen,disabledContainerColor=MaterialTheme.colorScheme.surfaceVariant,disabledContentColor=MaterialTheme.colorScheme.onSurfaceVariant)){Text(if(o?.status=="created") "Open UPI again — ₹299" else "Subscribe now — ₹299")}
                }
                if(!pilotAllowed) Text("This account is not invited for new pilot payments. You can still report an existing payment or restore access.")
                if(confirmPay) AlertDialog(onDismissRequest={confirmPay=false},title={Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Text("Pay once");PremiumPriceChip()}},text={Text("If you have already paid, cancel and submit your bank reference instead. Verify the merchant name in your UPI app.")},
                    confirmButton={TextButton(onClick={confirmPay=false;launchTask {
                        val created=r.create()
                        current=created
                        if(created.status=="created") r.pay(context,created)
                        else message="Existing payment request is pending. Do not pay again."
                    }}){Text("Open UPI")}},dismissButton={TextButton(onClick={confirmPay=false}){Text("Cancel")}})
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
                                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){PremiumPriceChip();Text(a.status+" | "+(a.reference ?: "No reference"),modifier=Modifier.weight(1f))}
                                    if(a.status=="reported") {
                                        Row { Checkbox(checked=confirmedOrder==a.orderId,onCheckedChange={confirmedOrder=if(it)a.orderId else null});Text("I verified the actual bank credit and reference.") }
                                        Button(enabled=!busy && BuildConfig.SPARK_CHECKOUT_ENABLED && confirmedOrder==a.orderId,onClick={launchTask { r.review(a,"approve",true);confirmedOrder=null;adminOrders=r.listOrders() }}){Text("Verify & activate")}
                                    }
                                    if(a.status in listOf("created","reported")) TextButton(enabled=!busy && BuildConfig.SPARK_CHECKOUT_ENABLED,onClick={launchTask { r.review(a,"reject",false);adminOrders=r.listOrders() }}){Text("Reject")}
                                    if(a.status=="approved") {
                                        Row {Checkbox(checked=confirmedOrder==a.orderId,onCheckedChange={confirmedOrder=if(it)a.orderId else null});Text("Confirm revocation / refund reviewed")}
                                        TextButton(enabled=!busy && BuildConfig.SPARK_CHECKOUT_ENABLED && !BuildConfig.DEBUG && confirmedOrder==a.orderId,onClick={launchTask {r.review(a,"revoke",true);confirmedOrder=null;adminOrders=r.listOrders()}}){Text("Revoke access")}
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
      }
    }
    legalDoc?.let { LegalDocumentDialog(docType=it,onDismiss={legalDoc=null}) }
}

@Composable
private fun SparkPremiumBenefits(totalTopics: Int, publishedTopics: Int) {
    OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("spark_premium_benefits")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Everything included in Premium", style = MaterialTheme.typography.titleMedium)
            Text("Complete syllabus & access", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SparkBenefitRow("CSIR NET Life Sciences & Biotechnology and All State SETs • 14 units, 97 subunits")
            SparkBenefitRow("Unit 1 is free without login; unlock Units 2–14 with Premium")
            SparkBenefitRow(if(totalTopics>0) "$totalTopics syllabus topics • $publishedTopics published offline chapters • ${totalTopics-publishedTopics} pending. New chapters require an app update." else "Offline chapter counts will appear once the syllabus loads.")
            HorizontalDivider()
            Text("Exam-focused learning", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SparkBenefitRow("Beginner-to-advanced scientific teaching and conceptual examples")
            SparkBenefitRow("Original scientific diagrams and illustrations")
            SparkBenefitRow("Scientific tables, graphs and equations")
            SparkBenefitRow("CSIR NET Part B conceptual practice with explanations")
            SparkBenefitRow("CSIR NET Part C analytical practice with explanations")
            SparkBenefitRow("Common misconceptions and conceptual traps")
            SparkBenefitRow("Chapter summaries and high-yield revision")
            SparkBenefitRow("Active recall prompts and mastery checklists")
            HorizontalDivider()
            Text("Learning experience", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SparkBenefitRow("Device-based progress and syllabus readiness tracking")
            SparkBenefitRow("Bookmarks and resume reading")
            SparkBenefitRow("Personalised reading themes and daily study goals")
            SparkBenefitRow("Ad-free learning")
            SparkBenefitRow("Contact support")
            SparkBenefitRow("Offline chapter reading")
            SparkBenefitRow("Syllabus search")
            SparkBenefitRow("Content updates during membership when published and included in an app update")
            HorizontalDivider()
            Text("Membership & payment", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SparkBenefitRow("12 months from verified activation, one upfront payment; no automatic renewal")
            SparkBenefitRow(if (BuildConfig.SPARK_CONTACT_ONLY) "Contact support for membership information. New purchases are not available in this edition." else "Manual UPI payment and bank credit verification before Premium access is activated")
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

// Separate read-only enquiry screen. No order creation, payment, report or admin mutation.
@Composable
private fun ContactAccessSheet(uid: String, hasActiveAccess: Boolean, totalTopics: Int, publishedTopics: Int, onDismiss: () -> Unit, onSignIn: () -> Unit, onRestore: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf(false) }
    var legal by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Life Science Academy Premium", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PremiumPriceChip()
                    Text("Planned annual membership • 12 months\\nNo automatic renewal", style = MaterialTheme.typography.bodyMedium)
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (hasActiveAccess) "Your verified Premium access is active." else "Online purchases are not available yet. Unit 1 remains free; contact us for information about future full access.", style = MaterialTheme.typography.bodyMedium)
                    SparkPremiumBenefits(totalTopics, publishedTopics)
                    TextButton(onClick = { legal = true }) { Text("Read membership terms") }
                    if (uid.isBlank()) TextButton(onClick = onSignIn) { Text("Sign in with Google (optional for enquiry)") }
                    else OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Text("Restore existing verified access") }
                    if (error) Text("Unable to open WhatsApp or a browser. Contact support using the phone or email in Profile.", color = MaterialTheme.colorScheme.error)
                    Text("Enquiry only. Do not send money, UPI PINs, OTPs or banking details. No purchase or access activation occurs by sending a message.", style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = {
                    val uri = Uri.parse("https://wa.me/917999145352").buildUpon()
                        .appendQueryParameter("text", "Hello Life Science Academy, I am interested in the planned ₹299 annual Premium Membership. Please share information about full access when available.").build()
                    error = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }.isFailure
                }, modifier = Modifier.fillMaxWidth().testTag("contact_full_access"), colors = ButtonDefaults.buttonColors(containerColor = PremiumPriceBlack, contentColor = PremiumPriceGreen)) {
                    Text("Contact for Full Access")
                }
                Text("Opens a WhatsApp draft for you to review and send.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (legal) LegalDocumentDialog(docType = LegalDocType.TERMS, onDismiss = { legal = false })
}
