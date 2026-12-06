package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.VerificationRecord
import com.example.data.model.VerificationVerdict
import com.example.ui.components.BiometricsCard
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
import com.example.ui.theme.PrimaryBlueBorder
import com.example.ui.theme.PrimaryBlueDark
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
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: SignatureViewModel,
    modifier: Modifier = Modifier
) {
    val records by viewModel.allRecords.collectAsState()
    val filter by viewModel.historyFilter.collectAsState()
    val searchQuery by viewModel.historySearchQuery.collectAsState()

    var showClearDialog by remember { mutableStateOf(false) }
    var selectedRecordForDetail by remember { mutableStateOf<VerificationRecord?>(null) }

    val filteredRecords = records.filter { record ->
        val matchesFilter = when (filter) {
            null -> true
            else -> record.verdict == filter
        }
        val matchesQuery = if (searchQuery.isBlank()) true else {
            record.documentTitle.contains(searchQuery, ignoreCase = true) ||
            record.filename.contains(searchQuery, ignoreCase = true) ||
            record.signerName.contains(searchQuery, ignoreCase = true)
        }
        matchesFilter && matchesQuery
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLightBg)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Screen Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(PrimaryBlueBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = PrimaryBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Riwayat Pemeriksaan",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "${records.size} catatan verifikasi tersimpan",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                if (records.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(SurfaceLightCard)
                            .border(1.dp, SurfaceLightBorder, CircleShape)
                            .testTag("clear_all_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Hapus Semua Riwayat",
                            tint = ForgeryRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Search Field
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setHistorySearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input"),
                placeholder = { Text("Cari catatan verifikasi...", color = TextTertiary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setHistorySearchQuery("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Hapus",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceLightCard,
                    unfocusedContainerColor = SurfaceLightCard,
                    focusedBorderColor = PrimaryBlue,
                    unfocusedBorderColor = SurfaceLightBorder
                )
            )
        }

        // Filter Chips Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // All Filter
                FilterChip(
                    selected = filter == null,
                    onClick = { viewModel.setHistoryFilter(null) },
                    label = { Text("Semua (${records.size})", fontSize = 12.sp, fontWeight = if (filter == null) FontWeight.Bold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlueBg,
                        selectedLabelColor = PrimaryBlueDark,
                        containerColor = SurfaceLightCard,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filter == null,
                        borderColor = if (filter == null) PrimaryBlue else SurfaceLightBorder
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                // Genuine Filter
                val genuineCount = records.count { it.verdict == VerificationVerdict.ASLI }
                FilterChip(
                    selected = filter == VerificationVerdict.ASLI,
                    onClick = { viewModel.setHistoryFilter(VerificationVerdict.ASLI) },
                    label = { Text("Cocok / Asli ($genuineCount)", fontSize = 12.sp, fontWeight = if (filter == VerificationVerdict.ASLI) FontWeight.Bold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GenuineGreenBg,
                        selectedLabelColor = GenuineGreenText,
                        containerColor = SurfaceLightCard,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filter == VerificationVerdict.ASLI,
                        borderColor = if (filter == VerificationVerdict.ASLI) GenuineGreen else SurfaceLightBorder
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                // Forged Filter
                val forgedCount = records.count { it.verdict == VerificationVerdict.PALSU }
                FilterChip(
                    selected = filter == VerificationVerdict.PALSU,
                    onClick = { viewModel.setHistoryFilter(VerificationVerdict.PALSU) },
                    label = { Text("Beda / Palsu ($forgedCount)", fontSize = 12.sp, fontWeight = if (filter == VerificationVerdict.PALSU) FontWeight.Bold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ForgeryRedBg,
                        selectedLabelColor = ForgeryRedText,
                        containerColor = SurfaceLightCard,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filter == VerificationVerdict.PALSU,
                        borderColor = if (filter == VerificationVerdict.PALSU) ForgeryRed else SurfaceLightBorder
                    ),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }

        // List of Records
        if (filteredRecords.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(SurfaceLightBorder)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = TextTertiary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (searchQuery.isNotEmpty()) "Pencarian tidak ditemukan" else "Belum ada riwayat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Hasil verifikasi yang Anda lakukan akan otomatis tersimpan rapi di sini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredRecords) { record ->
                HistoryRecordItem(
                    record = record,
                    onClick = { selectedRecordForDetail = record },
                    onDelete = { viewModel.deleteRecord(record) }
                )
            }
        }
    }

    // Detail Bottom Sheet Modal
    selectedRecordForDetail?.let { record ->
        ModalBottomSheet(
            onDismissRequest = { selectedRecordForDetail = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceLightCard
        ) {
            val dateFormat = SimpleDateFormat("EEEE, dd MMMM yyyy HH:mm", Locale.getDefault())
            val dateStr = dateFormat.format(Date(record.timestamp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Detail Riwayat Verifikasi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    IconButton(onClick = { selectedRecordForDetail = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                VerdictBadge(
                    verdict = record.verdict,
                    isComparisonMode = record.hasConfidenceMetrics
                )

                if (record.hasConfidenceMetrics) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceLightCardAlt)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Skor Kemiripan:",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "${record.confidenceScore.toInt()}%",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Waktu Pemeriksaan:",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = dateStr,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                    }

                    BiometricsCard(biometrics = record.biometrics)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceLightCardAlt)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HistoryDetailRow(
                            label = "Nama File Gambar",
                            value = record.filename.ifBlank { record.documentTitle.ifBlank { "-" } }
                        )
                        HistoryDetailRow(
                            label = "Status Pemeriksaan",
                            value = record.apiStatus.ifBlank { "success" }
                        )
                        HistoryDetailRow(
                            label = "Probabilitas Asli",
                            value = record.asliProbability?.let { formatHistoryProb(it) } ?: "Probabilitas tidak tersedia"
                        )
                        HistoryDetailRow(
                            label = "Probabilitas Palsu",
                            value = record.palsuProbability?.let { formatHistoryProb(it) } ?: "Probabilitas tidak tersedia"
                        )
                        HistoryDetailRow(
                            label = "Jumlah Fitur Model",
                            value = "${if (record.totalFeatures > 0) record.totalFeatures else 80} fitur"
                        )
                        HistoryDetailRow(
                            label = "Waktu Pemeriksaan",
                            value = dateStr
                        )
                        if (record.latencyMs > 0L) {
                            HistoryDetailRow(
                                label = "Waktu Pemrosesan",
                                value = "${record.latencyMs} ms"
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceLightCardAlt),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = androidx.compose.ui.graphics.SolidColor(SurfaceLightBorder)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (record.asliProbability != null || record.palsuProbability != null) {
                                    "Metrik Biometrik Detail"
                                } else {
                                    "Probabilitas & Metrik Biometrik"
                                },
                                style = MaterialTheme.typography.bodyMedium,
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

                Spacer(Modifier.height(8.dp))
            }
        }
    }

    // Clear All Confirmation Dialog
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Hapus Semua Riwayat?", fontWeight = FontWeight.Bold) },
            text = { Text("Tindakan ini akan menghapus seluruh catatan pemeriksaan tanda tangan. Tindakan tidak dapat dibatalkan.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearDialog = false
                    }
                ) {
                    Text("Ya, Hapus Semua", color = ForgeryRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Batal")
                }
            },
            containerColor = SurfaceLightCard
        )
    }
}

@Composable
private fun HistoryRecordItem(
    record: VerificationRecord,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
    val formattedDate = dateFormat.format(Date(record.timestamp))

    val (badgeBg, badgeBorder, badgeText, statusLabel) = when (record.verdict) {
        VerificationVerdict.ASLI -> HistoryVerdictBadgeInfo(
            GenuineGreenBg,
            GenuineGreenBorder,
            GenuineGreenText,
            if (record.hasConfidenceMetrics) "Cocok" else "Asli"
        )
        VerificationVerdict.PALSU -> HistoryVerdictBadgeInfo(
            ForgeryRedBg,
            ForgeryRedBorder,
            ForgeryRedText,
            if (record.hasConfidenceMetrics) "Indikasi Palsu" else "Palsu"
        )
        VerificationVerdict.MENCURIGAKAN -> HistoryVerdictBadgeInfo(
            WarningAmberBg,
            WarningAmberBorder,
            WarningAmberText,
            if (record.hasConfidenceMetrics) "Periksa Lagi" else "Waspada"
        )
    }

    val displayTitle = record.filename.ifBlank {
        record.documentTitle.ifBlank { "Verifikasi Tanda Tangan" }
    }
    val featureCount = if (record.totalFeatures > 0) record.totalFeatures else 80
    val subtitleText = if (record.hasConfidenceMetrics) {
        formattedDate
    } else {
        "$featureCount fitur • $formattedDate"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("history_record_${record.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceLightCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = androidx.compose.ui.graphics.SolidColor(SurfaceLightBorder)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeBg)
                        .border(1.dp, badgeBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (record.hasConfidenceMetrics) "${record.confidenceScore.toInt()}%" else "SVM",
                        fontSize = if (record.hasConfidenceMetrics) 14.sp else 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeText
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBg)
                        .border(1.dp, badgeBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeText
                    )
                }

                Spacer(Modifier.width(4.dp))

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Hapus",
                        tint = TextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatHistoryProb(value: Double): String {
    val symbols = DecimalFormatSymbols(Locale("id", "ID")).apply {
        decimalSeparator = ','
    }
    return "${DecimalFormat("0.00", symbols).format(value)}%"
}

private data class HistoryVerdictBadgeInfo(
    val first: Color,
    val second: Color,
    val third: Color,
    val fourth: String
)
