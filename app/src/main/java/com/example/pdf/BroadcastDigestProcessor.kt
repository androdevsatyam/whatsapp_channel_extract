package com.example.pdf

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.accessibility.CaptureCoordinator
import com.example.ai.GeminiBroadcastSummarizer
import com.example.ai.ensureAppCheckConfiguredForService
import com.example.data.BriefCastDatabase
import com.example.data.DigestEntity
import com.example.data.DigestRepository
import com.example.data.SettingsRepository
import com.example.model.CaptureState
import com.example.model.DigestJsonCodec
import com.example.model.ExtractedAttachment
import com.example.model.ExtractedMessage
import com.example.model.ProcessingStage
import com.example.model.StructuredSummary
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext

private const val TAG = "DigestProcessor"
private const val PDF_CHANNEL_ID = "briefcast_pdf_ready"

class BroadcastDigestProcessor(private val context: Context) {

    private val summarizer by lazy { GeminiBroadcastSummarizer() }
    private val pdfGenerator by lazy { PdfDigestGenerator(context.applicationContext) }
    private val digestRepository by lazy {
        DigestRepository(BriefCastDatabase.getInstance(context).digestDao())
    }
    private val settingsRepository by lazy { SettingsRepository(context.applicationContext) }

    suspend fun processCapturedBroadcast(
        channelTitle: String,
        sourcePackage: String,
        messages: List<ExtractedMessage>,
        attachments: List<ExtractedAttachment>,
        scrollStepsTaken: Int
    ) {
        if (messages.isEmpty() && attachments.isEmpty()) {
            CaptureCoordinator.updateState(
                CaptureState.Error("No readable broadcast content was found on screen. Open a WhatsApp broadcast channel and try again.")
            )
            return
        }

        val settings = settingsRepository.currentSettings()
        val createdAt = System.currentTimeMillis()
        val rawTranscript = messages.joinToString("\n\n") { msg ->
            if (msg.timestampHint.isNotBlank()) "[${msg.timestampHint}] ${msg.text}" else msg.text
        }

        try {
            CaptureCoordinator.updateState(
                CaptureState.Processing(
                    channelTitle = channelTitle,
                    messageCount = messages.size,
                    attachmentCount = attachments.size,
                    stage = ProcessingStage.SUMMARIZING
                )
            )

            // Guarantee FirebaseApp + App Check are initialized even when invoked from AccessibilityService
            val firebaseReady = ensureAppCheckConfiguredForService(context.applicationContext)
            if (!firebaseReady) {
                throw IllegalStateException(
                    "Firebase could not initialize in this APK build (google-services config missing). Your extracted messages were still saved to BriefCast."
                )
            }

            val summary = withContext(Dispatchers.IO) {
                summarizer.summarizeBroadcast(
                    channelTitle = channelTitle,
                    messages = messages,
                    rawAttachments = attachments
                )
            }

            CaptureCoordinator.updateState(
                CaptureState.Processing(
                    channelTitle = channelTitle,
                    messageCount = messages.size,
                    attachmentCount = summary.curatedAttachments.size,
                    stage = ProcessingStage.RENDERING_PDF
                )
            )

            val pdfResult = withContext(Dispatchers.IO) {
                pdfGenerator.generatePdf(
                    channelTitle = channelTitle,
                    summary = summary,
                    messages = messages,
                    includeRawTranscript = settings.includeRawTranscript,
                    saveCopyToDownloads = settings.saveCopyToDownloads,
                    createdAtMillis = createdAt
                )
            }

            CaptureCoordinator.updateState(
                CaptureState.Processing(
                    channelTitle = channelTitle,
                    messageCount = messages.size,
                    attachmentCount = summary.curatedAttachments.size,
                    stage = ProcessingStage.SAVING
                )
            )

            val entity = DigestEntity(
                channelTitle = channelTitle,
                digestTitle = summary.digestTitle,
                sourcePackage = sourcePackage,
                createdAtMillis = createdAt,
                messageCount = messages.size,
                attachmentCount = summary.curatedAttachments.size,
                scrollStepsTaken = scrollStepsTaken,
                executiveSummary = summary.executiveSummary,
                highlightsJson = DigestJsonCodec.encodeStringList(summary.keyHighlights),
                topicSectionsJson = DigestJsonCodec.encodeSections(summary.topicSections),
                attachmentsJson = DigestJsonCodec.encodeAttachments(summary.curatedAttachments),
                rawTranscript = rawTranscript,
                pdfFilePath = pdfResult.internalFilePath,
                downloadsUriString = pdfResult.downloadsUriString,
                pdfFileSizeBytes = pdfResult.fileSizeBytes,
                isAiSummarized = true,
                aiErrorMessage = null
            )

            val savedId = withContext(Dispatchers.IO) {
                digestRepository.saveDigest(entity)
            }

            CaptureCoordinator.updateState(
                CaptureState.Completed(
                    digestId = savedId,
                    channelTitle = summary.digestTitle,
                    pdfFilePath = pdfResult.internalFilePath,
                    downloadsDisplayPath = if (pdfResult.downloadsUriString != null) "Downloads/BriefCast" else null,
                    messageCount = messages.size,
                    attachmentCount = summary.curatedAttachments.size
                )
            )

            postReadyNotification(savedId, summary.digestTitle, summary.curatedAttachments.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val userError = when (e) {
                is TimeoutCancellationException -> "AI summarization timed out."
                else -> e.localizedMessage ?: "AI summarization failed."
            }
            Log.e(TAG, "AI summarization failed; preserving raw extracted messages and PDF", e)

            // Never discard extracted content: save raw transcript & links as a Raw Extracted PDF in Room + Downloads
            val preserved = runCatching {
                val rawSummary = StructuredSummary(
                    digestTitle = "$channelTitle — Raw Extracted Capture",
                    executiveSummary = "AI summarization could not complete ($userError). All ${messages.size} extracted messages and ${attachments.size} attachment link(s) are preserved below; open this item in BriefCast to export or retry AI summarization.",
                    keyHighlights = emptyList(),
                    topicSections = emptyList(),
                    curatedAttachments = attachments
                )

                val pdfResult = withContext(Dispatchers.IO) {
                    pdfGenerator.generatePdf(
                        channelTitle = channelTitle,
                        summary = rawSummary,
                        messages = messages,
                        includeRawTranscript = true,
                        saveCopyToDownloads = settings.saveCopyToDownloads,
                        createdAtMillis = createdAt
                    )
                }

                val rawEntity = DigestEntity(
                    channelTitle = channelTitle,
                    digestTitle = rawSummary.digestTitle,
                    sourcePackage = sourcePackage,
                    createdAtMillis = createdAt,
                    messageCount = messages.size,
                    attachmentCount = attachments.size,
                    scrollStepsTaken = scrollStepsTaken,
                    executiveSummary = rawSummary.executiveSummary,
                    highlightsJson = "[]",
                    topicSectionsJson = "[]",
                    attachmentsJson = DigestJsonCodec.encodeAttachments(attachments),
                    rawTranscript = rawTranscript,
                    pdfFilePath = pdfResult.internalFilePath,
                    downloadsUriString = pdfResult.downloadsUriString,
                    pdfFileSizeBytes = pdfResult.fileSizeBytes,
                    isAiSummarized = false,
                    aiErrorMessage = userError
                )

                val savedId = withContext(Dispatchers.IO) {
                    digestRepository.saveDigest(rawEntity)
                }
                savedId to pdfResult.internalFilePath
            }.getOrNull()

            CaptureCoordinator.updateState(
                CaptureState.Error(
                    message = if (preserved != null) {
                        "AI summary error: $userError\n\nGood news: all ${messages.size} extracted messages & ${attachments.size} links were saved as a Raw PDF in Digests & Downloads/BriefCast."
                    } else {
                        userError
                    },
                    savedDigestId = preserved?.first,
                    savedPdfFilePath = preserved?.second
                )
            )
        }
    }

    suspend fun retryAiSummarization(digest: DigestEntity): Result<DigestEntity> {
        return try {
            val firebaseReady = ensureAppCheckConfiguredForService(context.applicationContext)
            if (!firebaseReady) {
                return Result.failure(
                    IllegalStateException("Firebase is not initialized in this APK build.")
                )
            }

            val messages = digest.rawTranscript
                .split("\n\n")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { ExtractedMessage(text = it) }

            val attachments = digest.attachments()
            val settings = settingsRepository.currentSettings()

            val summary = withContext(Dispatchers.IO) {
                summarizer.summarizeBroadcast(
                    channelTitle = digest.channelTitle,
                    messages = messages,
                    rawAttachments = attachments
                )
            }

            val pdfResult = withContext(Dispatchers.IO) {
                runCatching { File(digest.pdfFilePath).delete() }
                pdfGenerator.generatePdf(
                    channelTitle = digest.channelTitle,
                    summary = summary,
                    messages = messages,
                    includeRawTranscript = settings.includeRawTranscript,
                    saveCopyToDownloads = settings.saveCopyToDownloads,
                    createdAtMillis = digest.createdAtMillis
                )
            }

            val updated = digest.copy(
                digestTitle = summary.digestTitle,
                attachmentCount = summary.curatedAttachments.size,
                executiveSummary = summary.executiveSummary,
                highlightsJson = DigestJsonCodec.encodeStringList(summary.keyHighlights),
                topicSectionsJson = DigestJsonCodec.encodeSections(summary.topicSections),
                attachmentsJson = DigestJsonCodec.encodeAttachments(summary.curatedAttachments),
                pdfFilePath = pdfResult.internalFilePath,
                downloadsUriString = pdfResult.downloadsUriString ?: digest.downloadsUriString,
                pdfFileSizeBytes = pdfResult.fileSizeBytes,
                isAiSummarized = true,
                aiErrorMessage = null
            )

            withContext(Dispatchers.IO) {
                digestRepository.updateDigest(updated)
            }
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Retry AI summarization failed", e)
            Result.failure(e)
        }
    }

    private fun postReadyNotification(digestId: Long, title: String, attachmentCount: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                PDF_CHANNEL_ID,
                context.getString(R.string.notification_channel_pdf),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_DIGEST_ID, digestId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            digestId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, PDF_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("PDF Digest Ready")
            .setContentText("$title • $attachmentCount attachment link(s)")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(2000 + (digestId % 1000).toInt(), notification)
    }
}
