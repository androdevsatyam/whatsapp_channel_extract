package com.example.model

import org.json.JSONArray
import org.json.JSONObject

data class ExtractedAttachment(
    val label: String,
    val type: String,
    val url: String,
    val contextNote: String = ""
)

data class ExtractedMessage(
    val text: String,
    val timestampHint: String = "",
    val senderHint: String = "",
    val attachments: List<ExtractedAttachment> = emptyList()
)

data class SummaryTopicSection(
    val heading: String,
    val summary: String,
    val keyDetails: String = ""
)

data class StructuredSummary(
    val digestTitle: String,
    val executiveSummary: String,
    val keyHighlights: List<String>,
    val topicSections: List<SummaryTopicSection>,
    val curatedAttachments: List<ExtractedAttachment>
)

data class CaptureSettings(
    val scrollDelayMs: Long = 850L,
    val maxScrollSteps: Int = 45,
    val includeRawTranscript: Boolean = true,
    val saveCopyToDownloads: Boolean = true,
    val trackballOpacity: Float = 0.92f
)

enum class ProcessingStage(val label: String) {
    PREPARING("Organizing extracted messages"),
    SUMMARIZING("Summarizing broadcast with Gemini AI"),
    RENDERING_PDF("Generating PDF with attachment links"),
    SAVING("Saving PDF to library & Downloads")
}

sealed interface CaptureState {
    data object Idle : CaptureState

    data class Scrolling(
        val channelTitle: String,
        val sourcePackage: String,
        val scrollStep: Int,
        val maxScrollSteps: Int,
        val capturedMessageCount: Int,
        val attachmentCount: Int,
        val statusNote: String
    ) : CaptureState

    data class Processing(
        val channelTitle: String,
        val messageCount: Int,
        val attachmentCount: Int,
        val stage: ProcessingStage
    ) : CaptureState

    data class Completed(
        val digestId: Long,
        val channelTitle: String,
        val pdfFilePath: String,
        val downloadsDisplayPath: String?,
        val messageCount: Int,
        val attachmentCount: Int
    ) : CaptureState

    data class Error(
        val message: String,
        val canRetry: Boolean = true,
        val savedDigestId: Long? = null,
        val savedPdfFilePath: String? = null
    ) : CaptureState
}

object DigestJsonCodec {
    fun encodeStringList(items: List<String>): String {
        val array = JSONArray()
        items.forEach { array.put(it) }
        return array.toString()
    }

    fun decodeStringList(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { array.getString(it) }
        }.getOrDefault(emptyList())
    }

    fun encodeSections(sections: List<SummaryTopicSection>): String {
        val array = JSONArray()
        sections.forEach { section ->
            array.put(
                JSONObject().apply {
                    put("heading", section.heading)
                    put("summary", section.summary)
                    put("keyDetails", section.keyDetails)
                }
            )
        }
        return array.toString()
    }

    fun decodeSections(json: String): List<SummaryTopicSection> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { idx ->
                val obj = array.getJSONObject(idx)
                SummaryTopicSection(
                    heading = obj.optString("heading"),
                    summary = obj.optString("summary"),
                    keyDetails = obj.optString("keyDetails")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeAttachments(items: List<ExtractedAttachment>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("label", item.label)
                    put("type", item.type)
                    put("url", item.url)
                    put("contextNote", item.contextNote)
                }
            )
        }
        return array.toString()
    }

    fun decodeAttachments(json: String): List<ExtractedAttachment> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { idx ->
                val obj = array.getJSONObject(idx)
                ExtractedAttachment(
                    label = obj.optString("label"),
                    type = obj.optString("type", "LINK"),
                    url = obj.optString("url"),
                    contextNote = obj.optString("contextNote")
                )
            }
        }.getOrDefault(emptyList())
    }
}
