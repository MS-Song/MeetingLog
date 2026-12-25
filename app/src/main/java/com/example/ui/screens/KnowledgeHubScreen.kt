package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.GlossaryTerm
import com.example.data.model.MeetingCategory
import com.example.data.model.SpeakerProfile
import com.example.data.model.StyleSample
import com.example.ui.theme.EditorialTagColors
import com.example.viewmodel.SpeakerEnrollmentUiState

@Composable
fun KnowledgeHubScreen(
    styleSamples: List<StyleSample>,
    glossaryTerms: List<GlossaryTerm>,
    speakers: List<SpeakerProfile>,
    categories: List<MeetingCategory>,
    enrollmentState: SpeakerEnrollmentUiState,
    onImportStyleSample: (title: String, content: String) -> Unit,
    onDeleteStyleSample: (Long) -> Unit,
    onAddGlossary: (term: String, aliases: String, desc: String) -> Unit,
    onDeleteGlossary: (Long) -> Unit,
    onAddSpeaker: (name: String, role: String, colorHex: Long) -> Unit,
    onRecordSpeakerSample: (SpeakerProfile) -> Unit,
    onDeleteSpeaker: (Long) -> Unit,
    onAddCategory: (name: String, colorHex: Long, sections: String) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showPasteStyleDialog by remember { mutableStateOf(false) }
    var showAddGlossaryDialog by remember { mutableStateOf(false) }
    var showAddSpeakerDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }

    // Zero-permission SAF text/markdown file import for existing meeting minutes
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val buffer = CharArray(20_000)
                    val readCount = reader.read(buffer, 0, buffer.size)
                    val content = if (readCount > 0) String(buffer, 0, readCount) else ""
                    if (content.isNotBlank()) {
                        val name = uri.lastPathSegment?.substringAfterLast("/")?.take(60) ?: "불러온 회의록"
                        onImportStyleSample(name, content)
                    }
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text(
                    text = "학습 · 용어 · 화자 허브",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "기존 회의록 문체, 사내 용어, 화자 음성 샘플, 카테고리를 기기 내에 암호화 등록합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("문체·패턴 (${styleSamples.size})") },
                    modifier = Modifier.testTag("knowledge_tab_style")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("용어 사전 (${glossaryTerms.size})") },
                    modifier = Modifier.testTag("knowledge_tab_glossary")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("화자 음성 (${speakers.size})") },
                    modifier = Modifier.testTag("knowledge_tab_speakers")
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("카테고리 (${categories.size})") },
                    modifier = Modifier.testTag("knowledge_tab_categories")
                )
            }

            when (selectedTab) {
                0 -> StyleSamplesTab(
                    samples = styleSamples,
                    onPasteClick = { showPasteStyleDialog = true },
                    onImportFileClick = { docPickerLauncher.launch(arrayOf("text/*")) },
                    onDelete = onDeleteStyleSample
                )
                1 -> GlossaryTab(
                    terms = glossaryTerms,
                    onAddClick = { showAddGlossaryDialog = true },
                    onDelete = onDeleteGlossary
                )
                2 -> SpeakersTab(
                    speakers = speakers,
                    enrollmentState = enrollmentState,
                    onAddClick = { showAddSpeakerDialog = true },
                    onRecordSample = onRecordSpeakerSample,
                    onDelete = onDeleteSpeaker
                )
                3 -> CategoriesTab(
                    categories = categories,
                    onAddClick = { showAddCategoryDialog = true },
                    onDelete = onDeleteCategory
                )
            }
        }
    }

    if (showPasteStyleDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteStyleDialog = false },
            title = { Text("기존 회의록 패턴 등록", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "평소 작성하던 회의록을 붙여넣으면 문체(개조식/경어체)와 섹션 구조를 자동 추출합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("패턴 이름") },
                        placeholder = { Text("예: 주간 보고서 표준 양식") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("기존 회의록 본문") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("style_sample_body_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (body.isNotBlank()) {
                            onImportStyleSample(title.ifBlank { "기존 회의록 패턴" }, body)
                            showPasteStyleDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_style_sample_button")
                ) { Text("분석 및 등록") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteStyleDialog = false }) { Text("취소") }
            }
        )
    }

    if (showAddGlossaryDialog) {
        var term by remember { mutableStateOf("") }
        var aliases by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddGlossaryDialog = false },
            title = { Text("도메인 용어 등록", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = term,
                        onValueChange = { term = it },
                        label = { Text("표준 용어 (예: 소록, MAU, OKR)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("glossary_term_input")
                    )
                    OutlinedTextField(
                        value = aliases,
                        onValueChange = { aliases = it },
                        label = { Text("음성 오인식 별칭 (쉼표 구분)") },
                        placeholder = { Text("예: 소독, 엠에이유, 오케이알") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("용어 설명 (AI 요약 문맥 반영)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (term.isNotBlank()) {
                            onAddGlossary(term, aliases, desc)
                            showAddGlossaryDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_glossary_button")
                ) { Text("등록") }
            },
            dismissButton = {
                TextButton(onClick = { showAddGlossaryDialog = false }) { Text("취소") }
            }
        )
    }

    if (showAddSpeakerDialog) {
        var name by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("") }
        var colorHex by remember { mutableLongStateOf(EditorialTagColors.first()) }
        AlertDialog(
            onDismissRequest = { showAddSpeakerDialog = false },
            title = { Text("화자 프로필 추가", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("화자 이름") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("speaker_name_input")
                    )
                    OutlinedTextField(
                        value = role,
                        onValueChange = { role = it },
                        label = { Text("역할 / 팀 (예: PM, 개발 리드)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ColorSwatchSelector(selected = colorHex, onSelect = { colorHex = it })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onAddSpeaker(name, role, colorHex)
                            showAddSpeakerDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_speaker_button")
                ) { Text("추가") }
            },
            dismissButton = {
                TextButton(onClick = { showAddSpeakerDialog = false }) { Text("취소") }
            }
        )
    }

    if (showAddCategoryDialog) {
        var name by remember { mutableStateOf("") }
        var sections by remember { mutableStateOf("핵심 안건, 주요 논의, 결정사항, 액션 아이템") }
        var colorHex by remember { mutableLongStateOf(EditorialTagColors.first()) }
        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            title = { Text("회의 카테고리 추가", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("카테고리명 (예: 스프린트 회고)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("category_name_input")
                    )
                    OutlinedTextField(
                        value = sections,
                        onValueChange = { sections = it },
                        label = { Text("요약 섹션 구성 (쉼표 구분)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    ColorSwatchSelector(selected = colorHex, onSelect = { colorHex = it })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onAddCategory(name, colorHex, sections)
                            showAddCategoryDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_category_button")
                ) { Text("추가") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCategoryDialog = false }) { Text("취소") }
            }
        )
    }
}

@Composable
private fun StyleSamplesTab(
    samples: List<StyleSample>,
    onPasteClick: () -> Unit,
    onImportFileClick: () -> Unit,
    onDelete: (Long) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPasteClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("paste_style_sample_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("회의록 붙여넣기")
                }
                OutlinedButton(
                    onClick = onImportFileClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_style_file_button")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("TXT/MD 불러오기")
                }
            }
        }
        if (samples.isEmpty()) {
            item {
                EmptyHubHint("기존에 작성하신 회의록을 등록하면 소록이 문체(개조식/경어체)와 선호 섹션 구조를 학습해 로컬·AI 요약에 자동 반영합니다.")
            }
        } else {
            items(samples, key = { it.id }) { sample ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(sample.title, style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { onDelete(sample.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "패턴 삭제")
                            }
                        }
                        Text(
                            text = "감지된 문체: ${sample.toneStyle}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "섹션 패턴: ${sample.detectedSections.joinToString(" → ")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun GlossaryTab(
    terms: List<GlossaryTerm>,
    onAddClick: () -> Unit,
    onDelete: (Long) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_add_glossary_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("도메인 용어 · 오인식 교정 추가")
            }
        }
        if (terms.isEmpty()) {
            item {
                EmptyHubHint("사내 프로젝트명이나 전문 약어, 자주 오인식되는 발음을 등록하면 실시간 전사 중 즉시 교정되고 요약 품질이 높아집니다.")
            }
        } else {
            items(terms, key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.term, style = MaterialTheme.typography.titleMedium)
                            if (item.aliases.isNotEmpty()) {
                                Text(
                                    text = "자동 교정 대상: ${item.aliases.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            if (item.description.isNotBlank()) {
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { onDelete(item.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "용어 삭제")
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun SpeakersTab(
    speakers: List<SpeakerProfile>,
    enrollmentState: SpeakerEnrollmentUiState,
    onAddClick: () -> Unit,
    onRecordSample: (SpeakerProfile) -> Unit,
    onDelete: (Long) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_add_speaker_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("새 화자 프로필 등록")
            }
        }

        if (enrollmentState.feedbackMessage != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (enrollmentState.isError) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = enrollmentState.feedbackMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (enrollmentState.isError) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (enrollmentState.isRecordingSample) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { enrollmentState.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (speakers.isEmpty()) {
            item {
                EmptyHubHint("팀원 화자 프로필을 추가하고 3.5초 음성 샘플을 녹음하면 기기 내부 음향 벡터로 암호화 학습되어 회의 중 화자를 구분합니다.")
            }
        } else {
            items(speakers, key = { it.id }) { speaker ->
                val isTrainingThis = enrollmentState.isRecordingSample && enrollmentState.targetSpeakerId == speaker.id
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(speaker.colorHex))
                                )
                                Column {
                                    Text(speaker.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${speaker.role.ifBlank { "참석자" }} · 음성 샘플 ${speaker.sampleCount}회 학습",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onDelete(speaker.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "화자 삭제")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(
                            onClick = { onRecordSample(speaker) },
                            enabled = !enrollmentState.isRecordingSample,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("enroll_voice_button_${speaker.id}")
                        ) {
                            Icon(
                                imageVector = if (isTrainingThis) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isTrainingThis) "음성 특징 추출 중…"
                                else if (speaker.sampleCount > 0) "음성 샘플 추가 학습 (3.5초)"
                                else "음성 샘플 첫 학습 시작 (3.5초)"
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun CategoriesTab(
    categories: List<MeetingCategory>,
    onAddClick: () -> Unit,
    onDelete: (Long) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_add_category_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("새 회의 카테고리 추가")
            }
        }
        items(categories, key = { it.id }) { cat ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(cat.colorHex))
                        )
                        Column {
                            Text(cat.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = cat.templateSections.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onDelete(cat.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "카테고리 삭제")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun EmptyHubHint(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp)
        )
    }
}

@Composable
private fun ColorSwatchSelector(
    selected: Long,
    onSelect: (Long) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EditorialTagColors.forEach { hex ->
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .then(
                        if (selected == hex) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else Modifier
                    )
                    .clickable { onSelect(hex) }
            )
        }
    }
}
