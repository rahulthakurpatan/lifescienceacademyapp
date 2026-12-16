package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Switch
import com.example.reminders.StudyReminders
import com.onesignal.OneSignal
import com.example.ui.components.PremiumPriceChip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.TargetExam
import com.example.data.remote.UserProfile
import com.example.ui.components.LegalDocType
import com.example.ui.components.LegalDocumentDialog
import com.example.ui.components.OfflineReadyChip
import com.example.ui.components.ScholarPaperCard
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.AcademyUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileComplianceScreen(
    uiState: AcademyUiState,
    onSelectTargetExam: (TargetExam) -> Unit,
    onSelectDailyGoal: (Int) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onOpenProPaywall: () -> Unit,
    onRestorePurchases: () -> Unit,
    onSignIn: () -> Unit,
    onClearLocalProgress: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccountConfirmed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profile = uiState.profile
    val hasPro = uiState.billingState.activePlayProductId != null

    var confirmClearLocal by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocType?>(null) }
    var showDeleteConfirmStep1 by remember { mutableStateOf(false) }
    var showDeleteConfirmStep2 by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("profile_screen_list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "ACCOUNT & COMPLIANCE",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = "Scholar Profile",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // 1. User Identity Card
        item {
            ScholarPaperCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!profile?.photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = profile?.photoUrl,
                            contentDescription = "Google profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = "Profile avatar",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile?.displayName ?: if (uiState.signedIn) "Life Science Scholar" else "Guest Scholar",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!profile?.email.isNullOrBlank()) {
                            Text(
                                text = profile?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (hasPro) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            }
                        ) {
                            Text(
                                text = if (hasPro) "PRO SCHOLAR · ALL 14 UNITS" else "FREE SAMPLE · DNA REPLICATION",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasPro) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!uiState.signedIn) Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text("Sign in with Google") }
                Text("Learning progress is stored on this device, independent of login.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { confirmClearLocal = true }) { Text("Clear device learning progress") }
            }
        }
        if (uiState.signedIn) item {
            ReminderPreference()
        }
        item {
            PushNotificationPreference()
        }
        // 2. Subscription Management (Google Play Billing)
        item {
            ScholarPaperCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WorkspacePremium,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = "12-Month Premium Access",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = if (hasPro) {
                            "Verified access until ${java.text.DateFormat.getDateInstance().format(java.util.Date(uiState.billingState.expiryMs ?: 0L))}."
                        } else {
                            if (com.example.BuildConfig.SPARK_CONTACT_ONLY) "Explore the free DNA Replication sample. Contact us for complete 14-unit access." else "Explore the free DNA Replication sample. Pay once for 12 months of complete syllabus access. No automatic renewal."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if(com.example.BuildConfig.SPARK_MANUAL_UPI && !hasPro) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){PremiumPriceChip();Text("12 months")}
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (com.example.BuildConfig.DEBUG || com.example.BuildConfig.SPARK_MANUAL_UPI) {
                                    onOpenProPaywall()
                                } else if (hasPro) {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://play.google.com/store/account/subscriptions")
                                    )
                                    runCatching { context.startActivity(intent) }
                                } else {
                                    onOpenProPaywall()
                                }
                            },
                            modifier = Modifier.testTag("profile_subscription_button")
                        ) {
                            Text(if (hasPro && !com.example.BuildConfig.DEBUG && !com.example.BuildConfig.SPARK_MANUAL_UPI) "Manage in Play Store" else if(com.example.BuildConfig.SPARK_MANUAL_UPI) "All Benefits & Plan" else "Membership Details")
                        }
                        OutlinedButton(
                            onClick = onRestorePurchases,
                            modifier = Modifier.testTag("profile_restore_button")
                        ) {
                            Text("Restore")
                        }
                    }
                }
            }
        }

        // 3. Target Exam & Daily Study Goal
        item {
            ScholarPaperCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Target Examination",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(TargetExam.CSIR_NET, TargetExam.OTHER_SET).forEach { exam ->
                            FilterChip(
                                selected = uiState.preferences.targetExam == exam,
                                onClick = { onSelectTargetExam(exam) },
                                label = { Text(exam.shortLabel, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Daily Study Goal",
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 45, 60, 90, 120).forEach { mins ->
                            FilterChip(
                                selected = uiState.preferences.dailyGoalMinutes == mins,
                                onClick = { onSelectDailyGoal(mins) },
                                label = { Text("${mins}m", style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Reading Theme",
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.preferences.themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Native Offline Bundle & Optional One-Time Import
        item {
            ScholarPaperCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Complete Study Notes",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OfflineReadyChip()
                    }
                    Text(
                        text = "Study offline with detailed explanations, diagrams, practice questions and revision aids across the 14-unit curriculum.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            ScholarPaperCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Contact & Support", style = MaterialTheme.typography.titleLarge)
                    Text("Your Support Manager", style = MaterialTheme.typography.labelMedium)
                    Text("Rahul Singh Thakur", style = MaterialTheme.typography.titleMedium)
                    Text("Life Science Academy – CSIR NET and All State SETs")
                    Text("+91 7999145352")
                    Text("rahulthakurpatan@gmail.com")
                    Text("257-B, Ward No. 07, Patan, Jabalpur (M.P.) 483113, India")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+917999145352"))) } }) { Text("Call Support") }
                        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:rahulthakurpatan@gmail.com"))) } }) { Text("Email") }
                    }
                }
            }
        }
        // 5. Legal & Play Store Compliance Hub
        item {
            ScholarPaperCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if(com.example.BuildConfig.SPARK_MANUAL_UPI) "Legal & Payment Information" else "Legal & Play Store Compliance",
                        style = MaterialTheme.typography.titleMedium
                    )
                    LegalActionRow(
                        icon = Icons.Filled.Policy,
                        label = "Privacy Policy",
                        testTag = "profile_privacy_button",
                        onClick = { activeLegalDoc = LegalDocType.PRIVACY }
                    )
                    LegalActionRow(
                        icon = Icons.Filled.Gavel,
                        label = "Terms & Conditions",
                        testTag = "profile_terms_button",
                        onClick = { activeLegalDoc = LegalDocType.TERMS }
                    )
                    LegalActionRow(
                        icon = Icons.Filled.Info,
                        label = "CSIR NET / State SET Non-Affiliation Notice",
                        testTag = "profile_disclaimer_button",
                        onClick = { activeLegalDoc = LegalDocType.DISCLAIMER }
                    )

                    LegalActionRow(
                        icon = Icons.Filled.Info,
                        label = "Copyright & Academic Integrity",
                        testTag = "profile_copyright_button",
                        onClick = { activeLegalDoc = LegalDocType.RIGHTS }
                    )
                    LegalActionRow(
                        icon = Icons.Filled.Info,
                        label = "Account & Data Deletion Policy",
                        testTag = "profile_deletion_policy_button",
                        onClick = { activeLegalDoc = LegalDocType.DELETION }
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )

                    if (uiState.signedIn) Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                        Button(
                            onClick = { showDeleteConfirmStep1 = true },
                            enabled = !uiState.isDeletingAccount,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("delete_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (uiState.isDeletingAccount) "Deleting..." else "Delete Data")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    activeLegalDoc?.let { doc ->
        LegalDocumentDialog(docType = doc, onDismiss = { activeLegalDoc = null })
    }

    if (confirmClearLocal) AlertDialog(onDismissRequest = { confirmClearLocal = false }, title = { Text("Clear local progress?") }, text = { Text("This deletes study progress and bookmarks on this device.") }, confirmButton = { TextButton(onClick = { confirmClearLocal = false; onClearLocalProgress() }) { Text("Clear") } }, dismissButton = { TextButton(onClick = { confirmClearLocal = false }) { Text("Cancel") } })

    if (showDeleteConfirmStep1) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmStep1 = false },
            title = { Text("Delete Account & Cloud Progress?") },
            text = {
                Text(
                    "This will permanently delete your profile, chapter mastery records, study streak, and bookmarks from Cloud Firestore. Prepaid access does not auto-renew. Local learning data is separate and can be cleared from Profile."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmStep1 = false
                        showDeleteConfirmStep2 = true
                    }
                ) {
                    Text("Continue", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmStep1 = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirmStep2) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmStep2 = false },
            title = { Text("Final Confirmation") },
            text = {
                Text("This action cannot be undone. Erase all cloud account data and sign out now?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmStep2 = false
                        onDeleteAccountConfirmed()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Permanently Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmStep2 = false }) {
                    Text("Keep Account")
                }
            }
        )
    }
}

@Composable
private fun LegalActionRow(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}


@Composable
private fun ReminderPreference() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(StudyReminders.enabled(context) && StudyReminders.permitted(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        StudyReminders.setEnabled(context, granted)
        enabled = granted && StudyReminders.permitted(context)
    }
    ScholarPaperCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Study & membership reminders", style = MaterialTheme.typography.titleMedium)
                    Text("Quiet reminders at most once every two days, only when you have not opened the app.",
                        style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = { value ->
                    if (!value) {
                        StudyReminders.setEnabled(context, false)
                        enabled = false
                    } else if (Build.VERSION.SDK_INT >= 33 && !StudyReminders.permitted(context)) {
                        StudyReminders.markPrompted(context)
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        StudyReminders.setEnabled(context, true)
                        enabled = StudyReminders.permitted(context)
                    }
                })
            }
            if (!StudyReminders.permitted(context)) TextButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
            }) { Text("Android notification settings") }
        }
    }
}


@Composable
private fun PushNotificationPreference() {
    val notificationScope = rememberCoroutineScope()
    ScholarPaperCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Life Science Academy notifications", style = MaterialTheme.typography.titleMedium)
            Text(
                "Receive important course updates and study announcements. You can change this anytime in Android notification settings.",
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = { notificationScope.launch { OneSignal.Notifications.requestPermission(false) } }) {
                Text("Enable push notifications")
            }
        }
    }
}
