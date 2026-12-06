package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import com.example.data.engine.SignatureBiometricEngine
import com.example.data.local.SignatureDatabase
import com.example.data.model.ApiRequestType
import com.example.data.model.ApiSettings
import com.example.data.model.ReferenceSpecimen
import com.example.data.model.SignatureBiometrics
import com.example.data.model.VerificationMode
import com.example.data.model.VerificationRecord
import com.example.data.model.VerificationVerdict
import com.example.data.network.ApiResponse
import com.example.data.network.SignatureApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class VerificationProcessResult(
    val verdict: VerificationVerdict,
    val confidence: Float,
    val biometrics: SignatureBiometrics,
    val diffBitmap: Bitmap?,
    val sourceLabel: String,
    val latencyMs: Long,
    val rawResponse: String? = null,
    val filename: String = "",
    val totalFeatures: Int = 0,
    val apiStatus: String = "",
    val asliProbability: Double? = null,
    val palsuProbability: Double? = null,
    val hasConfidenceMetrics: Boolean = true
) {
    val confidenceScore: Float get() = confidence
    val diffHeatmapBitmap: Bitmap? get() = diffBitmap
}

sealed class VerificationOutcome {
    data class Success(val result: VerificationProcessResult) : VerificationOutcome()
    data class Failure(val errorMessage: String) : VerificationOutcome()
}

class SignatureRepository(
    private val context: Context,
    private val database: SignatureDatabase = SignatureDatabase.getInstance(context),
    private val apiClient: SignatureApiClient = SignatureApiClient(),
    private val biometricEngine: SignatureBiometricEngine = SignatureBiometricEngine()
) {
    private val prefs = context.getSharedPreferences("signature_prefs", Context.MODE_PRIVATE)

    fun getAllRecords(): Flow<List<VerificationRecord>> = database.verificationDao().getAllRecords()

    fun getAllSpecimens(): Flow<List<ReferenceSpecimen>> = database.referenceDao().getAllSpecimens()

    suspend fun saveRecord(record: VerificationRecord): Long = database.verificationDao().insertRecord(record)

    suspend fun deleteRecord(record: VerificationRecord) = database.verificationDao().deleteRecord(record)

    suspend fun clearAllRecords() = database.verificationDao().clearAll()

    suspend fun saveSpecimen(specimen: ReferenceSpecimen): Long = database.referenceDao().insertSpecimen(specimen)

    suspend fun deleteSpecimen(specimen: ReferenceSpecimen) = database.referenceDao().deleteSpecimen(specimen)

    fun getApiSettings(): ApiSettings {
        val storedUrl = prefs.getString("endpoint_url", ApiSettings.DEFAULT_PREDICT_URL)
        val url = when {
            storedUrl.isNullOrBlank() ||
                storedUrl == "http://10.0.2.2:5000/predict" ||
                storedUrl == "http://127.0.0.1:8000/predict" -> {
                prefs.edit().putString("endpoint_url", ApiSettings.DEFAULT_PREDICT_URL).apply()
                ApiSettings.DEFAULT_PREDICT_URL
            }
            else -> storedUrl
        }
        val reqTypeStr = prefs.getString("request_type", ApiRequestType.MULTIPART_FORM.name)
        val reqType = runCatching { ApiRequestType.valueOf(reqTypeStr!!) }.getOrDefault(ApiRequestType.MULTIPART_FORM)
        val profileStr = prefs.getString("active_profile", com.example.data.model.InspectionProfile.GENERAL.name)
        val profile = runCatching { com.example.data.model.InspectionProfile.valueOf(profileStr!!) }.getOrDefault(com.example.data.model.InspectionProfile.GENERAL)
        val threshold = prefs.getInt("threshold_percent", profile.defaultThreshold)
        val fallback = prefs.getBoolean("fallback_local", false)

        return ApiSettings(
            endpointUrl = url,
            authToken = "",
            requestType = reqType,
            thresholdPercent = threshold,
            fallbackToLocalEngine = fallback,
            activeProfile = profile
        )
    }

    fun saveApiSettings(settings: ApiSettings) {
        prefs.edit()
            .putString("endpoint_url", settings.endpointUrl)
            .putString("auth_token", settings.authToken)
            .putString("request_type", settings.requestType.name)
            .putString("active_profile", settings.activeProfile.name)
            .putInt("threshold_percent", settings.thresholdPercent)
            .putBoolean("fallback_local", settings.fallbackToLocalEngine)
            .apply()
    }

    suspend fun testApiConnection(): ApiResponse<String> {
        val settings = getApiSettings()
        return apiClient.testConnection(settings)
    }

    suspend fun verifySignature(
        sampleBitmap: Bitmap,
        referenceBitmap: Bitmap?,
        mode: VerificationMode,
        useExternalApi: Boolean,
        filename: String = "signature.png"
    ): VerificationOutcome = withContext(Dispatchers.IO) {
        val settings = getApiSettings()
        val start = System.currentTimeMillis()

        if (useExternalApi && mode == VerificationMode.STANDALONE) {
            when (val apiRes = apiClient.verifySignature(sampleBitmap, filename, settings)) {
                is ApiResponse.Success -> {
                    val pred = apiRes.data
                    return@withContext VerificationOutcome.Success(
                        VerificationProcessResult(
                            verdict = pred.verdict,
                            confidence = 0f,
                            biometrics = SignatureBiometrics(),
                            diffBitmap = null,
                            sourceLabel = "FastAPI SVM (80 Fitur)",
                            latencyMs = apiRes.latencyMs,
                            rawResponse = pred.rawResponse,
                            filename = pred.filename,
                            totalFeatures = pred.totalFeatures,
                            apiStatus = pred.status,
                            asliProbability = pred.asliProbability,
                            palsuProbability = pred.palsuProbability,
                            hasConfidenceMetrics = false
                        )
                    )
                }
                is ApiResponse.Error -> {
                    if (!settings.fallbackToLocalEngine) {
                        return@withContext VerificationOutcome.Failure(apiRes.message)
                    }
                    // Optional local fallback only if explicitly enabled by user in settings
                }
            }
        }

        // On-Device Computer Vision & Biometric Pipeline (for 2-photo comparison or explicit offline fallback)
        if (mode == VerificationMode.COMPARISON && referenceBitmap != null) {
            val (verdict, biometrics, diff) = biometricEngine.compareSignatures(
                sampleBitmap,
                referenceBitmap,
                settings.thresholdPercent
            )
            val elapsed = System.currentTimeMillis() - start
            VerificationOutcome.Success(
                VerificationProcessResult(
                    verdict = verdict,
                    confidence = biometrics.overallScore,
                    biometrics = biometrics,
                    diffBitmap = diff,
                    sourceLabel = "Engine Biometrik Lokal",
                    latencyMs = elapsed,
                    filename = filename,
                    hasConfidenceMetrics = true
                )
            )
        } else {
            val (verdict, biometrics) = biometricEngine.analyzeSingle(sampleBitmap)
            val elapsed = System.currentTimeMillis() - start
            VerificationOutcome.Success(
                VerificationProcessResult(
                    verdict = verdict,
                    confidence = biometrics.overallScore,
                    biometrics = biometrics,
                    diffBitmap = null,
                    sourceLabel = "Engine Biometrik Lokal (Cadangan Offline)",
                    latencyMs = elapsed,
                    filename = filename,
                    hasConfidenceMetrics = true
                )
            )
        }
    }

    suspend fun saveBitmapToInternalStorage(bitmap: Bitmap, prefix: String = "sig"): String = withContext(Dispatchers.IO) {
        val filename = "${prefix}_${UUID.randomUUID()}.png"
        val file = File(context.filesDir, filename)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        Uri.fromFile(file).toString()
    }

    suspend fun loadBitmapFromUri(uriString: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                BitmapFactory.decodeFile(uri.path)
            } else {
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                }
            }
        }.getOrNull()
    }

    suspend fun seedInitialDataIfEmpty() = withContext(Dispatchers.IO) {
        // Keep history free of synthetic API predictions; only real verification results are stored.
        if (!prefs.getBoolean("has_seeded_initial_v3", false)) {
            prefs.edit().putBoolean("has_seeded_initial_v3", true).apply()
        }
    }

    fun createSyntheticSignatureBitmap(isGenuine: Boolean): Bitmap {
        val width = 400
        val height = 240
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Clean white/transparent background
        canvas.drawColor(android.graphics.Color.TRANSPARENT)

        val paint = Paint().apply {
            color = android.graphics.Color.rgb(20, 30, 60)
            strokeWidth = if (isGenuine) 5.5f else 4.0f
            style = Paint.Style.STROKE
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val path = Path()
        if (isGenuine) {
            // Smooth, fluid calligraphic loops
            path.moveTo(60f, 150f)
            path.cubicTo(90f, 60f, 130f, 70f, 160f, 140f)
            path.cubicTo(180f, 190f, 210f, 80f, 250f, 130f)
            path.cubicTo(270f, 150f, 310f, 110f, 340f, 140f)
            // Signature underline swoop
            path.moveTo(80f, 175f)
            path.quadTo(200f, 195f, 350f, 160f)
        } else {
            // Trembling hesitation, angular jagged lines typical of forgery
            path.moveTo(60f, 150f)
            path.lineTo(75f, 120f)
            path.lineTo(95f, 80f)
            path.lineTo(110f, 130f)
            path.lineTo(135f, 110f)
            path.lineTo(170f, 170f)
            path.lineTo(195f, 100f)
            path.lineTo(235f, 140f)
            path.lineTo(280f, 135f)
            path.lineTo(330f, 160f)
            // Ragged disjoint underline
            path.moveTo(80f, 185f)
            path.lineTo(180f, 180f)
            path.lineTo(260f, 195f)
            path.lineTo(340f, 175f)
        }

        canvas.drawPath(path, paint)
        return bitmap
    }
}
