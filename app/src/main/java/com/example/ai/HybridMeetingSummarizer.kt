package com.example.ai

import android.util.Log
import com.example.data.model.ActionItem
import com.example.data.model.GlossaryTerm
import com.example.data.model.MeetingCategory
import com.example.data.model.StyleSample
import com.example.data.model.TranscriptSegment
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "HybridSummarizer"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val REST_TIMEOUT_MS = 35_000
private const val MAX_REST_RESPONSE_BYTES = 1024 * 1024 // 1 MB cap

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val SYSTEM_PROMPT_TEXT = """
    당신은 한국어 전문 회의록 편집자 '소록(Sorok)'입니다.
    사용자가 사전에 등록한 '도메인 용어 사전'의 표기를 정확히 지키고,
    '기존 회의록 스타일 샘플'의 문체(개조식/경어체 등)와 섹션 구성을 충실히 반영하여 회의록을 작성합니다.
    [중요 발언] 및 [북마크] 태그가 붙은 발화는 반드시 요약과 결정사항에 우선 반영하세요.
    대화 내용에 없는 사실은 지어내지 말고, 담당자나 마감일이 불분명하면 '미지정' 또는 '추후 협의'로 표기하세요.
""".trimIndent()

private val OPENAI_JSON_FORMAT_DIRECTIVE = """
    반드시 설명 없이 아래 JSON 객체 형식만 반환하세요:
    {
      "summaryText": "한국어 구조화 회의 요약문",
      "decisions": ["핵심 결정사항 1", "핵심 결정사항 2"],
      "actionItems": [
        {"task": "실행 과제", "assignee": "담당자 또는 미지정", "dueDate": "마감일 또는 추후 협의"}
      ],
      "keywords": ["키워드1", "키워드2", "키워드3"]
    }
""".trimIndent()

/**
 * Hybrid meeting summarizer supporting three cloud paths:
 * 1) Built-in Firebase AI Logic (free Gemini models via App Check, no API key required)
 * 2) User-supplied Google Gemini API key (HTTPS x-goog-api-key header)
 * 3) Free-tier OpenAI-compatible LLM APIs (OpenRouter :free, Groq, Cerebras, Hugging Face, or custom HTTPS endpoint)
 */
class HybridMeetingSummarizer {

    private val summarySchema = Schema.obj(
        properties = mapOf(
            "summaryText" to Schema.string(
                description = "사용자의 기존 회의록 문체와 섹션 구조를 따른 한국어 구조화 회의 요약문"
            ),
            "decisions" to Schema.array(
                items = Schema.string(),
                description = "회의에서 확정되거나 합의된 핵심 결정사항 목록"
            ),
            "actionItems" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "task" to Schema.string(description = "구체적인 실행 과제"),
                        "assignee" to Schema.string(description = "담당자 이름 또는 미지정"),
                        "dueDate" to Schema.string(description = "마감일 표기 또는 추후 협의")
                    )
                ),
                description = "담당자와 마감일이 포함된 액션 아이템 목록"
            ),
            "keywords" to Schema.array(
                items = Schema.string(),
                description = "빠른 검색을 위한 핵심 키워드 및 도메인 용어 3~6개"
            )
        )
    )

    private val systemPrompt = content {
        text(SYSTEM_PROMPT_TEXT)
    }

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = summarySchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun enhanceWithGemini(
        meetingId: Long,
        title: String,
        category: MeetingCategory?,
        segments: List<TranscriptSegment>,
        glossary: List<GlossaryTerm>,
        styleSamples: List<StyleSample>,
        onStreamingChars: (Int) -> Unit = {}
    ): StructuredSummaryResult {
        val promptText = buildPrompt(title, category, segments, glossary, styleSamples)

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamingChars(buffer.length)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI 모델이 빈 응답을 반환했습니다.")
        }

        return parseStructuredSummaryJson(meetingId, jsonString)
    }

    /**
     * Dispatches summarization to any configured external free-tier API provider
     * (Google Gemini REST or OpenAI-compatible HTTPS endpoints like OpenRouter, Groq, Cerebras, Hugging Face).
     */
    suspend fun enhanceWithExternalProvider(
        providerId: FreeApiProviderId,
        apiKey: String,
        modelName: String,
        customEndpointUrl: String,
        meetingId: Long,
        title: String,
        category: MeetingCategory?,
        segments: List<TranscriptSegment>,
        glossary: List<GlossaryTerm>,
        styleSamples: List<StyleSample>,
        onStreamingChars: (Int) -> Unit = {}
    ): StructuredSummaryResult {
        val spec = FreeApiCatalog.getSpec(providerId)
        return when (spec.protocol) {
            ExternalApiProtocol.GEMINI_REST -> enhanceWithCustomApiKey(
                apiKey = apiKey,
                modelName = modelName,
                meetingId = meetingId,
                title = title,
                category = category,
                segments = segments,
                glossary = glossary,
                styleSamples = styleSamples,
                onStreamingChars = onStreamingChars
            )
            ExternalApiProtocol.OPENAI_COMPATIBLE -> enhanceWithOpenAiCompatibleApi(
                providerId = providerId,
                endpointUrl = resolveChatEndpoint(spec, customEndpointUrl),
                apiKey = apiKey,
                modelName = modelName,
                meetingId = meetingId,
                title = title,
                category = category,
                segments = segments,
                glossary = glossary,
                styleSamples = styleSamples,
                onStreamingChars = onStreamingChars
            )
        }
    }

    /**
     * Tests connection to any configured external free-tier API provider.
     */
    suspend fun testExternalProvider(
        providerId: FreeApiProviderId,
        apiKey: String,
        modelName: String,
        customEndpointUrl: String = ""
    ): Result<String> {
        val spec = FreeApiCatalog.getSpec(providerId)
        return when (spec.protocol) {
            ExternalApiProtocol.GEMINI_REST -> testCustomApiKey(apiKey, modelName)
            ExternalApiProtocol.OPENAI_COMPATIBLE -> testOpenAiCompatibleApi(
                providerId = providerId,
                endpointUrl = runCatching { resolveChatEndpoint(spec, customEndpointUrl) }
                    .getOrElse { return Result.failure(it) },
                apiKey = apiKey,
                modelName = modelName
            )
        }
    }

    /**
     * Calls the official Gemini Developer API over HTTPS using a user-supplied key stored
     * encrypted in Android Keystore. Key is sent only via the x-goog-api-key header.
     */
    suspend fun enhanceWithCustomApiKey(
        apiKey: String,
        modelName: String,
        meetingId: Long,
        title: String,
        category: MeetingCategory?,
        segments: List<TranscriptSegment>,
        glossary: List<GlossaryTerm>,
        styleSamples: List<StyleSample>,
        onStreamingChars: (Int) -> Unit = {}
    ): StructuredSummaryResult = withContext(Dispatchers.IO) {
        val safeModel = EndpointSecurityValidator.validateModelId(modelName, ExternalApiProtocol.GEMINI_REST)
        val promptText = buildPrompt(title, category, segments, glossary, styleSamples)

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT_TEXT)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", promptText)))
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", buildRestResponseSchema())
                    .put("maxOutputTokens", 4096)
            )
        }

        val responseText = executeGeminiRestRequest(apiKey = apiKey, safeModel = safeModel, body = payload)
        onStreamingChars(responseText.length)
        parseStructuredSummaryJson(meetingId, responseText)
    }

    suspend fun testCustomApiKey(apiKey: String, modelName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeModel = EndpointSecurityValidator.validateModelId(modelName, ExternalApiProtocol.GEMINI_REST)
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Gemini API 키를 입력해 주세요." }

            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", "OK라고 한 단어로만 답해주세요.")))
                    )
                )
                put("generationConfig", JSONObject().put("maxOutputTokens", 16))
            }

            val reply = executeGeminiRestRequest(apiKey = cleanKey, safeModel = safeModel, body = payload)
            "연결 성공 ($safeModel · 응답: ${reply.trim().take(24)})"
        }
    }

    private suspend fun enhanceWithOpenAiCompatibleApi(
        providerId: FreeApiProviderId,
        endpointUrl: String,
        apiKey: String,
        modelName: String,
        meetingId: Long,
        title: String,
        category: MeetingCategory?,
        segments: List<TranscriptSegment>,
        glossary: List<GlossaryTerm>,
        styleSamples: List<StyleSample>,
        onStreamingChars: (Int) -> Unit = {}
    ): StructuredSummaryResult = withContext(Dispatchers.IO) {
        val safeModel = EndpointSecurityValidator.validateModelId(modelName, ExternalApiProtocol.OPENAI_COMPATIBLE)
        val promptText = buildPrompt(title, category, segments, glossary, styleSamples)
        val systemContent = "$SYSTEM_PROMPT_TEXT\n\n$OPENAI_JSON_FORMAT_DIRECTIVE"

        fun createPayload(includeJsonMode: Boolean): JSONObject = JSONObject().apply {
            put("model", safeModel)
            put("temperature", 0.2)
            put("max_tokens", 2048)
            if (includeJsonMode) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemContent))
                    .put(JSONObject().put("role", "user").put("content", promptText))
            )
        }

        val responseText = try {
            executeOpenAiChatRequest(
                providerId = providerId,
                endpointUrl = endpointUrl,
                apiKey = apiKey,
                body = createPayload(includeJsonMode = true)
            )
        } catch (e: OpenAiBadRequestException) {
            // Some free models do not support response_format=json_object; retry with prompt-enforced JSON
            executeOpenAiChatRequest(
                providerId = providerId,
                endpointUrl = endpointUrl,
                apiKey = apiKey,
                body = createPayload(includeJsonMode = false)
            )
        }

        onStreamingChars(responseText.length)
        parseStructuredSummaryJson(meetingId, responseText)
    }

    private suspend fun testOpenAiCompatibleApi(
        providerId: FreeApiProviderId,
        endpointUrl: String,
        apiKey: String,
        modelName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeModel = EndpointSecurityValidator.validateModelId(modelName, ExternalApiProtocol.OPENAI_COMPATIBLE)
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "${FreeApiCatalog.getSpec(providerId).shortName} API 키를 입력해 주세요." }

            val payload = JSONObject().apply {
                put("model", safeModel)
                put("max_tokens", 16)
                put("temperature", 0.0)
                put(
                    "messages",
                    JSONArray().put(
                        JSONObject().put("role", "user").put("content", "Reply with only OK.")
                    )
                )
            }
            val reply = executeOpenAiChatRequest(
                providerId = providerId,
                endpointUrl = endpointUrl,
                apiKey = cleanKey,
                body = payload
            )
            "연결 성공 (${FreeApiCatalog.getSpec(providerId).shortName} · $safeModel · 응답: ${reply.trim().take(24)})"
        }
    }

    private fun resolveChatEndpoint(spec: FreeApiProviderSpec, customEndpointUrl: String): String {
        val raw = if (spec.id == FreeApiProviderId.CUSTOM_OPENAI) customEndpointUrl else spec.baseEndpointUrl
        return EndpointSecurityValidator.validateAndNormalizeChatEndpoint(raw)
    }

    private class OpenAiBadRequestException(message: String) : IllegalStateException(message)

    private fun executeOpenAiChatRequest(
        providerId: FreeApiProviderId,
        endpointUrl: String,
        apiKey: String,
        body: JSONObject
    ): String {
        EndpointSecurityValidator.verifyResolvedHostIsPublic(endpointUrl)
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = REST_TIMEOUT_MS
            readTimeout = REST_TIMEOUT_MS
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            if (providerId == FreeApiProviderId.OPENROUTER_FREE) {
                setRequestProperty("X-Title", "Sorok Meeting Notes")
            }
        }

        return try {
            conn.outputStream.use { out ->
                out.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val statusCode = conn.responseCode
            val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
            val rawResponse = readBoundedUtf8(stream)

            if (statusCode !in 200..299) {
                val apiMsg = runCatching {
                    val root = JSONObject(rawResponse)
                    root.optJSONObject("error")?.optString("message")
                        ?: root.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "요청 실패 (HTTP $statusCode)"

                if (statusCode == 400) {
                    throw OpenAiBadRequestException("요청 형식을 확인해 주세요: $apiMsg")
                }
                val friendly = when (statusCode) {
                    401, 403 -> "API 키 인증에 실패했습니다. 무료 키가 올바르게 입력되었는지 확인해 주세요."
                    404 -> "선택한 모델 또는 엔드포인트를 찾을 수 없습니다. 실시간 모델 찾기로 다시 선택해 보세요."
                    429 -> "해당 무료 API의 분당/일일 무료 한도를 초과했습니다. 잠시 후 재시도하거나 다른 무료 API로 전환해 보세요."
                    else -> apiMsg
                }
                throw IllegalStateException(friendly)
            }

            val root = JSONObject(rawResponse)
            val choices = root.optJSONArray("choices")
                ?: throw IllegalStateException("AI 응답에 choices 항목이 없습니다.")
            val message = choices.optJSONObject(0)?.optJSONObject("message")
                ?: throw IllegalStateException("AI 응답 메시지가 비어 있습니다.")
            val content = message.optString("content").trim()
            if (content.isEmpty()) {
                throw IllegalStateException("AI 모델이 빈 텍스트를 반환했습니다.")
            }
            content
        } finally {
            conn.disconnect()
        }
    }

    private fun executeGeminiRestRequest(
        apiKey: String,
        safeModel: String,
        body: JSONObject
    ): String {
        val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = REST_TIMEOUT_MS
            readTimeout = REST_TIMEOUT_MS
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey.trim())
        }

        return try {
            conn.outputStream.use { out ->
                out.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val statusCode = conn.responseCode
            val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
            val rawResponse = readBoundedUtf8(stream)

            if (statusCode !in 200..299) {
                val apiMsg = runCatching {
                    JSONObject(rawResponse).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "요청 실패 (HTTP $statusCode)"
                val friendly = when (statusCode) {
                    400 -> "요청 또는 API 키/모델 형식을 확인해 주세요: $apiMsg"
                    401, 403 -> "API 키 인증에 실패했습니다. 키 유효성과 권한을 확인해 주세요."
                    404 -> "선택한 모델($safeModel)을 찾을 수 없습니다."
                    429 -> "호출 한도(무료 쿼터)를 초과했습니다. 잠시 후 다시 시도하거나 다른 무료 API를 선택해 주세요."
                    else -> apiMsg
                }
                throw IllegalStateException(friendly)
            }

            val root = JSONObject(rawResponse)
            val candidates = root.optJSONArray("candidates")
                ?: throw IllegalStateException("AI 응답에 후보 결과가 없습니다.")
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("AI 응답 본문이 비어 있습니다.")

            val textBuilder = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (!part.optBoolean("thought", false)) {
                    textBuilder.append(part.optString("text"))
                }
            }
            val result = textBuilder.toString().trim()
            if (result.isEmpty()) {
                throw IllegalStateException("AI 모델이 빈 텍스트를 반환했습니다.")
            }
            result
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
                val allowed = minOf(read, MAX_REST_RESPONSE_BYTES - total)
                if (allowed > 0) {
                    out.write(buf, 0, allowed)
                    total += allowed
                }
                if (total >= MAX_REST_RESPONSE_BYTES) break
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun buildRestResponseSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject()
                .put(
                    "summaryText",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "사용자의 기존 회의록 문체와 섹션 구조를 따른 한국어 구조화 회의 요약문")
                )
                .put(
                    "decisions",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put("items", JSONObject().put("type", "STRING"))
                )
                .put(
                    "actionItems",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("task", JSONObject().put("type", "STRING"))
                                        .put("assignee", JSONObject().put("type", "STRING"))
                                        .put("dueDate", JSONObject().put("type", "STRING"))
                                )
                                .put("required", JSONArray().put("task").put("assignee").put("dueDate"))
                        )
                )
                .put(
                    "keywords",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put("items", JSONObject().put("type", "STRING"))
                )
        )
        put(
            "required",
            JSONArray().put("summaryText").put("decisions").put("actionItems").put("keywords")
        )
    }

    private fun extractJsonObjectText(raw: String): String {
        val trimmed = raw.trim()
        val unfenced = if (trimmed.startsWith("```")) {
            trimmed
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        } else {
            trimmed
        }
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        return if (start >= 0 && end > start) unfenced.substring(start, end + 1) else unfenced
    }

    private fun parseStructuredSummaryJson(meetingId: Long, rawResponse: String): StructuredSummaryResult {
        val cleaned = extractJsonObjectText(rawResponse)
        val root = runCatching { JSONObject(cleaned) }.getOrNull()
            ?: return StructuredSummaryResult(
                summaryText = rawResponse.trim().ifBlank { "요약 결과가 비어 있습니다." },
                decisions = emptyList(),
                actionItems = emptyList(),
                keywords = emptyList()
            )

        val summaryText = root.optString("summaryText").trim()
        val decisionsArr = root.optJSONArray("decisions")
        val decisions = buildList {
            if (decisionsArr != null) {
                for (i in 0 until decisionsArr.length()) {
                    val item = decisionsArr.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }
        val actionsArr = root.optJSONArray("actionItems")
        val actions = buildList {
            if (actionsArr != null) {
                for (i in 0 until actionsArr.length()) {
                    val obj = actionsArr.optJSONObject(i) ?: continue
                    val task = obj.optString("task").trim()
                    if (task.isNotEmpty()) {
                        add(
                            ActionItem(
                                meetingId = meetingId,
                                task = task,
                                assignee = obj.optString("assignee", "미지정").ifBlank { "미지정" },
                                dueDate = obj.optString("dueDate", "추후 협의").ifBlank { "추후 협의" },
                                isCompleted = false
                            )
                        )
                    }
                }
            }
        }
        val keywordsArr = root.optJSONArray("keywords")
        val keywords = buildList {
            if (keywordsArr != null) {
                for (i in 0 until keywordsArr.length()) {
                    val kw = keywordsArr.optString(i).trim()
                    if (kw.isNotEmpty()) add(kw)
                }
            }
        }

        return StructuredSummaryResult(
            summaryText = summaryText.ifBlank { "요약 결과가 비어 있습니다." },
            decisions = decisions,
            actionItems = actions,
            keywords = keywords
        )
    }

    private fun buildPrompt(
        title: String,
        category: MeetingCategory?,
        segments: List<TranscriptSegment>,
        glossary: List<GlossaryTerm>,
        styleSamples: List<StyleSample>
    ): String {
        val sb = StringBuilder()
        sb.append("회의 제목: ").append(title).append("\n")
        sb.append("회의 카테고리: ").append(category?.name ?: "일반 회의").append("\n")
        if (category != null && category.templateSections.isNotEmpty()) {
            sb.append("권장 섹션 구성: ").append(category.templateSections.joinToString(" > ")).append("\n")
        }

        if (styleSamples.isNotEmpty()) {
            val latestStyle = styleSamples.first()
            sb.append("\n[사용자 기존 회의록 문체 및 패턴]\n")
            sb.append("- 문체 특성: ").append(latestStyle.toneStyle).append("\n")
            sb.append("- 선호 섹션: ").append(latestStyle.detectedSections.joinToString(", ")).append("\n")
            sb.append("- 참고 발췌:\n").append(latestStyle.excerpt.take(500)).append("\n")
        }

        if (glossary.isNotEmpty()) {
            sb.append("\n[도메인 용어 사전]\n")
            glossary.take(25).forEach { term ->
                sb.append("- ").append(term.term)
                if (term.description.isNotBlank()) {
                    sb.append(": ").append(term.description)
                }
                sb.append("\n")
            }
        }

        sb.append("\n[회의 대화 기록]\n")
        segments.forEach { seg ->
            val mins = (seg.offsetMillis / 1000L) / 60L
            val secs = (seg.offsetMillis / 1000L) % 60L
            val timeTag = String.format("%02d:%02d", mins, secs)
            val flags = buildString {
                if (seg.isHighlighted) append("[중요 발언] ")
                if (seg.isBookmarked) append("[북마크] ")
            }
            sb.append("[$timeTag] ${seg.speakerName}: $flags${seg.text}")
            if (seg.memo.isNotBlank()) {
                sb.append(" (메모: ${seg.memo})")
            }
            sb.append("\n")
        }

        sb.append("\n위 내용을 바탕으로 스키마에 맞는 JSON으로 정확히 요약해 주세요.")
        return sb.toString()
    }
}
