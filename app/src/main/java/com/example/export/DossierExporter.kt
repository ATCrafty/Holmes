package com.example.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.TextUtils
import com.example.data.model.InvestigationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DossierExporter {

    suspend fun exportToHtml(
        context: Context,
        destinationUri: Uri,
        result: InvestigationResult,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val html = buildSafeHtmlDocument(result)
            context.contentResolver.openOutputStream(destinationUri)?.use { stream ->
                stream.write(html.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Unable to open destination file for HTML export.")
        }
    }

    suspend fun exportToPdf(
        context: Context,
        destinationUri: Uri,
        result: InvestigationResult,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val document = PdfDocument()
            try {
                renderPdfPages(document, result)
                context.contentResolver.openOutputStream(destinationUri)?.use { stream ->
                    document.writeTo(stream)
                    stream.flush()
                } ?: error("Unable to open destination file for PDF export.")
            } finally {
                document.close()
            }
        }
    }

    fun buildSafeHtmlDocument(result: InvestigationResult): String {
        val dateStr = formatTimestamp(result.checkedAtMillis)
        val sb = StringBuilder()
        sb.append(
            """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>Holmes 2.0 Dossier — ${esc(result.query)}</title>
              <style>
                body { font-family: system-ui, -apple-system, sans-serif; background: #070d1a; color: #f1f5f9; margin: 24px; line-height: 1.55; }
                .card { background: #131f36; border: 1px solid #283c61; border-radius: 12px; padding: 16px; margin-bottom: 16px; }
                h1 { color: #22d3ee; margin-bottom: 4px; }
                h2 { color: #38bdf8; font-size: 1.05rem; margin-top: 0; }
                .meta { color: #94a3b8; font-size: 0.9rem; }
                .badge { display: inline-block; padding: 2px 8px; border-radius: 999px; font-size: 0.78rem; background: #0e3344; color: #22d3ee; margin-right: 6px; }
                .warn { border-color: #f59e0b; background: #261b08; color: #fde68a; }
                a { color: #22d3ee; }
                ul { padding-left: 20px; }
              </style>
            </head>
            <body>
            """.trimIndent(),
        )
        sb.append("<h1>Holmes 2.0 Investigation Dossier</h1>")
        sb.append("<p class=\"meta\">Module: ${esc(result.module.title)} &bull; Target: <strong>${esc(result.query)}</strong> &bull; Checked: ${esc(dateStr)}</p>")

        sb.append("<div class=\"card warn\"><strong>Privacy &amp; Verification Notice:</strong> ${esc(result.absenceDisclaimer)}</div>")
        sb.append("<div class=\"card\"><h2>Verdict &amp; Executive Summary</h2><p><strong>${esc(result.verdict)}</strong></p><p>${esc(result.executiveSummary)}</p></div>")

        if (result.keyFacts.isNotEmpty()) {
            sb.append("<div class=\"card\"><h2>Findings &amp; Evidence Labels</h2><ul>")
            result.keyFacts.forEach { fact ->
                sb.append("<li><span class=\"badge\">${esc(fact.evidenceLabel.displayName)}</span><strong>[${esc(fact.category.label)}]</strong> ${esc(fact.fact)} <span class=\"meta\">(${esc(fact.sourceRef)})</span></li>")
            }
            sb.append("</ul></div>")
        }

        if (result.remediationSteps.isNotEmpty()) {
            sb.append("<div class=\"card\"><h2>Recommended Protection Steps</h2><ul>")
            result.remediationSteps.forEach { step ->
                sb.append("<li><strong>${esc(step.priority)}: ${esc(step.title)}</strong> — ${esc(step.detail)}")
                val safeHref = sanitizeHttpsUrl(step.actionUrl)
                if (safeHref != null) {
                    sb.append(" <a href=\"${esc(safeHref)}\">Official Link</a>")
                }
                sb.append("</li>")
            }
            sb.append("</ul></div>")
        }

        if (result.providerHealth.isNotEmpty()) {
            sb.append("<div class=\"card\"><h2>Sources Checked &amp; Provider Health</h2><ul>")
            result.providerHealth.forEach { ph ->
                sb.append("<li><strong>${esc(ph.providerName)}</strong>: ${esc(ph.status.label)} (${esc(ph.detail)})</li>")
            }
            sb.append("</ul></div>")
        }

        if (result.sources.isNotEmpty()) {
            sb.append("<div class=\"card\"><h2>Source Links (${result.sources.size})</h2><ul>")
            result.sources.forEach { src ->
                val safeHref = sanitizeHttpsUrl(src.url)
                sb.append("<li><span class=\"badge\">${esc(src.evidenceLabel.displayName)}</span><strong>[${esc(src.refId)}] ${esc(src.platform.displayName)}</strong>: ")
                if (safeHref != null) {
                    sb.append("<a href=\"${esc(safeHref)}\">${esc(src.title)}</a>")
                } else {
                    sb.append(esc(src.title))
                }
                if (src.snippet.isNotBlank()) {
                    sb.append("<br/><span class=\"meta\">${esc(src.snippet)}</span>")
                }
                sb.append("</li>")
            }
            sb.append("</ul></div>")
        }

        sb.append("<p class=\"meta\">Generated by Holmes 2.0 on ${esc(dateStr)}. Raw API keys and secret tokens are never exported.</p>")
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun renderPdfPages(document: PdfDocument, result: InvestigationResult) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val maxTextWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(8, 145, 178)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 10f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(71, 85, 105)
            textSize = 9f
        }

        var pageNum = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var y = margin + 12f

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - margin) {
                document.finishPage(page)
                pageNum++
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                y = margin + 12f
            }
        }

        fun drawWrapped(text: String, paint: Paint, lineHeight: Float = 14f) {
            if (text.isBlank()) return
            val words = text.replace("\n", " \n ").split(" ")
            val line = StringBuilder()
            for (word in words) {
                if (word == "\n") {
                    ensureSpace(lineHeight)
                    page.canvas.drawText(line.toString().trim(), margin, y, paint)
                    y += lineHeight
                    line.clear()
                    continue
                }
                val candidate = if (line.isEmpty()) word else "${line} $word"
                if (paint.measureText(candidate) > maxTextWidth && line.isNotEmpty()) {
                    ensureSpace(lineHeight)
                    page.canvas.drawText(line.toString(), margin, y, paint)
                    y += lineHeight
                    line.clear()
                    line.append(word)
                } else {
                    if (line.isNotEmpty()) line.append(" ")
                    line.append(word)
                }
            }
            if (line.isNotEmpty()) {
                ensureSpace(lineHeight)
                page.canvas.drawText(line.toString(), margin, y, paint)
                y += lineHeight
            }
        }

        drawWrapped("Holmes 2.0 Investigation Dossier", titlePaint, 22f)
        drawWrapped("Module: ${result.module.title} | Target: ${result.query}", mutedPaint, 14f)
        drawWrapped("Checked: ${formatTimestamp(result.checkedAtMillis)}", mutedPaint, 16f)

        drawWrapped("Verification Caveat", headingPaint, 18f)
        drawWrapped(result.absenceDisclaimer, bodyPaint)
        y += 6f

        drawWrapped("Verdict & Executive Summary", headingPaint, 18f)
        drawWrapped(result.verdict, bodyPaint)
        y += 4f
        drawWrapped(result.executiveSummary, bodyPaint)
        y += 8f

        if (result.keyFacts.isNotEmpty()) {
            drawWrapped("Key Findings (${result.keyFacts.size})", headingPaint, 18f)
            result.keyFacts.forEach { fact ->
                drawWrapped("• [${fact.evidenceLabel.displayName}] ${fact.fact} (${fact.sourceRef})", bodyPaint)
            }
            y += 8f
        }

        if (result.remediationSteps.isNotEmpty()) {
            drawWrapped("Account Protection & Remediation", headingPaint, 18f)
            result.remediationSteps.forEach { step ->
                drawWrapped("• [${step.priority}] ${step.title}: ${step.detail}", bodyPaint)
            }
            y += 8f
        }

        if (result.providerHealth.isNotEmpty()) {
            drawWrapped("Provider Health Status", headingPaint, 18f)
            result.providerHealth.forEach { ph ->
                drawWrapped("• ${ph.providerName}: ${ph.status.label} — ${ph.detail}", mutedPaint)
            }
            y += 8f
        }

        if (result.sources.isNotEmpty()) {
            drawWrapped("Sources (${result.sources.size})", headingPaint, 18f)
            result.sources.forEach { src ->
                drawWrapped("[${src.refId}] (${src.evidenceLabel.displayName}) ${src.title} — ${src.url}", mutedPaint)
            }
        }

        document.finishPage(page)
    }

    fun sanitizeHttpsUrl(raw: String): String? {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            trimmed
        } else {
            null
        }
    }

    private fun esc(raw: String): String = TextUtils.htmlEncode(raw)

    private fun formatTimestamp(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm z", Locale.US).format(Date(millis))
}
