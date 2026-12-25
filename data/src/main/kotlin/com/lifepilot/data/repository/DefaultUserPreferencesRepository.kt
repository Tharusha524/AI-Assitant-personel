package com.lifepilot.data.repository

import com.lifepilot.core.datastore.UserPreferencesDataSource
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

internal class DefaultUserPreferencesRepository @Inject constructor(
    private val dataSource: UserPreferencesDataSource,
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = dataSource.preferences

    override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        dataSource.update(transform)
    }
}
