package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.VerificationVerdict
import com.example.ui.components.BiometricsCard
import com.example.ui.components.CircularConfidenceGauge
import com.example.ui.components.DiffVisualizer
import com.example.ui.components.VerdictBadge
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
import com.example.ui.theme.SurfaceLightBg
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
import com.example.ui.viewmodel.SignatureViewModel
import com.example.ui.viewmodel.VerificationState
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

@Composable
fun ResultScreen(
    viewModel: SignatureViewModel,
    onBackToHome: () -> Unit,
    onVerifyAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val verificationState by viewModel.verificationState.collectAsState()
    val sampleBitmap by viewModel.sampleBitmap.collectAsState()
    val referenceBitmap by viewModel.referenceBitmap.collectAsState()

    val completedResult = (verificationState as? VerificationState.Completed)?.result

    if (completedResult == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(SurfaceLightBg),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Tidak ada data hasil verifikasi aktif", color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onBackToHome,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Kembali ke Beranda", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    val verdict = completedResult.verdict
    val hasMetrics = completedResult.hasConfidenceMetrics
    val isReadableComparison = !hasMetrics || completedResult.biometrics.isReadable
    val (verdictColor, verdictBgColor, verdictBorder, verdictText, verdictDesc) = when (verdict) {
        VerificationVerdict.ASLI -> Quintuple(
            GenuineGreenText,
            GenuineGreenBg,
            GenuineGreenBorder,
            if (hasMetrics) "Tidak terindikasi pemalsuan" else "ASLI",
            if (hasMetrics) {
                "Struktur bentuk, pola dan arah goresan, proporsi, kerapatan garis, kesinambungan, serta kemiringan tanda tangan konsisten dengan pembanding asli."
            } else {
                "Model SVM (80 fitur statistik citra & GLCM) mengklasifikasikan tanda tangan ini sebagai ASLI."
            }
        )
        VerificationVerdict.PALSU -> Quintuple(
            ForgeryRedText,
            ForgeryRedBg,
            ForgeryRedBorder,
            if (hasMetrics) "Terindikasi pemalsuan" else "PALSU",
            if (hasMetrics) {
                "Ditemukan perbedaan signifikan pada struktur bentuk, arah goresan, proporsi, atau kemiringan dibandingkan tanda tangan pembanding asli."
            } else {
                "Model SVM (80 fitur statistik citra & GLCM) mengklasifikasikan tanda tangan ini sebagai PALSU."
            }
        )
        VerificationVerdict.MENCURIGAKAN -> Quintuple(
            WarningAmberText,
            WarningAmberBg,
            WarningAmberBorder,
            if (hasMetrics) "Perlu pemeriksaan lebih lanjut" else "PERLU DIPERIKSA ULANG",
            if (hasMetrics && !isReadableComparison && completedResult.biometrics.qualityNote.isNotBlank()) {
                completedResult.biometrics.qualityNote
            } else {
                "Skor kemiripan berada pada rentang keraguan. Disarankan mengambil foto ulang dengan pencahayaan merata, latar bersih, dan fokus yang jelas."
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLightBg)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Navigation Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBackToHome,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SurfaceLightCard)
                            .border(1.dp, SurfaceLightBorder, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Kembali",
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Hasil Pemeriksaan",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Laporan analisis biometrik tanda tangan",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val details = if (hasMetrics) {
                            "Hasil Verifikasi Tanda Tangan (Signature App):\n" +
                                "Hasil: $verdictText\n" +
                                "Skor Kemiripan: ${completedResult.confidenceScore.toInt()}%\n" +
                                "Keterangan: $verdictDesc"
                        } else {
                            val asliLine = completedResult.asliProbability?.let {
                                "Probabilitas Asli: ${formatProbabilityPercent(it)}\n"
                            }.orEmpty()
                            val palsuLine = completedResult.palsuProbability?.let {
                                "Probabilitas Palsu: ${formatProbabilityPercent(it)}\n"
                            }.orEmpty()
                            "Hasil Klasifikasi Tanda Tangan (Signature App):\n" +
                                "Hasil: $verdictText\n" +
                                asliLine +
                                palsuLine +
                                "File: ${completedResult.filename.ifBlank { "-" }}\n" +
                                "Status API: ${completedResult.apiStatus.ifBlank { "success" }}\n" +
                                "Total Fitur: ${if (completedResult.totalFeatures > 0) completedResult.totalFeatures else 80}\n" +
                                "Waktu Proses: ${completedResult.latencyMs} ms"
                        }
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, details)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Bagikan Hasil Verifikasi"))
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SurfaceLightCard)
                        .border(1.dp, SurfaceLightBorder, CircleShape)
                        .testTag("share_result_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Bagikan",
                        tint = PrimaryBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Main Result Overview Card (API Verdict or Local Gauge)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = CardDefaults.outlinedCardBorder().copy(
                    brush = androidx.compose.ui.graphics.SolidColor(SurfaceLightBorder)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (hasMetrics) {
                        CircularConfidenceGauge(
                            score = completedResult.confidenceScore,
                            verdict = verdict
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(verdictBgColor)
                                .border(2.dp, verdictBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (verdict) {
                                    VerificationVerdict.ASLI -> Icons.Default.CheckCircle
                                    VerificationVerdict.PALSU -> Icons.Default.Dangerous
                                    VerificationVerdict.MENCURIGAKAN -> Icons.Default.Help
                                },
                                contentDescription = verdictText,
                                tint = verdictColor,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = verdictText,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = verdictColor,
                            letterSpacing = 1.sp
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    // Verdict Badge
                    VerdictBadge(
                        verdict = verdict,
                        isComparisonMode = hasMetrics
                    )

                    Spacer(Modifier.height(14.dp))

                    // Human Friendly Description
                    Text(
                        text = verdictDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        }

        // Probability Section Card (placed directly below main classification result)
        if (!hasMetrics || completedResult.asliProbability != null || completedResult.palsuProbability != null) {
            item {
                ProbabilitySectionCard(
                    asliProbability = completedResult.asliProbability,
                    palsuProbability = completedResult.palsuProbability
                )
            }
        }

        // Side-by-Side Visual Comparison Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                border = CardDefaults.outlinedCardBorder().copy(
                    brush = androidx.compose.ui.graphics.SolidColor(SurfaceLightBorder)
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (referenceBitmap != null) "Perbandingan Gambar" else "Gambar Tanda Tangan yang Dianalisis",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Sample Box
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Sampel Diperiksa",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFFAFAFA))
                                    .border(1.dp, SurfaceLightBorder, RoundedCornerShape(12.dp))
                                    .padding(6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                sampleBitmap?.let {
                                    Image(
                                        bitmap = it.asImageBitmap(),
                                        contentDescription = "Sampel",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } ?: Text("Tidak ada", color = TextTertiary, fontSize = 11.sp)
                            }
                        }

                        // Reference Box (only shown when comparing two images)
                        if (referenceBitmap != null) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Pembanding Asli",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFFAFAFA))
                                        .border(1.dp, SurfaceLightBorder, RoundedCornerShape(12.dp))
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = referenceBitmap!!.asImageBitmap(),
                                        contentDescription = "Pembanding",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Biometrics Breakdown Card (or honest API notice when unavailable)
        item {
            if (hasMetrics) {
                BiometricsCard(biometrics = completedResult.biometrics)
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(SurfaceLightBorder)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = PrimaryBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Metrik Biometrik Detail",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Tidak tersedia dari model API",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Diff Visualizer (If available)
        completedResult.diffHeatmapBitmap?.let { diffBmp ->
            item {
                DiffVisualizer(diffBitmap = diffBmp)
            }
        }

        // PDF Certificate Export Card
        item {
            Button(
                onClick = {
                    val record = com.example.data.model.VerificationRecord(
                        documentTitle = completedResult.filename.ifBlank { "Verifikasi Tanda Tangan" },
                        signerName = if (hasMetrics) "Masyarakat Umum" else "Model SVM (80 Fitur)",
                        verdict = verdict,
                        confidence = if (hasMetrics) completedResult.confidence else 0f,
                        mode = if (referenceBitmap != null) com.example.data.model.VerificationMode.COMPARISON else com.example.data.model.VerificationMode.STANDALONE,
                        sampleImageUri = "",
                        apiSource = completedResult.sourceLabel,
                        latencyMs = completedResult.latencyMs,
                        filename = completedResult.filename,
                        totalFeatures = completedResult.totalFeatures,
                        apiStatus = completedResult.apiStatus,
                        asliProbability = completedResult.asliProbability,
                        palsuProbability = completedResult.palsuProbability,
                        hasConfidenceMetrics = hasMetrics,
                        strokeContinuity = if (hasMetrics) completedResult.biometrics.strokeContinuity else 0f,
                        aspectProportionMatch = if (hasMetrics) completedResult.biometrics.aspectProportionMatch else 0f,
                        pixelDensityConsistency = if (hasMetrics) completedResult.biometrics.pixelDensityConsistency else 0f,
                        baselineSlope = if (hasMetrics) completedResult.biometrics.baselineSlope else 0f,
                        structuralSimilarity = if (hasMetrics) completedResult.biometrics.structuralSimilarity else 0f,
                        smoothnessScore = if (hasMetrics) completedResult.biometrics.smoothnessScore else 0f,
                        strokeDirectionSimilarity = if (hasMetrics) completedResult.biometrics.strokeDirectionSimilarity else 0f,
                        slopeSimilarity = if (hasMetrics) completedResult.biometrics.slopeSimilarity else 0f,
                        slopeDifferenceDeg = if (hasMetrics) completedResult.biometrics.slopeDifferenceDeg else 0f
                    )
                    val pdfFile = com.example.util.PdfReportGenerator.generateVerificationCertificatePdf(
                        context = context,
                        record = record,
                        sampleBitmap = sampleBitmap,
                        referenceBitmap = referenceBitmap
                    )
                    com.example.util.PdfReportGenerator.sharePdfReport(context, pdfFile)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlueBg),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, com.example.ui.theme.PrimaryBlueBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("download_pdf_report_button")
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.Share,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Ekspor Sertifikat / Laporan PDF Resmi",
                    color = com.example.ui.theme.PrimaryBlueDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        // Action Buttons Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBackToHome,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("result_home_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = TextSecondary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Beranda", color = TextPrimary, fontWeight = FontWeight.Medium)
                }

                Button(
                    onClick = onVerifyAnother,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("verify_another_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Periksa Lagi", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ProbabilitySectionCard(
    asliProbability: Double?,
    palsuProbability: Double?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("probability_section_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = androidx.compose.ui.graphics.SolidColor(SurfaceLightBorder)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "TINGKAT PROBABILITAS",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                color = TextPrimary
            )

            if (asliProbability == null && palsuProbability == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceLightCardAlt)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Probabilitas tidak tersedia dari model API.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                ProbabilityBarItem(
                    label = "ASLI",
                    subtitle = "Tanda Tangan Asli",
                    probability = asliProbability,
                    accentColor = GenuineGreen,
                    textColor = GenuineGreenText,
                    trackColor = GenuineGreenBg,
                    containerBorder = GenuineGreenBorder,
                    valueTag = "asli_probability_value",
                    barTag = "asli_probability_bar"
                )

                ProbabilityBarItem(
                    label = "PALSU",
                    subtitle = "Tanda Tangan Palsu",
                    probability = palsuProbability,
                    accentColor = ForgeryRed,
                    textColor = ForgeryRedText,
                    trackColor = ForgeryRedBg,
                    containerBorder = ForgeryRedBorder,
                    valueTag = "palsu_probability_value",
                    barTag = "palsu_probability_bar"
                )
            }
        }
    }
}

@Composable
private fun ProbabilityBarItem(
    label: String,
    subtitle: String,
    probability: Double?,
    accentColor: Color,
    textColor: Color,
    trackColor: Color,
    containerBorder: Color,
    valueTag: String,
    barTag: String
) {
    val targetFraction = if (probability != null) {
        (probability / 100.0).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 550),
        label = "prob_anim_$label"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceLightCardAlt)
            .border(1.dp, containerBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = textColor,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Spacer(Modifier.width(12.dp))

            Text(
                text = probability?.let { formatProbabilityPercent(it) } ?: "Probabilitas tidak tersedia",
                fontSize = if (probability != null) 20.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (probability != null) textColor else TextSecondary,
                modifier = Modifier.testTag(valueTag)
            )
        }

        if (probability != null) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .testTag(barTag),
                color = accentColor,
                trackColor = trackColor
            )
        }
    }
}

private fun formatProbabilityPercent(value: Double): String {
    val symbols = DecimalFormatSymbols(Locale("id", "ID")).apply {
        decimalSeparator = ','
    }
    val formatter = DecimalFormat("0.00", symbols)
    return "${formatter.format(value)}%"
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
