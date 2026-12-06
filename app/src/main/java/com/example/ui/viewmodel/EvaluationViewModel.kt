package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.evaluation.AndroidDatasetEvaluationRunner
import com.example.data.evaluation.BiometricEvaluationReport
import com.example.data.evaluation.DatasetDiscoveryResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed class EvaluationUiState {
    object Idle : EvaluationUiState()
    object ScanningDataset : EvaluationUiState()
    data class Running(
        val processedPairs: Int,
        val totalPairs: Int,
        val currentFile: String
    ) : EvaluationUiState()
    data class Completed(
        val report: BiometricEvaluationReport,
        val csvFile: File?
    ) : EvaluationUiState()
    data class DatasetMissing(
        val checkedLocations: List<String>
    ) : EvaluationUiState()
    data class Error(
        val message: String
    ) : EvaluationUiState()
}

class EvaluationViewModel(application: Application) : AndroidViewModel(application) {

    private val runner = AndroidDatasetEvaluationRunner(application)

    private val _uiState = MutableStateFlow<EvaluationUiState>(EvaluationUiState.Idle)
    val uiState: StateFlow<EvaluationUiState> = _uiState.asStateFlow()

    private val _selectedTreeUri = MutableStateFlow<Uri?>(null)
    val selectedTreeUri: StateFlow<Uri?> = _selectedTreeUri.asStateFlow()

    private val _exportStatusMessage = MutableStateFlow<String?>(null)
    val exportStatusMessage: StateFlow<String?> = _exportStatusMessage.asStateFlow()

    private var evaluationJob: Job? = null

    fun setSelectedDatasetUri(uri: Uri?) {
        if (uri != null) {
            runCatching {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        _selectedTreeUri.value = uri
        _exportStatusMessage.value = null
    }

    fun startEvaluation() {
        if (evaluationJob?.isActive == true) return
        _exportStatusMessage.value = null

        evaluationJob = viewModelScope.launch {
            _uiState.value = EvaluationUiState.ScanningDataset
            try {
                when (val discovery = runner.discoverDataset(_selectedTreeUri.value)) {
                    is DatasetDiscoveryResult.NotFound -> {
                        _uiState.value = EvaluationUiState.DatasetMissing(discovery.checkedLocations)
                    }
                    is DatasetDiscoveryResult.Found -> {
                        val dataset = discovery.dataset
                        _uiState.value = EvaluationUiState.Running(
                            processedPairs = 0,
                            totalPairs = dataset.pairs.size,
                            currentFile = "Mempersiapkan dataset..."
                        )
                        val report = runner.runEvaluation(dataset) { processed, total, current ->
                            _uiState.value = EvaluationUiState.Running(
                                processedPairs = processed,
                                totalPairs = total,
                                currentFile = current
                            )
                        }
                        val csvFile = runCatching { runner.saveReportCsv(report) }.getOrNull()
                        _uiState.value = EvaluationUiState.Completed(
                            report = report,
                            csvFile = csvFile
                        )
                    }
                }
            } catch (ce: CancellationException) {
                _uiState.value = EvaluationUiState.Idle
                throw ce
            } catch (e: Exception) {
                _uiState.value = EvaluationUiState.Error(
                    "Gagal menjalankan evaluasi: ${e.localizedMessage ?: "Kesalahan tidak diketahui"}"
                )
            }
        }
    }

    fun cancelEvaluation() {
        evaluationJob?.cancel()
        evaluationJob = null
        _uiState.value = EvaluationUiState.Idle
    }

    fun exportAndShareCsv(shareContext: android.content.Context) {
        val completed = _uiState.value as? EvaluationUiState.Completed ?: return
        viewModelScope.launch {
            try {
                val file = completed.csvFile?.takeIf { it.exists() } ?: runner.saveReportCsv(completed.report)
                _uiState.value = completed.copy(csvFile = file)
                runner.shareCsvFile(shareContext, file)
                _exportStatusMessage.value = "File CSV tersimpan (${file.name})"
            } catch (e: Exception) {
                _exportStatusMessage.value = "Gagal mengekspor CSV: ${e.localizedMessage ?: "Unknown"}"
            }
        }
    }

    fun clearExportStatus() {
        _exportStatusMessage.value = null
    }
}
