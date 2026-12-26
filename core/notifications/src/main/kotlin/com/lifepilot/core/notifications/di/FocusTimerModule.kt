package com.lifepilot.core.notifications.di

import com.lifepilot.core.notifications.FocusTimerController
import com.lifepilot.domain.repository.FocusTimer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class FocusTimerModule {
    @Binds
    abstract fun bindFocusTimer(impl: FocusTimerController): FocusTimer
}
