package com.example.data.model

import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SignaturePredictResponse(
    @Json(name = "status")
    val status: String? = null,
    @Json(name = "prediction")
    val prediction: String? = null,
    @Json(name = "original_label")
    val original_label: String? = null,
    @Json(name = "asli_probability")
    val asli_probability: Double? = null,
    @Json(name = "palsu_probability")
    val palsu_probability: Double? = null,
    @Json(name = "filename")
    val filename: String? = null,
    @Json(name = "total_features")
    val total_features: Int? = null,
    @Json(name = "detail")
    val detail: String? = null,
    @Json(name = "message")
    val message: String? = null
)

enum class VerificationVerdict(val labelIndo: String, val labelEnglish: String) {
    ASLI("Asli (Otentik)", "Genuine"),
    PALSU("Palsu (Tiruan)", "Forged"),
    MENCURIGAKAN("Perlu Analisis Ulang", "Inconclusive")
}

enum class VerificationMode(val displayName: String) {
    COMPARISON("Verifikasi Komparasi (1:1)"),
    STANDALONE("Klasifikasi Mandiri (Model AI)")
}

enum class InspectionProfile(
    val title: String,
    val subtitle: String,
    val defaultThreshold: Int,
    val badgeLabel: String
) {
    GENERAL(
        "Mode Umum & Harian",
        "Kuitansi, nota, surat izin, paket, & cek tanda tangan KTP pribadi",
        68,
        "MODE UMUM"
    ),
    PROFESSIONAL(
        "Mode Formal & Bisnis",
        "Kontrak kerja, perbankan, akta legal, & audit dokumen resmi",
        78,
        "MODE FORMAL"
    )
}

enum class GeneralUseCase(
    val title: String,
    val subtitle: String,
    val defaultDocTitle: String
) {
    RECEIPT("Kuitansi & Belanja", "Cek bukti bayar & transfer", "Kuitansi Pembayaran"),
    ID_CARD("Cek Tanda Tangan KTP", "Uji konsistensi sebelum ke bank", "Cek Tanda Tangan KTP"),
    CONTRACT("Surat Kontrak & Sewa", "Perjanjian sewa & pekerjaan", "Surat Perjanjian"),
    PACKAGE("Tanda Terima Paket", "Bukti serah terima ekspedisi", "Tanda Terima Barang")
}

data class SignatureBiometrics(
    val strokeContinuity: Float = 0f,          // Kesamaan kesinambungan goresan (0 - 100%)
    val aspectProportionMatch: Float = 0f,     // Kesamaan proporsi & rasio aspek (0 - 100%)
    val pixelDensityConsistency: Float = 0f,   // Kesamaan kerapatan garis (0 - 100%)
    val baselineSlope: Float = 0f,             // Sudut kemiringan tanda tangan sampel
    val structuralSimilarity: Float = 0f,      // Kemiripan struktur bentuk (0 - 100%)
    val smoothnessScore: Float = 0f,           // Kestabilan goresan (0 - 100%)
    val overallScore: Float = 0f,              // Skor kemiripan gabungan (0 - 100%)
    val strokeDirectionSimilarity: Float = 0f, // Kesamaan pola & arah goresan (0 - 100%)
    val slopeSimilarity: Float = 0f,           // Kesamaan kemiringan tanda tangan (0 - 100%)
    val slopeDifferenceDeg: Float = 0f,        // Selisih sudut kemiringan (derajat)
    val isReadable: Boolean = true,            // Status keterbacaan kualitas gambar
    val qualityNote: String = ""               // Catatan kualitas gambar jika buram/kosong
)

@Entity(tableName = "verification_records")
data class VerificationRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val documentTitle: String,
    val signerName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val verdict: VerificationVerdict,
    val confidence: Float,
    val mode: VerificationMode,
    val sampleImageUri: String,
    val referenceImageUri: String? = null,
    val apiSource: String, // "FastAPI SVM (80 Fitur)" or "Engine Biometrik Lokal"
    val latencyMs: Long = 0,
    val notes: String = "",
    val filename: String = "",
    val totalFeatures: Int = 0,
    val apiStatus: String = "",
    val asliProbability: Double? = null,
    val palsuProbability: Double? = null,
    val hasConfidenceMetrics: Boolean = true,
    // Metrics serialized as individual floats for clean room persistence
    val strokeContinuity: Float = 0f,
    val aspectProportionMatch: Float = 0f,
    val pixelDensityConsistency: Float = 0f,
    val baselineSlope: Float = 0f,
    val structuralSimilarity: Float = 0f,
    val smoothnessScore: Float = 0f,
    val strokeDirectionSimilarity: Float = 0f,
    val slopeSimilarity: Float = 0f,
    val slopeDifferenceDeg: Float = 0f
) {
    val confidenceScore: Float
        @Ignore get() = confidence

    val biometrics: SignatureBiometrics
        @Ignore get() = SignatureBiometrics(
            strokeContinuity = strokeContinuity,
            aspectProportionMatch = aspectProportionMatch,
            pixelDensityConsistency = pixelDensityConsistency,
            baselineSlope = baselineSlope,
            structuralSimilarity = structuralSimilarity,
            smoothnessScore = smoothnessScore,
            overallScore = confidence,
            strokeDirectionSimilarity = strokeDirectionSimilarity,
            slopeSimilarity = slopeSimilarity,
            slopeDifferenceDeg = slopeDifferenceDeg
        )
}

@Entity(tableName = "reference_specimens")
data class ReferenceSpecimen(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val roleOrTitle: String,
    val registeredDate: Long = System.currentTimeMillis(),
    val imageUri: String,
    val notes: String = "",
    val category: String = "Umum"
) {
    val personName: String
        @Ignore get() = name
}

data class ApiSettings(
    val endpointUrl: String = DEFAULT_PREDICT_URL,
    val authToken: String = "",
    val requestType: ApiRequestType = ApiRequestType.MULTIPART_FORM,
    val thresholdPercent: Int = 68,
    val fallbackToLocalEngine: Boolean = false,
    val activeProfile: InspectionProfile = InspectionProfile.GENERAL
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://signature-classification-api-80fitu.vercel.app/"
        const val DEFAULT_PREDICT_URL = "https://signature-classification-api-80fitu.vercel.app/predict"
        const val DEFAULT_HEALTH_URL = "https://signature-classification-api-80fitu.vercel.app/health"
    }
}

enum class ApiRequestType(val label: String) {
    MULTIPART_FORM("Multipart Form Data (file)"),
    JSON_BASE64("JSON Payload (base64)")
}
