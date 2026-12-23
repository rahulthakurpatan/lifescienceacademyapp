package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.PremiumPricing
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.remote.ChapterStatus

@Composable
fun MasteryRingCanvas(
    progress: Float,
    percentText: String,
    caption: String,
    modifier: Modifier = Modifier,
    ringSize: Dp = 112.dp,
    strokeWidth: Dp = 10.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 220f),
        label = "mastery_ring_progress"
    )
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedProgress > 0f) {
                drawArc(
                    color = if (animatedProgress >= 0.75f) primaryColor else accentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = percentText,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun UnitCodeBadge(
    code: String,
    isFree: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (isFree) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Text(
            text = code,
            style = MaterialTheme.typography.labelMedium,
            color = if (isFree) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ProLockPill(
    isFree: Boolean,
    isLocked: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isFree -> MaterialTheme.colorScheme.primaryContainer
        isLocked -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val fgColor = when {
        isFree -> MaterialTheme.colorScheme.onPrimaryContainer
        isLocked -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val label = when {
        isFree -> "FREE"
        isLocked -> "PRO"
        else -> "UNLOCKED"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isLocked) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Pro locked",
                    tint = fgColor,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fgColor
            )
        }
    }
}

@Composable
fun ChapterStatusPill(
    status: ChapterStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (status) {
        ChapterStatus.MASTERED -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Filled.CheckCircle
        )
        ChapterStatus.IN_PROGRESS -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Outlined.Schedule
        )
        ChapterStatus.NOT_STARTED -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Outlined.RadioButtonUnchecked
        )
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = status.label,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}

@Composable
fun OfflineReadyChip(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.OfflinePin,
            contentDescription = "Available offline",
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "Offline",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

@Composable
fun ScholarPaperCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surface
    )
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            colors = colors,
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            content()
        }
    } else {
        Card(
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            colors = colors,
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            content()
        }
    }
}

enum class LegalDocType(val title: String) {
    PRIVACY("Privacy Policy"),
    TERMS("Terms, Payments & Refunds"),
    DISCLAIMER("Exam Non-Affiliation Disclaimer"),
    RIGHTS("Copyright & Academic Integrity"),
    DELETION("Account & Data Deletion")
}

@Composable
fun LegalDocumentDialog(
    docType: LegalDocType,
    onDismiss: () -> Unit
) {
    val displayPrice by PremiumPricing.priceRupees.collectAsState()
    val contact = "Life Science Academy, operated by Rahul Singh Thakur, 257-B, Ward No. 07, Patan, Jabalpur, Madhya Pradesh 483113, India. Email: rahulthakurpatan@gmail.com. Phone: +91 7999145352."
    val grievance = "For consumer complaints and privacy requests, contact Rahul Singh Thakur, Support Manager and grievance contact, using the details below. Include your registered email and the nature of the issue; for payment complaints provide the PayU transaction reference, date and amount, never your PIN or OTP. We aim to acknowledge complaints within 48 hours, provide a copy or reference of the recorded complaint, and resolve them within one month. You may approach the National Consumer Helpline (1915; consumerhelpline.gov.in), competent consumer commissions or other authorities as applicable. These procedures do not restrict statutory remedies."
    val noRefund = "No Refund & Cancellation Policy: the detailed DNA Replication sample notes are available without sign-in. Review the sample and purchase terms before paying. You may cancel checkout before authorising payment. After successful payment and delivery of Premium access, change-of-mind cancellations and voluntary refunds for non-use are not offered. No automatic renewal or recurring debit. This policy does not restrict applicable legal rights, including eligible remedies for duplicate or erroneous charges, unauthorised payments, non-delivery, defective or materially misdescribed services, or mandatory provider obligations. Report a debit without access promptly; do not pay again. Accepted refunds are handled through the applicable payment method and statutory/provider timelines. Account deletion does not itself initiate a refund."
    val body = when (docType) {
        LegalDocType.TERMS -> """
            LIFE SCIENCE ACADEMY — TERMS & CONDITIONS
            Updated: 7 December 2026 | India

            1. Service and eligibility
            Life Science Academy is an independent educational service for CSIR NET and State SET preparation. A dedicated DNA Replication sample is accessible without registration; sign in with Google to purchase and restore Premium. Account creation and paid membership are intended for persons aged 18 or above. Keep your account secure; do not share credentials or payment secrets. By purchasing, you agree to these terms and the Privacy Policy. If you do not agree, do not purchase.

            2. Price, duration and content
            Premium costs INR $displayPrice as one upfront payment for 365 days from activation, without auto-renewal. Confirm the total payable price, including any applicable taxes, before authorising payment; do not proceed if the total differs from INR $displayPrice. Premium unlocks the available learning material across all 14 units. The current offline curriculum includes 710 developed chapters across 14 units and 96 subunits. Undeveloped topics are not listed in the active syllabus. Content and corrections may be provided through app updates. Internet is required for account sign-in, checkout, restoration and entitlement checks at least every 30 days, after device reboot where required, and at expiry. Access expires after the paid term. No examination result, score, qualification or employment is guaranteed.

            3. Payment and delivery
            Payments are processed on PayU's hosted checkout. The Academy receives checkout status and uses the signed-in account to activate membership. A browser return alone is not independent confirmation of settlement; discrepancies may require reconciliation with PayU. Access is normally enabled following checkout; if your account is not unlocked after debit, select Restore / Verify Purchase or contact Support. Keep your payment receipt. Do not make a duplicate payment. Access is linked to the original Google account and is not transferable. No additional payment or automatic renewal is required during the paid term.

            4. Cancellation and refunds
            $noRefund

            5. Acceptable use and rights
            Study material is licensed for your personal, non-commercial learning during authorised access. Do not sell, redistribute, scrape, circumvent access controls, or misrepresent the materials as your own work. Statutory exceptions to copyright remain available. Report errors or accessibility concerns to Support. We may restrict access for demonstrable abuse or fraud, subject to applicable rights and a reasonable opportunity to resolve disputes. We will not exclude remedies for non-delivery or misdescription. Nothing in these terms limits liability where law prohibits such limitation.

            6. Privacy, updates and service availability
            See the Privacy Policy for data handling and choices. We may revise terms prospectively and communicate material changes. Existing purchase rights remain subject to applicable law and the terms of the purchase. Internet or provider interruptions may affect online features; offline material is available subject to a valid access lease.

            7. Support and consumer grievances
            $contact
            $grievance

            8. Governing law
            Indian law applies, including applicable provisions of the Consumer Protection Act, 2019 and Consumer Protection (E-Commerce) Rules, 2020 as amended when in force. Consumers retain access to competent forums and remedies.
        """.trimIndent()
        LegalDocType.PRIVACY -> """
            LIFE SCIENCE ACADEMY — PRIVACY POLICY
            Updated: 7 December 2026 | India

            1. Who handles your data
            $contact
            This notice explains the personal data used by the Academy and your choices, with reference to the Information Technology Act, 2000 and applicable rules, and the Digital Personal Data Protection Act, 2023 and DPDP Rules, 2025 as their provisions take effect.

            2. Data and purposes
            Guest access: the dedicated DNA Replication sample notes may be read without sign-in. All 14 syllabus units require active verified Premium access. Study progress, bookmarks, reading position, study time, theme and target examination are stored on your device. Google sign-in: your name, email, profile image URL, Firebase UID and authentication information are used to identify your account, maintain your profile and restore access. Firebase Firestore stores account/profile data, membership status, access expiry, checkout session identifiers and related payment or reconciliation records where applicable. Older records may include cloud learning progress. Cloudflare processes authenticated requests, operational request metadata and payment-return status for service delivery, security, diagnostics and rate limiting. PayU collects the contact and payment details needed for checkout, authentication, settlement and its legal obligations; the Academy does not request or store card numbers, UPI PINs, passwords or OTPs. Support correspondence and transaction references you voluntarily provide are used to resolve your issue. We use no personal data for targeted advertising or sale.

            3. Choice and consent
            Sign-in and checkout are voluntary; the public DNA Replication sample remains available without an account. Necessary account and payment processing enables requested services. Optional reminders are local, use your membership category, last app activity and notification preference, and can be disabled in Profile or Android settings. We do not require notification permission to learn or purchase. You may withdraw consent where applicable by contacting Support or deleting your account; this may make account-dependent services unavailable. Withdrawal does not affect lawful prior processing or required records.

            4. Recipients and location
            Google/Firebase supports authentication and storage; Cloudflare hosts the access service; PayU handles payment; your device and payment app process their own information. These providers may process information outside India subject to applicable transfer restrictions and their policies. We may share information with authorised service providers and competent authorities only where necessary for service delivery, security, dispute resolution or legal requirements. Provider privacy policies are available at policies.google.com/privacy, cloudflare.com/privacypolicy and payu.in/privacy-policy.

            5. Retention and security
            Account data is retained while needed to operate your account. Payment, membership, security and complaint records may be retained as needed for reconciliation, fraud prevention, tax/accounting and legal obligations; thereafter they are to be deleted or anonymised when no longer required. Local learning data remains on your device until cleared or uninstalled, subject to Android backup settings. Authentication, restricted database access and encrypted HTTPS transport help protect information; no system is risk-free. We will investigate suspected breaches and notify affected persons and competent authorities where required by applicable law.

            6. Your rights and deletion
            Request access to your personal data and processing information, correction, updating, erasure, withdrawal of consent, nomination or grievance redressal as applicable, using the contact below. We may verify your identity proportionately before acting. Use Profile > Delete Data to remove the cloud profile, legacy progress and linked sign-in account; internet and fresh authentication may be needed. Clear device learning data separately in Profile or Android settings. Payment and membership records may remain when necessary for legal and reconciliation purposes; contact Support to request their review. Deleting your account can prevent future access restoration. For an external deletion or rights request, email Support from your registered address. We aim to respond within one month, subject to applicable statutory timelines.

            7. Children
            Account creation and purchase are intended for adults aged 18 or older. We do not offer a parental-consent registration process. If you believe a child has supplied personal data, contact Support so we can review and remove it as appropriate.

            8. Contact, grievances and changes
            $contact
            $grievance
            Where applicable, you may approach the Data Protection Board or other competent authority after using the grievance mechanism. Material privacy changes will be communicated where required.

            9. $noRefund
        """.trimIndent()
        LegalDocType.DISCLAIMER -> """
            Independent Educational Resource
            Life Science Academy is independent of CSIR, UGC, DBT, NTA and State SET authorities. Verify official syllabus, eligibility, dates and exam rules with the relevant authority. Examples, diagrams and practice questions are learning aids; no examination result is guaranteed. Scientific and medical content is educational, not personal medical advice.
        """.trimIndent()
        LegalDocType.RIGHTS -> """
            Copyright & Academic Integrity
            Content and illustrations are for personal learning. Rights remain with the respective rights holders; third-party sources retain their rights. Do not redistribute or sell material or submit copied work as your own. Statutory copyright exceptions are unaffected. Report errors, accessibility barriers or infringement using Support in Profile.
        """.trimIndent()
        LegalDocType.DELETION -> """
            Account & Data Deletion
            Sign in and select Profile > Delete Data. This targets your cloud profile, legacy chapter progress and linked authentication account; recent Google authentication and internet may be needed. Clear device learning records separately in Profile or Android settings. Payment and membership records may remain when needed for legal obligations or reconciliation. For requests outside the app, email the registered account address to Support, specifying the data you wish to access, correct or delete. Account deletion does not automatically refund a payment and may prevent restoration.
            $contact
            $grievance
        """.trimIndent()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = docType.title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
