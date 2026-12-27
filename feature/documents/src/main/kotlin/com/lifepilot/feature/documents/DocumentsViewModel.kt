package com.lifepilot.feature.documents

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.domain.knowledge.Document
import com.lifepilot.domain.knowledge.DocumentReadError
import com.lifepilot.domain.knowledge.DocumentReadException
import com.lifepilot.domain.knowledge.DocumentRepository
import com.lifepilot.domain.knowledge.DocumentTextReader
import com.lifepilot.domain.knowledge.KnowledgeSearch
import com.lifepilot.domain.knowledge.SearchHit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Search results for one query; [hits] is null while searching. */
data class SearchState(val query: String, val hits: List<SearchHit>?)

sealed interface DocumentsEvent {
    data class Added(val title: String, val id: Long) : DocumentsEvent
    data class Failed(val error: DocumentReadError) : DocumentsEvent
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class DocumentsViewModel @Inject constructor(
    private val repository: DocumentRepository,
    private val reader: DocumentTextReader,
    private val search: KnowledgeSearch,
    private val saved: SavedStateHandle,
) : ViewModel() {

    val query: StateFlow<String> = saved.getStateFlow(KEY_QUERY, "")

    val documents: StateFlow<List<Document>?> = repository.observeDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Searches again when the query or any document changes. */
    val results: StateFlow<SearchState?> = combine(query.debounce(SEARCH_DELAY_MS), repository.observeDocuments()) { q, _ -> q.trim() }
        .flatMapLatest { q ->
            if (q.isEmpty()) {
                flow<SearchState?> { emit(null) }
            } else {
                flow<SearchState?> {
                    emit(SearchState(q, null))
                    emit(SearchState(q, search.search(q)))
                }.flowOn(Dispatchers.Default) // ranking is CPU work; keep it off the main thread
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val events = Channel<DocumentsEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    fun setQuery(value: String) {
        saved[KEY_QUERY] = value.take(MAX_QUERY)
    }

    fun import(uri: String) {
        if (_importing.value) return
        _importing.value = true
        viewModelScope.launch {
            try {
                val doc = reader.read(uri)
                val id = repository.add(doc)
                events.send(DocumentsEvent.Added(doc.title, id))
            } catch (e: DocumentReadException) {
                events.send(DocumentsEvent.Failed(e.error))
            } finally {
                _importing.value = false
            }
        }
    }

    private companion object {
        const val KEY_QUERY = "query"
        const val SEARCH_DELAY_MS = 250L
        const val MAX_QUERY = 200
    }
}
