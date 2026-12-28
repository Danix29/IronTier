package io.github.danix29.irontier.presentation.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.body.BodyComposition
import io.github.danix29.irontier.domain.body.BodyFatSource
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.presentation.components.Choices
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.NumberField
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToInt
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

/** @param onBack null on the first run, when there is nowhere to go back to. */
@Composable
fun ProfileRoute(onBack: (() -> Unit)?, onSaved: () -> Unit = { onBack?.invoke() }, viewModel: ProfileViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    ProfileScreen(form, viewModel.today(), viewModel::change, { viewModel.save(onSaved) }, onBack)
}

@Composable
fun ProfileScreen(
    form: ProfileForm,
    today: LocalDate,
    onChange: (ProfileForm) -> Unit,
    onSave: () -> Unit,
    onBack: (() -> Unit)?,
) {
    IronScreen(
        Modifier.imePadding(),
        title = stringResource(if (onBack == null) R.string.profile_welcome else R.string.profile),
        onBack = onBack,
        actions = { MainButton(stringResource(R.string.save), onSave, enabled = form.toProfile(today) != null) },
    ) {
        if (onBack == null) item { Hint(stringResource(R.string.profile_intro)) }
        item { SectionTitle(stringResource(R.string.sex)) }
        item {
            Choices(BiologicalSex.entries, { it == form.sex }, { stringResource(it.label) }, { onChange(form.copy(sex = it)) })
        }
        item { SectionTitle(stringResource(R.string.birth_date)) }
        item {
            val isWrong = form.isBirthDateWritten && !form.isBirthDateValid(today)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(form.day, R.string.day, { onChange(form.copy(day = it)) }, Modifier.weight(1f), 2, isWrong)
                NumberField(form.month, R.string.month, { onChange(form.copy(month = it)) }, Modifier.weight(1f), 2, isWrong)
                NumberField(form.year, R.string.year, { onChange(form.copy(year = it)) }, Modifier.weight(1.4f), 4, isWrong)
            }
            if (isWrong) Hint(stringResource(R.string.birth_date_error), Modifier.padding(top = 6.dp), IronColors.Error)
        }
        item {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(
                    form.weight, R.string.body_weight, { onChange(form.copy(weight = it)) }, Modifier.weight(1f), 5,
                    isError = form.weight.length > 1 && !form.isWeightValid, isDecimal = true,
                )
                NumberField(
                    form.height, R.string.height, { onChange(form.copy(height = it)) }, Modifier.weight(1f), 5,
                    isError = form.height.length > 2 && !form.isHeightValid, isDecimal = true,
                )
            }
        }
        item { SectionTitle(stringResource(R.string.body_fat)) }
        item { BodyFatFields(form, today, onChange) }
        item { SectionTitle(stringResource(R.string.goal)) }
        item { Segmented(TrainingGoal.entries, form.goal, { stringResource(it.label) }, { onChange(form.copy(goal = it)) }) }
        item { SectionTitle(stringResource(R.string.experience)) }
        item {
            Segmented(
                ExperienceLevel.entries,
                form.experience,
                { stringResource(it.label) },
                { onChange(form.copy(experience = it)) },
            )
        }
        item { SectionTitle(stringResource(R.string.training_days)) }
        item {
            Choices(
                UserProfile.TRAINING_DAYS_RANGE.toList(),
                { it == form.trainingDays },
                { it.toString() },
                { onChange(form.copy(trainingDays = it)) },
            )
        }
        item { SectionTitle(stringResource(R.string.activity)) }
        item {
            Choices(
                ActivityLevel.entries,
                { it == form.activity },
                { stringResource(it.label) },
                { onChange(form.copy(activity = it)) },
            )
        }
        item { Hint(stringResource(R.string.profile_privacy), Modifier.padding(top = 12.dp)) }
    }
}

/** Lean mass sharpens the calories and compares strength more fairly, so it is worth asking, but it is optional. */
@Composable
private fun BodyFatFields(form: ProfileForm, today: LocalDate, onChange: (ProfileForm) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Segmented(BodyFatInput.entries, form.bodyFatInput, { stringResource(it.label) }, { onChange(form.copy(bodyFatInput = it)) })
        when (form.bodyFatInput) {
            BodyFatInput.UNKNOWN -> Hint(stringResource(R.string.body_fat_why))
            BodyFatInput.KNOWN -> NumberField(
                form.bodyFat, R.string.body_fat_percent, { onChange(form.copy(bodyFat = it)) }, Modifier.fillMaxWidth(), 4,
                isError = form.bodyFat.length > 1 && !form.isBodyFatValid, isDecimal = true,
            )
            BodyFatInput.TAPE -> {
                Hint(stringResource(if (form.sex == BiologicalSex.FEMALE) R.string.tape_how_female else R.string.tape_how_male))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(form.neck, R.string.neck, { onChange(form.copy(neck = it)) }, Modifier.weight(1f), 5, false, true)
                    NumberField(form.waist, R.string.waist, { onChange(form.copy(waist = it)) }, Modifier.weight(1f), 5, false, true)
                    if (form.sex == BiologicalSex.FEMALE) {
                        NumberField(form.hip, R.string.hip, { onChange(form.copy(hip = it)) }, Modifier.weight(1f), 5, false, true)
                    }
                }
            }
        }
        form.composition(today)?.let { CompositionPanel(it) }
    }
}

@Composable
private fun CompositionPanel(composition: BodyComposition) = Panel {
    val fat = formatDecimal(composition.bodyFatPercent.rounded())
    Text(
        stringResource(if (composition.source == BodyFatSource.NAVY) R.string.body_fat_estimated else R.string.body_fat_measured, fat),
        style = MaterialTheme.typography.titleMedium,
    )
    Hint(
        stringResource(
            R.string.lean_mass,
            formatDecimal(composition.leanMassKg.rounded()),
            formatDecimal(composition.ffmi.rounded()),
            formatDecimal(composition.normalizedFfmi.rounded()),
        ),
    )
    if (!composition.isReliable) Hint(stringResource(R.string.body_fat_unreliable))
}

/** One decimal: more would pretend a precision that no method has. */
private fun Double.rounded(): Double = (this * 10).roundToInt() / 10.0
