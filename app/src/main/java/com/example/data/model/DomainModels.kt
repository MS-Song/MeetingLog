package com.example.data.model

enum class SummaryStatus {
    LOCAL_ONLY,
    QUEUED_FOR_AI,
    AI_ENHANCED
}

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AiProviderMode {
    FIREBASE_AI,
    CUSTOM_API_KEY,
    LOCAL_ONLY
}

data class MeetingCategory(
    val id: Long = 0,
    val name: String,
    val colorHex: Long,
    val templateSections: List<String>
)

data class SpeakerProfile(
    val id: Long = 0,
    val name: String,
    val role: String,
    val colorHex: Long,
    val sampleCount: Int = 0,
    val voiceVector: List<Float> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class GlossaryTerm(
    val id: Long = 0,
    val term: String,
    val aliases: List<String>,
    val description: String
)

data class StyleSample(
    val id: Long = 0,
    val title: String,
    val toneStyle: String,
    val detectedSections: List<String>,
    val excerpt: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class CalendarRule(
    val id: Long = 0,
    val keyword: String,
    val categoryId: Long?,
    val autoStartEnabled: Boolean = true,
    val leadMinutes: Int = 0
)

data class Meeting(
    val id: Long = 0,
    val title: String,
    val categoryId: Long?,
    val startedAt: Long,
    val endedAt: Long?,
    val durationSeconds: Int,
    val calendarEventId: String? = null,
    val audioFilePath: String? = null,
    val summaryStatus: SummaryStatus = SummaryStatus.LOCAL_ONLY,
    val summaryText: String = "",
    val decisions: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val isEncrypted: Boolean = true
)

data class TranscriptSegment(
    val id: Long = 0,
    val meetingId: Long,
    val offsetMillis: Long,
    val speakerId: Long?,
    val speakerName: String,
    val confidence: Float = 0f,
    val text: String,
    val isBookmarked: Boolean = false,
    val isHighlighted: Boolean = false,
    val memo: String = ""
)

data class ActionItem(
    val id: Long = 0,
    val meetingId: Long,
    val task: String,
    val assignee: String,
    val dueDate: String,
    val isCompleted: Boolean = false
)

data class CalendarEventMatch(
    val eventId: String,
    val title: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val matchedRuleKeyword: String,
    val matchedCategoryId: Long?,
    val autoStartEnabled: Boolean
)

enum class SearchMatchType {
    TITLE,
    DECISION,
    SUMMARY,
    TRANSCRIPT,
    ACTION_ITEM
}

data class SearchResultItem(
    val meetingId: Long,
    val meetingTitle: String,
    val categoryName: String,
    val startedAt: Long,
    val matchType: SearchMatchType,
    val snippet: String,
    val timestampMillis: Long? = null
)
