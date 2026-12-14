package com.drawonly.app.ui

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    remoteLiveStroke: DrawStroke? = null,
    isOnlineCoop: Boolean = false,
    onBack: () -> Unit,
    onCommitStroke: (DrawStroke) -> Unit,
    onLiveStrokeChanged: ((DrawStroke?) -> Unit)? = null,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit
) {
    var activeTool by remember { mutableStateOf(DrawTool.PEN) }
    var selectedColorArgb by remember { mutableStateOf(DrawingColorPalette.first()) }
    var brushSizeRatio by remember { mutableFloatStateOf(0.012f) }
    var showGrid by remember { mutableStateOf(true) }
    var localLiveStroke by remember { mutableStateOf<DrawStroke?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (isPl) "Rysowanie (Tablica)" else "Drawing (Whiteboard)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isOnlineCoop) {
                                if (isPl) "Wspólna tablica P2P na żywo" else "Live shared P2P whiteboard"
                            } else {
                                if (isPl) "Rysuj, tłumacz i pokazuj" else "Draw, explain & sketch"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showGrid = !showGrid }) {
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = if (isPl) "Siatka" else "Grid",
                            tint = if (showGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onUndo, enabled = canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = if (isPl) "Cofnij" else "Undo")
                    }
                    IconButton(onClick = onRedo, enabled = canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = if (isPl) "Ponów" else "Redo")
                    }
                    IconButton(onClick = onClear, enabled = strokes.isNotEmpty()) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = if (isPl) "Wyczyść" else "Clear")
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
                    modifier = canvasModifier,
                    shape = RoundedCornerShape(16.dp),
                    color = CanvasPaperColor,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 2.dp
                ) {
                    DrawingCanvas(
                        strokes = strokes,
                        localLiveStroke = localLiveStroke,
                        remoteLiveStroke = remoteLiveStroke,
                        activeTool = activeTool,
                        selectedColorArgb = selectedColorArgb,
                        brushSizeRatio = brushSizeRatio,
                        showGrid = showGrid,
                        onLocalLiveChanged = { live ->
                            localLiveStroke = live
                            onLiveStrokeChanged?.invoke(live)
                        },
                        onStrokeFinished = { finished ->
                            localLiveStroke = null
                            onLiveStrokeChanged?.invoke(null)
                            onCommitStroke(finished)
                        }
                    )
                }
            }

            if (isWide) {
                // 2-pane adaptive layout for unfolded Fold / tablets / landscape
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    canvasSurface(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )

                    Card(
                        modifier = Modifier
                            .widthIn(min = 210.dp, max = 270.dp)
                            .fillMaxHeight(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DrawingToolsPanel(
                                isPl = isPl,
                                activeTool = activeTool,
                                selectedColorArgb = selectedColorArgb,
                                brushSizeRatio = brushSizeRatio,
                                compact = false,
                                onSelectTool = { activeTool = it },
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
                                selectedColorArgb = selectedColorArgb,
                                brushSizeRatio = brushSizeRatio,
                                compact = true,
                                onSelectTool = { activeTool = it },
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

@Composable
private fun DrawingToolsPanel(
    isPl: Boolean,
    activeTool: DrawTool,
    selectedColorArgb: Long,
    brushSizeRatio: Float,
    compact: Boolean,
    onSelectTool: (DrawTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onChangeSize: (Float) -> Unit
) {
    // 1) Tool selector: Pen / Highlighter / Eraser
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = activeTool == DrawTool.PEN,
            onClick = { onSelectTool(DrawTool.PEN) },
            leadingIcon = { Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (isPl) "Pisak" else "Pen", maxLines = 1) }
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

    // 2) Color palette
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
                    .size(if (compact) 30.dp else 34.dp)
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
                            DrawTool.PEN -> Color(selectedColorArgb)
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
    selectedColorArgb: Long,
    brushSizeRatio: Float,
    showGrid: Boolean,
    onLocalLiveChanged: (DrawStroke?) -> Unit,
    onStrokeFinished: (DrawStroke) -> Unit
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(activeTool, selectedColorArgb, brushSizeRatio) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val strokeId = UUID.randomUUID().toString()
                    val effectiveWidth = when (activeTool) {
                        DrawTool.ERASER -> (brushSizeRatio * 1.9f).coerceAtMost(0.08f)
                        DrawTool.HIGHLIGHTER -> (brushSizeRatio * 2.2f).coerceAtMost(0.09f)
                        DrawTool.PEN -> brushSizeRatio
                    }
                    val pts = mutableListOf(
                        DrawPoint(
                            x = (down.position.x / w).coerceIn(0f, 1f),
                            y = (down.position.y / h).coerceIn(0f, 1f)
                        )
                    )
                    var current = DrawStroke(
                        id = strokeId,
                        tool = activeTool,
                        colorArgb = selectedColorArgb,
                        widthRatio = effectiveWidth,
                        points = pts.toList()
                    )
                    onLocalLiveChanged(current)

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
                                onLocalLiveChanged(current)
                            }
                        }
                    }

                    onStrokeFinished(current)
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
        remoteLiveStroke?.let { drawSingleStroke(it) }
        localLiveStroke?.let { drawSingleStroke(it) }
    }
}

private fun DrawScope.drawSingleStroke(stroke: DrawStroke) {
    if (stroke.points.isEmpty()) return
    val baseDim = minOf(size.width, size.height)
    val strokePx = (stroke.widthRatio * baseDim).coerceAtLeast(2f)
    val strokeColor = when (stroke.tool) {
        DrawTool.ERASER -> CanvasPaperColor
        DrawTool.HIGHLIGHTER -> Color(stroke.colorArgb).copy(alpha = 0.34f)
        DrawTool.PEN -> Color(stroke.colorArgb)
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
