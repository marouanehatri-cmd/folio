package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.engine.DocumentRepository
import com.example.data.local.DocumentEntity
import com.example.data.local.PreferencesRepository
import com.example.data.model.DocumentFormat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DetailViewMode {
    ORIGINAL,
    SCAN_IMAGE,
    READ,
    EDIT,
    PREVIEW,
}

data class DocumentDetailUiState(
    val document: DocumentEntity? = null,
    val isLoading: Boolean = true,
    val mode: DetailViewMode = DetailViewMode.READ,
    val draftContent: String = "",
    val hasUnsavedChanges: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val saveStatus: String = "Saved",
    val readingFontScale: Float = 1.0f,
    val isBusy: Boolean = false,
    val toastMessage: String? = null,
    val isDeleted: Boolean = false,
)

class DocumentDetailViewModel(
    private val docId: Long,
    private val repository: DocumentRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

    private val _mode = MutableStateFlow(DetailViewMode.READ)
    private val _draftContent = MutableStateFlow("")
    private val _hasUnsavedChanges = MutableStateFlow(false)
    private val _saveStatus = MutableStateFlow("Saved")
    private val _isBusy = MutableStateFlow(false)
    private val _toastMessage = MutableStateFlow<String?>(null)
    private val _isDeleted = MutableStateFlow(false)
    private val _historyVersion = MutableStateFlow(0)

    private var initializedFromDb = false
    private var autoSaveJob: Job? = null
    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()

    private val documentFlow = repository.observeDocumentById(docId)

    val uiState: StateFlow<DocumentDetailUiState> = combine(
        documentFlow,
        _mode,
        _draftContent,
        _hasUnsavedChanges,
        preferencesRepository.preferences,
    ) { doc, mode, draft, dirty, prefs ->
        if (doc != null && !initializedFromDb) {
            initializedFromDb = true
            _draftContent.value = doc.editableContent
            _mode.value = when (doc.docFormat) {
                DocumentFormat.PDF, DocumentFormat.PPTX, DocumentFormat.CSV, DocumentFormat.XLSX -> DetailViewMode.ORIGINAL
                DocumentFormat.IMAGE_OCR -> if (doc.editableContent.isBlank()) DetailViewMode.SCAN_IMAGE else DetailViewMode.READ
                else -> if (doc.editableContent.isBlank()) DetailViewMode.EDIT else DetailViewMode.READ
            }
            if (com.example.data.engine.FileContentDetector.looksLikeRawBinaryText(doc.editableContent) ||
                com.example.data.engine.FileContentDetector.looksLikeRawBinaryText(doc.plainText)
            ) {
                viewModelScope.launch {
                    val repaired = repository.repairCorruptedDocumentIfNeeded(doc)
                    if (repaired.editableContent != _draftContent.value &&
                        !com.example.data.engine.FileContentDetector.looksLikeRawBinaryText(repaired.editableContent)
                    ) {
                        _draftContent.value = repaired.editableContent
                        _hasUnsavedChanges.value = false
                        _saveStatus.value = "Saved"
                        _historyVersion.value++
                    }
                }
            }
        }
        DocumentDetailUiState(
            document = doc,
            isLoading = false,
            mode = mode,
            draftContent = if (initializedFromDb) draft else doc?.editableContent.orEmpty(),
            hasUnsavedChanges = dirty,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            saveStatus = _saveStatus.value,
            readingFontScale = prefs.readingFontScale,
            isBusy = _isBusy.value,
            toastMessage = _toastMessage.value,
            isDeleted = _isDeleted.value,
        )
    }.combine(_historyVersion) { state, _ ->
        state.copy(
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            saveStatus = _saveStatus.value,
            isBusy = _isBusy.value,
            toastMessage = _toastMessage.value,
            isDeleted = _isDeleted.value,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DocumentDetailUiState(isLoading = true),
    )

    val toastEvents: StateFlow<String?> = _toastMessage.asStateFlow()

    fun setMode(mode: DetailViewMode) {
        if (_mode.value == DetailViewMode.EDIT && mode != DetailViewMode.EDIT && _hasUnsavedChanges.value) {
            saveNow()
        }
        _mode.value = mode
    }

    fun updateDraft(newContent: String, pushUndo: Boolean = true) {
        val current = _draftContent.value
        if (newContent == current) return
        if (pushUndo) {
            if (undoStack.size >= 40) undoStack.removeFirst()
            undoStack.addLast(current)
            redoStack.clear()
        }
        _draftContent.value = newContent
        _hasUnsavedChanges.value = true
        _saveStatus.value = "Editing…"
        _historyVersion.value++
        scheduleAutoSave()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _draftContent.value
        redoStack.addLast(current)
        val prev = undoStack.removeLast()
        _draftContent.value = prev
        _hasUnsavedChanges.value = true
        _saveStatus.value = "Editing…"
        _historyVersion.value++
        scheduleAutoSave()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _draftContent.value
        undoStack.addLast(current)
        val next = redoStack.removeLast()
        _draftContent.value = next
        _hasUnsavedChanges.value = true
        _saveStatus.value = "Editing…"
        _historyVersion.value++
        scheduleAutoSave()
    }

    fun replaceAll(findText: String, replaceWith: String): Int {
        if (findText.isEmpty()) return 0
        val current = _draftContent.value
        var count = 0
        var idx = current.indexOf(findText, ignoreCase = true)
        while (idx >= 0) {
            count++
            idx = current.indexOf(findText, idx + findText.length, ignoreCase = true)
        }
        if (count > 0) {
            val updated = current.replace(findText, replaceWith, ignoreCase = true)
            updateDraft(updated, pushUndo = true)
            _toastMessage.value = "Replaced $count occurrence${if (count == 1) "" else "s"}"
            _historyVersion.value++
        } else {
            _toastMessage.value = "No matches found"
            _historyVersion.value++
        }
        return count
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(550L)
            persistContent()
        }
    }

    fun saveNow() {
        autoSaveJob?.cancel()
        viewModelScope.launch {
            persistContent()
            _toastMessage.value = "Saved on device"
            _historyVersion.value++
        }
    }

    private suspend fun persistContent() {
        val text = _draftContent.value
        _saveStatus.value = "Saving…"
        _historyVersion.value++
        repository.saveDocumentContent(docId, text)
        _hasUnsavedChanges.value = false
        _saveStatus.value = "Saved"
        _historyVersion.value++
    }

    fun togglePin() {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            repository.setPinned(doc.id, !doc.isPinned)
        }
    }

    fun rename(newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(docId, newTitle)
            _toastMessage.value = "Title updated"
            _historyVersion.value++
        }
    }

    fun updateTags(tags: String) {
        viewModelScope.launch {
            repository.updateTags(docId, tags)
            _toastMessage.value = "Tags updated"
            _historyVersion.value++
        }
    }

    fun adjustReadingScale(delta: Float) {
        val next = (uiState.value.readingFontScale + delta).coerceIn(0.85f, 1.5f)
        viewModelScope.launch {
            preferencesRepository.setReadingFontScale(next)
        }
    }

    fun rerunOcr() {
        viewModelScope.launch {
            _isBusy.value = true
            _historyVersion.value++
            repository.rerunOcrForDocument(docId)
                .onSuccess { text ->
                    _draftContent.value = text
                    _hasUnsavedChanges.value = false
                    _saveStatus.value = "Saved"
                    _toastMessage.value = "Text extracted via offline OCR"
                }
                .onFailure { err ->
                    _toastMessage.value = err.message ?: "OCR extraction failed."
                }
            _isBusy.value = false
            _historyVersion.value++
        }
    }

    fun exportToUri(format: DocumentFormat, uri: Uri) {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _historyVersion.value++
            val latest = doc.copy(editableContent = _draftContent.value)
            repository.exportDocumentDirectly(latest, format, uri)
                .onSuccess {
                    _toastMessage.value = "Exported as ${format.shortBadge}"
                }
                .onFailure { err ->
                    _toastMessage.value = err.message ?: "Export failed"
                }
            _isBusy.value = false
            _historyVersion.value++
        }
    }

    suspend fun buildShareIntent(): Intent? {
        val doc = uiState.value.document ?: return null
        if (_hasUnsavedChanges.value) persistContent()
        return repository.shareDocument(doc.copy(editableContent = _draftContent.value))
    }

    fun deleteDocument() {
        val doc = uiState.value.document ?: return
        viewModelScope.launch {
            repository.deleteDocument(doc)
            _isDeleted.value = true
            _historyVersion.value++
        }
    }

    fun clearToast() {
        _toastMessage.value = null
        _historyVersion.value++
    }

    override fun onCleared() {
        super.onCleared()
        autoSaveJob?.cancel()
    }

    companion object {
        fun factory(
            docId: Long,
            repository: DocumentRepository,
            preferencesRepository: PreferencesRepository,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    DocumentDetailViewModel(docId, repository, preferencesRepository) as T
            }
    }
}
