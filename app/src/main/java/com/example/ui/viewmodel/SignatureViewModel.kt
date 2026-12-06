package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ApiSettings
import com.example.data.model.VerificationMode
import com.example.data.model.VerificationRecord
import com.example.data.model.VerificationVerdict
import com.example.data.network.ApiResponse
import com.example.data.repository.SignatureRepository
import com.example.data.repository.VerificationOutcome
import com.example.data.repository.VerificationProcessResult
import com.example.util.ImageProcessorUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed class VerificationState {
    object Idle : VerificationState()
    data class Processing(val progressMessage: String) : VerificationState()
    data class Completed(val result: VerificationProcessResult) : VerificationState()
    data class Failed(val error: String) : VerificationState()
}

data class BatchSignatureItem(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val bitmap: Bitmap,
    val result: VerificationProcessResult? = null,
    val errorMessage: String? = null,
    val isProcessing: Boolean = false
)

class SignatureViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SignatureRepository(application)

    val allRecords: StateFlow<List<VerificationRecord>> = repository.getAllRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Verification Workflow State (Default to direct API/AI standalone detection without vault)
    private val _verificationMode = MutableStateFlow(VerificationMode.STANDALONE)
    val verificationMode: StateFlow<VerificationMode> = _verificationMode.asStateFlow()

    private val _sampleBitmap = MutableStateFlow<Bitmap?>(null)
    val sampleBitmap: StateFlow<Bitmap?> = _sampleBitmap.asStateFlow()

    private val _sampleFilename = MutableStateFlow("signature.png")
    val sampleFilename: StateFlow<String> = _sampleFilename.asStateFlow()

    private val _referenceBitmap = MutableStateFlow<Bitmap?>(null)
    val referenceBitmap: StateFlow<Bitmap?> = _referenceBitmap.asStateFlow()

    private val _useExternalApi = MutableStateFlow(true)
    val useExternalApi: StateFlow<Boolean> = _useExternalApi.asStateFlow()

    private val _verificationState = MutableStateFlow<VerificationState>(VerificationState.Idle)
    val verificationState: StateFlow<VerificationState> = _verificationState.asStateFlow()

    private val _apiSettings = MutableStateFlow(repository.getApiSettings())
    val apiSettings: StateFlow<ApiSettings> = _apiSettings.asStateFlow()

    private val _inspectionProfile = MutableStateFlow(_apiSettings.value.activeProfile)
    val inspectionProfile: StateFlow<com.example.data.model.InspectionProfile> = _inspectionProfile.asStateFlow()

    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus.asStateFlow()

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi.asStateFlow()

    // History Filters
    private val _historyFilter = MutableStateFlow<VerificationVerdict?>(null)
    val historyFilter: StateFlow<VerificationVerdict?> = _historyFilter.asStateFlow()

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    // Batch Verification State
    private val _batchItems = MutableStateFlow<List<BatchSignatureItem>>(emptyList())
    val batchItems: StateFlow<List<BatchSignatureItem>> = _batchItems.asStateFlow()

    private val _isBatchProcessing = MutableStateFlow(false)
    val isBatchProcessing: StateFlow<Boolean> = _isBatchProcessing.asStateFlow()

    private val _batchProgress = MutableStateFlow(0 to 0)
    val batchProgress: StateFlow<Pair<Int, Int>> = _batchProgress.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedInitialDataIfEmpty()
        }
    }

    fun setInspectionProfile(profile: com.example.data.model.InspectionProfile) {
        _inspectionProfile.value = profile
        val updated = _apiSettings.value.copy(
            activeProfile = profile,
            thresholdPercent = profile.defaultThreshold
        )
        _apiSettings.value = updated
        repository.saveApiSettings(updated)
    }

    fun setVerificationMode(mode: VerificationMode) {
        _verificationMode.value = mode
    }

    fun setSampleBitmap(bitmap: Bitmap?, filename: String? = null) {
        _sampleBitmap.value = bitmap
        if (bitmap == null) {
            _sampleFilename.value = "signature.png"
        } else if (!filename.isNullOrBlank()) {
            _sampleFilename.value = filename
        }
        if (_verificationState.value is VerificationState.Failed) {
            _verificationState.value = VerificationState.Idle
        }
    }

    fun setReferenceBitmap(bitmap: Bitmap?) {
        _referenceBitmap.value = bitmap
        if (_verificationState.value is VerificationState.Failed) {
            _verificationState.value = VerificationState.Idle
        }
    }

    fun clearVerificationError() {
        if (_verificationState.value is VerificationState.Failed) {
            _verificationState.value = VerificationState.Idle
        }
    }

    fun setUseExternalApi(use: Boolean) {
        _useExternalApi.value = use
    }

    fun loadPresetDemoSignatures(asli: Boolean) {
        val sample = repository.createSyntheticSignatureBitmap(isGenuine = asli)
        _sampleBitmap.value = sample
        _sampleFilename.value = if (asli) "demo_asli.png" else "demo_palsu.png"
        if (_verificationMode.value == VerificationMode.COMPARISON && _referenceBitmap.value == null) {
            val ref = repository.createSyntheticSignatureBitmap(isGenuine = true)
            _referenceBitmap.value = ref
        }
    }

    fun resetVerification() {
        _verificationState.value = VerificationState.Idle
        _sampleBitmap.value = null
        _sampleFilename.value = "signature.png"
        _referenceBitmap.value = null
    }

    fun startVerification(
        documentTitle: String = "",
        signerName: String = ""
    ) {
        if (_verificationState.value is VerificationState.Processing) return

        val sample = _sampleBitmap.value
        if (sample == null || sample.isRecycled || sample.width <= 0 || sample.height <= 0) {
            _verificationState.value = VerificationState.Failed("Gambar tanda tangan kosong. Silakan pilih atau gambar tanda tangan terlebih dahulu.")
            return
        }

        val mode = _verificationMode.value
        val ref = _referenceBitmap.value

        if (mode == VerificationMode.COMPARISON && ref == null) {
            _verificationState.value = VerificationState.Failed("Mode bandingkan 2 foto membutuhkan tanda tangan pembanding.")
            return
        }

        val uploadFilename = _sampleFilename.value.ifBlank { "signature.png" }

        viewModelScope.launch {
            _verificationState.value = VerificationState.Processing("Mengirim gambar ke server FastAPI SVM...")

            try {
                when (val outcome = repository.verifySignature(
                    sampleBitmap = sample,
                    referenceBitmap = ref,
                    mode = mode,
                    useExternalApi = _useExternalApi.value,
                    filename = uploadFilename
                )) {
                    is VerificationOutcome.Failure -> {
                        _verificationState.value = VerificationState.Failed(outcome.errorMessage)
                    }
                    is VerificationOutcome.Success -> {
                        val result = outcome.result
                        val sampleUri = repository.saveBitmapToInternalStorage(sample, "sample")
                        val refUri = ref?.let { repository.saveBitmapToInternalStorage(it, "reference") }
                        val resolvedFile = result.filename.ifBlank { uploadFilename }

                        val record = VerificationRecord(
                            documentTitle = documentTitle.ifBlank { resolvedFile },
                            signerName = signerName.ifBlank {
                                if (result.hasConfidenceMetrics) "Pemeriksaan Lokal" else "Model SVM (80 Fitur)"
                            },
                            verdict = result.verdict,
                            confidence = if (result.hasConfidenceMetrics) result.confidence else 0f,
                            mode = mode,
                            sampleImageUri = sampleUri,
                            referenceImageUri = refUri,
                            apiSource = result.sourceLabel,
                            latencyMs = result.latencyMs,
                            notes = result.rawResponse ?: "",
                            filename = resolvedFile,
                            totalFeatures = result.totalFeatures,
                            apiStatus = result.apiStatus,
                            asliProbability = result.asliProbability,
                            palsuProbability = result.palsuProbability,
                            hasConfidenceMetrics = result.hasConfidenceMetrics,
                            strokeContinuity = if (result.hasConfidenceMetrics) result.biometrics.strokeContinuity else 0f,
                            aspectProportionMatch = if (result.hasConfidenceMetrics) result.biometrics.aspectProportionMatch else 0f,
                            pixelDensityConsistency = if (result.hasConfidenceMetrics) result.biometrics.pixelDensityConsistency else 0f,
                            baselineSlope = if (result.hasConfidenceMetrics) result.biometrics.baselineSlope else 0f,
                            structuralSimilarity = if (result.hasConfidenceMetrics) result.biometrics.structuralSimilarity else 0f,
                            smoothnessScore = if (result.hasConfidenceMetrics) result.biometrics.smoothnessScore else 0f,
                            strokeDirectionSimilarity = if (result.hasConfidenceMetrics) result.biometrics.strokeDirectionSimilarity else 0f,
                            slopeSimilarity = if (result.hasConfidenceMetrics) result.biometrics.slopeSimilarity else 0f,
                            slopeDifferenceDeg = if (result.hasConfidenceMetrics) result.biometrics.slopeDifferenceDeg else 0f
                        )
                        repository.saveRecord(record)

                        _verificationState.value = VerificationState.Completed(result)
                    }
                }
            } catch (e: Exception) {
                _verificationState.value = VerificationState.Failed("Terjadi kesalahan proses: ${e.localizedMessage ?: "Unknown"}")
            }
        }
    }

    fun updateApiSettings(settings: ApiSettings) {
        _apiSettings.value = settings.copy(authToken = "")
        repository.saveApiSettings(settings.copy(authToken = ""))
    }

    fun testApiConnection(endpointUrl: String? = null) {
        if (_isTestingApi.value) return
        viewModelScope.launch {
            _isTestingApi.value = true
            _apiTestStatus.value = "Memeriksa /health..."
            if (endpointUrl != null) {
                val current = _apiSettings.value.copy(
                    endpointUrl = endpointUrl.trim().ifBlank { ApiSettings.DEFAULT_PREDICT_URL },
                    authToken = ""
                )
                _apiSettings.value = current
                repository.saveApiSettings(current)
            }
            when (val res = repository.testApiConnection()) {
                is ApiResponse.Success -> {
                    _apiTestStatus.value = "API Online (${res.latencyMs} ms)"
                }
                is ApiResponse.Error -> {
                    _apiTestStatus.value = res.message
                }
            }
            _isTestingApi.value = false
        }
    }

    fun loadGeneralUseCase(useCase: com.example.data.model.GeneralUseCase) {
        val sample = repository.createSyntheticSignatureBitmap(isGenuine = true)
        val ref = repository.createSyntheticSignatureBitmap(isGenuine = true)
        _sampleBitmap.value = sample
        _sampleFilename.value = "usecase_${useCase.name.lowercase()}.png"
        _referenceBitmap.value = ref
        _verificationMode.value = VerificationMode.COMPARISON
    }

    fun getPracticalAdvice(
        verdict: VerificationVerdict,
        confidence: Float,
        profile: com.example.data.model.InspectionProfile
    ): String {
        val pctSuffix = if (confidence > 0f) " (Skor kemiripan ${confidence.toInt()}%)" else ""
        return if (profile == com.example.data.model.InspectionProfile.GENERAL) {
            when (verdict) {
                VerificationVerdict.ASLI ->
                    "Tidak terindikasi pemalsuan$pctSuffix."
                VerificationVerdict.PALSU ->
                    "Terindikasi pemalsuan$pctSuffix. Sebaiknya konfirmasi langsung kepada penandatangan."
                VerificationVerdict.MENCURIGAKAN ->
                    "Perlu pemeriksaan lebih lanjut$pctSuffix. Mintalah foto atau tanda tangan ulang yang lebih jelas."
            }
        } else {
            when (verdict) {
                VerificationVerdict.ASLI ->
                    "Tidak terindikasi pemalsuan$pctSuffix."
                VerificationVerdict.PALSU ->
                    "Terindikasi pemalsuan$pctSuffix. Diperlukan verifikasi dokumen fisik lebih lanjut."
                VerificationVerdict.MENCURIGAKAN ->
                    "Perlu pemeriksaan lebih lanjut$pctSuffix. Lakukan pemeriksaan ulang."
            }
        }
    }

    fun deleteRecord(record: VerificationRecord) {
        viewModelScope.launch {
            repository.deleteRecord(record)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllRecords()
        }
    }

    fun setHistoryFilter(verdict: VerificationVerdict?) {
        _historyFilter.value = verdict
    }

    fun setHistorySearchQuery(query: String) {
        _historySearchQuery.value = query
    }

    fun addBatchBitmaps(items: List<Pair<String, Bitmap>>) {
        val newItems = items.map { (label, bmp) ->
            BatchSignatureItem(label = label, bitmap = bmp)
        }
        _batchItems.value = _batchItems.value + newItems
    }

    fun removeBatchItem(id: String) {
        _batchItems.value = _batchItems.value.filterNot { it.id == id }
    }

    fun clearBatchItems() {
        _batchItems.value = emptyList()
        _batchProgress.value = 0 to 0
    }

    fun startBatchVerification(autoClean: Boolean) {
        val currentList = _batchItems.value
        if (currentList.isEmpty() || _isBatchProcessing.value) return

        viewModelScope.launch {
            _isBatchProcessing.value = true
            val total = currentList.size
            _batchProgress.value = 0 to total

            for (index in currentList.indices) {
                val target = _batchItems.value.getOrNull(index) ?: continue

                _batchItems.value = _batchItems.value.map {
                    if (it.id == target.id) it.copy(isProcessing = true, errorMessage = null) else it
                }

                val processedBitmap = if (autoClean) {
                    ImageProcessorUtil.autoCleanAndEnhance(target.bitmap)
                } else {
                    target.bitmap
                }

                when (val outcome = repository.verifySignature(
                    sampleBitmap = processedBitmap,
                    referenceBitmap = null,
                    mode = VerificationMode.STANDALONE,
                    useExternalApi = _useExternalApi.value,
                    filename = target.label
                )) {
                    is VerificationOutcome.Failure -> {
                        _batchItems.value = _batchItems.value.map {
                            if (it.id == target.id) {
                                it.copy(
                                    bitmap = processedBitmap,
                                    result = null,
                                    errorMessage = outcome.errorMessage,
                                    isProcessing = false
                                )
                            } else it
                        }
                    }
                    is VerificationOutcome.Success -> {
                        val result = outcome.result
                        val resolvedFile = result.filename.ifBlank { target.label }
                        val savedUri = repository.saveBitmapToInternalStorage(processedBitmap, "batch_sample")
                        repository.saveRecord(
                            VerificationRecord(
                                documentTitle = resolvedFile,
                                signerName = "Pemeriksaan Massal",
                                verdict = result.verdict,
                                confidence = if (result.hasConfidenceMetrics) result.confidence else 0f,
                                mode = VerificationMode.STANDALONE,
                                sampleImageUri = savedUri,
                                referenceImageUri = null,
                                apiSource = result.sourceLabel,
                                latencyMs = result.latencyMs,
                                notes = result.rawResponse ?: "",
                                filename = resolvedFile,
                                totalFeatures = result.totalFeatures,
                                apiStatus = result.apiStatus,
                                asliProbability = result.asliProbability,
                                palsuProbability = result.palsuProbability,
                                hasConfidenceMetrics = result.hasConfidenceMetrics,
                                strokeContinuity = if (result.hasConfidenceMetrics) result.biometrics.strokeContinuity else 0f,
                                aspectProportionMatch = if (result.hasConfidenceMetrics) result.biometrics.aspectProportionMatch else 0f,
                                pixelDensityConsistency = if (result.hasConfidenceMetrics) result.biometrics.pixelDensityConsistency else 0f,
                                baselineSlope = if (result.hasConfidenceMetrics) result.biometrics.baselineSlope else 0f,
                                structuralSimilarity = if (result.hasConfidenceMetrics) result.biometrics.structuralSimilarity else 0f,
                                smoothnessScore = if (result.hasConfidenceMetrics) result.biometrics.smoothnessScore else 0f,
                                strokeDirectionSimilarity = if (result.hasConfidenceMetrics) result.biometrics.strokeDirectionSimilarity else 0f,
                                slopeSimilarity = if (result.hasConfidenceMetrics) result.biometrics.slopeSimilarity else 0f,
                                slopeDifferenceDeg = if (result.hasConfidenceMetrics) result.biometrics.slopeDifferenceDeg else 0f
                            )
                        )

                        _batchItems.value = _batchItems.value.map {
                            if (it.id == target.id) {
                                it.copy(bitmap = processedBitmap, result = result, errorMessage = null, isProcessing = false)
                            } else it
                        }
                    }
                }
                _batchProgress.value = (index + 1) to total
            }

            _isBatchProcessing.value = false
        }
    }
}
