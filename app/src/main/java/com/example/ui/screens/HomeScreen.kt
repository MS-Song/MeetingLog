package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ActionItem
import com.example.data.model.CalendarEventMatch
import com.example.data.model.Meeting
import com.example.data.model.MeetingCategory
import com.example.data.model.SummaryStatus
import com.example.ui.components.SecurityAndNetworkStrip
import com.example.ui.components.SummaryStatusPill
import com.example.util.FormatUtils

@Composable
fun HomeScreen(
    meetings: List<Meeting>,
    categories: List<MeetingCategory>,
    allActionItems: List<ActionItem>,
    upcomingEvents: List<CalendarEventMatch>,
    hasCalendarPermission: Boolean,
    isOnline: Boolean,
    isHardwareEncrypted: Boolean,
    isRecordingActive: Boolean,
    onRequestCalendarPermission: () -> Unit,
    onRefreshCalendar: () -> Unit,
    onStartManualRecording: (title: String, categoryId: Long?) -> Unit,
    onStartCalendarRecording: (CalendarEventMatch) -> Unit,
    onResumeActiveRecording: () -> Unit,
    onOpenMeeting: (Long) -> Unit,
    onEnhanceQueuedMeeting: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var showNewMeetingDialog by remember { mutableStateOf(false) }

    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val openActionsByMeeting = remember(allActionItems) {
        allActionItems.filter { !it.isCompleted }.groupBy { it.meetingId }
    }
    val filteredMeetings = remember(meetings, selectedCategoryId) {
        if (selectedCategoryId == null) meetings
        else meetings.filter { it.categoryId == selectedCategoryId }
    }
    val queuedMeetings = remember(meetings) {
        meetings.filter { it.summaryStatus == SummaryStatus.QUEUED_FOR_AI }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(bottom = 112.dp)
        ) {
            // Editorial Archival Header
            item(key = "header") {
                EditorialHeroHeader(
                    isOnline = isOnline,
                    isHardwareEncrypted = isHardwareEncrypted,
                    totalMeetings = meetings.size,
                    openActionsCount = allActionItems.count { !it.isCompleted }
                )
            }

            // Active Recording Banner if minimized
            if (isRecordingActive) {
                item(key = "active_rec_banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                            .clickable(onClick = onResumeActiveRecording)
                            .testTag("resume_active_recording_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary)
                                )
                                Column {
                                    Text(
                                        text = "회의 녹음이 진행 중입니다",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "탭하여 실시간 전사 스튜디오로 돌아가기",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            // Google Calendar Auto-Start Routine Card
            item(key = "calendar_card") {
                CalendarAutomationCard(
                    hasPermission = hasCalendarPermission,
                    upcomingEvents = upcomingEvents,
                    onRequestPermission = onRequestCalendarPermission,
                    onRefresh = onRefreshCalendar,
                    onStartEvent = onStartCalendarRecording,
                    onOpenManualDialog = { showNewMeetingDialog = true },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }

            // Offline Queue Notification Banner
            if (queuedMeetings.isNotEmpty()) {
                item(key = "queued_ai") {
                    val firstQueued = queuedMeetings.first()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "오프라인 로컬 요약 ${queuedMeetings.size}건 대기 중",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = if (isOnline) "온라인 연결됨 · 지금 무료 Gemini AI로 정교화할 수 있습니다."
                                    else "온라인 복구 시 자동으로 문체 맞춤 AI 요약을 진행합니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            if (isOnline) {
                                TextButton(
                                    onClick = { onEnhanceQueuedMeeting(firstQueued.id) },
                                    modifier = Modifier.testTag("enhance_queued_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("정교화")
                                }
                            }
                        }
                    }
                }
            }

            // Category Filter Chips
            item(key = "categories") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedCategoryId == null,
                            onClick = { selectedCategoryId = null },
                            label = { Text("전체 (${meetings.size})") },
                            modifier = Modifier.testTag("filter_category_all")
                        )
                    }
                    items(categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id
                            },
                            label = { Text(cat.name) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(cat.colorHex))
                                )
                            },
                            modifier = Modifier.testTag("filter_category_${cat.id}")
                        )
                    }
                }
            }

            // Meeting Feed or Empty State
            if (filteredMeetings.isEmpty()) {
                item(key = "empty_state") {
                    EditorialEmptyNotesState(
                        hasFilter = selectedCategoryId != null,
                        onClearFilter = { selectedCategoryId = null },
                        onStartRecording = { showNewMeetingDialog = true },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                    )
                }
            } else {
                items(filteredMeetings, key = { it.id }) { meeting ->
                    val cat = categoryMap[meeting.categoryId]
                    val openCount = openActionsByMeeting[meeting.id]?.size ?: 0
                    MeetingFeedCard(
                        meeting = meeting,
                        category = cat,
                        openActionCount = openCount,
                        onClick = { onOpenMeeting(meeting.id) },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    if (showNewMeetingDialog) {
        StartManualMeetingDialog(
            categories = categories,
            onDismiss = { showNewMeetingDialog = false },
            onConfirm = { title, catId ->
                showNewMeetingDialog = false
                onStartManualRecording(title, catId)
            }
        )
    }
}

@Composable
private fun EditorialHeroHeader(
    isOnline: Boolean,
    isHardwareEncrypted: Boolean,
    totalMeetings: Int,
    openActionsCount: Int
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_editorial_header_1796938488449),
            contentDescription = stringResource(R.string.cd_editorial_header),
            contentScale = ContentScale.Crop,
            alpha = 0.42f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.25f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            SecurityAndNetworkStrip(
                isOnline = isOnline,
                isHardwareEncrypted = isHardwareEncrypted
            )
            Column {
                Text(
                    text = "소록",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "누적 회의록 ${totalMeetings}건  ·  미완료 액션 ${openActionsCount}건",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CalendarAutomationCard(
    hasPermission: Boolean,
    upcomingEvents: List<CalendarEventMatch>,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onStartEvent: (CalendarEventMatch) -> Unit,
    onOpenManualDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = stringResource(R.string.cd_calendar_auto),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "캘린더 자동화 루틴",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (hasPermission) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_calendar_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "캘린더 새로고침",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            if (!hasPermission) {
                Text(
                    text = "구글 캘린더 일정에서 지정한 키워드(예: [회의], 주간)를 감지해 녹음을 자동 시작합니다. 권한이 없어도 언제든 수동 녹음이 가능합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = onRequestPermission,
                        modifier = Modifier.testTag("grant_calendar_permission_button")
                    ) {
                        Text("캘린더 연동")
                    }
                    OutlinedButton(
                        onClick = onOpenManualDialog,
                        modifier = Modifier.testTag("manual_start_button")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("수동 시작")
                    }
                }
            } else if (upcomingEvents.isEmpty()) {
                Text(
                    text = "향후 24시간 내 키워드 규칙과 일치하는 회의 일정이 없습니다. 필요 시 수동으로 회의를 바로 시작하세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenManualDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("manual_start_button")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("수동 회의 녹음 시작")
                }
            } else {
                val nextEvent = upcomingEvents.first()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "규칙 '${nextEvent.matchedRuleKeyword}' 매칭",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "· ${FormatUtils.formatDateTime(nextEvent.startTimeMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = nextEvent.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onStartEvent(nextEvent) },
                        modifier = Modifier.testTag("start_matched_calendar_meeting_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("이 회의 바로 시작")
                    }
                    OutlinedButton(
                        onClick = onOpenManualDialog,
                        modifier = Modifier.testTag("manual_start_button")
                    ) {
                        Text("수동 시작")
                    }
                }
            }
        }
    }
}

@Composable
private fun MeetingFeedCard(
    meeting: Meeting,
    category: MeetingCategory?,
    openActionCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("meeting_card_${meeting.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(category?.colorHex ?: 0xFF214E3FL))
                    )
                    Text(
                        text = category?.name ?: "일반 회의",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "· ${FormatUtils.formatShortDate(meeting.startedAt)} · ${FormatUtils.formatDurationSeconds(meeting.durationSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = meeting.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (meeting.summaryText.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = meeting.summaryText.replace("\n", " "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryStatusPill(status = meeting.summaryStatus)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (meeting.decisions.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Gavel,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "결정 ${meeting.decisions.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (openActionCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "할 일 $openActionCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialEmptyNotesState(
    hasFilter: Boolean,
    onClearFilter: () -> Unit,
    onStartRecording: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_notes_1796938487455),
                contentDescription = stringResource(R.string.cd_empty_notes),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = if (hasFilter) "이 카테고리에 작성된 회의록이 없습니다" else "첫 번째 회의록을 기록해 보세요",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (hasFilter) "다른 카테고리를 선택하거나 새 회의를 시작해 보세요."
                else "오프라인에서도 암호화된 음성 기록과 로컬 요약이 즉시 생성되며, 온라인 시 무료 Gemini AI가 내 문체에 맞춰 정리해 드립니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            if (hasFilter) {
                OutlinedButton(onClick = onClearFilter) { Text("전체 보기") }
            } else {
                Button(
                    onClick = onStartRecording,
                    modifier = Modifier.testTag("empty_state_start_recording_button")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("새 회의 녹음 시작")
                }
            }
        }
    }
}

@Composable
fun StartManualMeetingDialog(
    categories: List<MeetingCategory>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, categoryId: Long?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedCatId by remember(categories) { mutableStateOf(categories.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("새 회의 녹음", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("회의 제목") },
                    placeholder = { Text("예: 12월 2주차 프로덕트 주간회의") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_meeting_title_input")
                )
                if (categories.isNotEmpty()) {
                    Text("카테고리 선택", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCatId == cat.id,
                                onClick = { selectedCatId = cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.ifBlank { "수동 회의록" }, selectedCatId) },
                modifier = Modifier.testTag("confirm_start_recording_button")
            ) {
                Text("녹음 시작")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}
