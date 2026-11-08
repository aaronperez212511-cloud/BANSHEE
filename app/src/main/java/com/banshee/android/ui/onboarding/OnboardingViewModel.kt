package com.banshee.android.ui.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.banshee.android.R
import com.banshee.android.data.firebase.DeviceRegistrationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel del onboarding.
 *
 * Gestiona el registro del dispositivo en BANSHEE-OPS. El registro es
 * opcional para entrar a los modos baliza/rescatista, pero necesario para
 * recibir alertas FCM automáticas cuando se detecta un sismo en la zona.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val registrationRepo: DeviceRegistrationRepository
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state.asStateFlow()

    init {
        _state.update { it.copy(isRegistered = registrationRepo.isRegistered()) }
    }

    /**
     * Registra el dispositivo en BANSHEE-OPS para recibir alertas sísmicas.
     * Requiere permiso de ubicación ya otorgado.
     */
    fun registerDevice() {
        _state.update { it.copy(isRegistering = true, error = null) }
        viewModelScope.launch {
            val result = registrationRepo.registerDevice()
            _state.update {
                if (result.isSuccess) {
                    it.copy(isRegistering = false, isRegistered = true)
                } else {
                    it.copy(
                        isRegistering = false,
                        error = result.exceptionOrNull()?.message
                            ?: context.getString(R.string.onboarding_register_error)
                    )
                }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }
}

data class OnboardingState(
    val isRegistering: Boolean = false,
    val isRegistered: Boolean = false,
    val error: String? = null
)
