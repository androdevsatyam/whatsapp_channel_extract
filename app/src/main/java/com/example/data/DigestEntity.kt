package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.DigestJsonCodec
import com.example.model.ExtractedAttachment
import com.example.model.SummaryTopicSection

@Entity(tableName = "digests")
data class DigestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelTitle: String,
    val digestTitle: String,
    val sourcePackage: String,
    val createdAtMillis: Long,
    val messageCount: Int,
    val attachmentCount: Int,
    val scrollStepsTaken: Int,
    val executiveSummary: String,
    val highlightsJson: String,
    val topicSectionsJson: String,
    val attachmentsJson: String,
    val rawTranscript: String,
    val pdfFilePath: String,
    val downloadsUriString: String?,
    val pdfFileSizeBytes: Long,
    val isAiSummarized: Boolean = true,
    val aiErrorMessage: String? = null
) {
    fun highlights(): List<String> = DigestJsonCodec.decodeStringList(highlightsJson)
    fun topicSections(): List<SummaryTopicSection> = DigestJsonCodec.decodeSections(topicSectionsJson)
    fun attachments(): List<ExtractedAttachment> = DigestJsonCodec.decodeAttachments(attachmentsJson)
}
