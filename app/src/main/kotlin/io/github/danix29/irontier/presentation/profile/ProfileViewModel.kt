package io.github.danix29.irontier.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.repository.ProfileRepository
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltViewModel
class ProfileViewModel @Inject constructor(private val profiles: ProfileRepository, private val clock: Clock) : ViewModel() {
    private val mutableForm = MutableStateFlow(ProfileForm())
    val form: StateFlow<ProfileForm> = mutableForm.asStateFlow()

    init {
        viewModelScope.launch { profiles.profile.first()?.let { mutableForm.value = ProfileForm.of(it) } }
    }

    fun today(): LocalDate = LocalDate.now(clock.withZone(ZoneId.systemDefault()))

    fun change(form: ProfileForm) {
        mutableForm.value = form
    }

    fun save(onDone: () -> Unit) {
        val profile = mutableForm.value.toProfile(today()) ?: return
        viewModelScope.launch {
            profiles.save(profile)
            onDone()
        }
    }
}
