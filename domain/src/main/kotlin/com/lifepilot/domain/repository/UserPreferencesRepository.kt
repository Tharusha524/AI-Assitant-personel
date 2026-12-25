package com.lifepilot.domain.repository

import com.lifepilot.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    /** Emits the current preferences, then again on every change. */
    val preferences: Flow<UserPreferences>

    /** Reads, changes and writes the preferences as one atomic step. */
    suspend fun update(transform: (UserPreferences) -> UserPreferences)
}
