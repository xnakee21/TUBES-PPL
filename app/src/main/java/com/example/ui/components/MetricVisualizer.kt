package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SignatureBiometrics
import com.example.data.model.VerificationVerdict
import com.example.ui.theme.ForgeryRed
import com.example.ui.theme.ForgeryRedBg
import com.example.ui.theme.ForgeryRedBorder
import com.example.ui.theme.ForgeryRedText
import com.example.ui.theme.GenuineGreen
import com.example.ui.theme.GenuineGreenBg
import com.example.ui.theme.GenuineGreenBorder
import com.example.ui.theme.GenuineGreenText
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueBg
import com.example.ui.theme.PrimaryBlueBorder
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SurfaceLightBorder
import com.example.ui.theme.SurfaceLightCard
import com.example.ui.theme.SurfaceLightCardAlt
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberText
import kotlin.math.roundToInt

fun Modifier.scannerCorners(
    color: Color = PrimaryBlue,
    length: Dp = 16.dp,
    stroke: Dp = 2.dp
): Modifier = this.drawBehind {
    val strokePx = stroke.toPx()
    val lengthPx = length.toPx()
    val w = size.width
    val h = size.height

    // Top Left
    drawLine(color, Offset(0f, 0f), Offset(lengthPx, 0f), strokePx)
    drawLine(color, Offset(0f, 0f), Offset(0f, lengthPx), strokePx)

    // Top Right
    drawLine(color, Offset(w, 0f), Offset(w - lengthPx, 0f), strokePx)
    drawLine(color, Offset(w, 0f), Offset(w, lengthPx), strokePx)

    // Bottom Left
    drawLine(color, Offset(0f, h), Offset(lengthPx, h), strokePx)
    drawLine(color, Offset(0f, h), Offset(0f, h - lengthPx), strokePx)

    // Bottom Right
    drawLine(color, Offset(w, h), Offset(w - lengthPx, h), strokePx)
    drawLine(color, Offset(w, h), Offset(w, h - lengthPx), strokePx)
}

@Composable
fun CircularConfidenceGauge(
    score: Float,
    verdict: VerificationVerdict,
    modifier: Modifier = Modifier
) {
    val animatedScore by animateFloatAsState(
        targetValue = score.coerceIn(0f, 100f),
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "score_counter"
    )

    val (glowBg, trackBrush, textColor) = when (verdict) {
        VerificationVerdict.ASLI -> Triple(
            GenuineGreenBg,
            Brush.sweepGradient(listOf(GenuineGreen, PrimaryBlue, GenuineGreen)),
            GenuineGreenText
        )
        VerificationVerdict.PALSU -> Triple(
            ForgeryRedBg,
            Brush.sweepGradient(listOf(ForgeryRed, Color(0xFFF97316), ForgeryRed)),
            ForgeryRedText
        )
        VerificationVerdict.MENCURIGAKAN -> Triple(
            WarningAmberBg,
            Brush.sweepGradient(listOf(WarningAmber, Color(0xFFFBBF24), WarningAmber)),
            WarningAmberText
        )
    }

    Box(
        modifier = modifier.size(190.dp),
        contentAlignment = Alignment.Center
    ) {
        // Soft outer ambient circular background
        Box(
            modifier = Modifier
                .size(180.dp)
                .clip(CircleShape)
                .background(glowBg)
        )

        // Radial gauge Canvas
        androidx.compose.foundation.Canvas(modifier = Modifier.size(150.dp)) {
            val strokeWidth = 12.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val arcTopLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            val arcSize = Size(diameter, diameter)

            // Background Track (Crisp light gray track)
            drawArc(
                color = Color(0xFFE2E8F0),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Foreground Progress Arc
            val sweepProgress = (animatedScore / 100f) * 270f
            drawArc(
                brush = trackBrush,
                startAngle = 135f,
                sweepAngle = sweepProgress,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        // Center Content
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "${animatedScore.roundToInt()}",
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = "%",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            Text(
                text = "SKOR KEMIRIPAN",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = TextTertiary
            )
        }
    }
}

@Composable
fun VerdictBadge(
    verdict: VerificationVerdict,
    isComparisonMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val (bgColor, borderColor, textColor, icon, label) = when (verdict) {
        VerificationVerdict.ASLI -> Quintuple(
            GenuineGreenBg,
            GenuineGreenBorder,
            GenuineGreenText,
            Icons.Default.CheckCircle,
            if (isComparisonMode) "Tidak terindikasi pemalsuan" else "TANDA TANGAN COCOK (ASLI)"
        )
        VerificationVerdict.PALSU -> Quintuple(
            ForgeryRedBg,
            ForgeryRedBorder,
            ForgeryRedText,
            Icons.Default.Dangerous,
            if (isComparisonMode) "Terindikasi pemalsuan" else "TERINDIKASI BERBEDA (PALSU)"
        )
        VerificationVerdict.MENCURIGAKAN -> Quintuple(
            WarningAmberBg,
            WarningAmberBorder,
            WarningAmberText,
            Icons.Default.Help,
            if (isComparisonMode) "Perlu pemeriksaan lebih lanjut" else "PERLU PERIKSA KEMBALI"
        )
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(32.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(32.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = textColor,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 0.3.sp
        )
    }
}

@Composable
fun MetricBar(
    label: String,
    value: Float,
    displayValue: String = "${value.toInt()}%",
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (value / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "metric_anim"
    )

    val (barColor, statusChipBg, statusChipText, statusLabel) = when {
        value >= 75f -> Quadruple(
            GenuineGreen,
            GenuineGreenBg,
            GenuineGreenText,
            "Sangat Baik"
        )
        value >= 50f -> Quadruple(
            WarningAmber,
            WarningAmberBg,
            WarningAmberText,
            "Cukup"
        )
        else -> Quadruple(
            ForgeryRed,
            ForgeryRedBg,
            ForgeryRedText,
            "Perbedaan Tinggi"
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 17.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusChipBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = statusLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusChipText,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = displayValue,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = 38.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFFE2E8F0))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun BiometricsCard(
    biometrics: SignatureBiometrics,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SurfaceLightBorder, SurfaceLightBorder)))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = PrimaryBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Rincian Analisis Perbandingan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Perbandingan karakteristik sampel vs pembanding asli",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            if (!biometrics.isReadable && biometrics.qualityNote.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(WarningAmberBg)
                        .border(1.dp, WarningAmberBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Help,
                        contentDescription = null,
                        tint = WarningAmberText,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = biometrics.qualityNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningAmberText,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            MetricBar(
                label = "Kemiripan Struktur Bentuk",
                value = biometrics.structuralSimilarity
            )

            MetricBar(
                label = "Kesamaan Pola & Arah Goresan",
                value = biometrics.strokeDirectionSimilarity
            )

            MetricBar(
                label = "Proporsi & Rasio Aspek",
                value = biometrics.aspectProportionMatch
            )

            MetricBar(
                label = "Kerapatan Garis",
                value = biometrics.pixelDensityConsistency
            )

            MetricBar(
                label = "Kesinambungan Goresan",
                value = biometrics.strokeContinuity
            )

            MetricBar(
                label = "Kemiringan Tanda Tangan",
                value = biometrics.slopeSimilarity
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceLightCardAlt)
                    .border(1.dp, SurfaceLightBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kemiringan Sampel & Selisih Sudut",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "${biometrics.baselineSlope}° (Selisih ${biometrics.slopeDifferenceDeg}°)",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
fun DiffVisualizer(
    diffBitmap: Bitmap,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SurfaceLightBorder, SurfaceLightBorder)))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Visualisasi Perbedaan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Tumpukan tanda tangan sampel vs referensi",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(PrimaryBlueBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Perbandingan",
                        fontSize = 11.sp,
                        color = PrimaryBlue,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFFAFAFA))
                    .border(1.dp, SurfaceLightBorder, RoundedCornerShape(16.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = diffBitmap.asImageBitmap(),
                    contentDescription = "Peta perbedaan tanda tangan",
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.height(14.dp))

            // Legend Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendItem(color = GenuineGreen, label = "Cocok / Identik")
                LegendItem(color = ForgeryRed, label = "Goresan Berbeda")
                LegendItem(color = PrimaryBlue, label = "Garis Referensi")
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
