package com.drawonly.app.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

data class DrawingExportResult(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val savedToPublicStorage: Boolean
)

object DrawingExporter {

    private const val PAPER_COLOR_INT: Int = 0xFFFFFEFA.toInt()
    private const val GRID_COLOR_INT: Int = 0xFFE2E8F0.toInt()

    fun exportCurrentPageToPng(
        context: Context,
        strokes: List<DrawStroke>,
        showGrid: Boolean,
        aspectRatio: Float = 0.75f
    ): DrawingExportResult {
        val safeRatio = aspectRatio.coerceIn(0.45f, 2.2f)
        val baseDim = 1440
        val (widthPx, heightPx) = if (safeRatio >= 1f) {
            (baseDim * safeRatio).roundToInt().coerceIn(1080, 2400) to baseDim
        } else {
            baseDim to (baseDim / safeRatio).roundToInt().coerceIn(1080, 2400)
        }

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            renderPageToCanvas(
                canvas = canvas,
                width = widthPx.toFloat(),
                height = heightPx.toFloat(),
                strokes = strokes,
                showGrid = showGrid
            )

            val fileName = "PlayWithMy_${timestamp()}.png"
            val exportFile = prepareExportFile(context, fileName)
            FileOutputStream(exportFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val savedPublic = saveToPublicMediaStore(
                context = context,
                sourceFile = exportFile,
                fileName = fileName,
                mimeType = "image/png",
                isPdf = false
            )
            return DrawingExportResult(
                file = exportFile,
                fileName = fileName,
                mimeType = "image/png",
                savedToPublicStorage = savedPublic
            )
        } finally {
            bitmap.recycle()
        }
    }

    fun exportPagesToPdf(
        context: Context,
        pages: List<List<DrawStroke>>,
        showGrid: Boolean,
        aspectRatio: Float = 0.75f
    ): DrawingExportResult {
        val isLandscape = aspectRatio > 1.05f
        val pageWidth = if (isLandscape) 842 else 595
        val pageHeight = if (isLandscape) 595 else 842

        val pdf = PdfDocument()
        try {
            val safePages = if (pages.isEmpty()) listOf(emptyList()) else pages
            safePages.forEachIndexed { index, pageStrokes ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                val page = pdf.startPage(pageInfo)
                renderPageToCanvas(
                    canvas = page.canvas,
                    width = pageWidth.toFloat(),
                    height = pageHeight.toFloat(),
                    strokes = pageStrokes,
                    showGrid = showGrid
                )
                pdf.finishPage(page)
            }

            val fileName = "PlayWithMy_${timestamp()}.pdf"
            val exportFile = prepareExportFile(context, fileName)
            FileOutputStream(exportFile).use { out ->
                pdf.writeTo(out)
            }
            val savedPublic = saveToPublicMediaStore(
                context = context,
                sourceFile = exportFile,
                fileName = fileName,
                mimeType = "application/pdf",
                isPdf = true
            )
            return DrawingExportResult(
                file = exportFile,
                fileName = fileName,
                mimeType = "application/pdf",
                savedToPublicStorage = savedPublic
            )
        } finally {
            pdf.close()
        }
    }

    fun shareExportedFile(context: Context, result: DrawingExportResult, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.file
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, result.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    internal fun renderPageToCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        strokes: List<DrawStroke>,
        showGrid: Boolean
    ) {
        canvas.drawColor(PAPER_COLOR_INT)

        if (showGrid) {
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = GRID_COLOR_INT
                strokeWidth = (min(width, height) / 700f).coerceAtLeast(1f)
                style = Paint.Style.STROKE
            }
            val step = (min(width, height) / 14f).coerceAtLeast(20f)
            var x = step
            while (x < width) {
                canvas.drawLine(x, 0f, x, height, gridPaint)
                x += step
            }
            var y = step
            while (y < height) {
                canvas.drawLine(0f, y, width, y, gridPaint)
                y += step
            }
        }

        val baseDim = min(width, height)
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val baseColor = stroke.colorArgb.toInt()

            if (stroke.tool == DrawTool.TEXT) {
                if (stroke.text.isBlank()) continue
                val p = stroke.points[0]
                val textSizePx = (stroke.widthRatio * baseDim * 3.2f)
                    .coerceIn(baseDim * 0.025f, baseDim * 0.14f)
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = baseColor
                    textSize = textSizePx
                    style = Paint.Style.FILL
                }
                val startX = p.x * width
                var lineY = p.y * height
                val lineStep = textSizePx * 1.25f
                for (line in stroke.text.split("\n")) {
                    canvas.drawText(line, startX, lineY, textPaint)
                    lineY += lineStep
                }
                continue
            }

            val strokePx = (stroke.widthRatio * baseDim).coerceAtLeast(2f)
            val paintColor = when (stroke.tool) {
                DrawTool.ERASER -> PAPER_COLOR_INT
                DrawTool.HIGHLIGHTER -> Color.argb(
                    (255 * 0.34f).roundToInt(),
                    Color.red(baseColor),
                    Color.green(baseColor),
                    Color.blue(baseColor)
                )
                DrawTool.PEN, DrawTool.LINE, DrawTool.TEXT -> baseColor
            }

            if (stroke.points.size == 1) {
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = paintColor
                    style = Paint.Style.FILL
                }
                val p = stroke.points[0]
                canvas.drawCircle(p.x * width, p.y * height, strokePx / 2f, dotPaint)
                continue
            }

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = paintColor
                strokeWidth = strokePx
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }

            if (stroke.tool == DrawTool.LINE || stroke.points.size == 2) {
                val a = stroke.points.first()
                val b = stroke.points.last()
                canvas.drawLine(a.x * width, a.y * height, b.x * width, b.y * height, strokePaint)
                continue
            }

            val path = Path().apply {
                val first = stroke.points[0]
                moveTo(first.x * width, first.y * height)
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val curr = stroke.points[i]
                    val midX = (prev.x + curr.x) * 0.5f * width
                    val midY = (prev.y + curr.y) * 0.5f * height
                    quadTo(prev.x * width, prev.y * height, midX, midY)
                }
                val last = stroke.points.last()
                lineTo(last.x * width, last.y * height)
            }
            canvas.drawPath(path, strokePaint)
        }
    }

    private fun prepareExportFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName)
    }

    private fun saveToPublicMediaStore(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String,
        isPdf: Boolean
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val resolver = context.contentResolver
            val (collection, relativePath) = if (isPdf) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/PlayWithMy"
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/PlayWithMy"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
}
