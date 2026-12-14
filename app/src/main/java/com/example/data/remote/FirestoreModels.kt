package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TargetExam(val displayName: String, val shortLabel: String) {
    CSIR_NET("CSIR-UGC NET Life Sciences", "CSIR NET"),
    MH_SET("Maharashtra SET (MH-SET)", "MH-SET"),
    GSET("Gujarat SET (GSET)", "GSET"),
    WB_SET("West Bengal SET (WB-SET)", "WB-SET"),
    K_SET("Karnataka SET (K-SET)", "K-SET"),
    TN_SET("Tamil Nadu SET (TN-SET)", "TN-SET"),
    AP_SET("Andhra Pradesh SET (AP-SET)", "AP-SET"),
    OTHER_SET("STATE SETS", "STATE SETS");

    companion object {
        fun fromWire(raw: String?): TargetExam =
            if (raw == null || raw == CSIR_NET.name) CSIR_NET else if (entries.any { it.name == raw }) OTHER_SET else CSIR_NET
    }
}

enum class SubscriptionTier(val label: String) {
    FREE("Free Sample Notes"),
    PRO("Pro Scholar");

    companion object {
        fun fromWire(raw: String?): SubscriptionTier =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class ChapterStatus(val label: String) {
    NOT_STARTED("Not Started"),
    IN_PROGRESS("In Progress"),
    MASTERED("Mastered");

    companion object {
        fun fromWire(raw: String?): ChapterStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_STARTED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Scholar",
    val email: String? = null,
    val photoUrl: String? = null,
    val targetExam: String = TargetExam.CSIR_NET.name,
    val dailyGoalMinutes: Long = 45L,
    val streakDays: Long = 0L,
    val lastStudiedChapterId: String? = null,
    val lastStudiedDateKey: String? = null,
    val githubPagesUrl: String? = DEFAULT_GITHUB_PAGES_URL,
    val subscriptionTier: String = SubscriptionTier.FREE.name,
    val subscriptionProductId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedTargetExam: TargetExam
        get() = TargetExam.fromWire(targetExam)

    val parsedTier: SubscriptionTier
        get() = SubscriptionTier.fromWire(subscriptionTier)

    val hasProAccess: Boolean
        get() = false // Legacy client-written subscription tier is not an entitlement.

    companion object {
        const val DEFAULT_GITHUB_PAGES_URL = "https://rahulthakurpatan.github.io/lifescienceacademy/"
    }
}

@Keep
@IgnoreExtraProperties
data class ChapterProgress(
    @DocumentId val chapterId: String = "",
    val unitId: Long = 1L,
    val status: String = ChapterStatus.NOT_STARTED.name,
    val scrollPercent: Long = 0L,
    val bookmarked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: ChapterStatus
        get() = ChapterStatus.fromWire(status)
}
