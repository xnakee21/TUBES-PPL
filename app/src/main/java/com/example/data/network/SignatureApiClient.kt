package com.example.data.network

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.example.data.model.ApiSettings
import com.example.data.model.SignaturePredictResponse
import com.example.data.model.VerificationVerdict
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed class ApiResponse<out T> {
    data class Success<out T>(val data: T, val latencyMs: Long) : ApiResponse<T>()
    data class Error(val message: String, val latencyMs: Long = 0) : ApiResponse<Nothing>()
}

data class ApiPredictionResult(
    val verdict: VerificationVerdict,
    val status: String,
    val prediction: String,
    val originalLabel: String,
    val asliProbability: Double?,
    val palsuProbability: Double?,
    val filename: String,
    val totalFeatures: Int,
    val rawResponse: String
)

class SignatureApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val moshi: Moshi = Moshi.Builder().build()
) {
    private val predictAdapter = moshi.adapter(SignaturePredictResponse::class.java)

    suspend fun testConnection(settings: ApiSettings): ApiResponse<String> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val healthUrl = buildHealthUrl(settings.endpointUrl)
            ?: return@withContext ApiResponse.Error("Gagal terhubung: URL endpoint API tidak valid.")

        try {
            val request = Request.Builder()
                .url(healthUrl)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - start
                if (response.isSuccessful) {
                    ApiResponse.Success("API Online", elapsed)
                } else {
                    ApiResponse.Error("API Offline (HTTP ${response.code})", elapsed)
                }
            }
        } catch (e: SocketTimeoutException) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Gagal terhubung: Waktu koneksi habis (timeout)", elapsed)
        } catch (e: UnknownHostException) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Gagal terhubung: Server tidak ditemukan / tidak ada internet", elapsed)
        } catch (e: ConnectException) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Gagal terhubung: Koneksi ditolak oleh server", elapsed)
        } catch (e: IOException) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Gagal terhubung: ${e.localizedMessage ?: "Kesalahan jaringan"}", elapsed)
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Gagal terhubung: ${e.localizedMessage ?: "Kesalahan tidak diketahui"}", elapsed)
        }
    }

    suspend fun verifySignature(
        sampleBitmap: Bitmap,
        filename: String = "signature.png",
        settings: ApiSettings
    ): ApiResponse<ApiPredictionResult> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()

        if (sampleBitmap.isRecycled || sampleBitmap.width <= 0 || sampleBitmap.height <= 0) {
            return@withContext ApiResponse.Error("Gambar tanda tangan kosong atau tidak valid.")
        }

        val predictUrl = buildPredictUrl(settings.endpointUrl)
            ?: return@withContext ApiResponse.Error("URL endpoint API tidak valid.")

        try {
            val (safeFilename, mediaType, imageBytes) = encodeBitmapForUpload(sampleBitmap, filename)
            if (imageBytes.isEmpty()) {
                return@withContext ApiResponse.Error("Format gambar tidak didukung atau gagal mengonversi gambar.")
            }

            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    safeFilename,
                    imageBytes.toRequestBody(mediaType.toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url(predictUrl)
                .post(multipartBody)
                .build()

            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - start
                val responseBody = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    val errorMsg = when (response.code) {
                        400, 415, 422 -> "Format gambar tidak didukung atau ditolak server (HTTP ${response.code})."
                        404 -> "Endpoint API /predict tidak ditemukan (HTTP 404)."
                        in 500..599 -> "Server error (HTTP ${response.code}). Silakan coba beberapa saat lagi."
                        else -> "Server merespons error HTTP ${response.code}: ${responseBody.ifBlank { response.message }}"
                    }
                    return@withContext ApiResponse.Error(errorMsg, elapsed)
                }

                when (val parsed = parseFastApiResponse(responseBody, safeFilename)) {
                    is ParseOutcome.Valid -> ApiResponse.Success(parsed.result, elapsed)
                    is ParseOutcome.Invalid -> ApiResponse.Error(parsed.errorMessage, elapsed)
                }
            }
        } catch (e: SocketTimeoutException) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Timeout: Server API terlalu lama merespons. Coba lagi.", elapsed)
        } catch (e: UnknownHostException) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Koneksi terputus: Tidak dapat menjangkau server API. Periksa koneksi internet.", elapsed)
        } catch (e: ConnectException) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Gagal terhubung ke server API. Pastikan koneksi internet aktif.", elapsed)
        } catch (e: IOException) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Koneksi jaringan bermasalah: ${e.localizedMessage ?: "IO Error"}", elapsed)
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            ApiResponse.Error("Terjadi kesalahan saat memanggil API: ${e.localizedMessage ?: "Unknown error"}", elapsed)
        }
    }

    internal sealed class ParseOutcome {
        data class Valid(val result: ApiPredictionResult) : ParseOutcome()
        data class Invalid(val errorMessage: String) : ParseOutcome()
    }

    internal fun parseFastApiResponse(rawJson: String, fallbackFilename: String): ParseOutcome {
        if (rawJson.isBlank()) {
            return ParseOutcome.Invalid("Respons server kosong.")
        }

        val parsedDto = try {
            predictAdapter.fromJson(rawJson)
        } catch (_: Exception) {
            null
        } ?: return ParseOutcome.Invalid("Format respons server bukan JSON yang valid.")

        val status = parsedDto.status.orEmpty().trim()
        if (!status.equals("success", ignoreCase = true)) {
            val serverDetail = parsedDto.detail?.takeIf { it.isNotBlank() }
                ?: parsedDto.message?.takeIf { it.isNotBlank() }
                ?: ""
            val detailSuffix = if (serverDetail.isNotBlank()) " ($serverDetail)" else ""
            return ParseOutcome.Invalid("Respons API gagal: status='${status.ifBlank { "kosong" }}'$detailSuffix")
        }

        // Prioritize prediction first, then original_label. Never treat "status" as verdict.
        val predictionRaw = parsedDto.prediction.orEmpty().trim()
        val originalLabelRaw = parsedDto.original_label.orEmpty().trim()
        val effectiveLabel = predictionRaw.ifBlank { originalLabelRaw }

        val verdict = when (effectiveLabel.lowercase()) {
            "asli" -> VerificationVerdict.ASLI
            "palsu" -> VerificationVerdict.PALSU
            else -> return ParseOutcome.Invalid(
                "Hasil prediksi API tidak sesuai: '${effectiveLabel.ifBlank { "kosong" }}' (harus 'Asli' atau 'Palsu')."
            )
        }

        val totalFeatures = parsedDto.total_features ?: -1
        if (totalFeatures != 80) {
            return ParseOutcome.Invalid(
                "Jumlah fitur model tidak sesuai: $totalFeatures (diharapkan 80)."
            )
        }

        val responseFilename = parsedDto.filename.orEmpty().trim().ifBlank { fallbackFilename }
        val normalizedPrediction = if (verdict == VerificationVerdict.ASLI) "Asli" else "Palsu"
        val normalizedOriginal = originalLabelRaw.ifBlank { normalizedPrediction.lowercase() }

        val validAsliProb = parsedDto.asli_probability?.takeIf { !it.isNaN() && !it.isInfinite() && it in 0.0..100.0 }
        val validPalsuProb = parsedDto.palsu_probability?.takeIf { !it.isNaN() && !it.isInfinite() && it in 0.0..100.0 }

        return ParseOutcome.Valid(
            ApiPredictionResult(
                verdict = verdict,
                status = status,
                prediction = predictionRaw.ifBlank { normalizedPrediction },
                originalLabel = normalizedOriginal,
                asliProbability = validAsliProb,
                palsuProbability = validPalsuProb,
                filename = responseFilename,
                totalFeatures = totalFeatures,
                rawResponse = rawJson
            )
        )
    }

    private fun encodeBitmapForUpload(bitmap: Bitmap, originalFilename: String): Triple<String, String, ByteArray> {
        val lowerName = originalFilename.trim().lowercase()
        val useJpeg = lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")
        val baseName = originalFilename.trim().ifBlank { "signature.png" }
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .ifBlank { "signature.png" }

        val stream = ByteArrayOutputStream()
        return if (useJpeg) {
            val safeName = if (baseName.endsWith(".jpg", true) || baseName.endsWith(".jpeg", true)) {
                baseName
            } else {
                "${baseName.substringBeforeLast('.')}.jpg"
            }
            val rgbBitmap = if (bitmap.hasAlpha()) {
                Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).apply {
                    val canvas = Canvas(this)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(bitmap, 0f, 0f, null)
                }
            } else {
                bitmap
            }
            val compressed = rgbBitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
            if (rgbBitmap !== bitmap) rgbBitmap.recycle()
            if (!compressed) Triple(safeName, "image/jpeg", ByteArray(0))
            else Triple(safeName, "image/jpeg", stream.toByteArray())
        } else {
            val safeName = if (baseName.endsWith(".png", true)) {
                baseName
            } else {
                "${baseName.substringBeforeLast('.')}.png"
            }
            val compressed = bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            if (!compressed) Triple(safeName, "image/png", ByteArray(0))
            else Triple(safeName, "image/png", stream.toByteArray())
        }
    }

    fun buildPredictUrl(rawUrl: String): HttpUrl? {
        val candidate = rawUrl.trim().ifBlank { ApiSettings.DEFAULT_PREDICT_URL }
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        val path = parsed.encodedPath
        return when {
            path.isBlank() || path == "/" -> parsed.newBuilder().encodedPath("/predict").build()
            path.endsWith("/health", ignoreCase = true) -> {
                parsed.newBuilder().encodedPath(path.removeSuffix("/health").removeSuffix("/HEALTH") + "/predict").build()
            }
            else -> parsed
        }
    }

    fun buildHealthUrl(rawUrl: String): HttpUrl? {
        val candidate = rawUrl.trim().ifBlank { ApiSettings.DEFAULT_PREDICT_URL }
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        val path = parsed.encodedPath
        return when {
            path.isBlank() || path == "/" -> parsed.newBuilder().encodedPath("/health").build()
            path.endsWith("/predict", ignoreCase = true) -> {
                val base = path.dropLast("/predict".length)
                parsed.newBuilder().encodedPath("$base/health").build()
            }
            path.endsWith("/predict/", ignoreCase = true) -> {
                val base = path.dropLast("/predict/".length)
                parsed.newBuilder().encodedPath("$base/health").build()
            }
            path.endsWith("/health", ignoreCase = true) -> parsed
            else -> parsed.newBuilder().encodedPath("/health").build()
        }
    }
}
