package com.example.data.local

import android.content.Context
import com.example.data.model.ActionItem
import com.example.data.model.CalendarRule
import com.example.data.model.GlossaryTerm
import com.example.data.model.Meeting
import com.example.data.model.MeetingCategory
import com.example.data.model.SearchMatchType
import com.example.data.model.SearchResultItem
import com.example.data.model.SpeakerProfile
import com.example.data.model.StyleSample
import com.example.data.model.SummaryStatus
import com.example.data.model.TranscriptSegment
import com.example.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

class SorokRepository(
    private val context: Context,
    private val dao: SorokDao,
    val crypto: CryptoManager
) {

    val categoriesFlow: Flow<List<MeetingCategory>> = dao.observeCategories().map { list ->
        list.map { it.toDomain() }
    }

    val speakersFlow: Flow<List<SpeakerProfile>> = dao.observeSpeakers().map { list ->
        list.map { it.toDomain() }
    }

    val glossaryFlow: Flow<List<GlossaryTerm>> = dao.observeGlossary().map { list ->
        list.map { it.toDomain() }
    }

    val styleSamplesFlow: Flow<List<StyleSample>> = dao.observeStyleSamples().map { list ->
        list.map { it.toDomain() }
    }

    val calendarRulesFlow: Flow<List<CalendarRule>> = dao.observeCalendarRules().map { list ->
        list.map { it.toDomain() }
    }

    val meetingsFlow: Flow<List<Meeting>> = dao.observeMeetings().map { list ->
        list.map { it.toDomain() }
    }

    val allActionItemsFlow: Flow<List<ActionItem>> = dao.observeAllActionItems().map { list ->
        list.map { it.toDomain() }
    }

    fun observeMeeting(meetingId: Long): Flow<Meeting?> =
        dao.observeMeetingById(meetingId).map { it?.toDomain() }

    fun observeSegments(meetingId: Long): Flow<List<TranscriptSegment>> =
        dao.observeSegmentsForMeeting(meetingId).map { list -> list.map { it.toDomain() } }

    fun observeActionItems(meetingId: Long): Flow<List<ActionItem>> =
        dao.observeActionItemsForMeeting(meetingId).map { list -> list.map { it.toDomain() } }

    /**
     * Seeds default structural categories and an initial calendar keyword rule once on first launch.
     * Deliberately never seeds fake meeting records.
     */
    suspend fun ensureInitialDefaults() = withContext(Dispatchers.IO) {
        if (dao.getCategoryCount() == 0) {
            val weeklyId = dao.insertCategory(
                MeetingCategoryEntity(
                    name = "주간 업무",
                    colorHex = 0xFF214E3FL,
                    templateSectionsCsv = "핵심 안건|진행 현황|주요 결정사항|담당자별 액션 아이템"
                )
            )
            dao.insertCategory(
                MeetingCategoryEntity(
                    name = "기획 · 제품",
                    colorHex = 0xFFC84B31L,
                    templateSectionsCsv = "기획 배경|논의 포인트|확정 스펙|후속 과제"
                )
            )
            dao.insertCategory(
                MeetingCategoryEntity(
                    name = "1:1 미팅",
                    colorHex = 0xFF2E5E82L,
                    templateSectionsCsv = "최근 성과|어려움 및 지원 사항|다음 목표"
                )
            )
            dao.insertCategory(
                MeetingCategoryEntity(
                    name = "고객 · 외부",
                    colorHex = 0xFF8C5A2BL,
                    templateSectionsCsv = "고객 요구사항|제안 및 합의 내용|일정 및 팔로업"
                )
            )
            if (dao.getCalendarRuleCount() == 0) {
                dao.insertCalendarRule(
                    CalendarRuleEntity(
                        keyword = "[회의]",
                        categoryId = weeklyId,
                        autoStartEnabled = true,
                        leadMinutes = 0
                    )
                )
                dao.insertCalendarRule(
                    CalendarRuleEntity(
                        keyword = "주간",
                        categoryId = weeklyId,
                        autoStartEnabled = true,
                        leadMinutes = 0
                    )
                )
            }
        }
    }

    // --- Categories ---
    suspend fun addCategory(name: String, colorHex: Long, sections: List<String>): Long =
        withContext(Dispatchers.IO) {
            dao.insertCategory(
                MeetingCategoryEntity(
                    name = name.trim(),
                    colorHex = colorHex,
                    templateSectionsCsv = sections.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("|")
                )
            )
        }

    suspend fun deleteCategory(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteCategory(id)
    }

    // --- Speakers ---
    suspend fun upsertSpeaker(profile: SpeakerProfile): Long = withContext(Dispatchers.IO) {
        val vecString = profile.voiceVector.joinToString(",")
        val entity = SpeakerProfileEntity(
            id = profile.id,
            name = profile.name.trim(),
            role = profile.role.trim(),
            colorHex = profile.colorHex,
            sampleCount = profile.sampleCount,
            encryptedVoiceVector = if (vecString.isNotEmpty()) crypto.encryptString(vecString) else "",
            updatedAt = System.currentTimeMillis()
        )
        dao.insertSpeaker(entity)
    }

    suspend fun getSpeakersOnce(): List<SpeakerProfile> = withContext(Dispatchers.IO) {
        dao.getSpeakersOnce().map { it.toDomain() }
    }

    suspend fun deleteSpeaker(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteSpeaker(id)
    }

    // --- Glossary ---
    suspend fun addGlossaryTerm(term: String, aliases: List<String>, description: String): Long =
        withContext(Dispatchers.IO) {
            dao.insertGlossaryTerm(
                GlossaryTermEntity(
                    term = term.trim(),
                    aliasesCsv = aliases.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("|"),
                    description = description.trim()
                )
            )
        }

    suspend fun getGlossaryOnce(): List<GlossaryTerm> = withContext(Dispatchers.IO) {
        dao.getGlossaryOnce().map { it.toDomain() }
    }

    suspend fun deleteGlossaryTerm(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteGlossaryTerm(id)
    }

    /**
     * Replaces registered alias/misrecognition variants with canonical domain terms.
     */
    fun applyGlossaryNormalization(rawText: String, glossary: List<GlossaryTerm>): String {
        var result = rawText
        for (item in glossary) {
            for (alias in item.aliases) {
                if (alias.isNotBlank() && result.contains(alias, ignoreCase = true)) {
                    result = result.replace(alias, item.term, ignoreCase = true)
                }
            }
        }
        return result
    }

    // --- Style Samples (Existing Meeting Minutes Analysis) ---
    suspend fun importExistingMinutesStyle(title: String, rawMinutesText: String): Long =
        withContext(Dispatchers.IO) {
            val cleaned = rawMinutesText.trim()
            val tone = detectWritingTone(cleaned)
            val sections = detectSectionHeadings(cleaned)
            val excerpt = cleaned.take(1200)
            dao.insertStyleSample(
                StyleSampleEntity(
                    title = title.trim().ifEmpty { "기존 회의록 패턴" },
                    toneStyle = tone,
                    detectedSectionsCsv = sections.joinToString("|"),
                    encryptedExcerpt = crypto.encryptString(excerpt),
                    createdAt = System.currentTimeMillis()
                )
            )
        }

    suspend fun getStyleSamplesOnce(): List<StyleSample> = withContext(Dispatchers.IO) {
        dao.getStyleSamplesOnce().map { it.toDomain() }
    }

    suspend fun deleteStyleSample(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteStyleSample(id)
    }

    private fun detectWritingTone(text: String): String {
        val bulletLines = text.lines().count { line ->
            val t = line.trim()
            t.startsWith("-") || t.startsWith("•") || t.startsWith("*") || Regex("^\\d+\\.").containsMatchIn(t)
        }
        val nominalEndings = Regex("(함|됨|음|임|예정|필요|확정)[.!?]?\\s*$", RegexOption.MULTILINE).findAll(text).count()
        val politeEndings = Regex("(습니다|합니다|해요|세요|드립니다)[.!?]?\\s*$", RegexOption.MULTILINE).findAll(text).count()

        return when {
            bulletLines >= 3 && nominalEndings >= politeEndings -> "개조식 명사형 보고체 (~함, ~예정)"
            politeEndings > nominalEndings -> "정중한 경어체 서술형 (~합니다, ~습니다)"
            bulletLines >= 3 -> "항목 중심 간결 요약체"
            else -> "실무 보고서 문체"
        }
    }

    private fun detectSectionHeadings(text: String): List<String> {
        val detected = mutableListOf<String>()
        for (line in text.lines()) {
            val t = line.trim()
            if (t.length in 2..36) {
                when {
                    t.startsWith("#") -> detected.add(t.trimStart('#').trim())
                    t.startsWith("[") && t.contains("]") -> detected.add(t.substringAfter("[").substringBefore("]").trim())
                    t.startsWith("■") || t.startsWith("▶") || t.startsWith("●") -> detected.add(t.drop(1).trim())
                    t.endsWith(":") -> detected.add(t.dropLast(1).trim())
                }
            }
        }
        return detected.filter { it.isNotBlank() }.distinct().take(6)
            .ifEmpty { listOf("회의 개요", "주요 논의", "결정사항", "액션 아이템") }
    }

    // --- Calendar Rules ---
    suspend fun addCalendarRule(keyword: String, categoryId: Long?, autoStart: Boolean): Long =
        withContext(Dispatchers.IO) {
            dao.insertCalendarRule(
                CalendarRuleEntity(
                    keyword = keyword.trim(),
                    categoryId = categoryId,
                    autoStartEnabled = autoStart,
                    leadMinutes = 0
                )
            )
        }

    suspend fun toggleCalendarRule(rule: CalendarRule, enabled: Boolean) = withContext(Dispatchers.IO) {
        dao.updateCalendarRule(
            CalendarRuleEntity(
                id = rule.id,
                keyword = rule.keyword,
                categoryId = rule.categoryId,
                autoStartEnabled = enabled,
                leadMinutes = rule.leadMinutes
            )
        )
    }

    suspend fun deleteCalendarRule(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteCalendarRule(id)
    }

    // --- Meetings & Segments & Action Items ---
    suspend fun saveCompleteMeeting(
        meeting: Meeting,
        segments: List<TranscriptSegment>,
        actionItems: List<ActionItem>
    ): Long = withContext(Dispatchers.IO) {
        val meetingId = dao.insertMeeting(meeting.toEntity())
        if (segments.isNotEmpty()) {
            dao.insertSegments(segments.map { it.copy(meetingId = meetingId).toEntity() })
        }
        if (actionItems.isNotEmpty()) {
            dao.insertActionItems(actionItems.map { it.copy(meetingId = meetingId).toEntity() })
        }
        meetingId
    }

    suspend fun updateMeetingSummary(
        meetingId: Long,
        summaryText: String,
        decisions: List<String>,
        keywords: List<String>,
        status: SummaryStatus,
        newActionItems: List<ActionItem>? = null
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getMeetingByIdOnce(meetingId) ?: return@withContext
        val updated = existing.copy(
            summaryStatus = status.name,
            encryptedSummary = crypto.encryptString(summaryText),
            encryptedDecisionsJson = crypto.encryptString(encodeStringList(decisions)),
            encryptedKeywordsJson = crypto.encryptString(encodeStringList(keywords))
        )
        dao.updateMeeting(updated)
        if (newActionItems != null) {
            dao.deleteActionItemsForMeeting(meetingId)
            if (newActionItems.isNotEmpty()) {
                dao.insertActionItems(newActionItems.map { it.copy(meetingId = meetingId).toEntity() })
            }
        }
    }

    suspend fun getMeetingWithSegmentsOnce(meetingId: Long): Pair<Meeting, List<TranscriptSegment>>? =
        withContext(Dispatchers.IO) {
            val meeting = dao.getMeetingByIdOnce(meetingId)?.toDomain() ?: return@withContext null
            val segments = dao.getSegmentsForMeetingOnce(meetingId).map { it.toDomain() }
            meeting to segments
        }

    suspend fun getQueuedAiMeetingsOnce(): List<Meeting> = withContext(Dispatchers.IO) {
        dao.getQueuedAiMeetingsOnce().map { it.toDomain() }
    }

    suspend fun updateSegment(segment: TranscriptSegment) = withContext(Dispatchers.IO) {
        dao.updateSegment(segment.toEntity())
    }

    suspend fun addActionItem(meetingId: Long, task: String, assignee: String, dueDate: String) =
        withContext(Dispatchers.IO) {
            dao.insertActionItem(
                ActionItem(
                    meetingId = meetingId,
                    task = task.trim(),
                    assignee = assignee.trim().ifEmpty { "미지정" },
                    dueDate = dueDate.trim().ifEmpty { "추후 협의" },
                    isCompleted = false
                ).toEntity()
            )
        }

    suspend fun toggleActionItem(item: ActionItem) = withContext(Dispatchers.IO) {
        dao.updateActionItem(item.copy(isCompleted = !item.isCompleted).toEntity())
    }

    suspend fun deleteActionItem(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteActionItem(id)
    }

    suspend fun deleteMeeting(meetingId: Long) = withContext(Dispatchers.IO) {
        val existing = dao.getMeetingByIdOnce(meetingId)
        existing?.audioFilePath?.let { path ->
            runCatching {
                val baseDir = File(context.filesDir, "encrypted_audio").canonicalFile
                val targetFile = File(path).canonicalFile
                if (targetFile.path.startsWith(baseDir.path + File.separator)) {
                    targetFile.delete()
                }
            }
        }
        dao.deleteMeeting(meetingId)
    }

    fun saveEncryptedAudioBytes(meetingStamp: Long, pcmBytes: ByteArray): String? {
        if (pcmBytes.isEmpty()) return null
        val dir = File(context.filesDir, "encrypted_audio")
        val target = File(dir, "sorok_$meetingStamp.enc")
        return if (crypto.encryptBytesToFile(pcmBytes, target)) target.absolutePath else null
    }

    /**
     * Full-text search across decrypted meeting titles, decisions, summaries, transcripts, and action items.
     */
    fun searchMeetingsFlow(query: String, onlyDecisions: Boolean): Flow<List<SearchResultItem>> {
        val normalized = query.trim().lowercase()
        return combine(
            meetingsFlow,
            categoriesFlow,
            dao.observeAllSegments().map { list -> list.map { it.toDomain() } },
            allActionItemsFlow
        ) { meetings, categories, segments, actionItems ->
            val catMap = categories.associateBy { it.id }
            val meetingMap = meetings.associateBy { it.id }
            val results = mutableListOf<SearchResultItem>()

            if (normalized.isEmpty()) {
                if (onlyDecisions) {
                    meetings.forEach { m ->
                        val catName = catMap[m.categoryId]?.name ?: "일반"
                        m.decisions.forEach { decision ->
                            results.add(
                                SearchResultItem(
                                    meetingId = m.id,
                                    meetingTitle = m.title,
                                    categoryName = catName,
                                    startedAt = m.startedAt,
                                    matchType = SearchMatchType.DECISION,
                                    snippet = decision
                                )
                            )
                        }
                    }
                }
                return@combine results
            }

            meetings.forEach { m ->
                val catName = catMap[m.categoryId]?.name ?: "일반"
                m.decisions.filter { it.lowercase().contains(normalized) }.forEach { dec ->
                    results.add(
                        SearchResultItem(
                            meetingId = m.id,
                            meetingTitle = m.title,
                            categoryName = catName,
                            startedAt = m.startedAt,
                            matchType = SearchMatchType.DECISION,
                            snippet = dec
                        )
                    )
                }
                if (!onlyDecisions) {
                    if (m.title.lowercase().contains(normalized) ||
                        m.keywords.any { it.lowercase().contains(normalized) }
                    ) {
                        results.add(
                            SearchResultItem(
                                meetingId = m.id,
                                meetingTitle = m.title,
                                categoryName = catName,
                                startedAt = m.startedAt,
                                matchType = SearchMatchType.TITLE,
                                snippet = m.keywords.joinToString(" · ").ifEmpty { m.summaryText.take(100) }
                            )
                        )
                    }
                    if (m.summaryText.lowercase().contains(normalized)) {
                        results.add(
                            SearchResultItem(
                                meetingId = m.id,
                                meetingTitle = m.title,
                                categoryName = catName,
                                startedAt = m.startedAt,
                                matchType = SearchMatchType.SUMMARY,
                                snippet = extractSnippet(m.summaryText, normalized)
                            )
                        )
                    }
                }
            }

            if (!onlyDecisions) {
                actionItems.forEach { action ->
                    val m = meetingMap[action.meetingId] ?: return@forEach
                    if (action.task.lowercase().contains(normalized) ||
                        action.assignee.lowercase().contains(normalized)
                    ) {
                        results.add(
                            SearchResultItem(
                                meetingId = m.id,
                                meetingTitle = m.title,
                                categoryName = catMap[m.categoryId]?.name ?: "일반",
                                startedAt = m.startedAt,
                                matchType = SearchMatchType.ACTION_ITEM,
                                snippet = "${action.task} (${action.assignee} · ${action.dueDate})"
                            )
                        )
                    }
                }

                segments.forEach { seg ->
                    val m = meetingMap[seg.meetingId] ?: return@forEach
                    if (seg.text.lowercase().contains(normalized) ||
                        seg.speakerName.lowercase().contains(normalized) ||
                        seg.memo.lowercase().contains(normalized)
                    ) {
                        results.add(
                            SearchResultItem(
                                meetingId = m.id,
                                meetingTitle = m.title,
                                categoryName = catMap[m.categoryId]?.name ?: "일반",
                                startedAt = m.startedAt,
                                matchType = SearchMatchType.TRANSCRIPT,
                                snippet = "${seg.speakerName}: ${extractSnippet(seg.text, normalized)}",
                                timestampMillis = seg.offsetMillis
                            )
                        )
                    }
                }
            }

            results.sortedByDescending { it.startedAt }.take(80)
        }
    }

    private fun extractSnippet(fullText: String, queryLower: String): String {
        val idx = fullText.lowercase().indexOf(queryLower)
        if (idx < 0) return fullText.take(120)
        val start = maxOf(0, idx - 32)
        val end = minOf(fullText.length, idx + queryLower.length + 68)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < fullText.length) "…" else ""
        return prefix + fullText.substring(start, end).replace("\n", " ") + suffix
    }

    // --- Mapping helpers ---
    private fun MeetingCategoryEntity.toDomain() = MeetingCategory(
        id = id,
        name = name,
        colorHex = colorHex,
        templateSections = templateSectionsCsv.split("|").filter { it.isNotBlank() }
    )

    private fun SpeakerProfileEntity.toDomain(): SpeakerProfile {
        val rawVec = crypto.decryptString(encryptedVoiceVector)
        val floats = if (rawVec.isBlank()) emptyList() else {
            rawVec.split(",").mapNotNull { it.toFloatOrNull() }
        }
        return SpeakerProfile(
            id = id,
            name = name,
            role = role,
            colorHex = colorHex,
            sampleCount = sampleCount,
            voiceVector = floats,
            updatedAt = updatedAt
        )
    }

    private fun GlossaryTermEntity.toDomain() = GlossaryTerm(
        id = id,
        term = term,
        aliases = aliasesCsv.split("|").filter { it.isNotBlank() },
        description = description
    )

    private fun StyleSampleEntity.toDomain() = StyleSample(
        id = id,
        title = title,
        toneStyle = toneStyle,
        detectedSections = detectedSectionsCsv.split("|").filter { it.isNotBlank() },
        excerpt = crypto.decryptString(encryptedExcerpt),
        createdAt = createdAt
    )

    private fun CalendarRuleEntity.toDomain() = CalendarRule(
        id = id,
        keyword = keyword,
        categoryId = categoryId,
        autoStartEnabled = autoStartEnabled,
        leadMinutes = leadMinutes
    )

    private fun MeetingEntity.toDomain() = Meeting(
        id = id,
        title = title,
        categoryId = categoryId,
        startedAt = startedAt,
        endedAt = endedAt,
        durationSeconds = durationSeconds,
        calendarEventId = calendarEventId,
        audioFilePath = audioFilePath,
        summaryStatus = runCatching { SummaryStatus.valueOf(summaryStatus) }
            .getOrDefault(SummaryStatus.LOCAL_ONLY),
        summaryText = crypto.decryptString(encryptedSummary),
        decisions = decodeStringList(crypto.decryptString(encryptedDecisionsJson)),
        keywords = decodeStringList(crypto.decryptString(encryptedKeywordsJson)),
        isEncrypted = isEncrypted
    )

    private fun Meeting.toEntity() = MeetingEntity(
        id = id,
        title = title,
        categoryId = categoryId,
        startedAt = startedAt,
        endedAt = endedAt,
        durationSeconds = durationSeconds,
        calendarEventId = calendarEventId,
        audioFilePath = audioFilePath,
        summaryStatus = summaryStatus.name,
        encryptedSummary = crypto.encryptString(summaryText),
        encryptedDecisionsJson = crypto.encryptString(encodeStringList(decisions)),
        encryptedKeywordsJson = crypto.encryptString(encodeStringList(keywords)),
        isEncrypted = isEncrypted
    )

    private fun TranscriptSegmentEntity.toDomain() = TranscriptSegment(
        id = id,
        meetingId = meetingId,
        offsetMillis = offsetMillis,
        speakerId = speakerId,
        speakerName = speakerName,
        confidence = confidence,
        text = crypto.decryptString(encryptedText),
        isBookmarked = isBookmarked,
        isHighlighted = isHighlighted,
        memo = crypto.decryptString(encryptedMemo)
    )

    private fun TranscriptSegment.toEntity() = TranscriptSegmentEntity(
        id = id,
        meetingId = meetingId,
        offsetMillis = offsetMillis,
        speakerId = speakerId,
        speakerName = speakerName,
        confidence = confidence,
        encryptedText = crypto.encryptString(text),
        isBookmarked = isBookmarked,
        isHighlighted = isHighlighted,
        encryptedMemo = crypto.encryptString(memo)
    )

    private fun ActionItemEntity.toDomain() = ActionItem(
        id = id,
        meetingId = meetingId,
        task = crypto.decryptString(encryptedTask),
        assignee = assignee,
        dueDate = dueDate,
        isCompleted = isCompleted
    )

    private fun ActionItem.toEntity() = ActionItemEntity(
        id = id,
        meetingId = meetingId,
        encryptedTask = crypto.encryptString(task),
        assignee = assignee,
        dueDate = dueDate,
        isCompleted = isCompleted
    )

    private fun encodeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun decodeStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }
}
