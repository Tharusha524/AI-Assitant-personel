package com.lifepilot.feature.projects

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.InvalidProjectException
import com.lifepilot.domain.model.MilestoneDraft
import com.lifepilot.domain.model.Project
import com.lifepilot.domain.model.ProjectDraft
import com.lifepilot.domain.model.ProjectDraftError
import com.lifepilot.domain.model.ProjectStatus
import com.lifepilot.domain.repository.ProjectRepository
import com.lifepilot.feature.projects.navigation.ProjectEditorRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject

/** The editor's working copy; plain data so it survives rotation and process death. */
@Serializable
data class ProjectEditorDraft(
    val name: String = "",
    val description: String = "",
    val status: ProjectStatus = ProjectStatus.ACTIVE,
    val startEpochDay: Long? = null,
    val deadlineEpochDay: Long? = null,
    val colorArgb: Int? = null,
    val milestones: List<MilestoneItem> = emptyList(),
) {
    fun toProjectDraft() = ProjectDraft(
        name = name,
        description = description,
        startDate = startEpochDay?.let(LocalDate::ofEpochDay),
        deadline = deadlineEpochDay?.let(LocalDate::ofEpochDay),
        status = status,
        colorArgb = colorArgb,
        milestones = milestones.map { MilestoneDraft(it.title, it.targetEpochDay?.let(LocalDate::ofEpochDay), it.isDone) },
    )

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): ProjectEditorDraft? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()

        fun from(project: Project) = ProjectEditorDraft(
            name = project.name,
            description = project.description,
            status = project.status,
            startEpochDay = project.startDate?.toEpochDay(),
            deadlineEpochDay = project.deadline?.toEpochDay(),
            colorArgb = project.colorArgb,
            milestones = project.milestones.mapIndexed { i, m -> MilestoneItem(i.toLong(), m.title, m.targetDate?.toEpochDay(), m.isDone) },
        )
    }
}

/** [key] keeps list rows stable while titles are edited. */
@Serializable
data class MilestoneItem(val key: Long, val title: String, val targetEpochDay: Long? = null, val isDone: Boolean = false)

data class ProjectEditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val missing: Boolean = false,
    val draft: ProjectEditorDraft = ProjectEditorDraft(),
    val original: ProjectEditorDraft = ProjectEditorDraft(),
    val errors: List<ProjectDraftError> = emptyList(),
    val saving: Boolean = false,
) {
    val hasChanges: Boolean get() = draft != original
}

@HiltViewModel
class ProjectEditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: ProjectRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val projectId = savedState.toRoute<ProjectEditorRoute>().projectId

    private val _state = MutableStateFlow(ProjectEditorUiState(isNew = projectId == 0L))
    val state: StateFlow<ProjectEditorUiState> = _state.asStateFlow()

    private val _closed = Channel<Unit>(Channel.CONFLATED)
    val closed = _closed.receiveAsFlow()

    val today: LocalDate get() = time.today()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val restored = savedState.get<String>(KEY_DRAFT)?.let(ProjectEditorDraft::decode)
        val restoredOriginal = savedState.get<String>(KEY_ORIGINAL)?.let(ProjectEditorDraft::decode)
        if (restored != null && restoredOriginal != null) {
            _state.update { it.copy(loading = false, draft = restored, original = restoredOriginal) }
            return
        }
        val original = if (projectId == 0L) {
            ProjectEditorDraft()
        } else {
            val project = repository.observeProject(projectId).first()
            if (project == null) {
                _state.update { it.copy(loading = false, missing = true) }
                return
            }
            ProjectEditorDraft.from(project)
        }
        savedState[KEY_ORIGINAL] = original.encode()
        savedState[KEY_DRAFT] = original.encode()
        _state.update { it.copy(loading = false, draft = original, original = original) }
    }

    fun edit(transform: (ProjectEditorDraft) -> ProjectEditorDraft) {
        _state.update { current ->
            val next = transform(current.draft)
            savedState[KEY_DRAFT] = next.encode()
            current.copy(draft = next, errors = if (current.errors.isEmpty()) emptyList() else validate(next))
        }
    }

    fun addMilestone() = edit { draft ->
        val key = (draft.milestones.maxOfOrNull { it.key } ?: -1L) + 1
        draft.copy(milestones = draft.milestones + MilestoneItem(key, ""))
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val errors = validate(current.draft)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val draft = current.draft.toProjectDraft()
                if (current.isNew) repository.create(draft) else repository.update(projectId, draft)
                savedState.remove<String>(KEY_DRAFT)
                savedState.remove<String>(KEY_ORIGINAL)
                _state.update { it.copy(saving = false, original = it.draft) }
                _closed.send(Unit)
            } catch (e: InvalidProjectException) {
                _state.update { it.copy(saving = false, errors = e.errors) }
            }
        }
    }

    private fun validate(draft: ProjectEditorDraft) = draft.toProjectDraft().normalized().validate()

    private companion object {
        const val KEY_DRAFT = "project_editor_draft"
        const val KEY_ORIGINAL = "project_editor_original"
    }
}
