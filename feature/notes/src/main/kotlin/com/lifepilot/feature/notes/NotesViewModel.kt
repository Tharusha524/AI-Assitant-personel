package com.lifepilot.feature.notes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.NoteQuery
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.ProjectRepository
import com.lifepilot.domain.repository.TaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A note with the names of what it is linked to. */
data class NoteItem(val note: Note, val taskTitle: String?, val projectName: String?)

data class NotesUiState(
    val query: String,
    val categoryId: Long?,
    /** Categories used by at least one note. */
    val categories: List<Category>,
    val notes: List<NoteItem>,
    val totalNotes: Int,
)

@HiltViewModel
class NotesViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val notes: NoteRepository,
    tasks: TaskRepository,
    projects: ProjectRepository,
) : ViewModel() {

    private val query = savedState.getStateFlow(KEY_QUERY, "")
    private val categoryId = savedState.getStateFlow<Long?>(KEY_CATEGORY, null)

    val state: StateFlow<NotesUiState?> = combine(
        notes.observeNotes(),
        tasks.observeTasks(),
        projects.observeProjects(),
        query,
        categoryId,
    ) { all, taskList, projectList, text, category ->
        val taskTitles = taskList.associate { it.id to it.title }
        val projectNames = projectList.associate { it.id to it.name }
        val categories = all.mapNotNull { it.category }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
        // A filter for a category that no note uses any more is dropped.
        val activeCategory = category?.takeIf { id -> categories.any { it.id == id } }
        NotesUiState(
            query = text,
            categoryId = activeCategory,
            categories = categories,
            notes = NoteQuery(text = text, categoryId = activeCategory).apply(all).map {
                NoteItem(it, it.taskId?.let(taskTitles::get), it.projectId?.let(projectNames::get))
            },
            totalNotes = all.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setQuery(text: String) {
        savedState[KEY_QUERY] = text.take(MAX_QUERY)
    }

    fun setCategory(id: Long?) {
        savedState[KEY_CATEGORY] = id
    }

    fun setPinned(id: Long, pinned: Boolean) {
        viewModelScope.launch { notes.setPinned(id, pinned) }
    }

    private companion object {
        const val KEY_QUERY = "notes_query"
        const val KEY_CATEGORY = "notes_category"
        const val MAX_QUERY = 200
    }
}
