package com.example.ai

import android.util.Log
import com.example.model.ExtractedAttachment
import com.example.model.ExtractedMessage
import com.example.model.StructuredSummary
import com.example.model.SummaryTopicSection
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiBroadcastSum"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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
    "deadline exceeded",
)

class GeminiBroadcastSummarizer {

    private val summarySchema: Schema = Schema.obj(
        properties = mapOf(
            "digestTitle" to Schema.string(description = "A concise, clear editorial title for the PDF digest"),
            "executiveSummary" to Schema.string(description = "A crisp 3-5 sentence executive summary of the broadcast channel updates"),
            "keyHighlights" to Schema.array(
                items = Schema.string(),
                description = "4 to 8 high-signal bullet takeaways from the broadcast"
            ),
            "topicSections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "heading" to Schema.string(description = "Short topic heading"),
                        "summary" to Schema.string(description = "Clear paragraph summarizing messages in this topic"),
                        "keyDetails" to Schema.string(description = "Important dates, prices, deadlines, or action items")
                    ),
                    optionalProperties = listOf("keyDetails")
                ),
                description = "Chronological or thematic sections grouping the broadcast messages"
            ),
            "curatedAttachments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(description = "Human-friendly attachment or link title"),
                        "type" to Schema.string(description = "Category: PDF, DOC, SHEET, SLIDE, VIDEO, AUDIO, IMAGE, ARCHIVE, FILE, or LINK"),
                        "url" to Schema.string(description = "Exact unmodified download URL or reference from the source"),
                        "contextNote" to Schema.string(description = "Brief explanation of what this attachment contains")
                    ),
                    optionalProperties = listOf("contextNote")
                ),
                description = "Every attachment and download link found in the broadcast with helpful labels"
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are an editorial analyst summarizing captured messages from a mobile broadcast channel " +
                "(such as a WhatsApp Broadcast Channel) for a clean multi-page PDF report. " +
                "Preserve every single real URL and attachment filename verbatim—never invent, alter, or shorten URLs. " +
                "Be concise, factual, and well-structured."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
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
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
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

    suspend fun summarizeBroadcast(
        channelTitle: String,
        messages: List<ExtractedMessage>,
        rawAttachments: List<ExtractedAttachment>
    ): StructuredSummary {
        val transcriptExcerpt = buildString {
            appendLine("Channel: $channelTitle")
            appendLine("Total captured messages: ${messages.size}")
            appendLine()
            appendLine("=== CHRONOLOGICAL BROADCAST MESSAGES ===")
            messages.forEachIndexed { index, msg ->
                val timePart = if (msg.timestampHint.isNotBlank()) " [${msg.timestampHint}]" else ""
                appendLine("${index + 1}.$timePart ${msg.text}")
            }
            if (rawAttachments.isNotEmpty()) {
                appendLine()
                appendLine("=== DETECTED ATTACHMENTS & DOWNLOAD LINKS ===")
                rawAttachments.forEachIndexed { idx, att ->
                    appendLine("${idx + 1}. [${att.type}] ${att.label} -> ${att.url}")
                }
            }
        }.take(24_000)

        val prompt = """
            Analyze the extracted broadcast channel transcript below and return the structured JSON summary.
            Make sure every URL and attachment listed in DETECTED ATTACHMENTS & DOWNLOAD LINKS appears verbatim in curatedAttachments.

            $transcriptExcerpt
        """.trimIndent()

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty summary response.")
        }

        val json = JSONObject(jsonString)
        val digestTitle = json.optString("digestTitle").ifBlank { "$channelTitle — Digest" }
        val executiveSummary = json.optString("executiveSummary").ifBlank {
            "Summary of ${messages.size} captured messages from $channelTitle."
        }

        val highlightsJson = json.optJSONArray("keyHighlights")
        val highlights = buildList {
            if (highlightsJson != null) {
                for (i in 0 until highlightsJson.length()) {
                    val value = highlightsJson.optString(i).trim()
                    if (value.isNotBlank()) add(value)
                }
            }
        }

        val sectionsJson = json.optJSONArray("topicSections")
        val topicSections = buildList {
            if (sectionsJson != null) {
                for (i in 0 until sectionsJson.length()) {
                    val item = sectionsJson.optJSONObject(i) ?: continue
                    val heading = item.optString("heading").trim()
                    val summary = item.optString("summary").trim()
                    val keyDetails = item.optString("keyDetails").trim()
                    if (heading.isNotBlank() || summary.isNotBlank()) {
                        add(
                            SummaryTopicSection(
                                heading = heading.ifBlank { "Update ${i + 1}" },
                                summary = summary,
                                keyDetails = keyDetails
                            )
                        )
                    }
                }
            }
        }

        val attachmentsMap = linkedMapOf<String, ExtractedAttachment>()
        val curatedJson = json.optJSONArray("curatedAttachments")
        if (curatedJson != null) {
            for (i in 0 until curatedJson.length()) {
                val obj = curatedJson.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                val label = obj.optString("label").trim()
                if (url.isNotBlank() || label.isNotBlank()) {
                    val key = url.ifBlank { label }.lowercase()
                    attachmentsMap[key] = ExtractedAttachment(
                        label = label.ifBlank { "Attachment ${i + 1}" },
                        type = obj.optString("type", "LINK").uppercase(),
                        url = url.ifBlank { label },
                        contextNote = obj.optString("contextNote").trim()
                    )
                }
            }
        }

        // Guarantee no raw detected URL or attachment is ever lost
        rawAttachments.forEach { raw ->
            val key = raw.url.lowercase()
            if (!attachmentsMap.containsKey(key)) {
                attachmentsMap[key] = raw
            }
        }

        return StructuredSummary(
            digestTitle = digestTitle,
            executiveSummary = executiveSummary,
            keyHighlights = highlights,
            topicSections = topicSections,
            curatedAttachments = attachmentsMap.values.toList()
        )
    }
}
