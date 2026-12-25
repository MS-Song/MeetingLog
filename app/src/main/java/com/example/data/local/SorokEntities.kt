package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "meeting_categories")
data class MeetingCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: Long,
    val templateSectionsCsv: String
)

@Entity(tableName = "speaker_profiles")
data class SpeakerProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: String,
    val colorHex: Long,
    val sampleCount: Int,
    val encryptedVoiceVector: String,
    val updatedAt: Long
)

@Entity(tableName = "glossary_terms")
data class GlossaryTermEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    val aliasesCsv: String,
    val description: String
)

@Entity(tableName = "style_samples")
data class StyleSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val toneStyle: String,
    val detectedSectionsCsv: String,
    val encryptedExcerpt: String,
    val createdAt: Long
)

@Entity(tableName = "calendar_rules")
data class CalendarRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val categoryId: Long?,
    val autoStartEnabled: Boolean,
    val leadMinutes: Int
)

@Entity(tableName = "meetings")
data class MeetingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val categoryId: Long?,
    val startedAt: Long,
    val endedAt: Long?,
    val durationSeconds: Int,
    val calendarEventId: String?,
    val audioFilePath: String?,
    val summaryStatus: String,
    val encryptedSummary: String,
    val encryptedDecisionsJson: String,
    val encryptedKeywordsJson: String,
    val isEncrypted: Boolean = true
)

@Entity(
    tableName = "transcript_segments",
    foreignKeys = [
        ForeignKey(
            entity = MeetingEntity::class,
            parentColumns = ["id"],
            childColumns = ["meetingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("meetingId")]
)
data class TranscriptSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meetingId: Long,
    val offsetMillis: Long,
    val speakerId: Long?,
    val speakerName: String,
    val confidence: Float,
    val encryptedText: String,
    val isBookmarked: Boolean,
    val isHighlighted: Boolean,
    val encryptedMemo: String
)

@Entity(
    tableName = "action_items",
    foreignKeys = [
        ForeignKey(
            entity = MeetingEntity::class,
            parentColumns = ["id"],
            childColumns = ["meetingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("meetingId")]
)
data class ActionItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meetingId: Long,
    val encryptedTask: String,
    val assignee: String,
    val dueDate: String,
    val isCompleted: Boolean
)
