package io.github.danix29.irontier.presentation.nutrition

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.nutrition.GramRange
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.nutrition.NutritionPlan
import io.github.danix29.irontier.domain.nutrition.SafetyAdjustment
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.presentation.components.Choices
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.Meter
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.components.label
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property plan null when the stored birth date gives an unsupported age, which only an edited backup can cause. */
data class NutritionState(val profile: UserProfile, val plan: NutritionPlan?)

@HiltViewModel
class NutritionViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    calculator: NutritionCalculator,
    clock: Clock,
) : ViewModel() {
    val state: StateFlow<NutritionState?> = profiles.profile
        .map { profile ->
            profile?.let {
                val today = LocalDate.now(clock.withZone(ZoneId.systemDefault()))
                NutritionState(it, if (it.ageOn(today) in UserProfile.AGE_RANGE) calculator.calculate(it, today) else null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(profile: UserProfile) {
        viewModelScope.launch { profiles.save(profile) }
    }
}

@Composable
fun NutritionRoute(onEditProfile: () -> Unit, viewModel: NutritionViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { NutritionScreen(it, viewModel::save, onEditProfile) } ?: Loading()
}

@Composable
fun NutritionScreen(state: NutritionState, onSave: (UserProfile) -> Unit, onEditProfile: () -> Unit) {
    val profile = state.profile
    val plan = state.plan
    IronScreen(
        title = stringResource(R.string.nav_nutrition),
        isTopLevel = true,
        actions = {
            Segmented(TrainingGoal.entries, profile.goal, { stringResource(it.label) }, { onSave(profile.copy(goal = it)) })
        },
    ) {
        if (plan == null) {
            item { Hint(stringResource(R.string.nutrition_unavailable)) }
        } else {
            item {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(formatWhole(plan.targetKcal), style = MaterialTheme.typography.displayLarge)
                    Hint(stringResource(R.string.kcal_per_day), Modifier.padding(bottom = 18.dp))
                }
                Hint(balanceText(plan))
            }
            plan.safetyAdjustment?.let { adjustment ->
                item { Panel { Text(stringResource(adjustment.explanation), style = MaterialTheme.typography.bodyMedium) } }
            }
            item { MacroRow(stringResource(R.string.protein), plan.protein, KCAL_PROTEIN, plan.targetKcal) }
            item { MacroRow(stringResource(R.string.carbs), plan.carbs, KCAL_CARBS, plan.targetKcal) }
            item { MacroRow(stringResource(R.string.fat), plan.fat, KCAL_FAT, plan.targetKcal) }
        }
        item { SectionTitle(stringResource(R.string.activity)) }
        item {
            Choices(
                ActivityLevel.entries,
                { it == profile.activity },
                { stringResource(it.label) },
                { onSave(profile.copy(activity = it)) },
            )
        }
        item { QuietButton(stringResource(R.string.update_profile), onEditProfile, Modifier.fillMaxWidth()) }
        item { Hint(stringResource(R.string.nutrition_note)) }
    }
}

@Composable
private fun balanceText(plan: NutritionPlan): String {
    val difference = plan.targetKcal - plan.tdeeKcal
    val spent = formatWhole(plan.tdeeKcal)
    return when {
        difference > 0 -> stringResource(R.string.balance_surplus, formatWhole(difference), spent)
        difference < 0 -> stringResource(R.string.balance_deficit, formatWhole(-difference), spent)
        else -> stringResource(R.string.balance_even, spent)
    }
}

/** The meter shows the share of the day's energy at the middle of the range. */
@Composable
private fun MacroRow(name: String, grams: GramRange, kcalPerGram: Int, targetKcal: Int) {
    val share = (grams.min + grams.max) / 2f * kcalPerGram / targetKcal
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.grams_range, grams.min, grams.max), style = MaterialTheme.typography.headlineSmall)
        }
        Meter(share)
    }
}

@get:StringRes
private val SafetyAdjustment.explanation: Int
    get() = when (this) {
        SafetyAdjustment.NO_DEFICIT_UNDER_18 -> R.string.adjustment_under_18
        SafetyAdjustment.NO_DEFICIT_UNDERWEIGHT -> R.string.adjustment_underweight
        SafetyAdjustment.DEFICIT_LIMITED -> R.string.adjustment_limited
    }

private const val KCAL_PROTEIN = 4
private const val KCAL_CARBS = 4
private const val KCAL_FAT = 9
