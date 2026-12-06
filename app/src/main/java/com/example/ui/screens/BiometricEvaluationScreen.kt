package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.SurfaceLightBg
import com.example.ui.theme.SurfaceLightBorder
import com.example.ui.theme.SurfaceLightCard
import com.example.ui.theme.SurfaceLightCardAlt
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WarningAmberBg
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberText
import com.example.ui.viewmodel.EvaluationUiState
import com.example.ui.viewmodel.EvaluationViewModel

private enum class EvaluationReportTab(val label: String) {
    ALL_PAIRS("Semua Pasangan"),
    SAME_SAMPLE("Sampel Sama"),
    DIFF_SAMPLE("Sampel Beda"),
    PER_OWNER("Per ID Pemilik"),
    PER_TEST_IMAGE("Per Gambar Test")
}

@Composable
fun BiometricEvaluationScreen(
    viewModel: EvaluationViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val selectedTreeUri by viewModel.selectedTreeUri.collectAsState()
    val exportStatus by viewModel.exportStatusMessage.collectAsState()

    var activeTab by remember { mutableStateOf(EvaluationReportTab.ALL_PAIRS) }
    var showDetailSheet by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setSelectedDatasetUri(uri)
        }
    }

    val completedState = uiState as? EvaluationUiState.Completed
    val isRunning = uiState is EvaluationUiState.Running || uiState is EvaluationUiState.ScanningDataset

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLightBg)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SurfaceLightCard)
                        .border(1.dp, SurfaceLightBorder, CircleShape)
                        .testTag("eval_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Evaluasi Algoritma Biometrik",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Uji otomatis SignatureBiometricEngine (≥70 ASLI, ≤50 PALSU, 51-69 MENCURIGAKAN)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Control Card (Dataset picker + Start + Export + View Details)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
                border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(SurfaceLightBorder))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kontrol Pengujian Dataset",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = if (selectedTreeUri != null) {
                                    "Folder terpilih: ${selectedTreeUri?.lastPathSegment ?: "dataset_split"}"
                                } else {
                                    "Otomatis mencari dataset_split di folder aplikasi / pilih manual"
                                },
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { folderPickerLauncher.launch(null) },
                        enabled = !isRunning,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_dataset_folder_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pilih Folder dataset_split", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            if (isRunning) viewModel.cancelEvaluation() else viewModel.startEvaluation()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) ForgeryRedText else PrimaryBlue
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_evaluation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isRunning) "Batalkan Evaluasi" else "Mulai Evaluasi",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.exportAndShareCsv(context) },
                            enabled = completedState != null && !isRunning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_evaluation_csv_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ekspor CSV", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = { showDetailSheet = true },
                            enabled = completedState != null && !isRunning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("view_evaluation_details_button")
                        ) {
                            Icon(Icons.Default.ListAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lihat Detail Hasil", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    exportStatus?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 11.sp,
                            color = PrimaryBlueDark,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Progress / State Feedback
        when (val state = uiState) {
            is EvaluationUiState.ScanningDataset -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Memindai struktur dataset_split...", fontWeight = FontWeight.Bold, color = TextPrimary)
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PrimaryBlue)
                        }
                    }
                }
            }

            is EvaluationUiState.Running -> {
                item {
                    val progress = if (state.totalPairs > 0) {
                        (state.processedPairs.toFloat() / state.totalPairs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Menjalankan Evaluasi...", fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text("${state.processedPairs} / ${state.totalPairs}", fontWeight = FontWeight.ExtraBold, color = PrimaryBlue)
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = PrimaryBlue
                            )
                            Text(
                                text = "Memproses: ${state.currentFile}",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            is EvaluationUiState.DatasetMissing -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = WarningAmberBg),
                        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(WarningAmberBorder))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmberText)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Folder dataset_split Belum Tersedia",
                                    fontWeight = FontWeight.Bold,
                                    color = WarningAmberText
                                )
                            }
                            Text(
                                text = "Aplikasi tidak membuat data dummy atau angka akurasi simulasi. Sediakan folder dataset_split (berisi train/asli/, test/asli/, test/palsu/) melalui salah satu cara berikut:",
                                fontSize = 12.sp,
                                color = TextPrimary,
                                lineHeight = 17.sp
                            )
                            Text(
                                text = "1. Tekan 'Pilih Folder dataset_split' di atas untuk memilih folder di penyimpanan perangkat.\n" +
                                    "2. Salin via ADB ke direktori aplikasi:\n   adb push dataset_split /sdcard/Android/data/com.aistudio.signature.detkxz/files/dataset_split\n" +
                                    "3. Atau jalankan runner JUnit di komputer dengan dataset lokal.",
                                fontSize = 11.sp,
                                color = TextSecondary,
                                lineHeight = 16.sp
                            )
                            Text(
                                text = "Lokasi yang telah diperiksa:\n• " + state.checkedLocations.joinToString("\n• "),
                                fontSize = 10.sp,
                                color = TextTertiary,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }

            is EvaluationUiState.Error -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = ForgeryRedBg),
                        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(ForgeryRedBorder))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Evaluasi Gagal", fontWeight = FontWeight.Bold, color = ForgeryRedText)
                            Spacer(Modifier.height(4.dp))
                            Text(state.message, fontSize = 12.sp, color = TextPrimary)
                        }
                    }
                }
            }

            is EvaluationUiState.Completed -> {
                val report = state.report

                // Anti-bias summary header
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = GenuineGreenBg),
                        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(GenuineGreenBorder))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = GenuineGreenText, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Evaluasi Selesai (${report.durationMs} ms)",
                                    fontWeight = FontWeight.Bold,
                                    color = GenuineGreenText
                                )
                            }
                            Text(
                                text = "Gambar test unik: ${report.uniqueTestImagesCount} (${report.uniqueTestAsliCount} ASLI, ${report.uniqueTestPalsuCount} PALSU) • Referensi train asli: ${report.uniqueReferenceImagesCount} • Total pasangan diuji: ${report.allPairsMetrics.totalPairsEvaluated}.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Catatan Anti-Bias: 1 gambar test dibandingkan dengan beberapa referensi asli pemilik sama sehingga ${report.allPairsMetrics.totalPairsEvaluated} pasangan bukan ${report.allPairsMetrics.totalPairsEvaluated} sampel independen. Lihat tab 'Per Gambar Test' untuk ringkasan per gambar unik.",
                                fontSize = 11.sp,
                                color = TextSecondary,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }

                // Tabs
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(EvaluationReportTab.entries) { tab ->
                            val selected = activeTab == tab
                            FilterChip(
                                selected = selected,
                                onClick = { activeTab = tab },
                                label = { Text(tab.label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryBlueBg,
                                    selectedLabelColor = PrimaryBlueDark,
                                    containerColor = SurfaceLightCard,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = if (selected) PrimaryBlue else SurfaceLightBorder
                                ),
                                modifier = Modifier.testTag("eval_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                // Active Tab Content
                item {
                    when (activeTab) {
                        EvaluationReportTab.ALL_PAIRS -> EvaluationMetricsSummaryCard(report.allPairsMetrics)
                        EvaluationReportTab.SAME_SAMPLE -> EvaluationMetricsSummaryCard(report.sameSamplePairsMetrics)
                        EvaluationReportTab.DIFF_SAMPLE -> EvaluationMetricsSummaryCard(report.differentSamplePairsMetrics)
                        EvaluationReportTab.PER_OWNER -> OwnerBreakdownCard(report.perOwnerSummaries)
                        EvaluationReportTab.PER_TEST_IMAGE -> UniqueTestImageSummaryCard(report.perTestImageSummaries)
                    }
                }
            }

            is EvaluationUiState.Idle -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
                        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(SurfaceLightBorder))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Siap Menguji Algoritma Perbandingan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Pengujian akan memasangkan gambar test dengan referensi asli train milik ID pemilik yang sama menggunakan fungsi compareSignatures() pada SignatureBiometricEngine (bobot 36/22/14/10/10/8%, threshold ≥70 ASLI, ≤50 PALSU, 51–69 MENCURIGAKAN).",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDetailSheet && completedState != null) {
        EvaluationDetailsBottomSheet(
            pairResults = completedState.report.pairResults,
            onDismiss = { showDetailSheet = false }
        )
    }
}
