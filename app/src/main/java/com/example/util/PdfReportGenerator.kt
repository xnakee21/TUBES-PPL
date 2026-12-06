package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.VerificationRecord
import com.example.data.model.VerificationVerdict
import java.io.File
import java.io.FileOutputStream
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfReportGenerator {

    fun generateVerificationCertificatePdf(
        context: Context,
        record: VerificationRecord,
        sampleBitmap: Bitmap?,
        referenceBitmap: Bitmap?
    ): File {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 at 72dpi
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val paint = Paint().apply { isAntiAlias = true }

        // Background
        canvas.drawColor(Color.WHITE)

        // Top Header Banner
        paint.color = Color.parseColor("#2563EB")
        canvas.drawRect(0f, 0f, 595f, 90f, paint)

        // Header Title
        paint.color = Color.WHITE
        paint.textSize = 20f
        paint.isFakeBoldText = true
        canvas.drawText("SERTIFIKAT VERIFIKASI TANDA TANGAN", 32f, 44f, paint)

        // Header Subtitle
        paint.textSize = 11f
        paint.isFakeBoldText = false
        canvas.drawText(
            if (record.hasConfidenceMetrics) "Laporan Analisis Biometrik & Keaslian Dokumen Resmi"
            else "Laporan Klasifikasi Keaslian Tanda Tangan (Model SVM 80 Fitur)",
            32f,
            68f,
            paint
        )

        // Metadata Bar
        paint.color = Color.parseColor("#F1F5F9")
        canvas.drawRoundRect(RectF(32f, 105f, 563f, 150f), 10f, 10f, paint)

        val dateFormat = SimpleDateFormat("dd MMMM yyyy, HH:mm:ss", Locale("id", "ID"))
        val dateStr = dateFormat.format(Date(record.timestamp))

        paint.color = Color.parseColor("#475569")
        paint.textSize = 10f
        canvas.drawText("ID Pemeriksaan: #SIG-${record.id.toString().padStart(5, '0')}", 46f, 126f, paint)
        canvas.drawText("Waktu: $dateStr", 46f, 140f, paint)

        val displayFileOrDoc = record.filename.ifBlank { record.documentTitle.ifBlank { "Verifikasi Mandiri" } }
        canvas.drawText(
            if (record.hasConfidenceMetrics) "Dokumen: $displayFileOrDoc" else "File: $displayFileOrDoc",
            320f,
            126f,
            paint
        )
        canvas.drawText("Subjek: ${record.signerName.ifBlank { "Masyarakat Umum" }}", 320f, 140f, paint)

        // Verdict Box
        val isGenuine = record.verdict == VerificationVerdict.ASLI
        val isSuspicious = record.verdict == VerificationVerdict.MENCURIGAKAN
        val (badgeBgColor, badgeBorderColor, badgeTextColor, verdictText) = when (record.verdict) {
            VerificationVerdict.ASLI -> listOf(
                Color.parseColor("#ECFDF5"),
                Color.parseColor("#10B981"),
                Color.parseColor("#047857"),
                if (record.hasConfidenceMetrics) "TANDA TANGAN COCOK (ASLI)" else "KLASIFIKASI: ASLI"
            )
            VerificationVerdict.PALSU -> listOf(
                Color.parseColor("#FEF2F2"),
                Color.parseColor("#EF4444"),
                Color.parseColor("#B91C1C"),
                if (record.hasConfidenceMetrics) "TERINDIKASI BERBEDA (PALSU)" else "KLASIFIKASI: PALSU"
            )
            VerificationVerdict.MENCURIGAKAN -> listOf(
                Color.parseColor("#FFFBEB"),
                Color.parseColor("#F59E0B"),
                Color.parseColor("#B45309"),
                "PERLU VERIFIKASI ULANG"
            )
        }

        // Verdict Card
        paint.color = badgeBgColor as Int
        canvas.drawRoundRect(RectF(32f, 165f, 563f, 245f), 14f, 14f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = badgeBorderColor as Int
        canvas.drawRoundRect(RectF(32f, 165f, 563f, 245f), 14f, 14f, paint)
        paint.style = Paint.Style.FILL

        val featureCount = if (record.totalFeatures > 0) record.totalFeatures else 80

        // Score or Feature Count in Box
        paint.color = badgeTextColor as Int
        if (record.hasConfidenceMetrics) {
            paint.textSize = 34f
            paint.isFakeBoldText = true
            canvas.drawText("${record.confidenceScore.toInt()}%", 52f, 218f, paint)

            paint.textSize = 10f
            paint.isFakeBoldText = true
            canvas.drawText("SKOR AKURASI", 52f, 233f, paint)
        } else {
            paint.textSize = 26f
            paint.isFakeBoldText = true
            canvas.drawText("$featureCount", 52f, 212f, paint)

            paint.textSize = 10f
            paint.isFakeBoldText = true
            canvas.drawText("FITUR SVM", 52f, 230f, paint)
        }

        // Verdict Text in Box
        paint.textSize = 16f
        paint.isFakeBoldText = true
        canvas.drawText(verdictText as String, 150f, 198f, paint)

        paint.textSize = 10f
        paint.isFakeBoldText = false
        paint.color = Color.parseColor("#475569")
        val verdictDesc = if (!record.hasConfidenceMetrics) {
            "Hasil klasifikasi langsung dari model Support Vector Machine (SVM) dengan $featureCount fitur statistik citra & GLCM."
        } else if (isGenuine) {
            "Karakteristik kontinuitas tarikan garis, proporsi aspek, dan kemiringan baseline konsisten dengan spesimen asli."
        } else if (isSuspicious) {
            "Tingkat kemiripan berada di ambang batas toleransi. Disarankan melakukan pengambilan ulang atau verifikasi fisik."
        } else {
            "Ditemukan deviasi struktur garis dan keraguan goresan yang signifikan dibanding tanda tangan pembanding."
        }
        canvas.drawText(verdictDesc, 150f, 220f, paint)

        // Section: Signature Comparison Images
        paint.color = Color.parseColor("#0F172A")
        paint.textSize = 13f
        paint.isFakeBoldText = true
        canvas.drawText(
            if (referenceBitmap != null) "Perbandingan Visual Tanda Tangan" else "Visual Tanda Tangan & Metode Analisis",
            32f,
            275f,
            paint
        )

        // Box 1: Sample
        paint.color = Color.parseColor("#F8FAFC")
        canvas.drawRoundRect(RectF(32f, 288f, 285f, 420f), 10f, 10f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.parseColor("#CBD5E1")
        canvas.drawRoundRect(RectF(32f, 288f, 285f, 420f), 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        paint.color = Color.parseColor("#475569")
        paint.textSize = 10f
        paint.isFakeBoldText = true
        canvas.drawText("Sampel yang Diperiksa", 44f, 308f, paint)

        sampleBitmap?.let { bmp ->
            val scaled = Bitmap.createScaledBitmap(bmp, 220, 95, true)
            canvas.drawBitmap(scaled, 48f, 318f, paint)
        }

        // Box 2: Reference or API Method Info
        paint.color = Color.parseColor("#F8FAFC")
        canvas.drawRoundRect(RectF(310f, 288f, 563f, 420f), 10f, 10f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.parseColor("#CBD5E1")
        canvas.drawRoundRect(RectF(310f, 288f, 563f, 420f), 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        if (referenceBitmap != null) {
            paint.color = Color.parseColor("#475569")
            paint.textSize = 10f
            paint.isFakeBoldText = true
            canvas.drawText("Pembanding Resmi (Acuan)", 322f, 308f, paint)

            val scaled = Bitmap.createScaledBitmap(referenceBitmap, 220, 95, true)
            canvas.drawBitmap(scaled, 326f, 318f, paint)
        } else {
            paint.color = Color.parseColor("#475569")
            paint.textSize = 10f
            paint.isFakeBoldText = true
            canvas.drawText("Metode Verifikasi", 322f, 308f, paint)

            paint.color = Color.parseColor("#1E293B")
            paint.textSize = 11f
            paint.isFakeBoldText = true
            canvas.drawText("Klasifikasi FastAPI SVM ($featureCount Fitur)", 322f, 340f, paint)

            paint.color = Color.parseColor("#64748B")
            paint.textSize = 9.5f
            paint.isFakeBoldText = false
            canvas.drawText("Sumber: ${record.apiSource}", 322f, 360f, paint)
            canvas.drawText("Status API: ${record.apiStatus.ifBlank { "success" }}", 322f, 376f, paint)
            canvas.drawText("Waktu Proses: ${record.latencyMs} ms", 322f, 392f, paint)
        }

        // Section: Metrics / API Info
        paint.color = Color.parseColor("#0F172A")
        paint.textSize = 13f
        paint.isFakeBoldText = true
        canvas.drawText(
            if (record.hasConfidenceMetrics) "Rincian Parameter Analisis Biometrik" else "Rincian Hasil Klasifikasi Model API",
            32f,
            450f,
            paint
        )

        // Metrics Table Container
        paint.color = Color.parseColor("#F8FAFC")
        canvas.drawRoundRect(RectF(32f, 465f, 563f, 655f), 12f, 12f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.parseColor("#E2E8F0")
        canvas.drawRoundRect(RectF(32f, 465f, 563f, 655f), 12f, 12f, paint)
        paint.style = Paint.Style.FILL

        if (record.hasConfidenceMetrics) {
            val bio = record.biometrics
            val metrics = listOf(
                Triple("1. Keutuhan & Alur Goresan (Stroke Continuity)", "${bio.strokeContinuity.toInt()}%", bio.strokeContinuity),
                Triple("2. Proporsi Ukuran & Rasio Aspek (Geometric Match)", "${bio.aspectProportionMatch.toInt()}%", bio.aspectProportionMatch),
                Triple("3. Distribusi Ketebalan Tinta (Density Consistency)", "${bio.pixelDensityConsistency.toInt()}%", bio.pixelDensityConsistency),
                Triple("4. Kemiripan Struktur Kurva (SSIM Index)", "${bio.structuralSimilarity.toInt()}%", bio.structuralSimilarity),
                Triple("5. Kestabilan Goresan (Smoothness vs Tremor)", "${bio.smoothnessScore.toInt()}%", bio.smoothnessScore),
                Triple("6. Sudut Kemiringan Garis Dasar (Baseline Slope)", "${bio.baselineSlope}°", 80f)
            )

            var yOffset = 495f
            metrics.forEach { (label, valueText, score) ->
                paint.color = Color.parseColor("#1E293B")
                paint.textSize = 11f
                paint.isFakeBoldText = false
                canvas.drawText(label, 48f, yOffset, paint)

                paint.isFakeBoldText = true
                paint.color = if (score >= 70f) Color.parseColor("#047857") else Color.parseColor("#B45309")
                canvas.drawText(valueText, 500f, yOffset, paint)

                // Progress bar line
                paint.color = Color.parseColor("#E2E8F0")
                paint.strokeWidth = 3f
                canvas.drawLine(48f, yOffset + 6f, 545f, yOffset + 6f, paint)

                paint.color = if (score >= 70f) Color.parseColor("#10B981") else Color.parseColor("#F59E0B")
                val barWidth = (score / 100f).coerceIn(0f, 1f) * 497f
                canvas.drawLine(48f, yOffset + 6f, 48f + barWidth, yOffset + 6f, paint)

                yOffset += 26f
            }
        } else {
            val symbols = DecimalFormatSymbols(Locale("id", "ID")).apply { decimalSeparator = ',' }
            val probFormat = DecimalFormat("0.00", symbols)
            val asliText = record.asliProbability?.let { "${probFormat.format(it)}%" } ?: "Tidak tersedia"
            val palsuText = record.palsuProbability?.let { "${probFormat.format(it)}%" } ?: "Tidak tersedia"

            val apiRows = listOf(
                "Nama File Gambar" to displayFileOrDoc,
                "Hasil Klasifikasi" to if (isGenuine) "Asli" else "Palsu",
                "Probabilitas Asli / Palsu" to "Asli: $asliText  |  Palsu: $palsuText",
                "Status Respons API" to record.apiStatus.ifBlank { "success" },
                "Jumlah Fitur Model" to "$featureCount fitur (Statistik Citra & GLCM)",
                "Waktu Pemrosesan" to "${record.latencyMs} ms"
            )

            var yOffset = 495f
            apiRows.forEach { (label, value) ->
                paint.color = Color.parseColor("#475569")
                paint.textSize = 11f
                paint.isFakeBoldText = false
                canvas.drawText(label, 48f, yOffset, paint)

                paint.color = Color.parseColor("#0F172A")
                paint.isFakeBoldText = true
                canvas.drawText(value, 280f, yOffset, paint)

                paint.color = Color.parseColor("#E2E8F0")
                paint.strokeWidth = 1f
                canvas.drawLine(48f, yOffset + 8f, 545f, yOffset + 8f, paint)

                yOffset += 27f
            }
        }

        // Section: Official Seal / Signature Note
        paint.color = Color.parseColor("#F0FDF4")
        canvas.drawRoundRect(RectF(32f, 675f, 563f, 755f), 10f, 10f, paint)

        paint.color = Color.parseColor("#166534")
        paint.textSize = 10f
        paint.isFakeBoldText = true
        canvas.drawText("Pernyataan Validasi Otomatis:", 48f, 695f, paint)
        paint.isFakeBoldText = false
        canvas.drawText("Laporan ini dihasilkan secara otomatis menggunakan teknologi ekstraksi fitur morfologi tanda tangan.", 48f, 712f, paint)
        canvas.drawText("Dapat digunakan sebagai data rujukan awal untuk verifikasi administratif, kuitansi, atau dokumen legal.", 48f, 727f, paint)

        // Footer
        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 9f
        paint.isFakeBoldText = false
        canvas.drawText("Aplikasi Signature v1.0 • Deteksi Keaslian Tanda Tangan Cerdas", 32f, 790f, paint)
        canvas.drawText("Halaman 1 dari 1", 500f, 790f, paint)

        pdfDocument.finishPage(page)

        // Save PDF to cache dir
        val outputDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val outputFile = File(outputDir, "Sertifikat_Verifikasi_${record.id}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outputFile).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()

        return outputFile
    }

    fun sharePdfReport(context: Context, pdfFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Laporan Verifikasi Tanda Tangan")
            putExtra(Intent.EXTRA_TEXT, "Berikut adalah lampiran Sertifikat Verifikasi Tanda Tangan resmi.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan Laporan PDF"))
    }
}
