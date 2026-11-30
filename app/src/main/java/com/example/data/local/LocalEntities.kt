package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "units")
data class UnitEntity(
    @PrimaryKey val unitId: Int,
    val code: String,
    val title: String,
    val shortTitle: String,
    val weightage: String,
    val isFree: Boolean
)

@Entity(
    tableName = "subunits",
    foreignKeys = [
        ForeignKey(
            entity = UnitEntity::class,
            parentColumns = ["unitId"],
            childColumns = ["unitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("unitId")]
)
data class SubunitEntity(
    @PrimaryKey val subunitId: String,
    val unitId: Int,
    val code: String,
    val title: String,
    val orderIndex: Int
)

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = UnitEntity::class,
            parentColumns = ["unitId"],
            childColumns = ["unitId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SubunitEntity::class,
            parentColumns = ["subunitId"],
            childColumns = ["subunitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("unitId"), Index("subunitId")]
)
data class ChapterEntity(
    @PrimaryKey val chapterId: String,
    val unitId: Int,
    val subunitId: String,
    val unitCode: String,
    val subunitCode: String,
    val subunitTitle: String,
    val title: String,
    val summary: String,
    val estimatedMinutes: Int,
    val assetPath: String,
    val remoteRelativePath: String,
    val htmlContent: String,
    val searchablePlainText: String,
    val orderIndex: Int,
    val syncedFromRemote: Boolean,
    val lastUpdatedEpochMs: Long
)
