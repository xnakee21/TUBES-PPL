package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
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
    val (verdictColor, verdictBgColor, verdictBorder, verdictText, verdictDesc) = when (verdict) {
        VerificationVerdict.ASLI -> Quintuple(
            GenuineGreenText,
            GenuineGreenBg,
            GenuineGreenBorder,
            "Tanda Tangan Cocok (Asli)",
            "Karakteristik alur goresan, kontinuitas garis, dan rasio proporsi sangat konsisten dengan tanda tangan referensi asli."
        )
        VerificationVerdict.PALSU -> Quintuple(
            ForgeryRedText,
            ForgeryRedBg,
            ForgeryRedBorder,
            "Terindikasi Berbeda (Palsu)",
            "Ditemukan deviasi signifikan pada pola kurvatur, kemiringan baseline, dan variasi ketebalan garis dibandingkan pola tanda tangan asli."
        )
        VerificationVerdict.MENCURIGAKAN -> Quintuple(
            WarningAmberText,
            WarningAmberBg,
            WarningAmberBorder,
            "Perlu Diperiksa Ulang",
            "Tingkat kemiripan berada di ambang batas keraguan. Disarankan mengambil foto ulang dengan pencahayaan lebih terang."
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
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Hasil Verifikasi Tanda Tangan (Signature App):\n" +
                                        "Status: $verdictText\n" +
                                        "Skor Kemiripan: ${completedResult.confidenceScore.toInt()}%\n" +
                                        "Keterangan: $verdictDesc"
                            )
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

        // Main Result Overview Card (Gauge & Verdict)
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
                    // Circular Confidence Gauge
                    CircularConfidenceGauge(
                        score = completedResult.confidenceScore,
                        verdict = verdict
                    )

                    Spacer(Modifier.height(18.dp))

                    // Verdict Badge
                    VerdictBadge(verdict = verdict)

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

        // Biometrics Breakdown Card
        item {
            BiometricsCard(biometrics = completedResult.biometrics)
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
                        documentTitle = "Verifikasi Tanda Tangan",
                        signerName = "Masyarakat Umum",
                        verdict = verdict,
                        confidence = completedResult.confidence,
                        mode = if (referenceBitmap != null) com.example.data.model.VerificationMode.COMPARISON else com.example.data.model.VerificationMode.STANDALONE,
                        sampleImageUri = "",
                        apiSource = completedResult.sourceLabel,
                        strokeContinuity = completedResult.biometrics.strokeContinuity,
                        aspectProportionMatch = completedResult.biometrics.aspectProportionMatch,
                        pixelDensityConsistency = completedResult.biometrics.pixelDensityConsistency,
                        baselineSlope = completedResult.biometrics.baselineSlope,
                        structuralSimilarity = completedResult.biometrics.structuralSimilarity,
                        smoothnessScore = completedResult.biometrics.smoothnessScore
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

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
