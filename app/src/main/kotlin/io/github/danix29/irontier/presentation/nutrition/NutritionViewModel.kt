package io.github.danix29.irontier.presentation.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.nutrition.DailyIntake
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.HydrationPlanner
import io.github.danix29.irontier.domain.nutrition.MealItem
import io.github.danix29.irontier.domain.nutrition.MealPlanner
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.usecase.NutritionDay
import io.github.danix29.irontier.domain.usecase.ObserveNutritionDay
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** @property day null when the stored birth date gives an unsupported age, which only an edited backup can cause. */
data class NutritionState(val profile: UserProfile, val date: LocalDate, val isToday: Boolean, val day: NutritionDay?)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NutritionViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val diary: DiaryRepository,
    observeDay: ObserveNutritionDay,
    private val clock: Clock,
    private val zone: ZoneId,
) : ViewModel() {
    /** Counted from today, so an app left open overnight shows the new day. */
    private val daysAgo = MutableStateFlow(0L)

    val state: StateFlow<NutritionState?> = daysAgo.flatMapLatest { ago ->
        val date = today().minusDays(ago)
        combine(profiles.profile, observeDay(date)) { profile, day -> profile?.let { NutritionState(it, date, ago == 0L, day) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun today(): LocalDate = LocalDate.now(clock.withZone(zone))

    fun currentSlot(): MealSlot = MealPlanner.slotAt(clock.instant().atZone(zone).hour)

    fun previousDay() = daysAgo.update { it + 1 }

    fun nextDay() = daysAgo.update { (it - 1).coerceAtLeast(0) }

    fun drink(milliliters: Int) = onDay { diary.addWater(WaterEntry(it.date, milliliters, clock.instant())) }

    fun undoDrink() = onDay { diary.undoWater(it.date) }

    /** Moves the goal of every day, on top of what weight and training ask for. */
    fun adjustWater(milliliters: Int) = onDay {
        diary.saveWaterAdjustment((diary.waterAdjustmentMl.first() + milliliters).coerceIn(HydrationPlanner.ADJUSTMENT_RANGE_ML))
    }

    fun delete(entry: FoodEntry) = onDay { diary.deleteEntry(entry.id) }

    /** Keeps the foods of a meal to log them again with one tap. */
    fun saveMeal(name: String, slot: MealSlot) = onDay { state ->
        val items = state.day?.intake?.favouriteItems(slot).orEmpty()
        if (items.isNotEmpty()) diary.saveMeal(SavedMeal(name, items))
    }

    fun save(profile: UserProfile) {
        viewModelScope.launch { profiles.save(profile) }
    }

    private fun onDay(action: suspend (NutritionState) -> Unit) {
        val current = state.value ?: return
        viewModelScope.launch { action(current) }
    }
}

/** Whole recipes and deleted foods cannot be part of a favourite meal, because they have no food behind. */
internal fun DailyIntake.favouriteItems(slot: MealSlot): List<MealItem> =
    entries.filter { it.slot == slot }.mapNotNull { entry -> entry.foodId?.let { MealItem(it, entry.grams) } }
