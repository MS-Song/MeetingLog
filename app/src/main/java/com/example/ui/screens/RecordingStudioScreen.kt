package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MeetingCategory
import com.example.data.model.SpeakerProfile
import com.example.data.model.TranscriptSegment
import com.example.ui.components.EditorialPillBadge
import com.example.ui.components.InkWaveformCanvas
import com.example.ui.components.SpeakerTagPill
import com.example.util.FormatUtils
import com.example.viewmodel.RecordingSessionState

@Composable
fun RecordingStudioScreen(
    state: RecordingSessionState,
    speakers: List<SpeakerProfile>,
    categories: List<MeetingCategory>,
    onNavigateBack: () -> Unit,
    onTogglePause: () -> Unit,
    onStopAndSave: () -> Unit,
    onAddBookmark: () -> Unit,
    onToggleHighlightArm: () -> Unit,
    onSelectActiveSpeaker: (Long?) -> Unit,
    onAddManualNote: (String) -> Unit,
    onToggleSegmentBookmark: (Long) -> Unit,
    onToggleSegmentHighlight: (Long) -> Unit,
    onReassignSegmentSpeaker: (Long, SpeakerProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }

    val listState = rememberLazyListState()
    var manualInput by remember { mutableStateOf("") }
    var reassignTargetSegment by remember { mutableStateOf<TranscriptSegment?>(null) }

    val speakerColorMap = remember(speakers) { speakers.associate { it.id to it.colorHex } }
    val currentCategory = remember(categories, state.categoryId) {
        categories.firstOrNull { it.id == state.categoryId }
    }

    LaunchedEffect(state.segments.size) {
        if (state.segments.isNotEmpty()) {
            listState.animateScrollToItem(state.segments.size - 1)
        }
    }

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
            // Top Editorial Studio Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("recording_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.title.ifBlank { "회의 녹음" },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1
                    )
                    Text(
                        text = "${currentCategory?.name ?: "일반"} · ${FormatUtils.formatDurationSeconds(state.elapsedSeconds)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                EditorialPillBadge(
                    label = "암호화",
                    icon = Icons.Rounded.Lock,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            // Live Ink Waveform + Engine Status
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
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
                                    .background(
                                        if (state.isPaused) MaterialTheme.colorScheme.outline
                                        else MaterialTheme.colorScheme.secondary
                                    )
                            )
                            Text(
                                text = state.engineStatus,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (state.startedFromAutoRoutine) {
                            Text(
                                text = "캘린더 자동 시작",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    InkWaveformCanvas(
                        amplitudes = state.waveformHistory,
                        isActive = state.isActive,
                        isPaused = state.isPaused
                    )
                }
            }

            // Active Speaker Quick-Pin Row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = state.activeSpeakerId == null,
                        onClick = { onSelectActiveSpeaker(null) },
                        label = { Text("음성 자동 식별") },
                        modifier = Modifier.testTag("speaker_auto_chip")
                    )
                }
                items(speakers, key = { it.id }) { speaker ->
                    FilterChip(
                        selected = state.activeSpeakerId == speaker.id,
                        onClick = { onSelectActiveSpeaker(speaker.id) },
                        label = { Text(speaker.name) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(speaker.colorHex))
                            )
                        },
                        modifier = Modifier.testTag("speaker_pin_chip_${speaker.id}")
                    )
                }
            }

            // Real-time Transcript Stream
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.segments.isEmpty() && state.partialCaption.isBlank()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "대화를 실시간으로 듣고 있습니다",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "등록된 용어 사전이 자동 적용되며, 아래 입력창으로 수동 발언 메모도 바로 기록할 수 있습니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(state.segments, key = { it.id }) { seg ->
                    LiveTranscriptRow(
                        segment = seg,
                        speakerColorHex = speakerColorMap[seg.speakerId] ?: 0xFF214E3FL,
                        onSpeakerTap = {
                            if (speakers.isNotEmpty()) reassignTargetSegment = seg
                        },
                        onBookmarkTap = { onToggleSegmentBookmark(seg.id) },
                        onHighlightTap = { onToggleSegmentHighlight(seg.id) }
                    )
                }

                if (state.partialCaption.isNotBlank()) {
                    item(key = "partial_caption") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${state.partialCaption} …",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }

            // Manual Utterance / Live Memo Input Bar (great for silent rooms or emulator testing)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = manualInput,
                    onValueChange = { manualInput = it },
                    placeholder = { Text("직접 발언·메모 추가 (사전 용어 자동 교정)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("live_manual_note_input")
                )
                FilledTonalIconButton(
                    onClick = {
                        if (manualInput.isNotBlank()) {
                            onAddManualNote(manualInput)
                            manualInput = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_live_manual_note_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "발언 기록 추가")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Bottom Studio Controls
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(
                            onClick = onAddBookmark,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("live_bookmark_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = stringResource(R.string.cd_bookmark_segment),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onToggleHighlightArm,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("live_highlight_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BorderColor,
                                contentDescription = stringResource(R.string.cd_highlight_segment),
                                tint = if (state.nextHighlightArmed) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onTogglePause,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("live_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (state.isPaused) "재개" else "일시정지"
                            )
                        }
                    }

                    Button(
                        onClick = onStopAndSave,
                        enabled = !state.isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("stop_and_save_recording_button")
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSecondary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("암호화 저장 중…")
                        } else {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("종료 및 요약")
                        }
                    }
                }
            }
        }
    }

    val target = reassignTargetSegment
    if (target != null) {
        AlertDialog(
            onDismissRequest = { reassignTargetSegment = null },
            title = { Text("화자 변경", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    speakers.forEach { sp ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onReassignSegmentSpeaker(target.id, sp)
                                    reassignTargetSegment = null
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
                                Text("${sp.name} (${sp.role.ifBlank { "참석자" }})", style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reassignTargetSegment = null }) { Text("닫기") }
            }
        )
    }
}

@Composable
private fun LiveTranscriptRow(
    segment: TranscriptSegment,
    speakerColorHex: Long,
    onSpeakerTap: () -> Unit,
    onBookmarkTap: () -> Unit,
    onHighlightTap: () -> Unit
) {
    val containerColor = if (segment.isHighlighted) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = 1.dp,
            color = if (segment.isBookmarked) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpeakerTagPill(
                        name = segment.speakerName,
                        colorHex = speakerColorHex,
                        onClick = onSpeakerTap
                    )
                    Text(
                        text = FormatUtils.formatOffsetMillis(segment.offsetMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onHighlightTap, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.BorderColor,
                            contentDescription = "중요 발언 토글",
                            tint = if (segment.isHighlighted) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onBookmarkTap, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (segment.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "북마크 토글",
                            tint = if (segment.isBookmarked) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = segment.text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
