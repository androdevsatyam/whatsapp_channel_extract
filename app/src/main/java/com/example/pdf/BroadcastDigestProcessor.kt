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
import com.example.data.BriefCastDatabase
import com.example.data.DigestEntity
import com.example.data.DigestRepository
import com.example.data.SettingsRepository
import com.example.model.CaptureState
import com.example.model.DigestJsonCodec
import com.example.model.ExtractedAttachment
import com.example.model.ExtractedMessage
import com.example.model.ProcessingStage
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

        try {
            val settings = settingsRepository.currentSettings()

            CaptureCoordinator.updateState(
                CaptureState.Processing(
                    channelTitle = channelTitle,
                    messageCount = messages.size,
                    attachmentCount = attachments.size,
                    stage = ProcessingStage.SUMMARIZING
                )
            )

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

            val createdAt = System.currentTimeMillis()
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

            val rawTranscript = messages.joinToString("\n\n") { msg ->
                if (msg.timestampHint.isNotBlank()) "[${msg.timestampHint}] ${msg.text}" else msg.text
            }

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
                pdfFileSizeBytes = pdfResult.fileSizeBytes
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
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini summarization timed out", e)
            CaptureCoordinator.updateState(
                CaptureState.Error("AI summarization timed out. Check your connection and try again.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to summarize broadcast or generate PDF", e)
            CaptureCoordinator.updateState(
                CaptureState.Error(e.localizedMessage ?: "Failed to summarize and generate PDF.")
            )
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
