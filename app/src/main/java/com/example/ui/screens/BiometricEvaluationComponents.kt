package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.evaluation.BiometricEvaluationCalculator
import com.example.data.evaluation.ConfusionMatrixStats
import com.example.data.evaluation.EvaluationMetricsSummary
import com.example.data.evaluation.EvaluationPairResult
import com.example.data.evaluation.OwnerEvaluationSummary
import com.example.data.evaluation.TestImageSummary
import com.example.data.model.VerificationVerdict
import com.example.ui.theme.ForgeryRedBg
import com.example.ui.theme.ForgeryRedBorder
import com.example.ui.theme.ForgeryRedText
import com.example.ui.theme.GenuineGreenBg
import com.example.ui.theme.GenuineGreenBorder
import com.example.ui.theme.GenuineGreenText
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueBg
import com.example.ui.theme.PrimaryBlueBorder
import com.example.ui.theme.PrimaryBlueDark
import com.example.ui.theme.SurfaceLightBorder
import com.example.ui.theme.SurfaceLightCard
import com.example.ui.theme.SurfaceLightCardAlt
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WarningAmberBg
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberText
import java.util.Locale

@Composable
internal fun EvaluationMetricsSummaryCard(metrics: EvaluationMetricsSummary) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(SurfaceLightBorder))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = metrics.subsetName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "${metrics.uniqueTestImagesCount} gambar test unik • ${metrics.totalPairsEvaluated} pasangan",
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
                        text = "${metrics.successfulPairsCount} sukses / ${metrics.failedPairsCount} gagal",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlueDark
                    )
                }
            }

            // 4 Core Metrics Grid (2x2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Accuracy",
                    value = String.format(Locale.US, "%.2f%%", metrics.accuracyPercent),
                    subtitle = "${metrics.correctCount}/${metrics.successfulPairsCount} benar"
                )
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Precision (ASLI)",
                    value = String.format(Locale.US, "%.2f%%", metrics.precisionPercent),
                    subtitle = "TP / (TP + FP)"
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Recall (ASLI)",
                    value = String.format(Locale.US, "%.2f%%", metrics.recallPercent),
                    subtitle = "Termasuk susp. sbg miss"
                )
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "F1-Score (ASLI)",
                    value = String.format(Locale.US, "%.2f%%", metrics.f1ScorePercent),
                    subtitle = "Harmonic mean"
                )
            }

            // Decision Distribution (ASLI / PALSU / MENCURIGAKAN)
            Text(
                text = "Distribusi Keputusan",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VerdictCountPill(
                    modifier = Modifier.weight(1f),
                    label = "ASLI",
                    count = metrics.confusionMatrix.predictedAsliCount,
                    bg = GenuineGreenBg,
                    border = GenuineGreenBorder,
                    textColor = GenuineGreenText
                )
                VerdictCountPill(
                    modifier = Modifier.weight(1f),
                    label = "PALSU",
                    count = metrics.confusionMatrix.predictedPalsuCount,
                    bg = ForgeryRedBg,
                    border = ForgeryRedBorder,
                    textColor = ForgeryRedText
                )
                VerdictCountPill(
                    modifier = Modifier.weight(1f),
                    label = "MENCURIGAKAN",
                    count = metrics.confusionMatrix.predictedSuspiciousCount,
                    bg = WarningAmberBg,
                    border = WarningAmberBorder,
                    textColor = WarningAmberText
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceLightCardAlt)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Prediksi MENCURIGAKAN (${metrics.confusionMatrix.predictedSuspiciousCount}) dilaporkan terpisah dan tidak pernah dihitung sebagai prediksi benar.",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    lineHeight = 15.sp
                )
            }

            // Confusion Matrix (2x3)
            ConfusionMatrixCard(cm = metrics.confusionMatrix)
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier,
    title: String,
    value: String,
    subtitle: String
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceLightCardAlt)
            .border(1.dp, SurfaceLightBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(title, fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 20.sp, color = PrimaryBlueDark, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, fontSize = 10.sp, color = TextTertiary)
    }
}

@Composable
private fun VerdictCountPill(
    modifier: Modifier,
    label: String,
    count: Int,
    bg: Color,
    border: Color,
    textColor: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$count", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun ConfusionMatrixCard(cm: ConfusionMatrixStats) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceLightCardAlt)
            .border(1.dp, SurfaceLightBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Confusion Matrix (Kelas Positif = ASLI)",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.weight(1.2f))
            MatrixHeaderCell(Modifier.weight(1f), "Pred: ASLI")
            MatrixHeaderCell(Modifier.weight(1f), "Pred: PALSU")
            MatrixHeaderCell(Modifier.weight(1f), "MENCURIGAKAN")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Aktual: ASLI", modifier = Modifier.weight(1.2f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GenuineGreenText)
            MatrixValueCell(Modifier.weight(1f), "${cm.truePositive}", "TP", GenuineGreenBg, GenuineGreenText)
            MatrixValueCell(Modifier.weight(1f), "${cm.falseNegative}", "FN", ForgeryRedBg, ForgeryRedText)
            MatrixValueCell(Modifier.weight(1f), "${cm.suspiciousOnAsli}", "Susp", WarningAmberBg, WarningAmberText)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Aktual: PALSU", modifier = Modifier.weight(1.2f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ForgeryRedText)
            MatrixValueCell(Modifier.weight(1f), "${cm.falsePositive}", "FP", ForgeryRedBg, ForgeryRedText)
            MatrixValueCell(Modifier.weight(1f), "${cm.trueNegative}", "TN", GenuineGreenBg, GenuineGreenText)
            MatrixValueCell(Modifier.weight(1f), "${cm.suspiciousOnPalsu}", "Susp", WarningAmberBg, WarningAmberText)
        }
    }
}

@Composable
private fun MatrixHeaderCell(modifier: Modifier, text: String) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun MatrixValueCell(
    modifier: Modifier,
    count: String,
    tag: String,
    bg: Color,
    fg: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(count, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = fg)
        Text(tag, fontSize = 9.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}

@Composable
internal fun OwnerBreakdownCard(owners: List<OwnerEvaluationSummary>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(SurfaceLightBorder))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Evaluasi Per ID Pemilik (${owners.size} pemilik)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            owners.forEachIndexed { idx, owner ->
                if (idx > 0) HorizontalDivider(color = SurfaceLightBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pemilik ID #${owner.ownerId}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "${owner.uniqueTestImagesCount} uji unik • ${owner.totalPairs} pasangan • A:${owner.predictedAsliCount} P:${owner.predictedPalsuCount} M:${owner.predictedSuspiciousCount}",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%.1f%%", owner.accuracyPercent),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (owner.accuracyPercent >= 70.0) GenuineGreenText else WarningAmberText
                    )
                }
            }
        }
    }
}

@Composable
internal fun UniqueTestImageSummaryCard(summaries: List<TestImageSummary>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(SurfaceLightBorder))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Ringkasan Per Gambar Test Unik (${summaries.size} gambar)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = "Analisis agregat per gambar test unik agar evaluasi pasangan tidak menimbulkan bias.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            summaries.forEachIndexed { idx, item ->
                if (idx > 0) HorizontalDivider(color = SurfaceLightBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.filenameTest,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ID #${item.ownerId} • Aktual: ${BiometricEvaluationCalculator.verdictLabelForCsv(item.actualLabel)} • Mayoritas: ${BiometricEvaluationCalculator.verdictLabelForCsv(item.majorityPredictedLabel)} (${item.correctPairCount}/${item.referencePairCount} cocok)",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${item.avgSimilarityScore.toInt()}%",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (item.isMajorityCorrect) GenuineGreenText else ForgeryRedText
                        )
                        Text(
                            text = if (item.isMajorityCorrect) "Mayoritas Benar" else "Melenceng",
                            fontSize = 10.sp,
                            color = if (item.isMajorityCorrect) GenuineGreenText else ForgeryRedText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private enum class DetailFilter(val label: String) {
    ALL("Semua"),
    CORRECT("Benar"),
    INCORRECT("Salah"),
    SUSPICIOUS("Mencurigakan"),
    SAME_SAMPLE("Sampel Sama"),
    FAILED("Gagal")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EvaluationDetailsBottomSheet(
    pairResults: List<EvaluationPairResult>,
    onDismiss: () -> Unit
) {
    var activeFilter by remember { mutableStateOf(DetailFilter.ALL) }
    val filtered = remember(pairResults, activeFilter) {
        when (activeFilter) {
            DetailFilter.ALL -> pairResults
            DetailFilter.CORRECT -> pairResults.filter { !it.isProcessingFailed && it.isCorrect }
            DetailFilter.INCORRECT -> pairResults.filter { !it.isProcessingFailed && !it.isCorrect }
            DetailFilter.SUSPICIOUS -> pairResults.filter { !it.isProcessingFailed && it.predictedLabel == VerificationVerdict.MENCURIGAKAN }
            DetailFilter.SAME_SAMPLE -> pairResults.filter { it.isSameSampleNumber }
            DetailFilter.FAILED -> pairResults.filter { it.isProcessingFailed }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceLightCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Detail Hasil Pasangan (${filtered.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Hasil perbandingan mentah SignatureBiometricEngine",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup")
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DetailFilter.entries) { filter ->
                    val selected = activeFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlueBg,
                            selectedLabelColor = PrimaryBlueDark
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = if (selected) PrimaryBlue else SurfaceLightBorder
                        )
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered) { item ->
                    val bg = when {
                        item.isProcessingFailed -> WarningAmberBg
                        item.isCorrect -> GenuineGreenBg
                        else -> ForgeryRedBg
                    }
                    val accent = when {
                        item.isProcessingFailed -> WarningAmberText
                        item.isCorrect -> GenuineGreenText
                        else -> ForgeryRedText
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceLightCardAlt)
                            .border(1.dp, SurfaceLightBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.filenameTest} vs ${item.filenameReference}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(bg)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (item.isProcessingFailed) "Gagal" else "${item.similarityScore.toInt()}%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent
                                )
                            }
                        }

                        Text(
                            text = "ID #${item.ownerId} • Sampel ${if (item.isSameSampleNumber) "Sama" else "Beda"} • Aktual: ${BiometricEvaluationCalculator.verdictLabelForCsv(item.actualLabel)} • Prediksi: ${if (item.isProcessingFailed) "GAGAL" else BiometricEvaluationCalculator.verdictLabelForCsv(item.predictedLabel)}",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )

                        Text(
                            text = "Struktur: ${item.structuralSimilarity.toInt()}% | Arah: ${item.strokeDirectionSimilarity.toInt()}% | Proporsi: ${item.aspectProportionMatch.toInt()}% | Densitas: ${item.pixelDensityConsistency.toInt()}% | Kontinuitas: ${item.strokeContinuity.toInt()}% | Kemiringan: ${item.slopeSimilarity.toInt()}%",
                            fontSize = 10.sp,
                            color = TextTertiary
                        )

                        if (item.qualityNote.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmberText, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(item.qualityNote, fontSize = 10.sp, color = WarningAmberText)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
