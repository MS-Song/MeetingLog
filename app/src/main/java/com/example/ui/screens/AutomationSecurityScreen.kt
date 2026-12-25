package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.FreeApiProviderId
import com.example.data.local.AppSettings
import com.example.data.model.AiProviderMode
import com.example.data.model.CalendarEventMatch
import com.example.data.model.CalendarRule
import com.example.data.model.MeetingCategory
import com.example.data.model.ThemePreference
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.FreeApiSetupCard
import com.example.util.FormatUtils
import com.example.viewmodel.FreeApiDiscoveryUiState
import com.example.viewmodel.GeminiSetupTestState

@Composable
fun AutomationSecurityScreen(
    settings: AppSettings,
    geminiTestState: GeminiSetupTestState,
    freeApiDiscoveryState: FreeApiDiscoveryUiState,
    calendarRules: List<CalendarRule>,
    categories: List<MeetingCategory>,
    upcomingEvents: List<CalendarEventMatch>,
    hasCalendarPermission: Boolean,
    isHardwareEncrypted: Boolean,
    onRequestCalendarPermission: () -> Unit,
    onAddCalendarRule: (keyword: String, categoryId: Long?) -> Unit,
    onToggleCalendarRule: (CalendarRule, Boolean) -> Unit,
    onDeleteCalendarRule: (Long) -> Unit,
    onSetOfflineFirstSpeech: (Boolean) -> Unit,
    onSetAutoEnhanceOnline: (Boolean) -> Unit,
    onSetCalendarAutoRoutine: (Boolean) -> Unit,
    onSetThemePreference: (ThemePreference) -> Unit,
    onSetAiProviderMode: (AiProviderMode) -> Unit,
    onSelectExternalProvider: (FreeApiProviderId) -> Unit,
    onSelectProviderModel: (FreeApiProviderId, String) -> Unit,
    onSaveExternalProviderConfig: (providerId: FreeApiProviderId, apiKey: String, modelId: String, customEndpointUrl: String) -> Unit,
    onClearExternalProviderKey: (FreeApiProviderId) -> Unit,
    onTestExternalProviderConnection: (providerId: FreeApiProviderId, draftKey: String, modelId: String, customEndpointUrl: String) -> Unit,
    onScanFreeApiProviders: () -> Unit,
    onDiscoverModelsForProvider: (providerId: FreeApiProviderId, draftKey: String, customEndpointUrl: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddRuleDialog by remember { mutableStateOf(false) }
    val catMap = remember(categories) { categories.associateBy { it.id } }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "자동화 · AI 설정 · 보안",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "무료 AI API 탐색 및 연결, 캘린더 자동화, 오프라인 최적화와 AES-256 암호화를 관리합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Security Verification Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isHardwareEncrypted) "Android Keystore AES-256-GCM 암호화 활성"
                                else "로컬 AES-256-GCM 암호화 활성",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "모든 회의록, 음성 특징 벡터, 오디오 파일 및 환경설정에 직접 입력한 무료 AI API 키는 기기 내부에만 암호화 저장됩니다. 소스 코드와 APK에는 어떤 비밀 키도 포함되지 않습니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }

            // Free AI API Finder & Connector Section
            item {
                EditorialSectionHeader(
                    title = "AI 연동 · 무료 API 탐색",
                    subtitle = "내장 무료 AI, 외부 무료 LLM API 탐색·연결, 또는 오프라인 전용"
                )
            }

            item {
                FreeApiSetupCard(
                    settings = settings,
                    testState = geminiTestState,
                    discoveryState = freeApiDiscoveryState,
                    onSelectMode = onSetAiProviderMode,
                    onSelectProvider = onSelectExternalProvider,
                    onSelectModel = onSelectProviderModel,
                    onSaveProviderConfig = onSaveExternalProviderConfig,
                    onClearProviderKey = onClearExternalProviderKey,
                    onTestConnection = onTestExternalProviderConnection,
                    onScanFreeProviders = onScanFreeApiProviders,
                    onDiscoverModelsForProvider = onDiscoverModelsForProvider,
                    onSetAutoEnhanceOnline = onSetAutoEnhanceOnline
                )
            }

            // Calendar Auto-Start Section
            item {
                EditorialSectionHeader(
                    title = "구글 캘린더 자동화 규칙",
                    subtitle = "특정 키워드가 포함된 일정만 회의로 인식",
                    trailing = {
                        TextButton(
                            onClick = { showAddRuleDialog = true },
                            modifier = Modifier.testTag("add_calendar_rule_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("규칙 추가")
                        }
                    }
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingSwitchRow(
                            title = "일정 시작 시 자동 녹음 루틴 활성화",
                            description = "키워드가 일치하는 캘린더 일정 시작 시각에 자동으로 녹음 시작을 안내·트리거합니다.",
                            checked = settings.calendarAutoRoutineEnabled,
                            onCheckedChange = onSetCalendarAutoRoutine,
                            testTag = "switch_calendar_auto_routine"
                        )
                        if (!hasCalendarPermission) {
                            FilledTonalButton(
                                onClick = onRequestCalendarPermission,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("기기 구글 캘린더 읽기 권한 허용")
                            }
                        } else if (upcomingEvents.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "감지된 예정 회의 (${upcomingEvents.size}건)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            upcomingEvents.take(3).forEach { ev ->
                                Text(
                                    text = "• [${ev.matchedRuleKeyword}] ${ev.title} (${FormatUtils.formatDateTime(ev.startTimeMillis)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            items(calendarRules, key = { it.id }) { rule ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("제목 포함 키워드: '${rule.keyword}'", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "연결 카테고리: ${catMap[rule.categoryId]?.name ?: "기본"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = rule.autoStartEnabled,
                                onCheckedChange = { onToggleCalendarRule(rule, it) }
                            )
                            IconButton(onClick = { onDeleteCalendarRule(rule.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "규칙 삭제")
                            }
                        }
                    }
                }
            }

            // Offline Speech Optimization
            item {
                EditorialSectionHeader(
                    title = "오프라인 음성 인식 최적화",
                    subtitle = "네트워크 없이도 기기 내부 자원 우선 사용"
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        SettingSwitchRow(
                            title = "온디바이스 오프라인 음성 인식 우선",
                            description = "기기 내 오프라인 음성 모델을 우선 사용하여 네트워크 없이도 실시간 전사를 유지합니다.",
                            checked = settings.offlineFirstSpeech,
                            onCheckedChange = onSetOfflineFirstSpeech,
                            testTag = "switch_offline_speech"
                        )
                    }
                }
            }

            // Editorial Theme Selection
            item {
                EditorialSectionHeader(title = "화면 스타일", subtitle = "에디토리얼 라이트 / 딥 잉크 다크")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { pref ->
                        val label = when (pref) {
                            ThemePreference.SYSTEM -> "시스템 설정"
                            ThemePreference.LIGHT -> "웜 페이퍼 라이트"
                            ThemePreference.DARK -> "딥 잉크 다크"
                        }
                        FilterChip(
                            selected = settings.themePreference == pref,
                            onClick = { onSetThemePreference(pref) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("theme_chip_${pref.name}")
                        )
                    }
                }
            }

            // Git Repository Sync Note
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text("Git 저장소 · 릴리스 APK 보안", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "API 키와 키스토어는 Git에 포함되지 않습니다. GitHub Release로 배포한 APK를 설치한 뒤 위 '무료 API 찾기'에서 Google AI Studio, OpenRouter, Groq 등의 무료 API를 연결해 바로 사용할 수 있습니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(84.dp)) }
        }
    }

    if (showAddRuleDialog) {
        var keyword by remember { mutableStateOf("") }
        var selectedCatId by remember(categories) { mutableStateOf(categories.firstOrNull()?.id) }
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("캘린더 자동 인식 키워드 추가", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        label = { Text("일정 제목 키워드 (예: [회의], 스크럼)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calendar_rule_keyword_input")
                    )
                    if (categories.isNotEmpty()) {
                        Text("자동 분류 카테고리", style = MaterialTheme.typography.labelLarge)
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
                    onClick = {
                        if (keyword.isNotBlank()) {
                            onAddCalendarRule(keyword, selectedCatId)
                            showAddRuleDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_calendar_rule_button")
                ) { Text("추가") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("취소") }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
