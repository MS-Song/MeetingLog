package com.example.ai

import com.example.data.model.ActionItem
import com.example.data.model.GlossaryTerm
import com.example.data.model.MeetingCategory
import com.example.data.model.StyleSample
import com.example.data.model.TranscriptSegment

data class StructuredSummaryResult(
    val summaryText: String,
    val decisions: List<String>,
    val actionItems: List<ActionItem>,
    val keywords: List<String>
)

/**
 * 100% on-device extractive & pattern-guided meeting summarizer.
 * Uses zero network calls, honors registered glossary terms, bookmarked/highlighted utterances,
 * category section templates, and writing style samples for instant offline productivity.
 */
object LocalOfflineSummarizer {

    private val decisionTriggers = listOf(
        "결정", "확정", "합의", "진행하기로", "채택", "승인", "결론", "마무리하기로", "적용하기로"
    )
    private val actionTriggers = listOf(
        "까지", "부탁", "담당", "공유해", "작성해", "검토해", "준비해", "확인해", "정리해", "할게요", "하겠습니다", "진행할게요"
    )
    private val dueDateRegex = Regex(
        "(\\d{1,2}월\\s*\\d{1,2}일|\\d{1,2}일까지|오늘|내일|모레|이번\\s*주[가-힣]*|다음\\s*주[가-힣]*|[월화수목금토일]요일)"
    )
    private val koreanStopWords = setOf(
        "그리고", "그래서", "하지만", "그런데", "이번에", "우리가", "저희가", "그냥", "조금", "정말", "아주",
        "있는", "없는", "하는", "되는", "합니다", "했습니다", "입니다", "같아요", "있습니다", "하겠습니다", "관련"
    )

    fun summarizeLocally(
        meetingId: Long,
        title: String,
        category: MeetingCategory?,
        segments: List<TranscriptSegment>,
        glossary: List<GlossaryTerm>,
        styleSamples: List<StyleSample>
    ): StructuredSummaryResult {
        if (segments.isEmpty()) {
            return StructuredSummaryResult(
                summaryText = "[$title]\n기록된 대화 텍스트가 아직 없습니다. 오디오 파일이 암호화 저장되었거나 수동 메모를 추가해 요약할 수 있습니다.",
                decisions = emptyList(),
                actionItems = emptyList(),
                keywords = glossary.take(3).map { it.term }
            )
        }

        val glossaryTerms = glossary.map { it.term }
        val preferredSections = styleSamples.firstOrNull()?.detectedSections?.takeIf { it.isNotEmpty() }
            ?: category?.templateSections?.takeIf { it.isNotEmpty() }
            ?: listOf("회의 개요", "주요 논의", "결정사항", "액션 아이템")
        val preferredTone = styleSamples.firstOrNull()?.toneStyle ?: "개조식 명사형 보고체 (~함, ~예정)"
        val usePolite = preferredTone.contains("경어체")

        // Score every segment by bookmarks, highlights, glossary presence, and decision/action cues
        val scored = segments.map { seg ->
            var score = 1.0
            if (seg.isBookmarked) score += 4.5
            if (seg.isHighlighted) score += 5.0
            if (glossaryTerms.any { term -> seg.text.contains(term, ignoreCase = true) }) score += 2.5
            if (decisionTriggers.any { seg.text.contains(it) }) score += 3.5
            if (actionTriggers.any { seg.text.contains(it) }) score += 2.5
            if (seg.text.length in 18..180) score += 1.0
            seg to score
        }.sortedByDescending { it.second }

        val topHighlights = scored.take(5).map { it.first }.sortedBy { it.offsetMillis }

        val decisions = segments
            .filter { seg ->
                seg.isHighlighted || decisionTriggers.any { trigger -> seg.text.contains(trigger) }
            }
            .map { formatSentence(it.text, usePolite) }
            .distinct()
            .take(5)

        val actionItems = segments
            .filter { seg -> actionTriggers.any { trigger -> seg.text.contains(trigger) } }
            .map { seg ->
                val due = dueDateRegex.find(seg.text)?.value ?: "일정 확인 필요"
                ActionItem(
                    meetingId = meetingId,
                    task = seg.text.trim(),
                    assignee = seg.speakerName.ifBlank { "미지정" },
                    dueDate = due,
                    isCompleted = false
                )
            }
            .distinctBy { it.task }
            .take(6)

        val keywords = extractTopKeywords(segments, glossaryTerms)
        val speakerList = segments.map { it.speakerName }.distinct().joinToString(", ")

        val builder = StringBuilder()
        val firstSection = preferredSections.getOrElse(0) { "회의 개요" }
        val secondSection = preferredSections.getOrElse(1) { "주요 논의" }
        builder.append("■ ").append(firstSection).append("\n")
        builder.append("- 회의명: ").append(title).append("\n")
        builder.append("- 분류: ").append(category?.name ?: "일반 회의")
            .append(" / 참석 화자: ").append(speakerList.ifBlank { "참석자" }).append("\n")
        builder.append("- 적용 문체: ").append(preferredTone).append(" (온디바이스 로컬 요약)\n\n")

        builder.append("■ ").append(secondSection).append("\n")
        topHighlights.forEach { seg ->
            val tag = buildString {
                if (seg.isHighlighted) append("[중요] ")
                if (seg.isBookmarked) append("[북마크] ")
            }
            builder.append("- ")
                .append(tag)
                .append(seg.speakerName)
                .append(": ")
                .append(formatSentence(seg.text, usePolite))
                .append("\n")
        }

        if (decisions.isNotEmpty()) {
            builder.append("\n■ ").append(preferredSections.getOrElse(2) { "주요 결정사항" }).append("\n")
            decisions.forEach { dec ->
                builder.append("- ").append(dec).append("\n")
            }
        }

        return StructuredSummaryResult(
            summaryText = builder.toString().trim(),
            decisions = decisions,
            actionItems = actionItems,
            keywords = keywords
        )
    }

    private fun formatSentence(raw: String, polite: Boolean): String {
        val cleaned = raw.trim().removeSuffix(".")
        return if (polite) {
            if (cleaned.endsWith("다") || cleaned.endsWith("요")) cleaned else "$cleaned."
        } else {
            cleaned
                .replace(Regex("하겠습니다$"), "진행 예정")
                .replace(Regex("했습니다$"), "완료함")
                .replace(Regex("합니다$"), "진행함")
                .replace(Regex("입니다$"), "임")
        }
    }

    private fun extractTopKeywords(
        segments: List<TranscriptSegment>,
        glossaryTerms: List<String>
    ): List<String> {
        val counts = mutableMapOf<String, Int>()
        val fullText = segments.joinToString(" ") { it.text }

        // Boost glossary hits first
        for (term in glossaryTerms) {
            if (term.isNotBlank() && fullText.contains(term, ignoreCase = true)) {
                counts[term] = (counts[term] ?: 0) + 5
            }
        }

        val tokenRegex = Regex("[가-힣A-Za-z0-9]{2,14}")
        tokenRegex.findAll(fullText).forEach { match ->
            val word = match.value
            if (word !in koreanStopWords && word.any { !it.isDigit() }) {
                counts[word] = (counts[word] ?: 0) + 1
            }
        }

        return counts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .distinct()
            .take(6)
    }
}
