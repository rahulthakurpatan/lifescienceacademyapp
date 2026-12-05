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
import androidx.compose.runtime.getValue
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
    val spark = com.example.BuildConfig.SPARK_MANUAL_UPI
    val contact = com.example.BuildConfig.SPARK_CONTACT_ONLY
    val instamojo = com.example.BuildConfig.INSTAMOJO_HOSTED
    val noRefund = "No Refund & Cancellation Policy: Unit 1 is available free without signing in so you can evaluate the content before purchase. Once payment is successful and Premium access is activated, voluntary refunds or cancellations for a change of mind, personal preference or non-use are not offered. There is no automatic renewal. This policy does not exclude applicable statutory remedies or mandatory payment-provider obligations, including eligible claims involving duplicate or erroneous charges, defective or undelivered access. Contact Support in Profile for payment grievances and reconciliation. Do not pay again if debited."
    val body = if(instamojo && docType == LegalDocType.TERMS) """
        Life Science Academy — Terms of Use, Payments and Refunds
        Unit 1 is free without signing in. Eligible adult learners can purchase verified Premium access to Units 2–14 for INR 299 for 365 days from activation, with no automatic renewal. Purchase is available only when checkout is enabled. Instamojo processes payment on its hosted page. The server verifies payment before granting access; screenshots and redirects alone do not establish payment. Restore with the original Google account. Internet verification is required at least every 30 days, after reboot and at expiry. Pending chapters arrive through app updates. No examination outcome is guaranteed. Content is for personal study only. Contact Support in Profile for payment and other grievances.
        $noRefund
    """.trimIndent() else if(instamojo && docType == LegalDocType.PRIVACY) """
        Life Science Academy — Privacy Notice (India)
        Google sign-in is optional for Unit 1 and supplies name, email, profile image URL and Firebase UID. Google/Firebase, Cloudflare and Instamojo process information for authentication, secure checkout, payment verification, access restoration, fraud prevention and reconciliation. Firestore stores account and transaction identifiers, membership status and expiry. Study progress and bookmarks are stored on the device. Payment information is entered on Instamojo; never share PINs, OTPs or banking passwords with us. We do not intend to sell personal data or use it for targeted advertising. Providers may process data outside India under their policies.
        Contact Support in Profile for access, correction, deletion and grievances. Payment and anti-fraud records may be retained where necessary for reconciliation or legal obligations. Account deletion may prevent restoration. Under-18 users should not create accounts. Applicable privacy and consumer rights remain unaffected.
        
        $noRefund
    """.trimIndent() else if(instamojo && docType == LegalDocType.DELETION) """
        Account & Data Deletion
        Use Profile > Delete Data to request removal of your cloud profile, legacy chapter progress and linked app account; internet and recent authentication may be necessary. Clear local learning records separately. Instamojo payment and membership records may remain where necessary for reconciliation or legal obligations. Contact Support for deletion or correction of those records. Account deletion does not itself issue a refund and may prevent access restoration.
    """.trimIndent() else if(contact && docType == LegalDocType.TERMS) """
        Life Science Academy — membership enquiry terms
        Unit 1 is free without sign-in. Units 2–14 require existing verified Premium entitlement. The planned annual membership price is INR 299 for 12 months, without automatic renewal. New purchases are unavailable in this edition. The WhatsApp link is for information only; do not send money or banking details. No entitlement is granted by contacting support. Future checkout, pricing, tax and refund terms will be disclosed before purchases become available.
        Restore existing verified access using the original Google account. Online checks are required at least every 30 days, after reboot and at expiry. Pending chapters require an app update. No examination result is guaranteed. Contact support in Profile for existing payment reconciliation, refund or grievance requests; statutory rights are not excluded.
    """.trimIndent() else if(contact && docType == LegalDocType.PRIVACY) """
        Life Science Academy — privacy notice
        Google sign-in is optional for free Unit 1. Sign-in supplies name, email, profile image URL and Firebase UID. Firestore stores account/profile information and existing membership and legacy payment records for access restoration, reconciliation and fraud prevention. Device study progress and bookmarks are local. New payment collection is disabled in this edition.
        The optional WhatsApp enquiry opens a generic draft without your account email, UID or transaction reference; you choose whether to send it. WhatsApp and Google/Firebase process information under their respective policies. Never share passwords, UPI PINs, OTPs or banking details. Contact support listed in Profile for access, correction, deletion and grievances. Legacy payment records may be retained for reconciliation and legal obligations. Under-18 users should not create accounts. External deletion request route and publisher review remain required before commercial publication.
    """.trimIndent() else if(contact && docType == LegalDocType.DELETION) """
        Account & Data Deletion
        Sign in and use Profile > Delete Data to request removal of your cloud profile, legacy chapter progress and linked app account. Internet and recent authentication may be required. Clear local learning records separately in Profile. Existing payment and membership records may remain for reconciliation or legal obligations. Contact support for correction or deletion of those records and existing payment issues. Deletion is not a refund and may prevent restoration. No new payment is accepted in this edition.
    """.trimIndent() else if(spark && docType == LegalDocType.TERMS) """
        Life Science Academy — UPI pilot terms and refunds
        Unit 1 is free. Eligible adult learners may pay INR 299 once for 12 months of access from verified activation. No automatic renewal. The UPI app must show the correct merchant and amount. Do not pay twice. Submit the bank reference; a payment screenshot or UPI app response is not proof of activation. Support verifies actual bank credit and activates access manually.
        Request assistance or refunds via the support contact in Profile. Duplicate, failed, incorrect or undelivered purchases will be investigated using the bank reference. Refunds are processed separately by the merchant; revocation or deletion does not automatically refund money. Statutory consumer remedies are not excluded.
        Restore using the original Google account. Online checks are required at least every 30 days, after reboot and at expiry. Pending chapters are added through app updates. No examination outcome is guaranteed. During the controlled pilot only invited accounts may pay. Final commercial terms and grievance process require publisher review before public checkout.
    """.trimIndent() else if(spark && docType == LegalDocType.PRIVACY) """
        Life Science Academy — UPI pilot privacy notice
        Google sign-in provides name, email, profile image URL and Firebase UID. Sign-in is optional for Unit 1. Firestore stores profile, payment request, bank reference, membership status, review and expiry records for account management and fraud prevention. Study progress and bookmarks are device-local. The UPI provider processes payment; never send PINs, OTPs or banking passwords. Optional WhatsApp support opens a draft with email, order ID and reference; you choose whether to send it. Google/Firebase and payment and messaging providers have their own privacy policies.
        Contact support via Profile for access, correction, deletion and grievances. Payment and anti-fraud records may be retained where necessary for reconciliation or legal obligations. Under-18 users should not create accounts. This pilot notice requires final publisher/legal review before commercial launch.
    """.trimIndent() else if(spark && docType == LegalDocType.DELETION) """
        Account & Data Deletion — UPI pilot
        Profile > Delete Data targets cloud profile and legacy chapter progress and the Google-linked app account. Local progress is separate and can be cleared in Profile. Payment requests, bank references and membership records may remain for reconciliation and applicable legal obligations; contact support for a deletion or correction request. Deleting the account does not automatically issue a refund and may prevent restoring access. Resolve pending payments before deletion. A final retention schedule and external request process require publisher review.
    """.trimIndent() else when (docType) {
        LegalDocType.PRIVACY -> """
            Life Science Academy — Privacy Notice (India)
            Effective for this test build: 30 November 2026.
            
            Data collected: Google sign-in supplies your name, email, profile image URL and Firebase UID. Sign-in is optional for free learning. Firestore stores account information and verified billing records when enabled; progress, bookmarks, reading position, study time, target exam and theme are stored on this device. Older builds may have stored progress in Firestore. Google Play may process purchase and transaction identifiers; the app does not collect card numbers, UPI PINs or banking passwords.
            
            Purpose: account authentication, learning features, local learning progress, purchase management, troubleshooting and protecting the service. Google/Firebase and Google Play provide these services under their own policies; data may be processed outside India. We do not intend to sell personal data or use it for targeted advertising.
            
            Your choices: you may sign out or clear device learning progress in Profile, or clear all local data through Android settings, and request account/data deletion in Profile > Delete Account & Cloud Data. Deletion requires internet and may require fresh Google sign-in. Payment records held by Google or records required by law may remain. Backups and provider retention are subject to their policies.
            
            Indian privacy rights: access, correction, erasure, withdrawal of consent and grievance redressal as applicable under the DPDP framework. This app is intended for adults preparing for postgraduate examinations; under-18 users should not create accounts until a compliant parental-consent process is available.
            
            Support: Rahul Singh Thakur, +91 7999145352, rahulthakurpatan@gmail.com, 257-B Ward No. 07, Patan, Jabalpur (M.P.) 483113, India. Formal grievance process and external deletion request page must be completed before commercial release. This is a test notice, not a claim of final legal compliance.
        """.trimIndent()
        LegalDocType.TERMS -> """
            Life Science Academy — Terms of Use, Payments and Refunds (India)
            
            This is an independent educational app for personal study. Unit 1 is free without signing in; Units 2–14 are locked until verified paid access. This test build allows plan preview but no payment. Do not purchase anything in this test version. The intended commercial plan is a single 12-month prepaid Google Play subscription with no automatic renewal; the actual price appears at checkout. Target India price: INR 299. Payment is disabled in debug builds. Verified access ends at expiry; an online entitlement check is required at least every 30 days.
            
            When paid access is launched, the actual price, tax and product terms shown by Google Play at checkout will govern the purchase, subject to applicable consumer law. Refunds may be requested through Google Play or the publisher's confirmed support channel; statutory consumer remedies are not excluded. No blanket no-refund rule applies to defective or misdescribed services. Account deletion does not automatically refund a Google Play purchase. Restore access with the original linked app account and Google Play account.
            
            Content is for your personal learning; do not resell, scrape or redistribute copyrighted material without permission. Statutory exceptions remain unaffected. Educational materials may contain errors or become outdated; no exam result or selection is guaranteed.
            
            Indian law applies without limiting mandatory consumer rights and remedies. The verified publisher identity, support address, grievance officer and complaint handling procedure must be supplied before commercial publication.
        """.trimIndent()
        LegalDocType.DISCLAIMER -> """
            Independent Educational Resource Notice
            
            Life Science Academy supports CSIR-UGC NET Life Sciences & Biotechnology and State SET preparation. It is not affiliated with or endorsed by CSIR, UGC, DBT, NTA, any university or State SET authority. Verify eligibility, syllabus, examination dates and official rules on the relevant authority's portal.
            
            The 14-unit Academy curriculum is an educational organisation of syllabus topics. Examples, diagrams and practice questions are learning aids, not official examination questions unless identified as such. No result, qualification or rank is guaranteed. Scientific or medical content is educational and not personal medical advice.
        """.trimIndent()
        LegalDocType.RIGHTS -> """
            Copyright, Academic Integrity and Accessibility
            
            Life Science Academy educational chapters and illustrations are provided for personal learning. Copyright remains with the respective rights holders; third-party references retain their original rights. Fair dealing and other statutory exceptions are unaffected. Do not submit copied material as your own research. Report suspected copyright infringement, scientific errors or accessibility barriers through the publisher's verified support channel once published.
        """.trimIndent()
        LegalDocType.DELETION -> """
            Account and Data Deletion
            
            In the app: sign in, open Profile, select Delete Data and confirm the deletion request. Internet and recent Google authentication may be necessary. Cloud profile and legacy chapter progress are targeted for deletion; local learning records are independent and can be cleared in Profile. Other locally cached data can be cleared in Android Settings > Apps > Life Science Academy > Storage. Google Play purchase history and any records required by law may remain. Manage prepaid access in Google Play separately; it does not auto-renew. A functional external deletion request link and verified support contact are required before public Play Store release.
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
