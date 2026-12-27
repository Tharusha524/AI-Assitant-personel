package com.lifepilot.feature.documents

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.domain.knowledge.Document
import com.lifepilot.domain.knowledge.DocumentChunk
import com.lifepilot.domain.knowledge.DocumentRepository
import com.lifepilot.domain.knowledge.TextChunker
import com.lifepilot.feature.documents.navigation.DocumentRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One part of the document for reading: its text without the overlap, and its page. */
data class ReadingPart(val chunk: DocumentChunk, val text: String)

data class DocumentDetailState(val document: Document?, val parts: List<ReadingPart>?, val focusChunk: Int?, val deleted: Boolean = false)

@HiltViewModel
class DocumentDetailViewModel @Inject constructor(
    private val repository: DocumentRepository,
    saved: SavedStateHandle,
) : ViewModel() {
    private val route = saved.toRoute<DocumentRoute>()
    private var everLoaded = false

    val state: StateFlow<DocumentDetailState> = repository.observeDocument(route.id)
        .map { doc ->
            if (doc == null) return@map DocumentDetailState(null, emptyList(), null, deleted = everLoaded)
            everLoaded = true
            val chunks = repository.chunks(doc.id)
            val parts = chunks.zip(TextChunker.forReading(chunks)) { c, t -> ReadingPart(c, t) }
            DocumentDetailState(doc, parts, route.chunk.takeIf { it >= 0 })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocumentDetailState(null, null, null))

    fun rename(title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.rename(route.id, title) }
    }

    fun delete() {
        viewModelScope.launch { repository.delete(route.id) }
    }
}
