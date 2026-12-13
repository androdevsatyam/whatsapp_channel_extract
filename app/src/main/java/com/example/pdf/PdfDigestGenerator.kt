package com.example.pdf

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.ExtractedMessage
import com.example.model.StructuredSummary
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeneratedPdfResult(
    val internalFilePath: String,
    val downloadsUriString: String?,
    val fileSizeBytes: Long
)

class PdfDigestGenerator(private val context: Context) {

    companion object {
        private const val PAGE_WIDTH = 595 // A4 width in pt
        private const val PAGE_HEIGHT = 842 // A4 height in pt
        private const val MARGIN_H = 42f
        private const val MARGIN_TOP = 44f
        private const val MARGIN_BOTTOM = 54f
        private const val CONTENT_WIDTH = (PAGE_WIDTH - MARGIN_H * 2).toInt()
    }

    private val colorEmerald = Color.parseColor("#0F5132")
    private val colorEmeraldLight = Color.parseColor("#D1EFE0")
    private val colorAmber = Color.parseColor("#C26A00")
    private val colorAmberLight = Color.parseColor("#FFF4E0")
    private val colorLink = Color.parseColor("#0B57D0")
    private val colorInk = Color.parseColor("#141A17")
    private val colorMuted = Color.parseColor("#4C5953")
    private val colorCardBg = Color.parseColor("#F6F3EC")
    private val colorDivider = Color.parseColor("#DCD5C7")

    fun generatePdf(
        channelTitle: String,
        summary: StructuredSummary,
        messages: List<ExtractedMessage>,
        includeRawTranscript: Boolean,
        saveCopyToDownloads: Boolean,
        createdAtMillis: Long
    ): GeneratedPdfResult {
        val document = PdfDocument()
        var pageNumber = 1
        var currentPage = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        )
        var canvas = currentPage.canvas
        var cursorY = MARGIN_TOP

        val dateFormatter = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault())
        val formattedDate = dateFormatter.format(Date(createdAtMillis))

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorMuted
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorDivider
            strokeWidth = 0.8f
        }

        fun drawFooter(c: Canvas, pageNum: Int) {
            val footerY = PAGE_HEIGHT - 28f
            c.drawLine(MARGIN_H, footerY - 12f, PAGE_WIDTH - MARGIN_H, footerY - 12f, dividerPaint)
            c.drawText("BriefCast Broadcast Digest • $channelTitle", MARGIN_H, footerY, footerPaint)
            val pageLabel = "Page $pageNum"
            val labelWidth = footerPaint.measureText(pageLabel)
            c.drawText(pageLabel, PAGE_WIDTH - MARGIN_H - labelWidth, footerY, footerPaint)
        }

        fun startNewPage() {
            drawFooter(canvas, pageNumber)
            document.finishPage(currentPage)
            pageNumber += 1
            currentPage = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            )
            canvas = currentPage.canvas
            cursorY = MARGIN_TOP
        }

        fun ensureSpace(neededHeight: Float) {
            if (cursorY + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                startNewPage()
            }
        }

        fun buildLayout(text: String, paint: TextPaint, width: Int): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(80))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2.5f, 1.0f)
                .setIncludePad(false)
                .build()

        // Text Paints
        val heroEyebrowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD28A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val heroTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val heroMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D5EFE0")
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorEmerald
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subHeadingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInk
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInk
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorMuted
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val linkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorLink
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            isUnderlineText = true
        }

        // 1. Editorial Hero Header Banner
        val titleLayout = buildLayout(summary.digestTitle, heroTitlePaint, CONTENT_WIDTH - 36)
        val headerHeight = 68f + titleLayout.height
        val headerRect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + headerHeight)
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorEmerald }
        canvas.drawRoundRect(headerRect, 12f, 12f, bannerPaint)

        // Amber left accent strip inside banner
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5A623") }
        canvas.drawRoundRect(
            RectF(MARGIN_H, cursorY, MARGIN_H + 6f, cursorY + headerHeight),
            4f,
            4f,
            accentPaint
        )

        canvas.drawText(
            "BRIEFCAST BROADCAST DIGEST  •  ${channelTitle.uppercase()}",
            MARGIN_H + 18f,
            cursorY + 24f,
            heroEyebrowPaint
        )
        canvas.save()
        canvas.translate(MARGIN_H + 18f, cursorY + 33f)
        titleLayout.draw(canvas)
        canvas.restore()

        val metaLine = "$formattedDate   |   ${messages.size} Messages   |   ${summary.curatedAttachments.size} Attachment Links"
        canvas.drawText(metaLine, MARGIN_H + 18f, cursorY + headerHeight - 14f, heroMetaPaint)
        cursorY += headerHeight + 20f

        // 2. Executive Summary Box
        val summaryLayout = buildLayout(summary.executiveSummary, bodyPaint, CONTENT_WIDTH - 32)
        val summaryBoxHeight = 36f + summaryLayout.height
        ensureSpace(summaryBoxHeight + 12f)

        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorCardBg }
        canvas.drawRoundRect(
            RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + summaryBoxHeight),
            10f,
            10f,
            cardBgPaint
        )
        canvas.drawRect(
            MARGIN_H,
            cursorY + 10f,
            MARGIN_H + 4f,
            cursorY + summaryBoxHeight - 10f,
            bannerPaint
        )
        canvas.drawText("EXECUTIVE SUMMARY", MARGIN_H + 16f, cursorY + 20f, sectionTitlePaint)
        canvas.save()
        canvas.translate(MARGIN_H + 16f, cursorY + 28f)
        summaryLayout.draw(canvas)
        canvas.restore()
        cursorY += summaryBoxHeight + 18f

        // 3. Key Highlights
        if (summary.keyHighlights.isNotEmpty()) {
            ensureSpace(34f)
            canvas.drawText("KEY HIGHLIGHTS", MARGIN_H, cursorY + 12f, sectionTitlePaint)
            cursorY += 22f

            summary.keyHighlights.forEachIndexed { index, bullet ->
                val bulletLayout = buildLayout(bullet, bodyPaint, CONTENT_WIDTH - 28)
                val rowHeight = bulletLayout.height + 10f
                ensureSpace(rowHeight)

                // Numbered pill circle
                val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorEmeraldLight }
                canvas.drawCircle(MARGIN_H + 8f, cursorY + 6f, 8f, circlePaint)
                val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colorEmerald
                    textSize = 8.5f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("${index + 1}", MARGIN_H + 8f, cursorY + 9f, numPaint)

                canvas.save()
                canvas.translate(MARGIN_H + 24f, cursorY)
                bulletLayout.draw(canvas)
                canvas.restore()
                cursorY += rowHeight
            }
            cursorY += 10f
        }

        // 4. Topic Breakdown
        if (summary.topicSections.isNotEmpty()) {
            ensureSpace(36f)
            canvas.drawText("TOPIC BREAKDOWN", MARGIN_H, cursorY + 12f, sectionTitlePaint)
            cursorY += 22f

            summary.topicSections.forEach { section ->
                val headingLayout = buildLayout(section.heading, subHeadingPaint, CONTENT_WIDTH)
                val bodyLayout = buildLayout(section.summary, bodyPaint, CONTENT_WIDTH)
                val detailLayout = if (section.keyDetails.isNotBlank()) {
                    buildLayout("Key Details: ${section.keyDetails}", mutedPaint, CONTENT_WIDTH - 12)
                } else null

                val blockHeight = headingLayout.height + bodyLayout.height +
                    (detailLayout?.height?.plus(10f) ?: 0f) + 20f
                ensureSpace(blockHeight.coerceAtMost(240f))

                canvas.save()
                canvas.translate(MARGIN_H, cursorY)
                headingLayout.draw(canvas)
                canvas.restore()
                cursorY += headingLayout.height + 4f

                canvas.save()
                canvas.translate(MARGIN_H, cursorY)
                bodyLayout.draw(canvas)
                canvas.restore()
                cursorY += bodyLayout.height + 5f

                if (detailLayout != null) {
                    val detailBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorAmberLight }
                    canvas.drawRoundRect(
                        RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + detailLayout.height + 10f),
                        6f,
                        6f,
                        detailBg
                    )
                    canvas.save()
                    canvas.translate(MARGIN_H + 8f, cursorY + 5f)
                    detailLayout.draw(canvas)
                    canvas.restore()
                    cursorY += detailLayout.height + 16f
                } else {
                    cursorY += 8f
                }

                canvas.drawLine(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY, dividerPaint)
                cursorY += 10f
            }
            cursorY += 8f
        }

        // 5. Attachments & Download Links Directory
        ensureSpace(44f)
        canvas.drawText("ATTACHMENTS & DOWNLOAD LINKS", MARGIN_H, cursorY + 12f, sectionTitlePaint)
        cursorY += 22f

        if (summary.curatedAttachments.isEmpty()) {
            val noneLayout = buildLayout(
                "No external download links or file attachments were detected in this broadcast capture.",
                mutedPaint,
                CONTENT_WIDTH
            )
            ensureSpace(noneLayout.height + 12f)
            canvas.save()
            canvas.translate(MARGIN_H, cursorY)
            noneLayout.draw(canvas)
            canvas.restore()
            cursorY += noneLayout.height + 16f
        } else {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorDivider
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorEmeraldLight }
            val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorEmerald
                textSize = 8f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }

            summary.curatedAttachments.forEach { att ->
                val labelLayout = buildLayout(att.label, subHeadingPaint, CONTENT_WIDTH - 86)
                val urlLayout = buildLayout(att.url, linkPaint, CONTENT_WIDTH - 24)
                val noteLayout = if (att.contextNote.isNotBlank()) {
                    buildLayout(att.contextNote, mutedPaint, CONTENT_WIDTH - 24)
                } else null

                val boxHeight = 20f + labelLayout.height + urlLayout.height +
                    (noteLayout?.height?.plus(6f) ?: 0f) + 12f
                ensureSpace(boxHeight)

                val rect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + boxHeight)
                canvas.drawRoundRect(rect, 8f, 8f, cardBgPaint)
                canvas.drawRoundRect(rect, 8f, 8f, borderPaint)

                // Type badge
                val typeTag = att.type.take(8).uppercase()
                val badgeWidth = (badgeTextPaint.measureText(typeTag) + 14f).coerceAtLeast(40f)
                canvas.drawRoundRect(
                    RectF(MARGIN_H + 10f, cursorY + 10f, MARGIN_H + 10f + badgeWidth, cursorY + 25f),
                    5f,
                    5f,
                    badgeBgPaint
                )
                canvas.drawText(typeTag, MARGIN_H + 17f, cursorY + 20.5f, badgeTextPaint)

                // Label beside badge
                canvas.save()
                canvas.translate(MARGIN_H + 18f + badgeWidth, cursorY + 10f)
                labelLayout.draw(canvas)
                canvas.restore()

                var innerY = cursorY + 16f + maxOf(16, labelLayout.height)
                if (noteLayout != null) {
                    canvas.save()
                    canvas.translate(MARGIN_H + 12f, innerY)
                    noteLayout.draw(canvas)
                    canvas.restore()
                    innerY += noteLayout.height + 5f
                }

                // Download URL
                canvas.save()
                canvas.translate(MARGIN_H + 12f, innerY)
                urlLayout.draw(canvas)
                canvas.restore()

                cursorY += boxHeight + 10f
            }
        }

        // 6. Optional Captured Transcript Appendix
        if (includeRawTranscript && messages.isNotEmpty()) {
            ensureSpace(44f)
            cursorY += 6f
            canvas.drawText("CAPTURED BROADCAST APPENDIX (${messages.size} ITEMS)", MARGIN_H, cursorY + 12f, sectionTitlePaint)
            cursorY += 22f

            messages.take(80).forEachIndexed { idx, msg ->
                val prefix = if (msg.timestampHint.isNotBlank()) "[${idx + 1} • ${msg.timestampHint}] " else "[${idx + 1}] "
                val msgLayout = buildLayout(prefix + msg.text, mutedPaint, CONTENT_WIDTH)
                val height = msgLayout.height + 8f
                ensureSpace(height.coerceAtMost(260f))

                canvas.save()
                canvas.translate(MARGIN_H, cursorY)
                msgLayout.draw(canvas)
                canvas.restore()
                cursorY += height
            }
        }

        drawFooter(canvas, pageNumber)
        document.finishPage(currentPage)

        // Write to app documents directory (accessible via FileProvider)
        val outDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
            "BriefCast"
        ).apply { mkdirs() }

        val safeTitle = channelTitle
            .replace(Regex("[^a-zA-Z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "Broadcast" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(createdAtMillis))
        val fileName = "BriefCast_${safeTitle}_$stamp.pdf"
        val outFile = File(outDir, fileName)

        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()

        val downloadsUri = if (saveCopyToDownloads && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            copyToPublicDownloads(outFile, fileName)
        } else null

        return GeneratedPdfResult(
            internalFilePath = outFile.absolutePath,
            downloadsUriString = downloadsUri,
            fileSizeBytes = outFile.length()
        )
    }

    private fun copyToPublicDownloads(sourceFile: File, displayName: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/BriefCast")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri.toString()
        }.getOrNull()
    }
}
