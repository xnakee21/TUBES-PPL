package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueBg
import com.example.ui.theme.SurfaceLightBorder
import com.example.ui.theme.SurfaceLightCard
import com.example.ui.theme.SurfaceLightCardAlt
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

data class PathPoint(val offset: Offset)
data class DrawnPath(
    val points: List<PathPoint>,
    val strokeWidth: Float = 6f,
    val color: Color = Color.Black
)

@Composable
fun SignatureCanvas(
    modifier: Modifier = Modifier,
    onSignatureConfirmed: (Bitmap) -> Unit,
    onCancel: () -> Unit
) {
    val paths = remember { mutableStateListOf<DrawnPath>() }
    var currentPathPoints by remember { mutableStateOf<List<PathPoint>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var selectedInkColor by remember { mutableStateOf(Color(0xFF0F172A)) } // Classic dark ink

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceLightCard)
            .border(1.dp, SurfaceLightBorder, RoundedCornerShape(20.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(PrimaryBlueBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Create,
                        contentDescription = null,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Kanvas Tanda Tangan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Goreskan tanda tangan dengan jari atau stylus",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        if (paths.isNotEmpty()) paths.removeAt(paths.size - 1)
                    },
                    enabled = paths.isNotEmpty(),
                    modifier = Modifier.testTag("undo_stroke_button")
                ) {
                    Icon(Icons.Default.Undo, contentDescription = "Undo", modifier = Modifier.size(16.dp))
                }

                OutlinedButton(
                    onClick = {
                        paths.clear()
                        currentPathPoints = emptyList()
                    },
                    enabled = paths.isNotEmpty() || currentPathPoints.isNotEmpty(),
                    modifier = Modifier.testTag("clear_canvas_button")
                ) {
                    Icon(Icons.Default.Clear, contentDescription = "Hapus", modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Ink Selector Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Warna Tinta:",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium
                )

                // Black Ink Option
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0F172A))
                        .border(
                            2.dp,
                            if (selectedInkColor == Color(0xFF0F172A)) PrimaryBlue else Color.Transparent,
                            CircleShape
                        )
                        .clickable { selectedInkColor = Color(0xFF0F172A) }
                )

                // Blue Pen Ink Option
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E40AF))
                        .border(
                            2.dp,
                            if (selectedInkColor == Color(0xFF1E40AF)) PrimaryBlue else Color.Transparent,
                            CircleShape
                        )
                        .clickable { selectedInkColor = Color(0xFF1E40AF) }
                )
            }

            Text(
                text = "${paths.size} goresan",
                fontSize = 11.sp,
                color = TextTertiary
            )
        }

        Spacer(Modifier.height(10.dp))

        // Drawing Paper Surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFFCFDFD))
                .border(1.5.dp, SurfaceLightBorder, RoundedCornerShape(16.dp))
                .onSizeChanged { canvasSize = it }
                .pointerInput(selectedInkColor) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            currentPathPoints = listOf(PathPoint(offset))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            currentPathPoints = currentPathPoints + PathPoint(change.position)
                        },
                        onDragEnd = {
                            if (currentPathPoints.isNotEmpty()) {
                                paths.add(DrawnPath(currentPathPoints, 6f, selectedInkColor))
                                currentPathPoints = emptyList()
                            }
                        },
                        onDragCancel = {
                            currentPathPoints = emptyList()
                        }
                    )
                }
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                // Subtle document baseline guide line
                val baselineY = size.height * 0.72f
                drawLine(
                    color = Color(0xFFCBD5E1),
                    start = Offset(24f, baselineY),
                    end = Offset(size.width - 24f, baselineY),
                    strokeWidth = 1.5f,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 12f))
                )

                // Render saved paths
                paths.forEach { drawnPath ->
                    if (drawnPath.points.size > 1) {
                        val path = androidx.compose.ui.graphics.Path()
                        path.moveTo(drawnPath.points.first().offset.x, drawnPath.points.first().offset.y)
                        for (i in 1 until drawnPath.points.size) {
                            path.lineTo(drawnPath.points[i].offset.x, drawnPath.points[i].offset.y)
                        }
                        drawPath(
                            path = path,
                            color = drawnPath.color,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = drawnPath.strokeWidth,
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                join = androidx.compose.ui.graphics.StrokeJoin.Round
                            )
                        )
                    }
                }

                // Render currently active path
                if (currentPathPoints.size > 1) {
                    val path = androidx.compose.ui.graphics.Path()
                    path.moveTo(currentPathPoints.first().offset.x, currentPathPoints.first().offset.y)
                    for (i in 1 until currentPathPoints.size) {
                        path.lineTo(currentPathPoints[i].offset.x, currentPathPoints[i].offset.y)
                    }
                    drawPath(
                        path = path,
                        color = selectedInkColor,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 6f,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            join = androidx.compose.ui.graphics.StrokeJoin.Round
                        )
                    )
                }
            }

            if (paths.isEmpty() && currentPathPoints.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Create,
                        contentDescription = null,
                        tint = Color(0xFFCBD5E1),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Tulis tanda tangan di area putih ini",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextTertiary
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("cancel_drawing_button")
            ) {
                Text("Batal", color = TextSecondary)
            }

            Button(
                onClick = {
                    if (canvasSize.width > 0 && canvasSize.height > 0 && paths.isNotEmpty()) {
                        val bitmap = exportPathsToBitmap(paths, canvasSize.width, canvasSize.height)
                        onSignatureConfirmed(bitmap)
                    }
                },
                enabled = paths.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryBlue,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp)
                    .testTag("confirm_signature_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Gunakan Tanda Tangan", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun exportPathsToBitmap(paths: List<DrawnPath>, width: Int, height: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    // Clean pure white background for ML models and image processing pipelines
    canvas.drawColor(android.graphics.Color.WHITE)

    val paint = Paint().apply {
        color = android.graphics.Color.BLACK
        strokeWidth = 6f
        style = Paint.Style.STROKE
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    paths.forEach { drawnPath ->
        if (drawnPath.points.size > 1) {
            val androidPath = Path()
            androidPath.moveTo(drawnPath.points.first().offset.x, drawnPath.points.first().offset.y)
            for (i in 1 until drawnPath.points.size) {
                androidPath.lineTo(drawnPath.points[i].offset.x, drawnPath.points[i].offset.y)
            }
            canvas.drawPath(androidPath, paint)
        }
    }

    return bitmap
}
