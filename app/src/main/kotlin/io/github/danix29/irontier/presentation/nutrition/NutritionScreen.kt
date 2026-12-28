package io.github.danix29.irontier.presentation.nutrition

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.nutrition.BmrFormula
import io.github.danix29.irontier.domain.nutrition.DailyIntake
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.GramRange
import io.github.danix29.irontier.domain.nutrition.HydrationPlanner
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.NutritionPlan
import io.github.danix29.irontier.domain.nutrition.SafetyAdjustment
import io.github.danix29.irontier.domain.usecase.NutritionDay
import io.github.danix29.irontier.presentation.components.Choices
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IconAction
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.Meter
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.Stepper
import io.github.danix29.irontier.presentation.components.TextDialog
import io.github.danix29.irontier.presentation.components.formatDay
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

class NutritionNavigation(
    val profile: () -> Unit = {},
    val addFood: (LocalDate, MealSlot) -> Unit = { _, _ -> },
    val recipes: (LocalDate, MealSlot) -> Unit = { _, _ -> },
)

class NutritionActions(
    val previousDay: () -> Unit = {},
    val nextDay: () -> Unit = {},
    val drink: (milliliters: Int) -> Unit = {},
    val undoDrink: () -> Unit = {},
    val adjustWater: (milliliters: Int) -> Unit = {},
    val delete: (FoodEntry) -> Unit = {},
    val saveMeal: (String, MealSlot) -> Unit = { _, _ -> },
    val saveProfile: (UserProfile) -> Unit = {},
)

@Composable
fun NutritionRoute(navigation: NutritionNavigation, viewModel: NutritionViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return Loading()
    val actions = remember(viewModel) {
        NutritionActions(
            viewModel::previousDay, viewModel::nextDay, viewModel::drink, viewModel::undoDrink, viewModel::adjustWater,
            viewModel::delete, viewModel::saveMeal, viewModel::save,
        )
    }
    NutritionScreen(current, viewModel::currentSlot, navigation, actions)
}

@Composable
fun NutritionScreen(state: NutritionState, currentSlot: () -> MealSlot, navigation: NutritionNavigation, actions: NutritionActions) {
    val day = state.day
    var toFavourite by rememberSaveable { mutableStateOf<MealSlot?>(null) }
    IronScreen(
        title = if (state.isToday) stringResource(R.string.nav_nutrition) else formatDay(state.date),
        isTopLevel = true,
        headerAction = {
            IconAction(IronIcons.Back, stringResource(R.string.previous_day), actions.previousDay)
            IconAction(IronIcons.Forward, stringResource(R.string.next_day), actions.nextDay, enabled = !state.isToday)
        },
        actions = if (day == null) null else ({
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuietButton(
                    stringResource(R.string.what_to_eat), { navigation.recipes(state.date, currentSlot()) }, Modifier.weight(1f).heightIn(min = 60.dp),
                )
                MainButton(stringResource(R.string.add_food), { navigation.addFood(state.date, currentSlot()) }, Modifier.weight(1.4f))
            }
        }),
    ) {
        if (day == null) {
            item { Hint(stringResource(R.string.nutrition_unavailable)) }
            item { QuietButton(stringResource(R.string.update_profile), navigation.profile, Modifier.fillMaxWidth()) }
            return@IronScreen
        }
        item(key = "summary") { IntakePanel(day) }
        item(key = "water") { WaterPanel(day, actions) }
        items(MealSlot.entries, key = { it.name }) { slot ->
            MealPanel(slot, day.intake, { navigation.addFood(state.date, slot) }, actions.delete, { toFavourite = slot })
        }
        item(key = "plan") { PlanDetail(day.plan, state.profile, actions.saveProfile, navigation.profile) }
    }
    toFavourite?.let { slot ->
        TextDialog(
            stringResource(R.string.favourite_name), stringResource(slot.label), Food.MAX_NAME_LENGTH,
            { actions.saveMeal(it, slot) }, { toFavourite = null },
        )
    }
}

@Composable
private fun IntakePanel(day: NutritionDay) {
    val eaten = day.intake.total
    val left = day.plan.targetKcal - eaten.kcal.roundToInt()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(formatWhole(abs(left)), style = MaterialTheme.typography.displayLarge)
            Hint(stringResource(if (left >= 0) R.string.kcal_left else R.string.kcal_over), Modifier.padding(bottom = 18.dp))
        }
        Hint(stringResource(R.string.kcal_eaten, formatWhole(eaten.kcal.roundToInt()), formatWhole(day.plan.targetKcal)))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MacroMeter(R.string.protein, eaten.protein, day.plan.protein, Modifier.weight(1f))
            MacroMeter(R.string.carbs, eaten.carbs, day.plan.carbs, Modifier.weight(1f))
            MacroMeter(R.string.fat, eaten.fat, day.plan.fat, Modifier.weight(1f))
        }
    }
}

/** Full at the start of the recommended range. */
@Composable
private fun MacroMeter(name: Int, eaten: Double, target: GramRange, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(name), style = MaterialTheme.typography.titleSmall)
        Meter((eaten / target.min.coerceAtLeast(1)).toFloat())
        Hint(stringResource(R.string.macro_progress, eaten.roundToInt(), target.min, target.max))
    }
}

@Composable
private fun WaterPanel(day: NutritionDay, actions: NutritionActions) {
    var isAdjusting by rememberSaveable { mutableStateOf(false) }
    Panel(onClick = { isAdjusting = !isAdjusting }) { WaterContent(day, isAdjusting, actions) }
}

@Composable
private fun WaterContent(day: NutritionDay, isAdjusting: Boolean, actions: NutritionActions) {
    val goal = day.water
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.water), style = MaterialTheme.typography.titleMedium)
            Hint(stringResource(R.string.water_progress, liters(day.drunkMl), liters(goal.totalMl)))
        }
        IconAction(IronIcons.Undo, stringResource(R.string.water_undo), actions.undoDrink, enabled = day.drunkMl > 0)
    }
    Meter(day.drunkMl.toFloat() / goal.totalMl, Modifier.padding(vertical = 10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HydrationPlanner.QUICK_ML.forEach { milliliters ->
            QuietButton(stringResource(R.string.water_add, milliliters), { actions.drink(milliliters) }, Modifier.weight(1f))
        }
    }
    AnimatedVisibility(isAdjusting) {
        Column(Modifier.padding(top = 12.dp)) {
            Hint(stringResource(if (goal.trainingMl > 0) R.string.water_why_training else R.string.water_why, liters(goal.baseMl), liters(goal.trainingMl)))
            Stepper(
                stringResource(R.string.water_adjustment),
                stringResource(R.string.water_goal, liters(goal.totalMl)),
                onMinus = { actions.adjustWater(-WATER_STEP_ML) },
                onPlus = { actions.adjustWater(WATER_STEP_ML) },
            )
        }
    }
}

@Composable
private fun MealPanel(slot: MealSlot, intake: DailyIntake, onAdd: () -> Unit, onDelete: (FoodEntry) -> Unit, onFavourite: () -> Unit) {
    val entries = intake.entries.filter { it.slot == slot }
    Panel(onClick = onAdd) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(slot.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (entries.isEmpty()) {
                Icon(IronIcons.Add, contentDescription = null, tint = IronColors.ChalkMuted)
            } else {
                Text(stringResource(R.string.kcal, formatWhole(intake.of(slot).kcal.roundToInt())), style = MaterialTheme.typography.titleLarge)
            }
        }
        entries.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(entry.name, style = MaterialTheme.typography.bodyMedium)
                    Hint(stringResource(R.string.entry_detail, formatDecimal(entry.grams), formatWhole(entry.nutrients.kcal.roundToInt())))
                }
                IconAction(IronIcons.Close, stringResource(R.string.remove_entry, entry.name), { onDelete(entry) })
            }
        }
        if (intake.favouriteItems(slot).size > 1) QuietButton(stringResource(R.string.favourite_save), onFavourite, Modifier.padding(top = 8.dp))
    }
}

/** Where the numbers come from, for those who want to know or change it. */
@Composable
private fun PlanDetail(plan: NutritionPlan, profile: UserProfile, onSave: (UserProfile) -> Unit, onEditProfile: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.plan_detail))
        Hint(balanceText(plan))
        Hint(stringResource(if (plan.formula == BmrFormula.KATCH_MCARDLE) R.string.formula_lean else R.string.formula_weight))
        plan.safetyAdjustment?.let { Hint(stringResource(it.explanation), color = IronColors.Chalk) }
        Segmented(TrainingGoal.entries, profile.goal, { stringResource(it.label) }, { onSave(profile.copy(goal = it)) })
        Hint(stringResource(R.string.activity))
        Choices(
            ActivityLevel.entries, { it == profile.activity }, { stringResource(it.label) }, { onSave(profile.copy(activity = it)) },
        )
        QuietButton(stringResource(R.string.update_profile), onEditProfile, Modifier.fillMaxWidth())
        Hint(stringResource(R.string.nutrition_note))
    }
}

/** 1250 as "1,25". */
private fun liters(milliliters: Int): String = formatDecimal(milliliters / 1000.0)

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

@get:StringRes
private val SafetyAdjustment.explanation: Int
    get() = when (this) {
        SafetyAdjustment.NO_DEFICIT_UNDER_18 -> R.string.adjustment_under_18
        SafetyAdjustment.NO_DEFICIT_UNDERWEIGHT -> R.string.adjustment_underweight
        SafetyAdjustment.DEFICIT_LIMITED -> R.string.adjustment_limited
    }

private const val WATER_STEP_ML = 250
