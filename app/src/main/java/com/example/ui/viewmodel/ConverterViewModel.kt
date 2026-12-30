package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.engine.DocumentRepository
import com.example.data.local.ConversionJobEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.PreferencesRepository
import com.example.data.model.ConversionOptions
import com.example.data.model.ConversionResult
import com.example.data.model.DocumentFormat
import com.example.data.model.ExportPageSize
import com.example.data.model.ExportTypography
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ConversionUiStatus {
    data object Idle : ConversionUiStatus
    data object Converting : ConversionUiStatus
    data class Completed(val result: ConversionResult) : ConversionUiStatus
    data class Failed(val message: String) : ConversionUiStatus
}

data class ConverterUiState(
    val documents: List<DocumentEntity> = emptyList(),
    val selectedDocument: DocumentEntity? = null,
    val options: ConversionOptions = ConversionOptions(),
    val recentJobs: List<ConversionJobEntity> = emptyList(),
    val status: ConversionUiStatus = ConversionUiStatus.Idle,
    val feedbackMessage: String? = null,
)

class ConverterViewModel(
    private val repository: DocumentRepository,
    private val preferencesRepository: PreferencesRepository,
    initialDocId: Long? = null,
) : ViewModel() {

    private val _selectedDocId = MutableStateFlow<Long?>(initialDocId)
    private val _options = MutableStateFlow(ConversionOptions())
    private val _status = MutableStateFlow<ConversionUiStatus>(ConversionUiStatus.Idle)
    private val _feedback = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            _options.value = _options.value.copy(
                pageSize = prefs.defaultPageSize,
                typography = prefs.defaultTypography,
            )
        }
    }

    val uiState: StateFlow<ConverterUiState> = combine(
        repository.observeAllDocuments(),
        _selectedDocId,
        _options,
        repository.observeRecentConversions(),
        _status,
    ) { docs, selectedId, options, jobs, status ->
        val selected = docs.firstOrNull { it.id == selectedId } ?: docs.firstOrNull()
        val effectiveTarget = if (selected != null && options.targetFormat == selected.docFormat) {
            DocumentFormat.exportTargets.firstOrNull { it != selected.docFormat } ?: options.targetFormat
        } else {
            options.targetFormat
        }
        ConverterUiState(
            documents = docs,
            selectedDocument = selected,
            options = options.copy(targetFormat = effectiveTarget),
            recentJobs = jobs,
            status = status,
            feedbackMessage = _feedback.value,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ConverterUiState(),
    )

    fun selectDocument(docId: Long) {
        _selectedDocId.value = docId
        _status.value = ConversionUiStatus.Idle
    }

    fun selectTargetFormat(format: DocumentFormat) {
        _options.value = _options.value.copy(targetFormat = format)
    }

    fun selectPageSize(size: ExportPageSize) {
        _options.value = _options.value.copy(pageSize = size)
    }

    fun selectTypography(typography: ExportTypography) {
        _options.value = _options.value.copy(typography = typography)
    }

    fun setFontScale(scale: Float) {
        _options.value = _options.value.copy(fontScale = scale.coerceIn(0.8f, 1.35f))
    }

    fun setIncludeHeader(include: Boolean) {
        _options.value = _options.value.copy(includeHeader = include)
    }

    fun setIncludePageNumbers(include: Boolean) {
        _options.value = _options.value.copy(includePageNumbers = include)
    }

    fun setSaveToLibrary(save: Boolean) {
        _options.value = _options.value.copy(saveToLibrary = save)
    }

    fun convertSelected() {
        val current = uiState.value
        val doc = current.selectedDocument ?: return
        viewModelScope.launch {
            _status.value = ConversionUiStatus.Converting
            repository.convertDocument(doc, current.options)
                .onSuccess { result ->
                    _status.value = ConversionUiStatus.Completed(result)
                }
                .onFailure { err ->
                    _status.value = ConversionUiStatus.Failed(
                        err.message ?: "Conversion failed. Please try another format."
                    )
                }
        }
    }

    fun saveConvertedCopyToUri(path: String, destinationUri: Uri, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            repository.writeFileToUri(path, destinationUri)
                .onSuccess { onDone(true, "Saved copy to device") }
                .onFailure { err -> onDone(false, err.message ?: "Could not save file") }
        }
    }

    fun createShareIntentForResult(result: ConversionResult): Intent? =
        repository.createShareIntent(
            filePath = result.outputPath,
            mimeType = result.targetFormat.mimeType,
            title = result.fileName,
        )

    fun createShareIntentForJob(job: ConversionJobEntity): Intent? =
        repository.createShareIntent(
            filePath = job.outputPath,
            mimeType = DocumentFormat.fromStorage(job.targetFormat).mimeType,
            title = job.outputFileName,
        )

    fun dismissStatus() {
        _status.value = ConversionUiStatus.Idle
    }

    fun deleteJob(id: Long) {
        viewModelScope.launch {
            repository.deleteConversionJob(id)
        }
    }

    companion object {
        fun factory(
            repository: DocumentRepository,
            preferencesRepository: PreferencesRepository,
            initialDocId: Long? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ConverterViewModel(repository, preferencesRepository, initialDocId) as T
            }
    }
}
