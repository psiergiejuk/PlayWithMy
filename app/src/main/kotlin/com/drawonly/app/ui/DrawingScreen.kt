package com.drawonly.app.ui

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
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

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
    var localLiveStroke by remember { mutableStateOf<DrawStroke?>(null) }
    var activeLineAngleDeg by remember { mutableStateOf<Int?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }
    var canvasAspectRatio by remember { mutableFloatStateOf(0.75f) }

    fun runExport(asPdf: Boolean) {
        showExportMenu = false
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    if (asPdf) {
                        DrawingExporter.exportPagesToPdf(
                            context = context,
                            pages = allPagesStrokes,
                            showGrid = showGrid,
                            aspectRatio = canvasAspectRatio
                        )
                    } else {
                        DrawingExporter.exportCurrentPageToPng(
                            context = context,
                            strokes = strokes,
                            showGrid = showGrid,
                            aspectRatio = canvasAspectRatio
                        )
                    }
                }
            }
            res.onSuccess { exported ->
                val msg = if (isPl) {
                    if (exported.savedToPublicStorage) {
                        "Zapisano: ${exported.fileName}"
                    } else {
                        "Wyeksportowano: ${exported.fileName}"
                    }
                } else {
                    if (exported.savedToPublicStorage) {
                        "Saved: ${exported.fileName}"
                    } else {
                        "Exported: ${exported.fileName}"
                    }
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

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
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
                        val sub = if (isOnlineCoop) {
                            "$pageLabel • P2P"
                        } else {
                            pageLabel
                        }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showGrid = !showGrid }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = if (isPl) "Siatka" else "Grid",
                            tint = if (showGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = if (isPl) "Cofnij" else "Undo")
                    }
                    IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = if (isPl) "Ponów" else "Redo")
                    }
                    IconButton(onClick = onClear, enabled = strokes.isNotEmpty(), modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = if (isPl) "Wyczyść" else "Clear")
                    }
                    IconButton(onClick = onNewPage, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = if (isPl) "Nowa strona" else "New page")
                    }
                    Box {
                        IconButton(onClick = { showExportMenu = true }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Share, contentDescription = if (isPl) "Eksportuj" else "Export")
                        }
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
                            canvasAspectRatio = sz.width.toFloat() / sz.height.toFloat()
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

                        // Multi-page switcher pill when notebook has >1 page
                        if (pageCount > 1) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp),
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
                // 2-pane adaptive layout for unfolded Fold / tablets / landscape
                val panelWidth = minOf(220.dp, maxWidth * 0.34f).coerceAtLeast(172.dp)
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
                // Portrait phone layout: large canvas on top, compact tool dock at bottom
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

@OptIn(ExperimentalLayoutApi::class)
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
    val toolChips: @Composable () -> Unit = {
        FilterChip(
            selected = activeTool == DrawTool.PEN,
            onClick = { onSelectTool(DrawTool.PEN) },
            leadingIcon = { Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (isPl) "Pisak" else "Pen", maxLines = 1) }
        )
        FilterChip(
            selected = activeTool == DrawTool.LINE,
            onClick = { onSelectTool(DrawTool.LINE) },
            leadingIcon = { Icon(Icons.Default.Timeline, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (isPl) "Linia" else "Line", maxLines = 1) }
        )
        FilterChip(
            selected = activeTool == DrawTool.HIGHLIGHTER,
            onClick = { onSelectTool(DrawTool.HIGHLIGHTER) },
            leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (isPl) "Zakreślacz" else "Marker", maxLines = 1) }
        )
        FilterChip(
            selected = activeTool == DrawTool.ERASER,
            onClick = { onSelectTool(DrawTool.ERASER) },
            leadingIcon = { Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (isPl) "Gumka" else "Eraser", maxLines = 1) }
        )
    }

    // 1) Tool selector: Pen / Line / Highlighter / Eraser
    if (compact) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            toolChips()
        }
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            toolChips()
        }
    }

    // 1b) Straight line angle snap options (Free / 90° / 45° / 30°) + vector vertex snap toggle
    if (activeTool == DrawTool.LINE) {
        val snapChips: @Composable () -> Unit = {
            FilterChip(
                selected = snapToPoints,
                onClick = onToggleSnapToPoints,
                leadingIcon = {
                    Icon(
                        Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(if (isPl) "Do punktów" else "Snap points", maxLines = 1) }
            )
            LineAngleSnap.entries.forEach { snap ->
                val label = when (snap) {
                    LineAngleSnap.FREE -> if (isPl) "Dowolny kąt" else "Free angle"
                    LineAngleSnap.DEG_90 -> "90°"
                    LineAngleSnap.DEG_45 -> "45°"
                    LineAngleSnap.DEG_30 -> "30°"
                }
                FilterChip(
                    selected = lineAngleSnap == snap,
                    onClick = { onSelectAngleSnap(snap) },
                    label = { Text(label, maxLines = 1) }
                )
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
                snapChips()
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                snapChips()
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

    // 3) Brush size slider + live dot preview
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
                            DrawTool.PEN, DrawTool.LINE -> Color(selectedColorArgb)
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
    onLocalLiveChanged: (DrawStroke?, Int?) -> Unit,
    onStrokeFinished: (DrawStroke) -> Unit
) {
    val snapVertices = remember(strokes) { collectLineSnapVertices(strokes) }
    val latestSnapVertices by rememberUpdatedState(snapVertices)
    var snappedStartVertex by remember { mutableStateOf<DrawPoint?>(null) }
    var snappedEndVertex by remember { mutableStateOf<DrawPoint?>(null) }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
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
                        DrawTool.PEN, DrawTool.LINE -> brushSizeRatio
                    }
                    val rawStartPt = DrawPoint(
                        x = (down.position.x / w).coerceIn(0f, 1f),
                        y = (down.position.y / h).coerceIn(0f, 1f)
                    )

                    if (activeTool == DrawTool.LINE) {
                        val snapRadiusPx = (minOf(w, h) * 0.045f).coerceIn(28f, 64f)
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
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val rawEnd = DrawPoint(
                                x = (change.position.x / w).coerceIn(0f, 1f),
                                y = (change.position.y / h).coerceIn(0f, 1f)
                            )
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
                        onStrokeFinished(current)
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
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val nx = (change.position.x / w).coerceIn(0f, 1f)
                            val ny = (change.position.y / h).coerceIn(0f, 1f)
                            val last = pts.last()
                            val dx = nx - last.x
                            val dy = ny - last.y
                            if (dx * dx + dy * dy >= 0.000015f) {
                                pts.add(DrawPoint(nx, ny))
                                current = current.copy(points = pts.toList())
                                val now = System.currentTimeMillis()
                                if (now - lastSentMs >= 35L) {
                                    lastSentMs = now
                                    onLocalLiveChanged(current, null)
                                }
                            }
                        }

                        onStrokeFinished(current)
                    }
                }
            }
    ) {
        // Optional subtle notebook grid (great for math / explaining diagrams)
        if (showGrid) {
            val step = (minOf(size.width, size.height) / 14f).coerceAtLeast(24f)
            val gridColor = Color(0xFFE2E8F0)
            var x = step
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }

        for (stroke in strokes) {
            drawSingleStroke(stroke)
        }

        // Vector-editor vertex handles on existing straight-line endpoints when Line + Snap is active
        if (activeTool == DrawTool.LINE && snapToPoints && snapVertices.isNotEmpty()) {
            val handleRadius = (minOf(size.width, size.height) * 0.0085f).coerceIn(5f, 9f)
            for (v in snapVertices) {
                val center = Offset(v.x * size.width, v.y * size.height)
                drawCircle(color = Color.White, radius = handleRadius, center = center)
                drawCircle(
                    color = Color(0xFF2563EB).copy(alpha = 0.75f),
                    radius = handleRadius,
                    center = center,
                    style = Stroke(width = 2.2f)
                )
            }
        }

        remoteLiveStroke?.let { drawSingleStroke(it) }
        localLiveStroke?.let { live ->
            drawSingleStroke(live)
            if (live.tool == DrawTool.LINE && live.points.size >= 2) {
                val baseDim = minOf(size.width, size.height)
                val dotRadius = (live.widthRatio * baseDim * 0.7f).coerceIn(4f, 12f)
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
        val snapRingRadius = (minOf(size.width, size.height) * 0.018f).coerceIn(11f, 18f)
        snappedStartVertex?.let { v ->
            val center = Offset(v.x * size.width, v.y * size.height)
            drawCircle(color = Color(0xFF10B981).copy(alpha = 0.24f), radius = snapRingRadius, center = center)
            drawCircle(color = Color(0xFF10B981), radius = snapRingRadius, center = center, style = Stroke(width = 3f))
        }
        snappedEndVertex?.let { v ->
            val center = Offset(v.x * size.width, v.y * size.height)
            drawCircle(color = Color(0xFF10B981).copy(alpha = 0.24f), radius = snapRingRadius, center = center)
            drawCircle(color = Color(0xFF10B981), radius = snapRingRadius, center = center, style = Stroke(width = 3f))
        }
    }
}

private fun DrawScope.drawSingleStroke(stroke: DrawStroke) {
    if (stroke.points.isEmpty()) return
    val baseDim = minOf(size.width, size.height)
    val strokePx = (stroke.widthRatio * baseDim).coerceAtLeast(2f)
    val strokeColor = when (stroke.tool) {
        DrawTool.ERASER -> CanvasPaperColor
        DrawTool.HIGHLIGHTER -> Color(stroke.colorArgb).copy(alpha = 0.34f)
        DrawTool.PEN, DrawTool.LINE -> Color(stroke.colorArgb)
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
