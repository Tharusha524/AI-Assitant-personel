package com.lifepilot.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Holds the user's answers as a draft. Nothing is saved until the user finishes or skips,
 * so leaving halfway does not store half an answer set.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val repository: UserPreferencesRepository,
) : ViewModel() {

    private val _draft = MutableStateFlow(UserPreferences())
    val draft: StateFlow<UserPreferences> = _draft.asStateFlow()

    private var edited = false

    init {
        viewModelScope.launch {
            val stored = repository.preferences.first()
            if (!edited) _draft.value = stored
        }
    }

    fun edit(transform: (UserPreferences) -> UserPreferences) {
        edited = true
        _draft.update(transform)
    }

    /** Saves every answer and marks onboarding done. */
    fun finish() {
        val answers = _draft.value
        viewModelScope.launch {
            repository.update { answers.copy(onboardingCompleted = true) }
        }
    }

    /** Keeps defaults (and anything stored before) and marks onboarding done. */
    fun skip() {
        viewModelScope.launch {
            repository.update { it.copy(onboardingCompleted = true) }
        }
    }
}
