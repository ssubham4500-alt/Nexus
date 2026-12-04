package com.example.research

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.nexus.data.NexusDownloadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ResearchEvidenceType {
    FULL_SITE,
    SELECTED_TEXT,
    NOTE
}

data class ResearchEvidenceItem(
    val id: String = UUID.randomUUID().toString(),
    val type: ResearchEvidenceType,
    val title: String,
    val url: String = "",
    val content: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class ResearchProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val topicOrWhy: String = "",
    val items: List<ResearchEvidenceItem> = emptyList(),
    val generatedReportMarkdown: String = "",
    val generatedPdfPath: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

class ResearchProjectsManager(private val context: Context) {

    private val storeFile = File(context.filesDir, "deep_research_projects.json")
    private val pdfDir = File(context.filesDir, "research_pdfs").apply { mkdirs() }

    @Synchronized
    fun loadProjects(): List<ResearchProject> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val raw = storeFile.readText()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val itemsArr = o.optJSONArray("items") ?: JSONArray()
                    val items = buildList {
                        for (j in 0 until itemsArr.length()) {
                            val it = itemsArr.optJSONObject(j) ?: continue
                            val typeStr = it.optString("type", "SELECTED_TEXT")
                            val type = runCatching { ResearchEvidenceType.valueOf(typeStr) }
                                .getOrDefault(ResearchEvidenceType.SELECTED_TEXT)
                            add(
                                ResearchEvidenceItem(
                                    id = it.optString("id", UUID.randomUUID().toString()),
                                    type = type,
                                    title = it.optString("title", "Source"),
                                    url = it.optString("url", ""),
                                    content = it.optString("content", ""),
                                    addedAt = it.optLong("addedAt", System.currentTimeMillis())
                                )
                            )
                        }
                    }
                    add(
                        ResearchProject(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            name = o.optString("name", "Research Project"),
                            topicOrWhy = o.optString("topicOrWhy", ""),
                            items = items,
                            generatedReportMarkdown = o.optString("generatedReportMarkdown", ""),
                            generatedPdfPath = o.optString("generatedPdfPath", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveProjects(projects: List<ResearchProject>) {
        runCatching {
            val arr = JSONArray()
            projects.forEach { p ->
                val obj = JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("topicOrWhy", p.topicOrWhy)
                    put("generatedReportMarkdown", p.generatedReportMarkdown)
                    put("generatedPdfPath", p.generatedPdfPath)
                    put("createdAt", p.createdAt)
                    put("updatedAt", p.updatedAt)
                    val itemsArr = JSONArray()
                    p.items.forEach { item ->
                        itemsArr.put(
                            JSONObject().apply {
                                put("id", item.id)
                                put("type", item.type.name)
                                put("title", item.title)
                                put("url", item.url)
                                put("content", item.content)
                                put("addedAt", item.addedAt)
                            }
                        )
                    }
                    put("items", itemsArr)
                }
                arr.put(obj)
            }
            storeFile.writeText(arr.toString())
        }
    }

    fun getPdfFileForProject(project: ResearchProject): File? {
        if (project.generatedPdfPath.isBlank()) return null
        val f = File(project.generatedPdfPath)
        return f.takeIf { it.exists() && it.length() > 0L }
    }

    suspend fun generateProjectPdf(project: ResearchProject): File = withContext(Dispatchers.IO) {
        pdfDir.mkdirs()
        val safeName = project.name.lowercase(Locale.US)
            .replace("[^a-z0-9]+".toRegex(), "_")
            .trim('_')
            .ifBlank { "nexus_research" }
            .take(36)
        val outFile = File(pdfDir, "${safeName}_${project.id.take(6)}.pdf")

        val nativeSucceeded = runCatching {
            // A4 at 72 DPI
            val pageWidth = 595
            val pageHeight = 842
            val marginX = 44f
            val contentWidth = (pageWidth - marginX * 2).toInt()
            val topYStart = 54f
            val bottomLimit = pageHeight - 54f

            val doc = PdfDocument()
            var pageNumber = 1
            var currentPage = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas: Canvas = currentPage.canvas
            var cursorY = topYStart

        val bgHeaderPaint = Paint().apply { color = Color.rgb(18, 30, 56) }
        val accentPaint = Paint().apply { color = Color.rgb(37, 99, 235) }
        val dividerPaint = Paint().apply {
            color = Color.rgb(218, 224, 235)
            strokeWidth = 1f
        }
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val docTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val h1Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 15.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val h2Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 64, 175)
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        fun drawFooter(c: Canvas, pNum: Int) {
            c.drawLine(marginX, pageHeight - 38f, pageWidth - marginX, pageHeight - 38f, dividerPaint)
            c.drawText("NEXUS Deep Research • Answered by Dino", marginX, pageHeight - 23f, footerPaint)
            val pageStr = "Page $pNum"
            val pw = footerPaint.measureText(pageStr)
            c.drawText(pageStr, pageWidth - marginX - pw, pageHeight - 23f, footerPaint)
        }

        fun newPage() {
            drawFooter(canvas, pageNumber)
            doc.finishPage(currentPage)
            pageNumber++
            currentPage = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = currentPage.canvas
            cursorY = topYStart
            // Top subtle running header on pages 2+
            canvas.drawText("${project.name} — Deep Research Report", marginX, 30f, mutedPaint)
            canvas.drawLine(marginX, 37f, pageWidth - marginX, 37f, dividerPaint)
        }

        fun drawWrappedBlock(text: String, paint: TextPaint, indent: Float = 0f, extraBottomSpace: Float = 6f) {
            val clean = text.trim()
            if (clean.isEmpty()) {
                cursorY += 6f
                return
            }
            val availWidth = (contentWidth - indent).toInt().coerceAtLeast(120)
            val layout = StaticLayout.Builder.obtain(clean, 0, clean.length, paint, availWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2.5f, 1.05f)
                .build()

            if (cursorY + layout.height > bottomLimit) {
                // Draw line by line cleanly across page boundaries
                for (lineIdx in 0 until layout.lineCount) {
                    val lineStart = layout.getLineStart(lineIdx)
                    val lineEnd = layout.getLineEnd(lineIdx)
                    val lineStr = clean.substring(lineStart, lineEnd).trimEnd()
                    val lineHeight = (layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)).toFloat().coerceAtLeast(14f)
                    if (cursorY + lineHeight > bottomLimit) {
                        newPage()
                    }
                    canvas.drawText(lineStr, marginX + indent, cursorY + paint.textSize, paint)
                    cursorY += lineHeight
                }
                cursorY += extraBottomSpace
            } else {
                canvas.save()
                canvas.translate(marginX + indent, cursorY)
                layout.draw(canvas)
                canvas.restore()
                cursorY += layout.height + extraBottomSpace
            }
        }

        // Cover Header Card on Page 1
        canvas.drawRoundRect(marginX, 36f, pageWidth - marginX, 148f, 12f, 12f, bgHeaderPaint)
        canvas.drawRect(marginX, 36f, marginX + 6f, 148f, accentPaint)
        canvas.drawText("NEXUS • DINO AI DEEP RESEARCH REPORT", marginX + 18f, 58f, brandPaint)

        val titleLayout = StaticLayout.Builder.obtain(
            project.name.ifBlank { "Deep Research Report" },
            0,
            project.name.ifBlank { "Deep Research Report" }.length,
            docTitlePaint,
            (contentWidth - 32)
        ).setLineSpacing(2f, 1.0f).build()
        canvas.save()
        canvas.translate(marginX + 18f, 68f)
        titleLayout.draw(canvas)
        canvas.restore()

        val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())
        canvas.drawText(
            "Generated $dateStr • ${project.items.size} collected source(s)",
            marginX + 18f,
            136f,
            headerMetaPaint
        )
        cursorY = 168f

        if (project.topicOrWhy.isNotBlank()) {
            drawWrappedBlock("Research Topic / Question / Goal", h2Paint, extraBottomSpace = 2f)
            drawWrappedBlock(project.topicOrWhy, bodyPaint, indent = 8f, extraBottomSpace = 10f)
            canvas.drawLine(marginX, cursorY, pageWidth - marginX, cursorY, dividerPaint)
            cursorY += 12f
        }

        // Render Synthesized Markdown Report
        val reportText = project.generatedReportMarkdown
            .ifBlank { "No synthesized report text available yet." }
            .replace("\r\n", "\n")

        for (rawLine in reportText.lines()) {
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> cursorY += 5f
                trimmed.startsWith("# ") -> {
                    cursorY += 6f
                    drawWrappedBlock(trimmed.removePrefix("# ").replace("**", ""), h1Paint, extraBottomSpace = 4f)
                }
                trimmed.startsWith("## ") -> {
                    cursorY += 4f
                    drawWrappedBlock(trimmed.removePrefix("## ").replace("**", ""), h2Paint, extraBottomSpace = 3f)
                }
                trimmed.startsWith("### ") -> {
                    drawWrappedBlock(trimmed.removePrefix("### ").replace("**", ""), h2Paint, indent = 4f, extraBottomSpace = 2f)
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                    val bullet = "• " + trimmed.drop(2).replace("**", "")
                    drawWrappedBlock(bullet, bodyPaint, indent = 12f, extraBottomSpace = 3f)
                }
                else -> {
                    drawWrappedBlock(trimmed.replace("**", ""), bodyPaint, extraBottomSpace = 4f)
                }
            }
        }

        // Source Appendix
        if (project.items.isNotEmpty()) {
            cursorY += 10f
            if (cursorY > bottomLimit - 60f) newPage()
            canvas.drawLine(marginX, cursorY, pageWidth - marginX, cursorY, dividerPaint)
            cursorY += 12f
            drawWrappedBlock("Collected Evidence & Websites (${project.items.size})", h1Paint, extraBottomSpace = 6f)
            project.items.forEachIndexed { idx, item ->
                val tag = when (item.type) {
                    ResearchEvidenceType.FULL_SITE -> "FULL SITE"
                    ResearchEvidenceType.SELECTED_TEXT -> "SELECTED QUOTE"
                    ResearchEvidenceType.NOTE -> "RESEARCH NOTE"
                }
                drawWrappedBlock("${idx + 1}. [$tag] ${item.title}", h2Paint, extraBottomSpace = 2f)
                if (item.url.isNotBlank()) {
                    drawWrappedBlock(item.url, mutedPaint, indent = 10f, extraBottomSpace = 2f)
                }
                drawWrappedBlock(item.content.take(700), bodyPaint, indent = 10f, extraBottomSpace = 8f)
            }
        }

            drawFooter(canvas, pageNumber)
            doc.finishPage(currentPage)

            FileOutputStream(outFile).use { fos ->
                doc.writeTo(fos)
            }
            doc.close()
        }.isSuccess

        if (!nativeSucceeded || !outFile.exists() || outFile.length() == 0L) {
            writePureKotlinFallbackPdf(project, outFile)
        }
        outFile
    }

    private fun writePureKotlinFallbackPdf(project: ResearchProject, outFile: File) {
        val rawLines = buildList {
            add("NEXUS - DINO AI DEEP RESEARCH REPORT")
            add(project.name.ifBlank { "Deep Research Report" })
            if (project.topicOrWhy.isNotBlank()) {
                add("Topic / Goal: ${project.topicOrWhy}")
            }
            add("")
            val report = project.generatedReportMarkdown.ifBlank { "No report text available." }
            report.replace("\r\n", "\n").lines().forEach { add(it) }
            if (project.items.isNotEmpty()) {
                add("")
                add("Collected Sources (${project.items.size}):")
                project.items.forEachIndexed { idx, item ->
                    add("${idx + 1}. [${item.type.name}] ${item.title} ${item.url}".trim())
                    add(item.content.take(400))
                }
            }
            add("")
            add("NEXUS Deep Research - Answered by Dino")
        }

        val wrappedLines = rawLines.flatMap { line ->
            val clean = line.replace("[^\\x20-\\x7E]".toRegex(), " ").trimEnd()
            if (clean.length <= 82) listOf(clean) else clean.chunked(82)
        }
        val pageChunks = wrappedLines.chunked(46).ifEmpty { listOf(listOf(project.name)) }

        val sb = StringBuilder()
        val offsets = mutableListOf<Int>()
        fun appendObj(id: Int, body: String) {
            offsets.add(sb.length)
            sb.append("$id 0 obj\n$body\nendobj\n")
        }

        sb.append("%PDF-1.4\n")
        val pageObjIds = mutableListOf<Int>()
        var nextId = 4
        val pageContentPairs = pageChunks.map { lines ->
            val pageId = nextId++
            val contentId = nextId++
            pageObjIds.add(pageId)
            Triple(pageId, contentId, lines)
        }

        appendObj(1, "<< /Type /Catalog /Pages 2 0 R >>")
        appendObj(2, "<< /Type /Pages /Kids [${pageObjIds.joinToString(" ") { "$it 0 R" }}] /Count ${pageObjIds.size} >>")
        appendObj(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")

        pageContentPairs.forEach { (pageId, contentId, lines) ->
            appendObj(
                pageId,
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents $contentId 0 R >>"
            )
            val stream = buildString {
                append("BT\n/F1 11 Tf\n48 790 Td\n15 TL\n")
                lines.forEach { ln ->
                    val escaped = ln.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                    append("($escaped) Tj T*\n")
                }
                append("ET\n")
            }
            appendObj(contentId, "<< /Length ${stream.toByteArray(Charsets.ISO_8859_1).size} >>\nstream\n$stream\nendstream")
        }

        val xrefStart = sb.length
        val totalObjs = offsets.size + 1
        sb.append("xref\n0 $totalObjs\n0000000000 65535 f \n")
        offsets.forEach { off ->
            sb.append(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        sb.append("trailer\n<< /Size $totalObjs /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")
        outFile.writeBytes(sb.toString().toByteArray(Charsets.ISO_8859_1))
    }

    suspend fun renderPdfPagesToBitmaps(pdfFile: File, maxPages: Int = 20): List<Bitmap> = withContext(Dispatchers.IO) {
        if (!pdfFile.exists() || pdfFile.length() == 0L) return@withContext emptyList()
        val bitmaps = mutableListOf<Bitmap>()
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount.coerceAtMost(maxPages)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val targetW = 1080
                            val targetH = ((targetW.toFloat() / page.width.coerceAtLeast(1)) * page.height).toInt().coerceAtLeast(200)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmaps.add(bmp)
                        }
                    }
                }
            }
        }
        bitmaps
    }

    suspend fun savePdfToDownloads(pdfFile: File, displayName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!pdfFile.exists()) error("PDF file not found.")
            val cleanName = displayName
                .replace("[^a-zA-Z0-9._-]+".toRegex(), "_")
                .trim('_')
                .ifBlank { "nexus_deep_research" }
                .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NEXUS")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to access Downloads storage")
                resolver.openOutputStream(uri)?.use { out ->
                    pdfFile.inputStream().use { inp -> inp.copyTo(out) }
                } ?: error("Unable to open Downloads output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                runCatching {
                    NexusDownloadManager.recordExternalSavedFile(
                        context = context,
                        fileName = cleanName,
                        sourceUrl = "nexus://deep-research/$cleanName",
                        mimeType = "application/pdf",
                        localUri = uri,
                        sizeBytes = pdfFile.length(),
                        notify = true
                    )
                }
                "Downloads/NEXUS/$cleanName"
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                val target = File(dir, cleanName)
                pdfFile.copyTo(target, overwrite = true)
                val shareUri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                }.getOrNull()
                runCatching {
                    NexusDownloadManager.recordExternalSavedFile(
                        context = context,
                        fileName = cleanName,
                        sourceUrl = "nexus://deep-research/$cleanName",
                        mimeType = "application/pdf",
                        localUri = shareUri,
                        sizeBytes = target.length(),
                        notify = true
                    )
                }
                target.absolutePath
            }
        }
    }
}
