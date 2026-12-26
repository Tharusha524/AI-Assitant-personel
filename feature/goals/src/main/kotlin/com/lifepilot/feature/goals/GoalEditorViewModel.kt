package com.lifepilot.feature.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.GoalDraft
import com.lifepilot.domain.model.GoalDraftError
import com.lifepilot.domain.model.InvalidGoalException
import com.lifepilot.domain.model.MilestoneDraft
import com.lifepilot.domain.repository.GoalRepository
import com.lifepilot.feature.goals.navigation.GoalEditorRoute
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
data class GoalEditorDraft(
    val title: String = "",
    val description: String = "",
    val targetEpochDay: Long? = null,
    val milestones: List<MilestoneItem> = emptyList(),
) {
    val targetDate: LocalDate? get() = targetEpochDay?.let(LocalDate::ofEpochDay)

    fun toGoalDraft() = GoalDraft(
        title = title,
        description = description,
        targetDate = targetDate,
        milestones = milestones.map { MilestoneDraft(it.title, it.targetEpochDay?.let(LocalDate::ofEpochDay), it.isDone) },
    )

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): GoalEditorDraft? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()

        fun from(goal: Goal) = GoalEditorDraft(
            title = goal.title,
            description = goal.description,
            targetEpochDay = goal.targetDate?.toEpochDay(),
            milestones = goal.milestones.mapIndexed { i, m -> MilestoneItem(i.toLong(), m.title, m.targetDate?.toEpochDay(), m.isDone) },
        )
    }
}

/** [key] keeps list rows stable while titles are edited. */
@Serializable
data class MilestoneItem(val key: Long, val title: String, val targetEpochDay: Long? = null, val isDone: Boolean = false)

data class GoalEditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val missing: Boolean = false,
    val draft: GoalEditorDraft = GoalEditorDraft(),
    val original: GoalEditorDraft = GoalEditorDraft(),
    val errors: List<GoalDraftError> = emptyList(),
    val saving: Boolean = false,
) {
    val hasChanges: Boolean get() = draft != original
}

@HiltViewModel
class GoalEditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: GoalRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val goalId = savedState.toRoute<GoalEditorRoute>().goalId

    private val _state = MutableStateFlow(GoalEditorUiState(isNew = goalId == 0L))
    val state: StateFlow<GoalEditorUiState> = _state.asStateFlow()

    private val _closed = Channel<Unit>(Channel.CONFLATED)
    val closed = _closed.receiveAsFlow()

    val today: LocalDate get() = time.today()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val restored = savedState.get<String>(KEY_DRAFT)?.let(GoalEditorDraft::decode)
        val restoredOriginal = savedState.get<String>(KEY_ORIGINAL)?.let(GoalEditorDraft::decode)
        if (restored != null && restoredOriginal != null) {
            _state.update { it.copy(loading = false, draft = restored, original = restoredOriginal) }
            return
        }
        val original = if (goalId == 0L) {
            GoalEditorDraft()
        } else {
            val goal = repository.observeGoal(goalId).first()
            if (goal == null) {
                _state.update { it.copy(loading = false, missing = true) }
                return
            }
            GoalEditorDraft.from(goal)
        }
        savedState[KEY_ORIGINAL] = original.encode()
        savedState[KEY_DRAFT] = original.encode()
        _state.update { it.copy(loading = false, draft = original, original = original) }
    }

    fun edit(transform: (GoalEditorDraft) -> GoalEditorDraft) {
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
                val draft = current.draft.toGoalDraft()
                if (current.isNew) repository.create(draft) else repository.update(goalId, draft)
                savedState.remove<String>(KEY_DRAFT)
                savedState.remove<String>(KEY_ORIGINAL)
                _state.update { it.copy(saving = false, original = it.draft) }
                _closed.send(Unit)
            } catch (e: InvalidGoalException) {
                _state.update { it.copy(saving = false, errors = e.errors) }
            }
        }
    }

    private fun validate(draft: GoalEditorDraft) = draft.toGoalDraft().normalized().validate()

    private companion object {
        const val KEY_DRAFT = "goal_editor_draft"
        const val KEY_ORIGINAL = "goal_editor_original"
    }
}
