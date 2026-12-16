package com.drawonly.app.ui

import android.graphics.Paint as AndroidPaint
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.roundToInt

private val DrawingColorPalette = listOf(
    0xFF0F172A, // Ink black
    0xFFDC2626, // Red
    0xFF2563EB, // Blue
    0xFF16A34A, // Green
    0xFFEA580C, // Orange
    0xFF7C3AED, // Purple
    0xFF854D0E, // Brown
    0xFF0891B2  // Cyan
)

private val CanvasPaperColor = Color(0xFFFFFEFA)
private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawingScreen(
    isPl: Boolean,
    strokes: List<DrawStroke>,
    canUndo: Boolean,
    canRedo: Boolean,
    currentPageIndex: Int = 0,
    pageCount: Int = 1,
    allPagesStrokes: List<List<DrawStroke>> = listOf(strokes),
    remoteLiveStroke: DrawStroke? = null,
    isOnlineCoop: Boolean = false,
    onBack: () -> Unit,
    onCommitStroke: (DrawStroke) -> Unit,
    onLiveStrokeChanged: ((DrawStroke?) -> Unit)? = null,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onNewPage: () -> Unit = {},
    onPreviousPage: () -> Unit = {},
    onNextPage: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTool by rememberSaveable { mutableStateOf(DrawTool.PEN) }
    var lineAngleSnap by rememberSaveable { mutableStateOf(LineAngleSnap.FREE) }
    var snapToPoints by rememberSaveable { mutableStateOf(true) }
    var selectedColorArgb by rememberSaveable { mutableStateOf(DrawingColorPalette.first()) }
    var brushSizeRatio by rememberSaveable { mutableFloatStateOf(0.012f) }
    var showGrid by rememberSaveable { mutableStateOf(true) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var panX by rememberSaveable { mutableFloatStateOf(0f) }
    var panY by rememberSaveable { mutableFloatStateOf(0f) }

    var localLiveStroke by remember { mutableStateOf<DrawStroke?>(null) }
    var activeLineAngleDeg by remember { mutableStateOf<Int?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }
    var canvasSizePx by remember { mutableStateOf(IntSize(1, 1)) }
    var pendingTextPoint by remember { mutableStateOf<DrawPoint?>(null) }
    var textDraft by remember { mutableStateOf("") }

    fun applyZoom(newZoom: Float, newPanX: Float = panX, newPanY: Float = panY) {
        val clampedZoom = newZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        zoom = clampedZoom
        if (clampedZoom <= 1.01f) {
            zoom = 1f
            panX = 0f
            panY = 0f
        } else {
            val (cx, cy) = clampCanvasPan(
                panX = newPanX,
                panY = newPanY,
                canvasWidth = canvasSizePx.width.toFloat(),
                canvasHeight = canvasSizePx.height.toFloat(),
                zoom = clampedZoom
            )
            panX = cx
            panY = cy
        }
    }

    fun runExport(asPdf: Boolean) {
        showExportMenu = false
        val ratio = if (canvasSizePx.width > 0 && canvasSizePx.height > 0) {
            canvasSizePx.width.toFloat() / canvasSizePx.height.toFloat()
        } else {
            0.75f
        }
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    if (asPdf) {
                        DrawingExporter.exportPagesToPdf(
                            context = context,
                            pages = allPagesStrokes,
                            showGrid = showGrid,
                            aspectRatio = ratio
                        )
                    } else {
                        DrawingExporter.exportCurrentPageToPng(
                            context = context,
                            strokes = strokes,
                            showGrid = showGrid,
                            aspectRatio = ratio
                        )
                    }
                }
            }
            res.onSuccess { exported ->
                val msg = if (isPl) {
                    if (exported.savedToPublicStorage) "Zapisano: ${exported.fileName}"
                    else "Wyeksportowano: ${exported.fileName}"
                } else {
                    if (exported.savedToPublicStorage) "Saved: ${exported.fileName}"
                    else "Exported: ${exported.fileName}"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                DrawingExporter.shareExportedFile(
                    context = context,
                    result = exported,
                    chooserTitle = if (isPl) "Udostępnij rysunek" else "Share drawing"
                )
            }.onFailure { err ->
                val msg = if (isPl) {
                    "Błąd eksportu: ${err.localizedMessage ?: "nieznany"}"
                } else {
                    "Export failed: ${err.localizedMessage ?: "unknown"}"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    // Text placement dialog
    val textPt = pendingTextPoint
    if (textPt != null) {
        AlertDialog(
            onDismissRequest = {
                pendingTextPoint = null
                textDraft = ""
            },
            title = { Text(if (isPl) "Dodaj tekst" else "Add text") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    placeholder = { Text(if (isPl) "Wpisz tekst..." else "Enter text...") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = textDraft.isNotBlank(),
                    onClick = {
                        val cleaned = textDraft.trim()
                        if (cleaned.isNotEmpty()) {
                            onCommitStroke(
                                DrawStroke(
                                    id = UUID.randomUUID().toString(),
                                    tool = DrawTool.TEXT,
                                    colorArgb = selectedColorArgb,
                                    widthRatio = brushSizeRatio,
                                    points = listOf(textPt),
                                    text = cleaned
                                )
                            )
                        }
                        pendingTextPoint = null
                        textDraft = ""
                    }
                ) {
                    Text(if (isPl) "Dodaj" else "Add")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        pendingTextPoint = null
                        textDraft = ""
                    }
                ) {
                    Text(if (isPl) "Anuluj" else "Cancel")
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                navigationIcon = {
                    TooltipIconButton(
                        tooltip = if (isPl) "Wróć" else "Back",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        onClick = onBack
                    )
                },
                title = {
                    Column {
                        Text(
                            text = if (isPl) "Rysowanie" else "Drawing",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        val pageLabel = if (isPl) {
                            "Str. ${currentPageIndex + 1}/$pageCount"
                        } else {
                            "Pg ${currentPageIndex + 1}/$pageCount"
                        }
                        val sub = if (isOnlineCoop) "$pageLabel • P2P" else pageLabel
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                actions = {
                    TooltipIconButton(
                        tooltip = if (isPl) "Siatka" else "Grid",
                        icon = Icons.Default.GridOn,
                        tint = if (showGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { showGrid = !showGrid }
                    )
                    TooltipIconButton(
                        tooltip = if (isPl) "Cofnij" else "Undo",
                        icon = Icons.AutoMirrored.Filled.Undo,
                        enabled = canUndo,
                        onClick = onUndo
                    )
                    TooltipIconButton(
                        tooltip = if (isPl) "Ponów" else "Redo",
                        icon = Icons.AutoMirrored.Filled.Redo,
                        enabled = canRedo,
                        onClick = onRedo
                    )
                    TooltipIconButton(
                        tooltip = if (isPl) "Wyczyść" else "Clear",
                        icon = Icons.Default.DeleteSweep,
                        enabled = strokes.isNotEmpty(),
                        onClick = onClear
                    )
                    TooltipIconButton(
                        tooltip = if (isPl) "Nowa strona" else "New page",
                        icon = Icons.AutoMirrored.Filled.NoteAdd,
                        onClick = onNewPage
                    )
                    Box {
                        TooltipIconButton(
                            tooltip = if (isPl) "Eksportuj" else "Export",
                            icon = Icons.Default.Share,
                            onClick = { showExportMenu = true }
                        )
                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isPl) "Eksportuj PNG (bieżąca strona)"
                                        else "Export PNG (current page)"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                onClick = { runExport(asPdf = false) }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isPl) {
                                            if (pageCount > 1) "Eksportuj PDF ($pageCount strony)" else "Eksportuj PDF"
                                        } else {
                                            if (pageCount > 1) "Export PDF ($pageCount pages)" else "Export PDF"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                onClick = { runExport(asPdf = true) }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            val isWide = maxWidth >= 600.dp || maxWidth > maxHeight * 1.15f

            val canvasSurface: @Composable (Modifier) -> Unit = { canvasModifier ->
                Surface(
                    modifier = canvasModifier.onSizeChanged { sz ->
                        if (sz.width > 0 && sz.height > 0) {
                            canvasSizePx = sz
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = CanvasPaperColor,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 2.dp
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        DrawingCanvas(
                            strokes = strokes,
                            localLiveStroke = localLiveStroke,
                            remoteLiveStroke = remoteLiveStroke,
                            activeTool = activeTool,
                            lineAngleSnap = lineAngleSnap,
                            snapToPoints = snapToPoints,
                            selectedColorArgb = selectedColorArgb,
                            brushSizeRatio = brushSizeRatio,
                            showGrid = showGrid,
                            zoom = zoom,
                            panX = panX,
                            panY = panY,
                            onTransformChanged = { newZoom, newPanX, newPanY ->
                                applyZoom(newZoom, newPanX, newPanY)
                            },
                            onLocalLiveChanged = { live, angleDeg ->
                                localLiveStroke = live
                                activeLineAngleDeg = angleDeg
                                onLiveStrokeChanged?.invoke(live)
                            },
                            onStrokeFinished = { finished ->
                                localLiveStroke = null
                                activeLineAngleDeg = null
                                onLiveStrokeChanged?.invoke(null)
                                onCommitStroke(finished)
                            },
                            onRequestTextAt = { pt ->
                                textDraft = ""
                                pendingTextPoint = pt
                            }
                        )

                        // Live angle badge while drawing a straight line
                        val angle = activeLineAngleDeg
                        if (angle != null && activeTool == DrawTool.LINE) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                shadowElevation = 2.dp
                            ) {
                                val stepLabel = lineAngleSnap.stepDegrees?.let { " (${if (isPl) "skok" else "snap"} ${it}°)" } ?: ""
                                Text(
                                    text = "${angle}°$stepLabel",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        // Compact floating Zoom In / Reset / Zoom Out pill on canvas
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 8.dp, bottom = 8.dp),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 3.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                TooltipIconButton(
                                    tooltip = if (isPl) "Pomniejsz" else "Zoom out",
                                    icon = Icons.Default.ZoomOut,
                                    enabled = zoom > MIN_ZOOM + 0.01f,
                                    onClick = { applyZoom(zoom - 0.5f) }
                                )
                                TooltipBox(
                                    positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                                    tooltip = { PlainTooltip { Text(if (isPl) "Resetuj powiększenie" else "Reset zoom") } },
                                    state = rememberTooltipState()
                                ) {
                                    Text(
                                        text = "${(zoom * 100f).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .semantics {
                                                contentDescription = if (isPl) "Resetuj powiększenie" else "Reset zoom"
                                            }
                                            .clickable(enabled = zoom > 1.01f) { applyZoom(1f, 0f, 0f) }
                                            .padding(horizontal = 4.dp, vertical = 6.dp)
                                    )
                                }
                                TooltipIconButton(
                                    tooltip = if (isPl) "Powiększ" else "Zoom in",
                                    icon = Icons.Default.ZoomIn,
                                    enabled = zoom < MAX_ZOOM - 0.01f,
                                    onClick = { applyZoom(zoom + 0.5f) }
                                )
                            }
                        }

                        // Multi-page switcher pill when notebook has >1 page
                        if (pageCount > 1) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 8.dp, bottom = 8.dp),
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shadowElevation = 3.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    IconButton(
                                        onClick = onPreviousPage,
                                        enabled = currentPageIndex > 0,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = if (isPl) "Poprzednia strona" else "Previous page"
                                        )
                                    }
                                    Text(
                                        text = "${currentPageIndex + 1} / $pageCount",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                    IconButton(
                                        onClick = onNextPage,
                                        enabled = currentPageIndex < pageCount - 1,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = if (isPl) "Następna strona" else "Next page"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isWide) {
                val panelWidth = minOf(224.dp, maxWidth * 0.34f).coerceAtLeast(176.dp)
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    canvasSurface(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )

                    Card(
                        modifier = Modifier
                            .width(panelWidth)
                            .fillMaxHeight(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DrawingToolsPanel(
                                isPl = isPl,
                                activeTool = activeTool,
                                lineAngleSnap = lineAngleSnap,
                                snapToPoints = snapToPoints,
                                selectedColorArgb = selectedColorArgb,
                                brushSizeRatio = brushSizeRatio,
                                compact = false,
                                onSelectTool = { activeTool = it },
                                onSelectAngleSnap = { lineAngleSnap = it },
                                onToggleSnapToPoints = { snapToPoints = !snapToPoints },
                                onSelectColor = {
                                    selectedColorArgb = it
                                    if (activeTool == DrawTool.ERASER) activeTool = DrawTool.PEN
                                },
                                onChangeSize = { brushSizeRatio = it }
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    canvasSurface(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DrawingToolsPanel(
                                isPl = isPl,
                                activeTool = activeTool,
                                lineAngleSnap = lineAngleSnap,
                                snapToPoints = snapToPoints,
                                selectedColorArgb = selectedColorArgb,
                                brushSizeRatio = brushSizeRatio,
                                compact = true,
                                onSelectTool = { activeTool = it },
                                onSelectAngleSnap = { lineAngleSnap = it },
                                onToggleSnapToPoints = { snapToPoints = !snapToPoints },
                                onSelectColor = {
                                    selectedColorArgb = it
                                    if (activeTool == DrawTool.ERASER) activeTool = DrawTool.PEN
                                },
                                onChangeSize = { brushSizeRatio = it }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TooltipIconButton(
    tooltip: String,
    icon: ImageVector,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(40.dp)
        ) {
            if (tint == Color.Unspecified) {
                Icon(imageVector = icon, contentDescription = tooltip)
            } else {
                Icon(imageVector = icon, contentDescription = tooltip, tint = tint)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TooltipToolToggle(
    tooltip: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        FilledTonalIconToggleButton(
            checked = selected,
            onCheckedChange = { onClick() },
            modifier = Modifier.size(40.dp),
            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tooltip,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DrawingToolsPanel(
    isPl: Boolean,
    activeTool: DrawTool,
    lineAngleSnap: LineAngleSnap,
    snapToPoints: Boolean,
    selectedColorArgb: Long,
    brushSizeRatio: Float,
    compact: Boolean,
    onSelectTool: (DrawTool) -> Unit,
    onSelectAngleSnap: (LineAngleSnap) -> Unit,
    onToggleSnapToPoints: () -> Unit,
    onSelectColor: (Long) -> Unit,
    onChangeSize: (Float) -> Unit
) {
    val toolButtons: @Composable () -> Unit = {
        TooltipToolToggle(
            tooltip = if (isPl) "Pisak" else "Pen",
            icon = Icons.Default.Brush,
            selected = activeTool == DrawTool.PEN,
            onClick = { onSelectTool(DrawTool.PEN) }
        )
        TooltipToolToggle(
            tooltip = if (isPl) "Linia" else "Line",
            icon = Icons.Default.Timeline,
            selected = activeTool == DrawTool.LINE,
            onClick = { onSelectTool(DrawTool.LINE) }
        )
        TooltipToolToggle(
            tooltip = if (isPl) "Wypełnienie" else "Fill",
            icon = Icons.Default.FormatColorFill,
            selected = activeTool == DrawTool.FILL,
            onClick = { onSelectTool(DrawTool.FILL) }
        )
        TooltipToolToggle(
            tooltip = if (isPl) "Tekst" else "Text",
            icon = Icons.Default.TextFields,
            selected = activeTool == DrawTool.TEXT,
            onClick = { onSelectTool(DrawTool.TEXT) }
        )
        TooltipToolToggle(
            tooltip = if (isPl) "Zakreślacz" else "Marker",
            icon = Icons.Default.AutoFixHigh,
            selected = activeTool == DrawTool.HIGHLIGHTER,
            onClick = { onSelectTool(DrawTool.HIGHLIGHTER) }
        )
        TooltipToolToggle(
            tooltip = if (isPl) "Gumka" else "Eraser",
            icon = Icons.Default.CleaningServices,
            selected = activeTool == DrawTool.ERASER,
            onClick = { onSelectTool(DrawTool.ERASER) }
        )
    }

    // 1) Icon-only tool selector (long-press any icon for tooltip)
    if (compact) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            toolButtons()
        }
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            toolButtons()
        }
    }

    // 1b) Straight line options: icon-only vertex snap + compact angle snap chips
    if (activeTool == DrawTool.LINE) {
        val snapControls: @Composable () -> Unit = {
            TooltipToolToggle(
                tooltip = if (isPl) "Przyciągaj do punktów" else "Snap to points",
                icon = Icons.Default.CenterFocusStrong,
                selected = snapToPoints,
                onClick = onToggleSnapToPoints
            )
            LineAngleSnap.entries.forEach { snap ->
                val label = when (snap) {
                    LineAngleSnap.FREE -> "∞"
                    LineAngleSnap.DEG_90 -> "90°"
                    LineAngleSnap.DEG_45 -> "45°"
                    LineAngleSnap.DEG_30 -> "30°"
                }
                val tip = when (snap) {
                    LineAngleSnap.FREE -> if (isPl) "Dowolny kąt" else "Free angle"
                    LineAngleSnap.DEG_90 -> if (isPl) "Skok co 90°" else "Snap 90°"
                    LineAngleSnap.DEG_45 -> if (isPl) "Skok co 45°" else "Snap 45°"
                    LineAngleSnap.DEG_30 -> if (isPl) "Skok co 30°" else "Snap 30°"
                }
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                    tooltip = { PlainTooltip { Text(tip) } },
                    state = rememberTooltipState()
                ) {
                    FilterChip(
                        selected = lineAngleSnap == snap,
                        onClick = { onSelectAngleSnap(snap) },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }
        }
        if (compact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                snapControls()
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                snapControls()
            }
        }
    }

    // 2) Color palette
    if (compact) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (argb in DrawingColorPalette) {
                val isSelected = selectedColorArgb == argb && activeTool != DrawTool.ERASER
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { onSelectColor(argb) }
                )
            }
        }
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (argb in DrawingColorPalette) {
                val isSelected = selectedColorArgb == argb && activeTool != DrawTool.ERASER
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { onSelectColor(argb) }
                )
            }
        }
    }

    // 3) Brush / text size slider + live dot preview
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val previewDp = (brushSizeRatio * 750f).coerceIn(5f, 26f).dp
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(previewDp)
                    .clip(CircleShape)
                    .background(
                        when (activeTool) {
                            DrawTool.ERASER -> Color(0xFF94A3B8)
                            DrawTool.HIGHLIGHTER -> Color(selectedColorArgb).copy(alpha = 0.45f)
                            DrawTool.PEN, DrawTool.LINE, DrawTool.FILL, DrawTool.TEXT -> Color(selectedColorArgb)
                        }
                    )
            )
        }
        Slider(
            value = brushSizeRatio,
            onValueChange = onChangeSize,
            valueRange = 0.004f..0.045f,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DrawingCanvas(
    strokes: List<DrawStroke>,
    localLiveStroke: DrawStroke?,
    remoteLiveStroke: DrawStroke?,
    activeTool: DrawTool,
    lineAngleSnap: LineAngleSnap,
    snapToPoints: Boolean,
    selectedColorArgb: Long,
    brushSizeRatio: Float,
    showGrid: Boolean,
    zoom: Float,
    panX: Float,
    panY: Float,
    onTransformChanged: (Float, Float, Float) -> Unit,
    onLocalLiveChanged: (DrawStroke?, Int?) -> Unit,
    onStrokeFinished: (DrawStroke) -> Unit,
    onRequestTextAt: (DrawPoint) -> Unit
) {
    val snapVertices = remember(strokes) { collectLineSnapVertices(strokes) }
    val latestSnapVertices by rememberUpdatedState(snapVertices)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPanX by rememberUpdatedState(panX)
    val latestPanY by rememberUpdatedState(panY)
    val latestOnTransform by rememberUpdatedState(onTransformChanged)
    val latestOnRequestText by rememberUpdatedState(onRequestTextAt)

    var snappedStartVertex by remember { mutableStateOf<DrawPoint?>(null) }
    var snappedEndVertex by remember { mutableStateOf<DrawPoint?>(null) }
    var measuredSizePx by remember { mutableStateOf(IntSize.Zero) }
    val hasFillStrokes = remember(strokes) { strokes.any { it.tool == DrawTool.FILL } }
    var rasterizedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(strokes, measuredSizePx, hasFillStrokes) {
        if (!hasFillStrokes || measuredSizePx.width <= 0 || measuredSizePx.height <= 0) {
            rasterizedBitmap = null
            return@LaunchedEffect
        }
        val maxDim = 960f
        val w = measuredSizePx.width.toFloat()
        val h = measuredSizePx.height.toFloat()
        val scale = (maxDim / maxOf(w, h)).coerceAtMost(1f)
        val bmpW = (w * scale).roundToInt().coerceAtLeast(1)
        val bmpH = (h * scale).roundToInt().coerceAtLeast(1)
        val rendered = withContext(Dispatchers.Default) {
            DrawingRasterizer.renderStrokesToBitmap(bmpW, bmpH, strokes).asImageBitmap()
        }
        rasterizedBitmap = rendered
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                if (sz.width > 0 && sz.height > 0) {
                    measuredSizePx = sz
                }
            }
            .clipToBounds()
            .pointerInput(activeTool, lineAngleSnap, snapToPoints, selectedColorArgb, brushSizeRatio) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val strokeId = UUID.randomUUID().toString()
                    val effectiveWidth = when (activeTool) {
                        DrawTool.ERASER -> (brushSizeRatio * 1.9f).coerceAtMost(0.08f)
                        DrawTool.HIGHLIGHTER -> (brushSizeRatio * 2.2f).coerceAtMost(0.09f)
                        DrawTool.PEN, DrawTool.LINE, DrawTool.FILL, DrawTool.TEXT -> brushSizeRatio
                    }

                    fun toNorm(pos: Offset): DrawPoint = screenToNormalizedCanvas(
                        screenX = pos.x,
                        screenY = pos.y,
                        canvasWidth = w,
                        canvasHeight = h,
                        zoom = latestZoom,
                        panX = latestPanX,
                        panY = latestPanY
                    )

                    val rawStartPt = toNorm(down.position)
                    var isMultiTouchZoom = false
                    var prevMultiCentroid: Offset? = null
                    var prevMultiDist: Float? = null

                    if (activeTool == DrawTool.TEXT || activeTool == DrawTool.FILL) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                isMultiTouchZoom = true
                                pressed.forEach { it.consume() }
                                val p0 = pressed[0].position
                                val p1 = pressed[1].position
                                val centroid = Offset((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f)
                                val dist = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
                                val lastC = prevMultiCentroid
                                val lastD = prevMultiDist
                                if (lastC != null && lastD != null && lastD > 10f) {
                                    val zoomDelta = (dist / lastD).coerceIn(0.8f, 1.25f)
                                    val newZ = (latestZoom * zoomDelta).coerceIn(MIN_ZOOM, MAX_ZOOM)
                                    val newPx = latestPanX + (centroid.x - lastC.x)
                                    val newPy = latestPanY + (centroid.y - lastC.y)
                                    latestOnTransform(newZ, newPx, newPy)
                                }
                                prevMultiCentroid = centroid
                                prevMultiDist = dist
                            }
                        }
                        if (!isMultiTouchZoom) {
                            if (activeTool == DrawTool.TEXT) {
                                latestOnRequestText(rawStartPt)
                            } else {
                                onStrokeFinished(
                                    DrawStroke(
                                        id = strokeId,
                                        tool = DrawTool.FILL,
                                        colorArgb = selectedColorArgb,
                                        widthRatio = effectiveWidth,
                                        points = listOf(rawStartPt)
                                    )
                                )
                            }
                        }
                        return@awaitEachGesture
                    }

                    if (activeTool == DrawTool.LINE) {
                        val snapRadiusPx = ((minOf(w, h) * 0.045f).coerceIn(28f, 64f)) / latestZoom.coerceAtLeast(1f)
                        val candidates = if (snapToPoints) latestSnapVertices else emptyList()
                        val snappedStart = if (snapToPoints) {
                            findNearestSnapVertex(rawStartPt, candidates, w, h, snapRadiusPx)
                        } else {
                            null
                        }
                        val startPt = snappedStart ?: rawStartPt
                        snappedStartVertex = snappedStart
                        snappedEndVertex = null

                        var current = DrawStroke(
                            id = strokeId,
                            tool = DrawTool.LINE,
                            colorArgb = selectedColorArgb,
                            widthRatio = effectiveWidth,
                            points = listOf(startPt, startPt)
                        )
                        onLocalLiveChanged(current, 0)

                        var lastSentMs = System.currentTimeMillis()
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                if (!isMultiTouchZoom) {
                                    isMultiTouchZoom = true
                                    snappedStartVertex = null
                                    snappedEndVertex = null
                                    onLocalLiveChanged(null, null)
                                }
                                pressed.forEach { it.consume() }
                                val p0 = pressed[0].position
                                val p1 = pressed[1].position
                                val centroid = Offset((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f)
                                val dist = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
                                val lastC = prevMultiCentroid
                                val lastD = prevMultiDist
                                if (lastC != null && lastD != null && lastD > 10f) {
                                    val zoomDelta = (dist / lastD).coerceIn(0.8f, 1.25f)
                                    val newZ = (latestZoom * zoomDelta).coerceIn(MIN_ZOOM, MAX_ZOOM)
                                    val newPx = latestPanX + (centroid.x - lastC.x)
                                    val newPy = latestPanY + (centroid.y - lastC.y)
                                    latestOnTransform(newZ, newPx, newPy)
                                }
                                prevMultiCentroid = centroid
                                prevMultiDist = dist
                                continue
                            }
                            if (isMultiTouchZoom) continue

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val rawEnd = toNorm(change.position)
                            val snapped = snapLineEndPoint(
                                start = startPt,
                                rawEnd = rawEnd,
                                canvasWidth = w,
                                canvasHeight = h,
                                angleSnap = lineAngleSnap,
                                snapVertices = candidates,
                                snapRadiusPx = if (snapToPoints) snapRadiusPx else 0f
                            )
                            snappedEndVertex = if (snapped.snappedToVertex) snapped.end else null
                            current = current.copy(points = listOf(startPt, snapped.end))
                            val now = System.currentTimeMillis()
                            if (now - lastSentMs >= 25L) {
                                lastSentMs = now
                                onLocalLiveChanged(current, snapped.angleDegrees)
                            }
                        }

                        snappedStartVertex = null
                        snappedEndVertex = null
                        if (!isMultiTouchZoom) {
                            onStrokeFinished(current)
                        }
                    } else {
                        val pts = mutableListOf(rawStartPt)
                        var current = DrawStroke(
                            id = strokeId,
                            tool = activeTool,
                            colorArgb = selectedColorArgb,
                            widthRatio = effectiveWidth,
                            points = pts.toList()
                        )
                        onLocalLiveChanged(current, null)

                        var lastSentMs = System.currentTimeMillis()
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                if (!isMultiTouchZoom) {
                                    isMultiTouchZoom = true
                                    onLocalLiveChanged(null, null)
                                }
                                pressed.forEach { it.consume() }
                                val p0 = pressed[0].position
                                val p1 = pressed[1].position
                                val centroid = Offset((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f)
                                val dist = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
                                val lastC = prevMultiCentroid
                                val lastD = prevMultiDist
                                if (lastC != null && lastD != null && lastD > 10f) {
                                    val zoomDelta = (dist / lastD).coerceIn(0.8f, 1.25f)
                                    val newZ = (latestZoom * zoomDelta).coerceIn(MIN_ZOOM, MAX_ZOOM)
                                    val newPx = latestPanX + (centroid.x - lastC.x)
                                    val newPy = latestPanY + (centroid.y - lastC.y)
                                    latestOnTransform(newZ, newPx, newPy)
                                }
                                prevMultiCentroid = centroid
                                prevMultiDist = dist
                                continue
                            }
                            if (isMultiTouchZoom) continue

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val pt = toNorm(change.position)
                            val last = pts.last()
                            val dx = pt.x - last.x
                            val dy = pt.y - last.y
                            if (dx * dx + dy * dy >= 0.000010f) {
                                pts.add(pt)
                                current = current.copy(points = pts.toList())
                                val now = System.currentTimeMillis()
                                if (now - lastSentMs >= 35L) {
                                    lastSentMs = now
                                    onLocalLiveChanged(current, null)
                                }
                            }
                        }

                        if (!isMultiTouchZoom) {
                            onStrokeFinished(current)
                        }
                    }
                }
            }
    ) {
        withTransform({
            translate(left = panX, top = panY)
            scale(scaleX = zoom, scaleY = zoom, pivot = Offset(size.width * 0.5f, size.height * 0.5f))
        }) {
            // Optional subtle notebook grid
            if (showGrid) {
                val step = (minOf(size.width, size.height) / 14f).coerceAtLeast(24f)
                val gridColor = Color(0xFFE2E8F0)
                val gridStroke = (1f / zoom).coerceAtLeast(0.4f)
                var x = step
                while (x < size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = gridStroke)
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = gridStroke)
                    y += step
                }
            }

            val raster = rasterizedBitmap
            if (hasFillStrokes && raster != null) {
                drawImage(
                    image = raster,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(
                        width = size.width.roundToInt().coerceAtLeast(1),
                        height = size.height.roundToInt().coerceAtLeast(1)
                    )
                )
            } else {
                for (stroke in strokes) {
                    drawSingleStroke(stroke)
                }
            }

            // Vector-editor vertex handles on existing straight-line endpoints when Line + Snap is active
            if (activeTool == DrawTool.LINE && snapToPoints && snapVertices.isNotEmpty()) {
                val handleRadius = ((minOf(size.width, size.height) * 0.0085f).coerceIn(5f, 9f)) / zoom
                for (v in snapVertices) {
                    val center = Offset(v.x * size.width, v.y * size.height)
                    drawCircle(color = Color.White, radius = handleRadius, center = center)
                    drawCircle(
                        color = Color(0xFF2563EB).copy(alpha = 0.75f),
                        radius = handleRadius,
                        center = center,
                        style = Stroke(width = 2.2f / zoom)
                    )
                }
            }

            remoteLiveStroke?.let { drawSingleStroke(it) }
            localLiveStroke?.let { live ->
                drawSingleStroke(live)
                if (live.tool == DrawTool.LINE && live.points.size >= 2) {
                    val baseDim = minOf(size.width, size.height)
                    val dotRadius = ((live.widthRatio * baseDim * 0.7f).coerceIn(4f, 12f)) / zoom
                    val a = live.points.first()
                    val b = live.points.last()
                    drawCircle(
                        color = Color(live.colorArgb).copy(alpha = 0.7f),
                        radius = dotRadius,
                        center = Offset(a.x * size.width, a.y * size.height)
                    )
                    drawCircle(
                        color = Color(live.colorArgb).copy(alpha = 0.7f),
                        radius = dotRadius,
                        center = Offset(b.x * size.width, b.y * size.height)
                    )
                }
            }

            // Highlight magnetically snapped start/end vertices with a crisp emerald ring
            val snapRingRadius = ((minOf(size.width, size.height) * 0.018f).coerceIn(11f, 18f)) / zoom
            snappedStartVertex?.let { v ->
                val center = Offset(v.x * size.width, v.y * size.height)
                drawCircle(color = Color(0xFF10B981).copy(alpha = 0.24f), radius = snapRingRadius, center = center)
                drawCircle(color = Color(0xFF10B981), radius = snapRingRadius, center = center, style = Stroke(width = 3f / zoom))
            }
            snappedEndVertex?.let { v ->
                val center = Offset(v.x * size.width, v.y * size.height)
                drawCircle(color = Color(0xFF10B981).copy(alpha = 0.24f), radius = snapRingRadius, center = center)
                drawCircle(color = Color(0xFF10B981), radius = snapRingRadius, center = center, style = Stroke(width = 3f / zoom))
            }
        }
    }
}

private fun DrawScope.drawSingleStroke(stroke: DrawStroke) {
    if (stroke.points.isEmpty() || stroke.tool == DrawTool.FILL) return
    val baseDim = minOf(size.width, size.height)

    if (stroke.tool == DrawTool.TEXT) {
        if (stroke.text.isBlank()) return
        val p = stroke.points[0]
        val textSizePx = (stroke.widthRatio * baseDim * 3.2f)
            .coerceIn(baseDim * 0.025f, baseDim * 0.14f)
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = stroke.colorArgb.toInt()
            textSize = textSizePx
            style = AndroidPaint.Style.FILL
        }
        val startX = p.x * size.width
        var lineY = p.y * size.height
        val lineStep = textSizePx * 1.25f
        val native = drawContext.canvas.nativeCanvas
        for (line in stroke.text.split("\n")) {
            native.drawText(line, startX, lineY, paint)
            lineY += lineStep
        }
        return
    }

    val strokePx = (stroke.widthRatio * baseDim).coerceAtLeast(2f)
    val strokeColor = when (stroke.tool) {
        DrawTool.ERASER -> CanvasPaperColor
        DrawTool.HIGHLIGHTER -> Color(stroke.colorArgb).copy(alpha = 0.34f)
        DrawTool.PEN, DrawTool.LINE, DrawTool.TEXT, DrawTool.FILL -> Color(stroke.colorArgb)
    }

    if (stroke.points.size == 1) {
        val p = stroke.points[0]
        drawCircle(
            color = strokeColor,
            radius = strokePx / 2f,
            center = Offset(p.x * size.width, p.y * size.height)
        )
        return
    }

    if (stroke.tool == DrawTool.LINE || stroke.points.size == 2) {
        val a = stroke.points.first()
        val b = stroke.points.last()
        drawLine(
            color = strokeColor,
            start = Offset(a.x * size.width, a.y * size.height),
            end = Offset(b.x * size.width, b.y * size.height),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        return
    }

    val path = Path().apply {
        val first = stroke.points[0]
        moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = (prev.x + curr.x) * 0.5f * size.width
            val midY = (prev.y + curr.y) * 0.5f * size.height
            quadraticTo(prev.x * size.width, prev.y * size.height, midX, midY)
        }
        val last = stroke.points.last()
        lineTo(last.x * size.width, last.y * size.height)
    }

    drawPath(
        path = path,
        color = strokeColor,
        style = Stroke(
            width = strokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}
