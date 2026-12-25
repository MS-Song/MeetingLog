package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.DiscoveredFreeModel
import com.example.ai.EndpointSecurityValidator
import com.example.ai.ExternalApiProtocol
import com.example.ai.FreeApiCatalog
import com.example.ai.FreeApiProviderId
import com.example.ai.FreeApiProviderSpec
import com.example.ai.ProviderScanItem
import com.example.data.local.AppSettings
import com.example.data.model.AiProviderMode
import com.example.viewmodel.FreeApiDiscoveryUiState
import com.example.viewmodel.GeminiSetupTestState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FreeApiSetupCard(
    settings: AppSettings,
    testState: GeminiSetupTestState,
    discoveryState: FreeApiDiscoveryUiState,
    onSelectMode: (AiProviderMode) -> Unit,
    onSelectProvider: (FreeApiProviderId) -> Unit,
    onSelectModel: (FreeApiProviderId, String) -> Unit,
    onSaveProviderConfig: (providerId: FreeApiProviderId, apiKey: String, modelId: String, customEndpointUrl: String) -> Unit,
    onClearProviderKey: (FreeApiProviderId) -> Unit,
    onTestConnection: (providerId: FreeApiProviderId, draftKey: String, modelId: String, customEndpointUrl: String) -> Unit,
    onScanFreeProviders: () -> Unit,
    onDiscoverModelsForProvider: (providerId: FreeApiProviderId, draftKey: String, customEndpointUrl: String) -> Unit,
    onSetAutoEnhanceOnline: (Boolean) -> Unit
) {
    val activeProviderId = settings.externalProviderId
    val activeSpec = remember(activeProviderId) { FreeApiCatalog.getSpec(activeProviderId) }
    val uriHandler = LocalUriHandler.current

    var apiKeyDraft by remember(activeProviderId) { mutableStateOf("") }
    var showKeyText by remember(activeProviderId) { mutableStateOf(false) }
    var modelDraft by remember(activeProviderId, settings.activeExternalModel) {
        mutableStateOf(settings.activeExternalModel)
    }
    var customEndpointDraft by remember(settings.customOpenAiEndpoint) {
        mutableStateOf(settings.customOpenAiEndpoint)
    }
    var showFinderDialog by remember { mutableStateOf(false) }

    val openVerifiedUrl: (String?) -> Unit = { rawUrl ->
        val safeUrl = EndpointSecurityValidator.validateOfficialSignupUrl(rawUrl)
        if (safeUrl != null) {
            runCatching { uriHandler.openUri(safeUrl) }
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "요약 엔진 모드",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FilledTonalButton(
                    onClick = { showFinderDialog = true },
                    modifier = Modifier.testTag("open_free_api_finder_button")
                ) {
                    Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("무료 API 찾기")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = settings.aiProviderMode == AiProviderMode.FIREBASE_AI,
                    onClick = { onSelectMode(AiProviderMode.FIREBASE_AI) },
                    label = { Text("내장 무료 AI") },
                    modifier = Modifier.testTag("ai_mode_firebase")
                )
                FilterChip(
                    selected = settings.aiProviderMode == AiProviderMode.CUSTOM_API_KEY,
                    onClick = { onSelectMode(AiProviderMode.CUSTOM_API_KEY) },
                    label = {
                        Text(
                            if (settings.aiProviderMode == AiProviderMode.CUSTOM_API_KEY) {
                                "무료 API (${activeSpec.shortName})"
                            } else {
                                "무료 API 연결"
                            }
                        )
                    },
                    modifier = Modifier.testTag("ai_mode_custom_key")
                )
                FilterChip(
                    selected = settings.aiProviderMode == AiProviderMode.LOCAL_ONLY,
                    onClick = { onSelectMode(AiProviderMode.LOCAL_ONLY) },
                    label = { Text("오프라인 로컬 전용") },
                    modifier = Modifier.testTag("ai_mode_local_only")
                )
            }

            when (settings.aiProviderMode) {
                AiProviderMode.FIREBASE_AI -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Firebase AI Logic + App Check로 별도 API 키 없이 무료 Gemini 모델을 바로 사용합니다. OpenRouter($0 무료 모델), Groq, Google AI Studio 등 다른 무료 API를 찾아 연결하려면 위 '무료 API 찾기'를 눌러 보세요.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                AiProviderMode.CUSTOM_API_KEY -> {
                    // Quick Provider Selector Chips
                    Text(
                        text = "무료 API 제공자 선택",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FreeApiCatalog.providers.forEach { spec ->
                            val hasKey = !settings.providerKeyMasks[spec.id].isNullOrBlank()
                            FilterChip(
                                selected = activeProviderId == spec.id,
                                onClick = { onSelectProvider(spec.id) },
                                label = {
                                    Text(
                                        text = if (hasKey) "${spec.shortName} ✓" else spec.shortName,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("provider_chip_${spec.id.name}")
                            )
                        }
                    }

                    // Active provider info & quick official free key link
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeSpec.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = activeSpec.freeTierBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (activeSpec.keySignupUrl != null) {
                                    TextButton(
                                        onClick = { openVerifiedUrl(activeSpec.keySignupUrl) },
                                        modifier = Modifier.testTag("open_key_signup_${activeSpec.id.name}")
                                    ) {
                                        Text("무료 키 발급")
                                        Spacer(Modifier.width(4.dp))
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            Text(
                                text = activeSpec.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (settings.hasActiveExternalKey) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            EditorialPillBadge(
                                label = "암호화 저장됨 · ${settings.activeExternalKeyMask}",
                                icon = Icons.Rounded.Key,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            TextButton(
                                onClick = {
                                    apiKeyDraft = ""
                                    onClearProviderKey(activeProviderId)
                                },
                                modifier = Modifier.testTag("clear_gemini_api_key_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("키 삭제")
                            }
                        }
                    }

                    if (activeProviderId == FreeApiProviderId.CUSTOM_OPENAI) {
                        OutlinedTextField(
                            value = customEndpointDraft,
                            onValueChange = { customEndpointDraft = it },
                            label = { Text("OpenAI 호환 HTTPS 엔드포인트 URL") },
                            placeholder = { Text("https://api.example.com/v1/chat/completions") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_openai_endpoint_input")
                        )
                    }

                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        label = {
                            Text(
                                if (settings.hasActiveExternalKey) "새 ${activeSpec.shortName} API 키로 교체"
                                else "${activeSpec.shortName} API 키 입력"
                            )
                        },
                        placeholder = { Text(activeSpec.keyPlaceholder) },
                        singleLine = true,
                        visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showKeyText = !showKeyText },
                                modifier = Modifier.testTag("toggle_api_key_visibility_button")
                            ) {
                                Icon(
                                    imageVector = if (showKeyText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showKeyText) "API 키 숨기기" else "API 키 보기"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_api_key_input")
                    )

                    // Live Model Discovery Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "사용할 무료 모델",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = {
                                onDiscoverModelsForProvider(activeProviderId, apiKeyDraft, customEndpointDraft)
                            },
                            enabled = !discoveryState.isLoadingModels,
                            modifier = Modifier.testTag("discover_free_models_button")
                        ) {
                            if (discoveryState.isLoadingModels) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("탐색 중…")
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (activeSpec.supportsKeylessDiscovery) "$0 무료 모델 실시간 찾기"
                                    else "사용 가능 모델 조회"
                                )
                            }
                        }
                    }

                    val liveModelsForCurrent = if (discoveryState.discoveredModelsForProvider == activeProviderId) {
                        discoveryState.discoveredModels
                    } else {
                        emptyList()
                    }

                    if (liveModelsForCurrent.isNotEmpty()) {
                        DiscoveredModelsStrip(
                            models = liveModelsForCurrent,
                            selectedModelId = modelDraft,
                            onPickModel = { picked ->
                                modelDraft = picked
                                onSelectModel(activeProviderId, picked)
                            }
                        )
                    } else if (activeSpec.recommendedModels.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            activeSpec.recommendedModels.forEach { modelId ->
                                FilterChip(
                                    selected = modelDraft == modelId,
                                    onClick = {
                                        modelDraft = modelId
                                        onSelectModel(activeProviderId, modelId)
                                    },
                                    label = { Text(modelId, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("gemini_model_chip_$modelId")
                                )
                            }
                        }
                    }

                    if (discoveryState.statusMessage != null && discoveryState.discoveredModelsForProvider == activeProviderId) {
                        StatusBanner(
                            message = discoveryState.statusMessage,
                            isSuccess = !discoveryState.isError
                        )
                    }

                    OutlinedTextField(
                        value = modelDraft,
                        onValueChange = { modelDraft = it },
                        label = { Text("모델 ID 직접 지정") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_model_input")
                    )

                    val hasEndpointChanged = activeProviderId == FreeApiProviderId.CUSTOM_OPENAI &&
                        customEndpointDraft.trim() != settings.customOpenAiEndpoint
                    val hasModelChanged = modelDraft.trim().isNotEmpty() && modelDraft.trim() != settings.activeExternalModel

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveProviderConfig(activeProviderId, apiKeyDraft, modelDraft, customEndpointDraft)
                                if (apiKeyDraft.isNotBlank()) {
                                    apiKeyDraft = ""
                                    showKeyText = false
                                }
                            },
                            enabled = apiKeyDraft.isNotBlank() || hasModelChanged || hasEndpointChanged,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_gemini_api_key_button")
                        ) {
                            Text(if (apiKeyDraft.isNotBlank()) "암호화 저장" else "설정 저장")
                        }
                        OutlinedButton(
                            onClick = {
                                onTestConnection(activeProviderId, apiKeyDraft, modelDraft, customEndpointDraft)
                            },
                            enabled = !testState.isTesting && (apiKeyDraft.isNotBlank() || settings.hasActiveExternalKey),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("test_gemini_api_key_button")
                        ) {
                            if (testState.isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("확인 중…")
                            } else {
                                Text("연결 테스트")
                            }
                        }
                    }

                    val headerDesc = if (activeSpec.protocol == ExternalApiProtocol.GEMINI_REST) {
                        "HTTPS 헤더(x-goog-api-key)"
                    } else {
                        "HTTPS 헤더(Authorization: Bearer)"
                    }
                    Text(
                        text = "입력한 키는 이 기기의 Android Keystore AES-256-GCM으로 암호화 저장되며, 요청 시 ${headerDesc}로만 선택한 HTTPS 서버에 전송됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AiProviderMode.LOCAL_ONLY -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "외부 AI 서버로 대화 내용이 전혀 전송되지 않으며, 기기 내부의 온디바이스 로컬 요약 엔진만 사용합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (testState.message != null) {
                StatusBanner(
                    message = testState.message,
                    isSuccess = testState.isSuccess
                )
            }

            if (settings.aiProviderMode != AiProviderMode.LOCAL_ONLY) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("온라인 시 AI 자동 정교화", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "오프라인에서 생성한 로컬 요약을 네트워크 복구 시 현재 연결된 AI로 자동 보강합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoEnhanceWhenOnline,
                        onCheckedChange = onSetAutoEnhanceOnline,
                        modifier = Modifier.testTag("switch_auto_enhance_ai")
                    )
                }
            }
        }
    }

    if (showFinderDialog) {
        FreeApiExplorerDialog(
            settings = settings,
            discoveryState = discoveryState,
            onScanNow = onScanFreeProviders,
            onOpenSignupUrl = openVerifiedUrl,
            onSelectProviderAndConnect = { providerId ->
                showFinderDialog = false
                onSelectProvider(providerId)
                if (providerId == FreeApiProviderId.OPENROUTER_FREE) {
                    onDiscoverModelsForProvider(providerId, "", "")
                }
            },
            onDismiss = { showFinderDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoveredModelsStrip(
    models: List<DiscoveredFreeModel>,
    selectedModelId: String,
    onPickModel: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        models.take(12).forEach { model ->
            val ctxLabel = model.contextLength?.let { ctx ->
                if (ctx >= 1000) " · ${ctx / 1000}K" else ""
            }.orEmpty()
            FilterChip(
                selected = selectedModelId == model.id,
                onClick = { onPickModel(model.id) },
                label = {
                    Text(
                        text = "${model.id}$ctxLabel",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier.testTag("discovered_model_chip_${model.id}")
            )
        }
    }
}

@Composable
private fun FreeApiExplorerDialog(
    settings: AppSettings,
    discoveryState: FreeApiDiscoveryUiState,
    onScanNow: () -> Unit,
    onOpenSignupUrl: (String?) -> Unit,
    onSelectProviderAndConnect: (FreeApiProviderId) -> Unit,
    onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) {
        if (discoveryState.scanItems.isEmpty() && !discoveryState.isScanningProviders) {
            onScanNow()
        }
    }

    val scanMap = remember(discoveryState.scanItems) {
        discoveryState.scanItems.associateBy { it.providerId }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("무료 제공 AI API 탐색", style = MaterialTheme.typography.titleLarge)
                IconButton(
                    onClick = onScanNow,
                    enabled = !discoveryState.isScanningProviders,
                    modifier = Modifier.testTag("rescan_free_apis_button")
                ) {
                    if (discoveryState.isScanningProviders) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "무료 API 다시 탐색")
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "신용카드 없이 무료 티어를 제공하는 주요 LLM API의 연결 상태와 OpenRouter 실시간 $0 무료 모델을 확인하고 바로 연결할 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (discoveryState.statusMessage != null) {
                    StatusBanner(
                        message = discoveryState.statusMessage,
                        isSuccess = !discoveryState.isError
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(FreeApiCatalog.providers, key = { it.id.name }) { spec ->
                        FreeApiProviderChoiceCard(
                            spec = spec,
                            scanItem = scanMap[spec.id],
                            isCurrentlySelected = settings.aiProviderMode == AiProviderMode.CUSTOM_API_KEY &&
                                settings.externalProviderId == spec.id,
                            hasSavedKey = !settings.providerKeyMasks[spec.id].isNullOrBlank(),
                            onOpenSignup = { onOpenSignupUrl(spec.keySignupUrl) },
                            onSelect = { onSelectProviderAndConnect(spec.id) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}

@Composable
private fun FreeApiProviderChoiceCard(
    spec: FreeApiProviderSpec,
    scanItem: ProviderScanItem?,
    isCurrentlySelected: Boolean,
    hasSavedKey: Boolean,
    onOpenSignup: () -> Unit,
    onSelect: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentlySelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrentlySelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = spec.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (hasSavedKey) {
                    EditorialPillBadge(
                        label = "키 저장됨",
                        icon = Icons.Rounded.Key,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Text(
                text = spec.freeTierBadge,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = spec.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (scanItem != null) {
                Text(
                    text = if (scanItem.isReachable) "● ${scanItem.summaryNote}" else "○ ${scanItem.summaryNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (scanItem.isReachable) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.secondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (spec.keySignupUrl != null) {
                    OutlinedButton(
                        onClick = onOpenSignup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_signup_${spec.id.name}")
                    ) {
                        Text("무료 키 발급", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Button(
                    onClick = onSelect,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dialog_select_provider_${spec.id.name}")
                ) {
                    Text(
                        if (isCurrentlySelected) "선택됨" else "이 API 연결",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBanner(
    message: String,
    isSuccess: Boolean
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSuccess) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isSuccess) Icons.Rounded.CheckCircleOutline else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (isSuccess) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
