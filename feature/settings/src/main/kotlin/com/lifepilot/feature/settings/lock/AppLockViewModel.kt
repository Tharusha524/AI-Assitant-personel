package com.lifepilot.feature.settings.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.notifications.DataReplacement
import com.lifepilot.domain.model.PinCheck
import com.lifepilot.domain.model.PinPolicy
import com.lifepilot.domain.repository.AppLockRepository
import com.lifepilot.domain.repository.BackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LockUiState(
    val digits: Int = 0,
    val checking: Boolean = false,
    /** Wrong PINs left before a wait; null when no PIN was wrong yet. */
    val attemptsLeft: Int? = null,
    /** Seconds until a PIN is accepted again. */
    val waitSeconds: Long = 0,
    val biometric: Boolean = false,
)

@HiltViewModel
class AppLockViewModel @Inject constructor(
    private val repository: AppLockRepository,
    private val controller: AppLockController,
    private val backups: BackupRepository,
    private val replacement: DataReplacement,
    private val time: TimeSource,
) : ViewModel() {

    // The PIN typed so far stays in this array only; it is wiped after every check.
    private var entered = CharArray(PinPolicy.MAX_LENGTH)
    private var length = 0

    private val _state = MutableStateFlow(LockUiState(biometric = controller.settings.value?.biometric == true))
    val state: StateFlow<LockUiState> = _state.asStateFlow()

    init {
        controller.settings.value?.lockedUntilMillis?.let(::countDown)
    }

    fun type(digit: Char) {
        if (_state.value.checking || _state.value.waitSeconds > 0 || length >= PinPolicy.MAX_LENGTH) return
        entered[length++] = digit
        _state.update { it.copy(digits = length) }
    }

    fun backspace() {
        if (length == 0 || _state.value.checking) return
        entered[--length] = ' '
        _state.update { it.copy(digits = length) }
    }

    fun submit() {
        if (length < PinPolicy.MIN_LENGTH || _state.value.checking) return
        val pin = entered.copyOf(length)
        clearEntry()
        _state.update { it.copy(checking = true, digits = 0) }
        viewModelScope.launch {
            val result = repository.checkPin(pin)
            pin.fill(' ')
            when (result) {
                PinCheck.Correct -> controller.unlock()
                is PinCheck.Wrong -> _state.update { it.copy(checking = false, attemptsLeft = result.attemptsBeforeWait) }
                is PinCheck.Wait -> {
                    _state.update { it.copy(checking = false, attemptsLeft = null) }
                    countDown(result.untilMillis)
                }
            }
        }
    }

    fun biometricSucceeded() {
        viewModelScope.launch {
            repository.unlockedByBiometric()
            controller.unlock()
        }
    }

    /** "Forgot PIN": the only way back in is to start over without the data. */
    fun deleteEverything() {
        viewModelScope.launch {
            replacement.beforeReplacing()
            backups.deleteAllData()
            replacement.afterReplacing(clearNotifications = true)
            controller.unlock()
        }
    }

    private fun countDown(untilMillis: Long) {
        viewModelScope.launch {
            while (true) {
                val left = (untilMillis - time.now().toEpochMilli() + 999) / 1000
                _state.update { it.copy(waitSeconds = left.coerceAtLeast(0)) }
                if (left <= 0) break
                delay(1_000)
            }
        }
    }

    private fun clearEntry() {
        entered.fill(' ')
        length = 0
    }

    override fun onCleared() {
        clearEntry()
    }
}
