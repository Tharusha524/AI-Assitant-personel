package com.lifepilot.feature.settings.lock

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.notifications.ApplicationScope
import com.lifepilot.domain.model.AppLockSettings
import com.lifepilot.domain.model.PinPolicy
import com.lifepilot.domain.repository.AppLockRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the app is locked right now. Locks on a fresh start and when the app comes back after
 * the chosen time in the background. Lives for the whole process, so rotating the phone or
 * opening another screen never asks for the PIN again.
 */
@Singleton
class AppLockController @Inject constructor(
    repository: AppLockRepository,
    private val time: TimeSource,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    /** Null until the lock settings are read (the splash screen waits for that). */
    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked: StateFlow<Boolean?> = _locked.asStateFlow()

    private val _settings = MutableStateFlow<AppLockSettings?>(null)
    val settings: StateFlow<AppLockSettings?> = _settings.asStateFlow()

    private var backgroundSince: Long? = null
    private var skipNext = false

    init {
        scope.launch {
            _locked.value = repository.settings.first().enabled
            repository.settings.collect { settings ->
                _settings.value = settings
                if (!settings.enabled) _locked.value = false
            }
        }
    }

    fun onBackground() {
        if (skipNext) {
            skipNext = false
            return
        }
        backgroundSince = time.now().toEpochMilli()
    }

    fun onForeground() {
        val since = backgroundSince ?: return
        backgroundSince = null
        val settings = _settings.value ?: return
        if (PinPolicy.shouldLock(settings, since, time.now().toEpochMilli())) _locked.value = true
    }

    /** The app is about to open a system screen of its own (file picker): do not lock on return. */
    fun skipNextLock() {
        skipNext = true
    }

    fun unlock() {
        _locked.value = false
    }
}
