package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

enum class ExternalApiProtocol {
    GEMINI_REST,
    OPENAI_COMPATIBLE
}

enum class FreeApiProviderId {
    GOOGLE_GEMINI,
    OPENROUTER_FREE,
    GROQ_FREE,
    CEREBRAS_FREE,
    HUGGINGFACE_FREE,
    CUSTOM_OPENAI
}

data class FreeApiProviderSpec(
    val id: FreeApiProviderId,
    val displayName: String,
    val shortName: String,
    val protocol: ExternalApiProtocol,
    val freeTierBadge: String,
    val noCardRequired: Boolean,
    val description: String,
    val baseEndpointUrl: String,
    val modelsEndpointUrl: String?,
    val supportsKeylessDiscovery: Boolean,
    val keySignupUrl: String?,
    val keyPlaceholder: String,
    val defaultModel: String,
    val recommendedModels: List<String>
)

data class DiscoveredFreeModel(
    val id: String,
    val displayName: String,
    val contextLength: Int? = null,
    val isLiveDiscovered: Boolean = true,
    val badge: String = "무료"
)

data class ProviderScanItem(
    val providerId: FreeApiProviderId,
    val isReachable: Boolean,
    val latencyMs: Long?,
    val liveFreeModelCount: Int?,
    val summaryNote: String
)

object FreeApiCatalog {
    val providers: List<FreeApiProviderSpec> = listOf(
        FreeApiProviderSpec(
            id = FreeApiProviderId.GOOGLE_GEMINI,
            displayName = "Google AI Studio (Gemini)",
            shortName = "Gemini API",
            protocol = ExternalApiProtocol.GEMINI_REST,
            freeTierBadge = "카드 불필요 · 한국어 우수",
            noCardRequired = true,
            description = "Google AI Studio 무료 티어 API 키로 Gemini Flash 모델을 직접 호출합니다. 한국어 회의록 요약과 JSON 구조화 정확도가 뛰어납니다.",
            baseEndpointUrl = "https://generativelanguage.googleapis.com/v1beta",
            modelsEndpointUrl = "https://generativelanguage.googleapis.com/v1beta/models",
            supportsKeylessDiscovery = false,
            keySignupUrl = "https://aistudio.google.com/apikey",
            keyPlaceholder = "AIza... (Google AI Studio 발급 키)",
            defaultModel = "gemini-3.8-flash",
            recommendedModels = listOf(
                "gemini-3.8-flash",
                "gemini-3.6-flash",
                "gemini-3.1-flash-lite",
                "gemini-flash-latest"
            )
        ),
        FreeApiProviderSpec(
            id = FreeApiProviderId.OPENROUTER_FREE,
            displayName = "OpenRouter 무료 모델 (:free)",
            shortName = "OpenRouter",
            protocol = ExternalApiProtocol.OPENAI_COMPATIBLE,
            freeTierBadge = "$0 모델 실시간 탐색 · 자동 라우터",
            noCardRequired = true,
            description = "결제 없이 $0 무료 모델을 실시간으로 탐색해 연결합니다. 'openrouter/free'를 선택하면 현재 사용 가능한 무료 모델로 자동 라우팅됩니다.",
            baseEndpointUrl = "https://openrouter.ai/api/v1/chat/completions",
            modelsEndpointUrl = "https://openrouter.ai/api/v1/models",
            supportsKeylessDiscovery = true,
            keySignupUrl = "https://openrouter.ai/keys",
            keyPlaceholder = "sk-or-v1-... (OpenRouter 무료 키)",
            defaultModel = "openrouter/free",
            recommendedModels = listOf(
                "openrouter/free",
                "meta-llama/llama-3.3-70b-instruct:free",
                "google/gemma-3-27b-it:free",
                "qwen/qwen3-235b-a22b:free"
            )
        ),
        FreeApiProviderSpec(
            id = FreeApiProviderId.GROQ_FREE,
            displayName = "Groq 초고속 무료 티어",
            shortName = "Groq",
            protocol = ExternalApiProtocol.OPENAI_COMPATIBLE,
            freeTierBadge = "카드 불필요 · 초고속 LPU",
            noCardRequired = true,
            description = "신용카드 등록 없이 무료 키를 발급받아 Llama 3.3 70B 등 오픈 모델을 초고속으로 실행합니다.",
            baseEndpointUrl = "https://api.groq.com/openai/v1/chat/completions",
            modelsEndpointUrl = "https://api.groq.com/openai/v1/models",
            supportsKeylessDiscovery = false,
            keySignupUrl = "https://console.groq.com/keys",
            keyPlaceholder = "gsk_... (Groq Console 무료 키)",
            defaultModel = "llama-3.3-70b-versatile",
            recommendedModels = listOf(
                "llama-3.3-70b-versatile",
                "llama-3.1-8b-instant",
                "qwen/qwen3-32b"
            )
        ),
        FreeApiProviderSpec(
            id = FreeApiProviderId.CEREBRAS_FREE,
            displayName = "Cerebras 무료 추론",
            shortName = "Cerebras",
            protocol = ExternalApiProtocol.OPENAI_COMPATIBLE,
            freeTierBadge = "초고속 무료 개발자 티어",
            noCardRequired = true,
            description = "OpenAI 호환 API로 대형 오픈 모델을 빠르게 추론할 수 있는 무료 개발자 티어를 제공합니다.",
            baseEndpointUrl = "https://api.cerebras.ai/v1/chat/completions",
            modelsEndpointUrl = "https://api.cerebras.ai/v1/models",
            supportsKeylessDiscovery = false,
            keySignupUrl = "https://cloud.cerebras.ai/",
            keyPlaceholder = "csk-... (Cerebras API 키)",
            defaultModel = "llama-3.3-70b",
            recommendedModels = listOf(
                "llama-3.3-70b",
                "llama3.1-8b"
            )
        ),
        FreeApiProviderSpec(
            id = FreeApiProviderId.HUGGINGFACE_FREE,
            displayName = "Hugging Face 무료 라우터",
            shortName = "Hugging Face",
            protocol = ExternalApiProtocol.OPENAI_COMPATIBLE,
            freeTierBadge = "무료 추론 크레딧 · 오픈 모델",
            noCardRequired = true,
            description = "Hugging Face 무료 계정의 액세스 토큰으로 Inference Providers 라우터를 통해 다양한 오픈 LLM을 연결합니다.",
            baseEndpointUrl = "https://router.huggingface.co/v1/chat/completions",
            modelsEndpointUrl = "https://router.huggingface.co/v1/models",
            supportsKeylessDiscovery = false,
            keySignupUrl = "https://huggingface.co/settings/tokens",
            keyPlaceholder = "hf_... (Hugging Face Access Token)",
            defaultModel = "Qwen/Qwen2.5-72B-Instruct",
            recommendedModels = listOf(
                "Qwen/Qwen2.5-72B-Instruct",
                "meta-llama/Llama-3.3-70B-Instruct"
            )
        ),
        FreeApiProviderSpec(
            id = FreeApiProviderId.CUSTOM_OPENAI,
            displayName = "직접 입력 (OpenAI 호환 HTTPS)",
            shortName = "사용자 API",
            protocol = ExternalApiProtocol.OPENAI_COMPATIBLE,
            freeTierBadge = "HTTPS 엔드포인트 직접 지정",
            noCardRequired = true,
            description = "OpenAI Chat Completions(/v1/chat/completions) 규격을 지원하는 다른 무료 LLM API의 HTTPS 주소를 직접 연결합니다.",
            baseEndpointUrl = "",
            modelsEndpointUrl = null,
            supportsKeylessDiscovery = false,
            keySignupUrl = null,
            keyPlaceholder = "API 키 (Bearer 토큰)",
            defaultModel = "gpt-4o-mini",
            recommendedModels = emptyList()
        )
    )

    fun getSpec(id: FreeApiProviderId): FreeApiProviderSpec =
        providers.firstOrNull { it.id == id } ?: providers.first()
}

/**
 * Validates outbound HTTPS endpoints and model identifiers to prevent cleartext leakage,
 * path injection, and private/loopback network targeting.
 */
object EndpointSecurityValidator {
    private val GEMINI_MODEL_REGEX = Regex("^[a-zA-Z0-9._-]{1,100}$")
    private val OPENAI_MODEL_REGEX = Regex("^[a-zA-Z0-9._:/-]{1,140}$")

    fun validateModelId(raw: String, protocol: ExternalApiProtocol): String {
        val candidate = raw.trim()
        if (candidate.isEmpty() || candidate.contains("..")) {
            throw IllegalArgumentException("모델 ID 형식이 올바르지 않습니다.")
        }
        val valid = when (protocol) {
            ExternalApiProtocol.GEMINI_REST -> GEMINI_MODEL_REGEX.matches(candidate)
            ExternalApiProtocol.OPENAI_COMPATIBLE -> OPENAI_MODEL_REGEX.matches(candidate)
        }
        if (!valid) {
            throw IllegalArgumentException("모델 ID에 허용되지 않는 문자가 포함되어 있습니다.")
        }
        return candidate
    }

    /**
     * Normalizes and validates an HTTPS chat-completions endpoint URL.
     * Blocks non-HTTPS schemes, embedded credentials, loopback, link-local, and private network hosts.
     */
    fun validateAndNormalizeChatEndpoint(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("API 엔드포인트 HTTPS 주소를 입력해 주세요.")
        }
        val uri = runCatching { URI(trimmed) }.getOrElse {
            throw IllegalArgumentException("올바른 HTTPS URL 형식이 아닙니다.")
        }
        validatePublicHttpsUri(uri)

        val normalized = trimmed.trimEnd('/')
        return when {
            normalized.endsWith("/chat/completions", ignoreCase = true) -> normalized
            normalized.endsWith("/v1", ignoreCase = true) -> "$normalized/chat/completions"
            else -> normalized
        }
    }

    fun deriveModelsEndpoint(chatEndpointUrl: String): String? {
        val normalized = runCatching { validateAndNormalizeChatEndpoint(chatEndpointUrl) }.getOrNull()
            ?: return null
        return if (normalized.endsWith("/chat/completions", ignoreCase = true)) {
            normalized.removeSuffix("/chat/completions") + "/models"
        } else {
            null
        }
    }

    fun validateOfficialSignupUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase() ?: return null
        val allowedHosts = setOf(
            "aistudio.google.com",
            "openrouter.ai",
            "console.groq.com",
            "cloud.cerebras.ai",
            "huggingface.co"
        )
        return if (host in allowedHosts) uri.toString() else null
    }

    /**
     * Syntactic + literal-IP validation safe to call on any thread.
     * Call [verifyResolvedHostIsPublic] on Dispatchers.IO before opening any socket.
     */
    private fun validatePublicHttpsUri(uri: URI) {
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("보안을 위해 HTTPS 주소만 연결할 수 있습니다.")
        }
        if (!uri.userInfo.isNullOrEmpty()) {
            throw IllegalArgumentException("URL에 인증 정보를 포함할 수 없습니다.")
        }
        val host = uri.host?.lowercase()?.trim()?.trim('[', ']')
            ?: throw IllegalArgumentException("유효한 호스트명이 없습니다.")
        if (
            host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host == "0.0.0.0" ||
            host == "::1" ||
            isPrivateLiteralIpv4(host) ||
            isPrivateLiteralIpv6(host)
        ) {
            throw IllegalArgumentException("로컬 또는 사설 네트워크 주소에는 연결할 수 없습니다.")
        }
    }

    /**
     * Performs DNS resolution on an IO thread to verify the target does not resolve to
     * loopback, link-local, or private network ranges.
     */
    fun verifyResolvedHostIsPublic(urlStr: String) {
        val uri = runCatching { URI(urlStr.trim()) }.getOrElse {
            throw IllegalArgumentException("올바른 HTTPS URL 형식이 아닙니다.")
        }
        validatePublicHttpsUri(uri)
        val host = uri.host?.trim()?.trim('[', ']') ?: throw IllegalArgumentException("유효한 호스트명이 없습니다.")
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull().orEmpty()
        for (addr in addresses) {
            if (
                addr.isAnyLocalAddress ||
                addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isMulticastAddress ||
                isUniqueLocalIpv6(addr)
            ) {
                throw IllegalArgumentException("사설 또는 링크-로컬 네트워크 주소에는 연결할 수 없습니다.")
            }
        }
    }

    private fun isPrivateLiteralIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 100 && b in 64..127)
    }

    private fun isPrivateLiteralIpv6(host: String): Boolean {
        if (!host.contains(':')) return false
        val lower = host.lowercase()
        return lower == "::" ||
            lower == "::1" ||
            lower.startsWith("fc") ||
            lower.startsWith("fd") ||
            lower.startsWith("fe80:")
    }

    private fun isUniqueLocalIpv6(addr: InetAddress): Boolean {
        val bytes = addr.address
        if (bytes.size != 16) return false
        val firstByte = bytes[0].toInt() and 0xFF
        return (firstByte and 0xFE) == 0xFC // fc00::/7
    }
}

/**
 * Live discovery client that queries public & authenticated model directories
 * to find currently available free LLM APIs and $0 models.
 */
class FreeApiDiscoveryService {
    companion object {
        private const val DISCOVERY_TIMEOUT_MS = 15_000
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2 MB cap
    }

    suspend fun discoverFreeModels(
        providerId: FreeApiProviderId,
        apiKey: String?,
        customEndpointUrl: String = ""
    ): Result<List<DiscoveredFreeModel>> = withContext(Dispatchers.IO) {
        runCatching {
            val spec = FreeApiCatalog.getSpec(providerId)
            val cleanKey = apiKey?.trim().orEmpty()

            when (providerId) {
                FreeApiProviderId.OPENROUTER_FREE -> fetchOpenRouterFreeModels()
                FreeApiProviderId.GOOGLE_GEMINI -> {
                    if (cleanKey.isEmpty()) {
                        spec.recommendedModels.map { modelId ->
                            DiscoveredFreeModel(
                                id = modelId,
                                displayName = modelId,
                                isLiveDiscovered = false,
                                badge = "추천 무료 티어"
                            )
                        }
                    } else {
                        fetchGeminiModels(cleanKey)
                    }
                }
                FreeApiProviderId.GROQ_FREE,
                FreeApiProviderId.CEREBRAS_FREE,
                FreeApiProviderId.HUGGINGFACE_FREE -> {
                    val modelsUrl = spec.modelsEndpointUrl
                    if (cleanKey.isEmpty() || modelsUrl == null) {
                        spec.recommendedModels.map { modelId ->
                            DiscoveredFreeModel(
                                id = modelId,
                                displayName = modelId,
                                isLiveDiscovered = false,
                                badge = "추천 무료 모델"
                            )
                        }
                    } else {
                        fetchOpenAiCompatibleModels(modelsUrl, cleanKey, providerId)
                    }
                }
                FreeApiProviderId.CUSTOM_OPENAI -> {
                    val modelsUrl = EndpointSecurityValidator.deriveModelsEndpoint(customEndpointUrl)
                        ?: throw IllegalArgumentException("먼저 유효한 HTTPS 엔드포인트 주소를 입력해 주세요.")
                    fetchOpenAiCompatibleModels(modelsUrl, cleanKey, providerId)
                }
            }
        }
    }

    /**
     * Scans curated free-tier providers concurrently:
     * - Queries OpenRouter's live public $0 models list (no API key needed)
     * - Verifies HTTPS reachability & latency of other curated free providers
     */
    suspend fun scanFreeProviders(): List<ProviderScanItem> = withContext(Dispatchers.IO) {
        coroutineScope {
            val curated = FreeApiCatalog.providers.filter { it.id != FreeApiProviderId.CUSTOM_OPENAI }
            curated.map { spec ->
                async {
                    val startMs = System.currentTimeMillis()
                    if (spec.id == FreeApiProviderId.OPENROUTER_FREE) {
                        val modelsResult = runCatching { fetchOpenRouterFreeModels() }
                        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        modelsResult.fold(
                            onSuccess = { models ->
                                ProviderScanItem(
                                    providerId = spec.id,
                                    isReachable = true,
                                    latencyMs = elapsed,
                                    liveFreeModelCount = models.size,
                                    summaryNote = "실시간 $0 무료 모델 ${models.size}개 확인 (${elapsed}ms)"
                                )
                            },
                            onFailure = {
                                ProviderScanItem(
                                    providerId = spec.id,
                                    isReachable = false,
                                    latencyMs = null,
                                    liveFreeModelCount = null,
                                    summaryNote = "응답 확인 실패 · 네트워크 상태를 확인해 주세요"
                                )
                            }
                        )
                    } else {
                        val probeUrl = spec.modelsEndpointUrl ?: spec.baseEndpointUrl
                        val reachable = probeHttpsEndpoint(probeUrl)
                        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        if (reachable) {
                            ProviderScanItem(
                                providerId = spec.id,
                                isReachable = true,
                                latencyMs = elapsed,
                                liveFreeModelCount = spec.recommendedModels.size,
                                summaryNote = "API 서버 정상 응답 (${elapsed}ms) · 추천 모델 ${spec.recommendedModels.size}개"
                            )
                        } else {
                            ProviderScanItem(
                                providerId = spec.id,
                                isReachable = false,
                                latencyMs = null,
                                liveFreeModelCount = null,
                                summaryNote = "서버 응답 지연 또는 접근 불가"
                            )
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private fun fetchOpenRouterFreeModels(): List<DiscoveredFreeModel> {
        val rawJson = executeGet(
            urlStr = "https://openrouter.ai/api/v1/models",
            headers = mapOf("Accept" to "application/json")
        )
        val root = JSONObject(rawJson)
        val data = root.optJSONArray("data") ?: return emptyList()

        val freeModels = mutableListOf<DiscoveredFreeModel>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            val validatedId = runCatching {
                EndpointSecurityValidator.validateModelId(id, ExternalApiProtocol.OPENAI_COMPATIBLE)
            }.getOrNull() ?: continue

            val pricing = item.optJSONObject("pricing")
            val promptPrice = pricing?.optString("prompt")?.toDoubleOrNull()
            val completionPrice = pricing?.optString("completion")?.toDoubleOrNull()
            val isZeroPriced = (promptPrice != null && completionPrice != null && promptPrice == 0.0 && completionPrice == 0.0)
            val isFreeTagged = validatedId.endsWith(":free") || validatedId == "openrouter/free"

            if (isZeroPriced || isFreeTagged) {
                val name = item.optString("name").trim().ifEmpty { validatedId }
                val contextLen = item.optInt("context_length", 0).takeIf { it > 0 }
                val badge = if (validatedId == "openrouter/free") "자동 무료 라우터" else "$0 무료"
                freeModels.add(
                    DiscoveredFreeModel(
                        id = validatedId,
                        displayName = name,
                        contextLength = contextLen,
                        isLiveDiscovered = true,
                        badge = badge
                    )
                )
            }
        }

        // Prioritize openrouter/free router and high-quality multilingual models for Korean meeting notes
        val preferredKeywords = listOf("openrouter/free", "gemma", "qwen", "llama-3.3", "deepseek", "gemini", "mistral")
        val sorted = freeModels.distinctBy { it.id }.sortedWith(
            compareByDescending<DiscoveredFreeModel> { it.id == "openrouter/free" }
                .thenByDescending { model ->
                    val lower = model.id.lowercase()
                    preferredKeywords.any { kw -> kw in lower }
                }
                .thenByDescending { it.contextLength ?: 0 }
        )

        val result = if (sorted.none { it.id == "openrouter/free" }) {
            listOf(
                DiscoveredFreeModel(
                    id = "openrouter/free",
                    displayName = "OpenRouter 자동 무료 라우터",
                    contextLength = null,
                    isLiveDiscovered = true,
                    badge = "자동 무료 라우터"
                )
            ) + sorted
        } else {
            sorted
        }
        return result.take(20)
    }

    private fun fetchGeminiModels(apiKey: String): List<DiscoveredFreeModel> {
        val rawJson = executeGet(
            urlStr = "https://generativelanguage.googleapis.com/v1beta/models",
            headers = mapOf(
                "Accept" to "application/json",
                "x-goog-api-key" to apiKey
            )
        )
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("models") ?: return emptyList()
        val results = mutableListOf<DiscoveredFreeModel>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val rawName = item.optString("name").removePrefix("models/").trim()
            if (!rawName.startsWith("gemini", ignoreCase = true)) continue
            if ("embedding" in rawName.lowercase() || "aqa" in rawName.lowercase()) continue

            val methods = item.optJSONArray("supportedGenerationMethods")
            var supportsGenerate = false
            if (methods != null) {
                for (m in 0 until methods.length()) {
                    if (methods.optString(m) == "generateContent") {
                        supportsGenerate = true
                        break
                    }
                }
            }
            if (!supportsGenerate) continue

            val safeId = runCatching {
                EndpointSecurityValidator.validateModelId(rawName, ExternalApiProtocol.GEMINI_REST)
            }.getOrNull() ?: continue

            val displayName = item.optString("displayName").trim().ifEmpty { safeId }
            val inputLimit = item.optInt("inputTokenLimit", 0).takeIf { it > 0 }
            results.add(
                DiscoveredFreeModel(
                    id = safeId,
                    displayName = displayName,
                    contextLength = inputLimit,
                    isLiveDiscovered = true,
                    badge = if ("flash" in safeId.lowercase()) "빠른 무료 티어" else "Gemini"
                )
            )
        }
        return results
            .sortedWith(
                compareByDescending<DiscoveredFreeModel> { "flash" in it.id.lowercase() }
                    .thenByDescending { it.id }
            )
            .take(15)
    }

    private fun fetchOpenAiCompatibleModels(
        modelsUrl: String,
        apiKey: String,
        providerId: FreeApiProviderId
    ): List<DiscoveredFreeModel> {
        val headers = mutableMapOf("Accept" to "application/json")
        if (apiKey.isNotEmpty()) {
            headers["Authorization"] = "Bearer $apiKey"
        }
        val rawJson = executeGet(modelsUrl, headers)
        val root = JSONObject(rawJson)
        val data = root.optJSONArray("data") ?: return emptyList()

        val excludedFragments = listOf("whisper", "tts", "audio", "embed", "guard", "moderation", "image", "vision-preview")
        val results = mutableListOf<DiscoveredFreeModel>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            val lower = id.lowercase()
            if (excludedFragments.any { it in lower }) continue

            val safeId = runCatching {
                EndpointSecurityValidator.validateModelId(id, ExternalApiProtocol.OPENAI_COMPATIBLE)
            }.getOrNull() ?: continue

            val ctx = item.optInt("context_window", 0)
                .takeIf { it > 0 }
                ?: item.optInt("context_length", 0).takeIf { it > 0 }

            results.add(
                DiscoveredFreeModel(
                    id = safeId,
                    displayName = safeId,
                    contextLength = ctx,
                    isLiveDiscovered = true,
                    badge = when (providerId) {
                        FreeApiProviderId.GROQ_FREE -> "Groq 실시간"
                        FreeApiProviderId.CEREBRAS_FREE -> "Cerebras 실시간"
                        FreeApiProviderId.HUGGINGFACE_FREE -> "HF 실시간"
                        else -> "사용 가능"
                    }
                )
            )
        }
        return results.distinctBy { it.id }.take(20)
    }

    private fun probeHttpsEndpoint(urlStr: String): Boolean {
        val conn = runCatching {
            (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
        }.getOrNull() ?: return false

        return try {
            val code = conn.responseCode
            // 2xx, 401, 403, or 405 all confirm the HTTPS API host is alive and reachable
            code in 200..299 || code == 401 || code == 403 || code == 405
        } catch (_: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }

    private fun executeGet(urlStr: String, headers: Map<String, String>): String {
        EndpointSecurityValidator.verifyResolvedHostIsPublic(urlStr)
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = DISCOVERY_TIMEOUT_MS
            readTimeout = DISCOVERY_TIMEOUT_MS
            instanceFollowRedirects = false
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val statusCode = conn.responseCode
            val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
            val body = readBoundedUtf8(stream)
            if (statusCode !in 200..299) {
                val friendly = when (statusCode) {
                    401, 403 -> "API 키 인증이 필요합니다. 무료 키를 입력한 뒤 다시 조회해 주세요."
                    429 -> "요청이 일시적으로 많습니다. 잠시 후 다시 시도해 주세요."
                    else -> "모델 목록을 불러오지 못했습니다 (HTTP $statusCode)."
                }
                throw IllegalStateException(friendly)
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun readBoundedUtf8(stream: InputStream?): String {
        if (stream == null) return ""
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                val allowed = minOf(read, MAX_RESPONSE_BYTES - total)
                if (allowed > 0) {
                    out.write(buf, 0, allowed)
                    total += allowed
                }
                if (total >= MAX_RESPONSE_BYTES) break
            }
            out.toString(Charsets.UTF_8.name())
        }
    }
}
