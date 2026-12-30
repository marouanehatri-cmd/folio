package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.engine.DocumentRepository
import com.example.data.local.DocumentEntity
import com.example.data.model.LibraryFilter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class SearchUiState(
    val query: String = "",
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val results: List<DocumentEntity> = emptyList(),
    val totalIndexedCount: Int = 0,
    val hasSearched: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val repository: DocumentRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _filter = MutableStateFlow(LibraryFilter.ALL)

    private val debouncedResults = _query
        .debounce(120L)
        .flatMapLatest { q -> repository.searchDocuments(q) }

    val uiState: StateFlow<SearchUiState> = combine(
        _query,
        _filter,
        debouncedResults,
        repository.observeDocumentCount(),
    ) { query, filter, matches, totalCount ->
        val filtered = matches.filter { doc ->
            when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.PINNED -> doc.isPinned
                else -> doc.docFormat.filterGroup == filter
            }
        }
        SearchUiState(
            query = query,
            activeFilter = filter,
            results = filtered,
            totalIndexedCount = totalCount,
            hasSearched = query.trim().isNotEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchUiState(),
    )

    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }

    fun selectFilter(filter: LibraryFilter) {
        _filter.value = filter
    }

    fun clearQuery() {
        _query.value = ""
    }

    companion object {
        fun factory(repository: DocumentRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SearchViewModel(repository) as T
            }
    }
}
