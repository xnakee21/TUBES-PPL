package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import com.example.ui.components.ImageEditorDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.VerificationMode
import com.example.ui.components.SignatureCanvas
import com.example.ui.theme.ForgeryRed
import com.example.ui.theme.ForgeryRedBg
import com.example.ui.theme.ForgeryRedBorder
import com.example.ui.theme.ForgeryRedText
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueBg
import com.example.ui.theme.PrimaryBlueBorder
import com.example.ui.theme.PrimaryBlueDark
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SurfaceLightBg
import com.example.ui.theme.SurfaceLightBorder
import com.example.ui.theme.SurfaceLightCard
import com.example.ui.theme.SurfaceLightCardAlt
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.viewmodel.SignatureViewModel
import com.example.ui.viewmodel.VerificationState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyScreen(
    viewModel: SignatureViewModel,
    onVerificationCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val sampleBitmap by viewModel.sampleBitmap.collectAsState()
    val referenceBitmap by viewModel.referenceBitmap.collectAsState()
    val verificationMode by viewModel.verificationMode.collectAsState()
    val verificationState by viewModel.verificationState.collectAsState()

    var isDrawingForSample by remember { mutableStateOf(false) }
    var isDrawingForReference by remember { mutableStateOf(false) }
    var isCameraForSample by remember { mutableStateOf(false) }
    var isCameraForReference by remember { mutableStateOf(false) }
    var editingSampleBitmap by remember { mutableStateOf(false) }
    var editingReferenceBitmap by remember { mutableStateOf(false) }
    var localInputError by remember { mutableStateOf<String?>(null) }

    val isLoading = verificationState is VerificationState.Processing

    // Android Photo Picker for Sample
    val samplePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            localInputError = null
            val mime = context.contentResolver.getType(it)?.lowercase().orEmpty()
            val filename = resolveDisplayName(context, it, "signature.png")
            val isSupported = mime.isBlank() ||
                mime == "image/jpeg" ||
                mime == "image/jpg" ||
                mime == "image/png" ||
                filename.endsWith(".png", true) ||
                filename.endsWith(".jpg", true) ||
                filename.endsWith(".jpeg", true)

            if (!isSupported) {
                localInputError = "Format gambar tidak didukung ($mime). Gunakan file JPEG atau PNG."
            } else {
                val bmp = loadBitmapSafely(context, it)
                if (bmp == null || bmp.width <= 0 || bmp.height <= 0) {
                    localInputError = "Gagal membaca gambar. Pastikan file gambar valid dan tidak rusak."
                } else {
                    viewModel.setSampleBitmap(bmp, filename)
                }
            }
        }
    }

    // Android Photo Picker for Reference
    val referencePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            localInputError = null
            val bmp = loadBitmapSafely(context, it)
            if (bmp == null || bmp.width <= 0 || bmp.height <= 0) {
                localInputError = "Gagal membaca gambar pembanding. Pastikan format JPEG atau PNG valid."
            } else {
                viewModel.setReferenceBitmap(bmp)
            }
        }
    }

    // Handle completed state safely once per completion
    LaunchedEffect(verificationState) {
        if (verificationState is VerificationState.Completed) {
            onVerificationCompleted()
        }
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
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, PrimaryBlueBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.signature_app_icon_1795765271083),
                                contentDescription = "Logo Aplikasi Signature",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Verifikasi Tanda Tangan",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Deteksi keaslian via API Model ML & biometrik",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    if (sampleBitmap != null || referenceBitmap != null) {
                        IconButton(
                            onClick = { viewModel.resetVerification() },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(SurfaceLightCard)
                                .border(1.dp, SurfaceLightBorder, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Reset",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Verification Mode Switcher (Direct API vs 2-Photo Comparison)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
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
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isStandalone = verificationMode == VerificationMode.STANDALONE
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isStandalone) PrimaryBlue else Color.Transparent)
                            .clickable { viewModel.setVerificationMode(VerificationMode.STANDALONE) }
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                            .testTag("mode_standalone_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Deteksi API (1 Foto)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isStandalone) Color.White else TextSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (!isStandalone) PrimaryBlue else Color.Transparent)
                            .clickable { viewModel.setVerificationMode(VerificationMode.COMPARISON) }
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                            .testTag("mode_comparison_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Bandingkan (2 Foto)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isStandalone) Color.White else TextSecondary
                        )
                    }
                }
            }
        }

        // STEP 1 CARD: Tanda Tangan yang Diperiksa (Sampel)
        item {
            SignatureInputCard(
                title = if (verificationMode == VerificationMode.STANDALONE) "Tanda Tangan yang Diperiksa" else "1. Tanda Tangan yang Diperiksa",
                subtitle = "Sampel dari dokumen, kuitansi, atau surat",
                badgeText = "Sampel",
                bitmap = sampleBitmap,
                enabled = !isLoading,
                onGalleryClick = {
                    samplePhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onCameraClick = { isCameraForSample = true },
                onDrawClick = { isDrawingForSample = true },
                onEditClick = { editingSampleBitmap = true },
                onClearClick = {
                    localInputError = null
                    viewModel.setSampleBitmap(null)
                },
                testTagPrefix = "sample"
            )
        }

        if (verificationMode == VerificationMode.COMPARISON) {
            // Swap / Comparison Divider Icon
            item {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(SurfaceLightCard)
                            .border(1.dp, SurfaceLightBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "Bandingkan",
                            tint = PrimaryBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // STEP 2 CARD: Tanda Tangan Pembanding (Opsional Mode 2 Foto)
            item {
                SignatureInputCard(
                    title = "2. Tanda Tangan Pembanding (Asli)",
                    subtitle = "Unggah, foto, atau gambar tanda tangan pembanding",
                    badgeText = "Pembanding",
                    bitmap = referenceBitmap,
                    enabled = !isLoading,
                    onGalleryClick = {
                        referencePhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onCameraClick = { isCameraForReference = true },
                    onDrawClick = { isDrawingForReference = true },
                    onEditClick = { editingReferenceBitmap = true },
                    onClearClick = {
                        viewModel.setReferenceBitmap(null)
                    },
                    testTagPrefix = "reference"
                )
            }
        }

        // Error Feedback Banner (network, timeout, unsupported image, server error)
        val activeError = localInputError ?: (verificationState as? VerificationState.Failed)?.error
        if (activeError != null) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verification_error_banner"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = ForgeryRedBg),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(ForgeryRedBorder)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeError,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ForgeryRedText,
                            modifier = Modifier.weight(1f),
                            lineHeight = 18.sp
                        )
                        IconButton(
                            onClick = {
                                localInputError = null
                                viewModel.clearVerificationError()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Tutup Error",
                                tint = ForgeryRed,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Primary Verification Action Button
        item {
            val isReady = if (verificationMode == VerificationMode.STANDALONE) {
                sampleBitmap != null
            } else {
                sampleBitmap != null && referenceBitmap != null
            }

            Button(
                onClick = {
                    localInputError = null
                    viewModel.startVerification()
                },
                enabled = isReady && !isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryBlue,
                    disabledContainerColor = Color(0xFFE2E8F0),
                    disabledContentColor = TextTertiary
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("start_verification_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Mengirim & Menganalisis...",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            isReady -> "Mulai Periksa Keaslian"
                            verificationMode == VerificationMode.STANDALONE -> "Masukkan Gambar Tanda Tangan"
                            else -> "Lengkapi Kedua Gambar Tanda Tangan"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Friendly Info Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PrimaryBlueBg),
                border = CardDefaults.outlinedCardBorder().copy(
                    brush = androidx.compose.ui.graphics.SolidColor(PrimaryBlueBorder)
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Tips: Pastikan kedua gambar tanda tangan jelas, fokus, dan tidak terpotong agar hasil analisis optimal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PrimaryBlueDark,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }

    // Modal Canvas for Sample
    if (isDrawingForSample) {
        ModalBottomSheet(
            onDismissRequest = { isDrawingForSample = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceLightCard
        ) {
            SignatureCanvas(
                onSignatureConfirmed = { bmp ->
                    localInputError = null
                    viewModel.setSampleBitmap(bmp, "canvas_${System.currentTimeMillis()}.png")
                    isDrawingForSample = false
                },
                onCancel = { isDrawingForSample = false }
            )
        }
    }

    // Modal Canvas for Reference
    if (isDrawingForReference) {
        ModalBottomSheet(
            onDismissRequest = { isDrawingForReference = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceLightCard
        ) {
            SignatureCanvas(
                onSignatureConfirmed = { bmp ->
                    localInputError = null
                    viewModel.setReferenceBitmap(bmp)
                    isDrawingForReference = false
                },
                onCancel = { isDrawingForReference = false }
            )
        }
    }

    // Camera for Sample
    if (isCameraForSample) {
        CameraCaptureScreen(
            title = "Foto Tanda Tangan Sampel",
            onPhotoCaptured = { bmp ->
                localInputError = null
                viewModel.setSampleBitmap(bmp, "camera_${System.currentTimeMillis()}.jpg")
                isCameraForSample = false
            },
            onCancel = { isCameraForSample = false }
        )
    }

    // Camera for Reference
    if (isCameraForReference) {
        CameraCaptureScreen(
            title = "Foto Tanda Tangan Referensi (Asli)",
            onPhotoCaptured = { bmp ->
                viewModel.setReferenceBitmap(bmp)
                isCameraForReference = false
            },
            onCancel = { isCameraForReference = false }
        )
    }
    // Image Editor for Sample
    if (editingSampleBitmap && sampleBitmap != null) {
        ImageEditorDialog(
            initialBitmap = sampleBitmap!!,
            onConfirm = {
                viewModel.setSampleBitmap(it)
                editingSampleBitmap = false
            },
            onDismiss = { editingSampleBitmap = false }
        )
    }

    // Image Editor for Reference
    if (editingReferenceBitmap && referenceBitmap != null) {
        ImageEditorDialog(
            initialBitmap = referenceBitmap!!,
            onConfirm = {
                viewModel.setReferenceBitmap(it)
                editingReferenceBitmap = false
            },
            onDismiss = { editingReferenceBitmap = false }
        )
    }
}

@Composable
private fun SignatureInputCard(
    title: String,
    subtitle: String,
    badgeText: String,
    bitmap: Bitmap?,
    enabled: Boolean = true,
    onGalleryClick: () -> Unit,
    onCameraClick: () -> Unit,
    onDrawClick: () -> Unit,
    onEditClick: (() -> Unit)? = null,
    onClearClick: () -> Unit,
    testTagPrefix: String
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(PrimaryBlueBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue
                    )
                }
            }

            // Image Preview or Placeholder
            if (bitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFFAFAFA))
                        .border(1.dp, SurfaceLightBorder, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = title,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (onEditClick != null) {
                            IconButton(
                                onClick = onEditClick,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .border(1.dp, SurfaceLightBorder, CircleShape)
                                    .testTag("${testTagPrefix}_crop_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Crop,
                                    contentDescription = "Potong & Putar",
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onClearClick,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(1.dp, SurfaceLightBorder, CircleShape)
                                .testTag("${testTagPrefix}_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Hapus",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceLightCardAlt)
                        .border(1.5.dp, SurfaceLightBorder, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            tint = TextTertiary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Belum ada tanda tangan terpilih",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "Pilih metode input di bawah ini",
                            fontSize = 11.sp,
                            color = TextTertiary
                        )
                    }
                }
            }

            // Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onGalleryClick,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${testTagPrefix}_gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = PrimaryBlue
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Galeri",
                        fontSize = 12.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onCameraClick,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${testTagPrefix}_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = PrimaryBlue
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Kamera",
                        fontSize = 12.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onDrawClick,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${testTagPrefix}_draw_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Create,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = PrimaryBlue
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Gambar",
                        fontSize = 12.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun resolveDisplayName(context: Context, uri: Uri, fallback: String): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
}

private fun loadBitmapSafely(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    }.getOrNull()
}
