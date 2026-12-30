package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.engine.DocumentRepository
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentFormat
import com.example.data.model.LibraryFilter
import com.example.data.model.OperationState
import com.example.data.model.SortOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class LibraryUiState(
    val allDocuments: List<DocumentEntity> = emptyList(),
    val filteredDocuments: List<DocumentEntity> = emptyList(),
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val sortOrder: SortOrder = SortOrder.RECENT,
    val totalCount: Int = 0,
    val totalStorageBytes: Long = 0L,
    val operationState: OperationState = OperationState.Idle,
    val lastDeleted: DocumentEntity? = null,
)

class LibraryViewModel(
    private val repository: DocumentRepository,
) : ViewModel() {

    private val _activeFilter = MutableStateFlow(LibraryFilter.ALL)
    private val _sortOrder = MutableStateFlow(SortOrder.RECENT)
    private val _operationState = MutableStateFlow<OperationState>(OperationState.Idle)
    private val _lastDeleted = MutableStateFlow<DocumentEntity?>(null)

    val operationState: StateFlow<OperationState> = _operationState.asStateFlow()

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.observeAllDocuments(),
        _activeFilter,
        _sortOrder,
        _operationState,
        _lastDeleted,
    ) { docs, filter, sort, opState, deleted ->
        val filtered = docs.filter { doc ->
            when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.PINNED -> doc.isPinned
                else -> doc.docFormat.filterGroup == filter
            }
        }
        val sorted = when (sort) {
            SortOrder.RECENT -> filtered.sortedWith(
                compareByDescending<DocumentEntity> { it.isPinned }.thenByDescending { it.modifiedAt }
            )
            SortOrder.TITLE -> filtered.sortedWith(
                compareByDescending<DocumentEntity> { it.isPinned }.thenBy { it.title.lowercase() }
            )
            SortOrder.SIZE -> filtered.sortedWith(
                compareByDescending<DocumentEntity> { it.isPinned }.thenByDescending { it.sizeBytes }
            )
            SortOrder.FORMAT -> filtered.sortedWith(
                compareByDescending<DocumentEntity> { it.isPinned }
                    .thenBy { it.docFormat.shortBadge }
                    .thenByDescending { it.modifiedAt }
            )
        }
        LibraryUiState(
            allDocuments = docs,
            filteredDocuments = sorted,
            activeFilter = filter,
            sortOrder = sort,
            totalCount = docs.size,
            totalStorageBytes = docs.sumOf { it.sizeBytes },
            operationState = opState,
            lastDeleted = deleted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState(),
    )

    fun selectFilter(filter: LibraryFilter) {
        _activeFilter.value = filter
    }

    fun selectSort(sort: SortOrder) {
        _sortOrder.value = sort
    }

    fun clearOperationState() {
        _operationState.value = OperationState.Idle
    }

    fun importUris(uris: List<Uri>, onSingleImported: ((Long) -> Unit)? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _operationState.value = OperationState.Processing(
                if (uris.size == 1) "Reading & indexing document…" else "Importing ${uris.size} documents…"
            )
            var successCount = 0
            var lastId: Long? = null
            var lastError: String? = null
            for (uri in uris) {
                val res = repository.importFromUri(uri)
                res.onSuccess { entity ->
                    successCount++
                    lastId = entity.id
                }.onFailure { err ->
                    lastError = err.message ?: "Could not read file."
                }
            }
            if (successCount > 0) {
                val msg = if (successCount == 1) "Document imported and indexed" else "Imported $successCount documents"
                _operationState.value = OperationState.Success(msg, documentId = lastId)
                if (uris.size == 1 && lastId != null) {
                    onSingleImported?.invoke(lastId)
                }
            } else {
                _operationState.value = OperationState.Error(lastError ?: "Could not import selected file.")
            }
        }
    }

    fun importScannedFile(file: File, onImported: (Long) -> Unit) {
        viewModelScope.launch {
            _operationState.value = OperationState.Processing("Running on-device text scan (OCR)…")
            repository.importScannedImageFile(file)
                .onSuccess { entity ->
                    val msg = if (entity.plainText.isBlank()) {
                        "Image saved — no printed text detected"
                    } else {
                        "Scanned ${entity.wordCount} words offline"
                    }
                    _operationState.value = OperationState.Success(msg, entity.id)
                    onImported(entity.id)
                }
                .onFailure { err ->
                    _operationState.value = OperationState.Error(err.message ?: "OCR scan failed.")
                }
        }
    }

    fun importImageUriForOcr(uri: Uri, onImported: (Long) -> Unit) {
        viewModelScope.launch {
            _operationState.value = OperationState.Processing("Scanning text from image…")
            repository.importFromUri(uri)
                .onSuccess { entity ->
                    val msg = if (entity.plainText.isBlank()) {
                        "Photo imported — no printed text detected"
                    } else {
                        "Scanned ${entity.wordCount} words offline"
                    }
                    _operationState.value = OperationState.Success(msg, entity.id)
                    onImported(entity.id)
                }
                .onFailure { err ->
                    _operationState.value = OperationState.Error(err.message ?: "Could not scan image.")
                }
        }
    }

    fun createNewDocument(
        title: String,
        format: DocumentFormat,
        template: String,
        onCreated: (Long) -> Unit,
    ) {
        viewModelScope.launch {
            val id = repository.createNewDocument(title, format, template)
            onCreated(id)
        }
    }

    fun togglePin(doc: DocumentEntity) {
        viewModelScope.launch {
            repository.setPinned(doc.id, !doc.isPinned)
        }
    }

    fun renameDocument(doc: DocumentEntity, newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(doc.id, newTitle)
            _operationState.value = OperationState.Success("Renamed document")
        }
    }

    fun deleteDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            _lastDeleted.value = doc
            repository.deleteDocument(doc, deleteBackingFile = false)
            _operationState.value = OperationState.Success("Deleted “${doc.title}”")
        }
    }

    fun undoDelete() {
        val doc = _lastDeleted.value ?: return
        viewModelScope.launch {
            repository.restoreDocument(doc)
            _lastDeleted.value = null
            _operationState.value = OperationState.Idle
        }
    }

    suspend fun buildShareIntent(doc: DocumentEntity): Intent? = repository.shareDocument(doc)

    fun createCameraCaptureTarget() = repository.createCameraCaptureTarget()

    companion object {
        fun factory(repository: DocumentRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LibraryViewModel(repository) as T
            }
    }
}
