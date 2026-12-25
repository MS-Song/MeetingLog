package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.FreeApiCatalog
import com.example.ai.FreeApiProviderId
import com.example.data.model.ActionItem
import com.example.data.model.AiProviderMode
import com.example.data.model.Meeting
import com.example.data.model.MeetingCategory
import com.example.data.model.SpeakerProfile
import com.example.data.model.TranscriptSegment
import com.example.ui.components.EditorialPillBadge
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.SpeakerTagPill
import com.example.ui.components.SummaryStatusPill
import com.example.util.FormatUtils
import com.example.viewmodel.AiEnhancementState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeetingDetailScreen(
    meeting: Meeting?,
    category: MeetingCategory?,
    segments: List<TranscriptSegment>,
    actionItems: List<ActionItem>,
    speakers: List<SpeakerProfile>,
    aiState: AiEnhancementState,
    aiProviderMode: AiProviderMode,
    externalProviderId: FreeApiProviderId,
    isOnline: Boolean,
    onBack: () -> Unit,
    onEnhanceWithGemini: (Long) -> Unit,
    onRegenerateLocal: (Long) -> Unit,
    onToggleActionItem: (ActionItem) -> Unit,
    onAddActionItem: (Long, String, String, String) -> Unit,
    onDeleteActionItem: (Long) -> Unit,
    onToggleSegmentBookmark: (TranscriptSegment) -> Unit,
    onToggleSegmentHighlight: (TranscriptSegment) -> Unit,
    onReassignSegmentSpeaker: (TranscriptSegment, SpeakerProfile) -> Unit,
    onDeleteMeeting: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (meeting == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("회의록을 불러오는 중입니다…", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var transcriptFilter by remember { mutableIntStateOf(0) } // 0=all, 1=bookmarked, 2=highlighted
    var showAddActionDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reassignSegment by remember { mutableStateOf<TranscriptSegment?>(null) }

    val speakerColorMap = remember(speakers) { speakers.associate { it.id to it.colorHex } }
    val filteredSegments = remember(segments, transcriptFilter) {
        when (transcriptFilter) {
            1 -> segments.filter { it.isBookmarked }
            2 -> segments.filter { it.isHighlighted }
            else -> segments
        }
    }

    val isRunningForThis = aiState is AiEnhancementState.Running && aiState.meetingId == meeting.id
    val errorForThis = (aiState as? AiEnhancementState.Error)?.takeIf { it.meetingId == meeting.id }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .statusBarsPadding()
        ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryStatusPill(status = meeting.summaryStatus)
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("delete_meeting_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "회의록 삭제",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Document Header
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(category?.colorHex ?: 0xFF214E3FL))
                    )
                    Text(
                        text = category?.name ?: "일반 회의",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "· ${FormatUtils.formatDateTime(meeting.startedAt)} · ${FormatUtils.formatDurationSeconds(meeting.durationSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = meeting.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorialPillBadge(
                        label = "AES-256-GCM 로컬 암호화",
                        icon = Icons.Rounded.Lock,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (!meeting.audioFilePath.isNullOrBlank()) {
                        EditorialPillBadge(
                            label = "오디오 암호화 보관됨",
                            icon = Icons.Rounded.Memory,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Editorial Tabs
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("요약 · 액션 (${actionItems.size})") },
                    modifier = Modifier.testTag("detail_tab_summary")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("대화 전문 (${segments.size})") },
                    modifier = Modifier.testTag("detail_tab_transcript")
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Hybrid AI Control Strip
                    item(key = "ai_controls") {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                if (isRunningForThis) {
                                    val chars = (aiState as AiEnhancementState.Running).streamedChars
                                    val aiLabel = if (aiProviderMode == AiProviderMode.CUSTOM_API_KEY) {
                                        FreeApiCatalog.getSpec(externalProviderId).shortName
                                    } else {
                                        "무료 Gemini AI"
                                    }
                                    Text(
                                        text = if (chars > 0) "${aiLabel}가 내 문체와 용어 사전으로 정교화 중… (${chars}자 수신)"
                                        else "${aiLabel} 연결 및 분석 중…",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                } else {
                                    if (errorForThis != null) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.ErrorOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.secondary
                                                )
                                                Text(
                                                    text = errorForThis.message,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onEnhanceWithGemini(meeting.id) },
                                            enabled = isOnline && segments.isNotEmpty() && aiProviderMode != AiProviderMode.LOCAL_ONLY,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("enhance_gemini_button")
                                        ) {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                when {
                                                    aiProviderMode == AiProviderMode.LOCAL_ONLY -> "로컬 전용 모드"
                                                    !isOnline -> "오프라인 (AI 대기)"
                                                    aiProviderMode == AiProviderMode.CUSTOM_API_KEY ->
                                                        "${FreeApiCatalog.getSpec(externalProviderId).shortName}로 정교화"
                                                    else -> "Gemini AI 정교화"
                                                }
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onRegenerateLocal(meeting.id) },
                                            modifier = Modifier.testTag("regenerate_local_summary_button")
                                        ) {
                                            Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("로컬 요약")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Keywords Strip
                    if (meeting.keywords.isNotEmpty()) {
                        item(key = "keywords") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                meeting.keywords.forEach { kw ->
                                    AssistChip(
                                        onClick = {},
                                        label = { Text("#$kw", style = MaterialTheme.typography.labelMedium) }
                                    )
                                }
                            }
                        }
                    }

                    // Structured Summary Paper Card
                    item(key = "summary_doc") {
                        EditorialSectionHeader(title = "회의 요약", subtitle = "등록된 문체 · 도메인 용어 반영")
                        Spacer(Modifier.height(10.dp))
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = meeting.summaryText.ifBlank { "요약 내용이 없습니다." },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }

                    // Key Decisions
                    item(key = "decisions") {
                        EditorialSectionHeader(
                            title = "핵심 결정사항",
                            subtitle = "빠른 검색 색인 대상"
                        )
                        Spacer(Modifier.height(10.dp))
                        if (meeting.decisions.isEmpty()) {
                            Text(
                                text = "추출된 결정사항이 없습니다. 대화 전문에서 중요 발언을 하이라이트한 뒤 요약을 다시 실행해 보세요.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                meeting.decisions.forEach { decision ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Gavel,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(18.dp)
                                            )
                                            Text(
                                                text = decision,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Action Items Checklist
                    item(key = "action_items_header") {
                        EditorialSectionHeader(
                            title = "액션 아이템",
                            subtitle = "담당자 · 마감일 추적",
                            trailing = {
                                TextButton(
                                    onClick = { showAddActionDialog = true },
                                    modifier = Modifier.testTag("add_action_item_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("추가")
                                }
                            }
                        )
                    }

                    if (actionItems.isEmpty()) {
                        item(key = "no_actions") {
                            Text(
                                text = "등록된 액션 아이템이 없습니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(actionItems, key = { it.id }) { item ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = item.isCompleted,
                                        onCheckedChange = { onToggleActionItem(item) },
                                        modifier = Modifier.testTag("action_checkbox_${item.id}")
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.task,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                            color = if (item.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "담당: ${item.assignee}  ·  마감: ${item.dueDate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteActionItem(item.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "액션 삭제",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(32.dp)) }
                }
            } else {
                // Transcript Tab
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = transcriptFilter == 0,
                            onClick = { transcriptFilter = 0 },
                            label = { Text("전체 (${segments.size})") }
                        )
                        FilterChip(
                            selected = transcriptFilter == 1,
                            onClick = { transcriptFilter = 1 },
                            label = { Text("북마크 (${segments.count { it.isBookmarked }})") }
                        )
                        FilterChip(
                            selected = transcriptFilter == 2,
                            onClick = { transcriptFilter = 2 },
                            label = { Text("중요 발언 (${segments.count { it.isHighlighted }})") }
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (filteredSegments.isEmpty()) {
                            item {
                                Text(
                                    text = "해당 조건의 대화 기록이 없습니다.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        } else {
                            items(filteredSegments, key = { it.id }) { seg ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (seg.isHighlighted) {
                                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                                        } else MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (seg.isBookmarked) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                SpeakerTagPill(
                                                    name = seg.speakerName,
                                                    colorHex = speakerColorMap[seg.speakerId] ?: 0xFF214E3FL,
                                                    onClick = {
                                                        if (speakers.isNotEmpty()) reassignSegment = seg
                                                    }
                                                )
                                                Text(
                                                    text = FormatUtils.formatOffsetMillis(seg.offsetMillis),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row {
                                                IconButton(
                                                    onClick = { onToggleSegmentHighlight(seg) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.BorderColor,
                                                        contentDescription = "중요 발언",
                                                        tint = if (seg.isHighlighted) MaterialTheme.colorScheme.tertiary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onToggleSegmentBookmark(seg) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        if (seg.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                        contentDescription = "북마크",
                                                        tint = if (seg.isBookmarked) MaterialTheme.colorScheme.secondary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = seg.text,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }

    if (showAddActionDialog) {
        var task by remember { mutableStateOf("") }
        var assignee by remember { mutableStateOf(speakers.firstOrNull()?.name ?: "") }
        var due by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddActionDialog = false },
            title = { Text("액션 아이템 추가", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = task,
                        onValueChange = { task = it },
                        label = { Text("할 일 내용") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = assignee,
                        onValueChange = { assignee = it },
                        label = { Text("담당자") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = due,
                        onValueChange = { due = it },
                        label = { Text("마감일 (예: 금요일, 12/15)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (task.isNotBlank()) {
                        onAddActionItem(meeting.id, task, assignee, due)
                        showAddActionDialog = false
                    }
                }) { Text("추가") }
            },
            dismissButton = {
                TextButton(onClick = { showAddActionDialog = false }) { Text("취소") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("회의록 삭제") },
            text = { Text("암호화된 회의록, 대화 전문, 오디오 파일이 기기에서 영구 삭제됩니다.") },
            confirmButton = {
                Button(onClick = {
                    showDeleteConfirm = false
                    onDeleteMeeting(meeting.id)
                }) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("취소") }
            }
        )
    }

    val targetSeg = reassignSegment
    if (targetSeg != null) {
        AlertDialog(
            onDismissRequest = { reassignSegment = null },
            title = { Text("화자 수정") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    speakers.forEach { sp ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onReassignSegmentSpeaker(targetSeg, sp)
                                    reassignSegment = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(sp.colorHex))
                                )
                                Text(sp.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reassignSegment = null }) { Text("닫기") }
            }
        )
    }
}
