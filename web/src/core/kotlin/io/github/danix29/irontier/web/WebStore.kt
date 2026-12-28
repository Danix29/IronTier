package io.github.danix29.irontier.web

import io.github.danix29.irontier.data.backup.BackupSnapshot
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.SharedOccupancy
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.FinishedSession
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodCatalog
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.FoodSearch
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.FoodRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.settings.TrainingSettings
import io.github.danix29.irontier.domain.tier.BestRanks
import io.github.danix29.irontier.domain.tier.RankMemory
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * All the repositories of the web app over a single immutable value, the same one that a backup holds. Whoever saves it
 * only has to watch [data], and importing a backup is replacing it.
 */
internal class WebStore(initial: BackupSnapshot = EMPTY, settings: TrainingSettings = TrainingSettings(), ranks: BestRanks? = null) :
    ProfileRepository,
    ExerciseRepository,
    WorkoutRepository,
    MobilityRepository,
    RoutineRepository,
    SettingsRepository,
    BaselineRepository,
    CoachRepository,
    GymProfileRepository,
    FoodRepository,
    DiaryRepository,
    RankMemory {
    private val state = MutableStateFlow(initial.withIds())
    private val bestRanks = MutableStateFlow(ranks)
    private val trainingSettings = MutableStateFlow(settings)

    val data: StateFlow<BackupSnapshot> = state.asStateFlow()

    /** Backups do not carry the identifiers of what nothing refers to. With other data, what was celebrated means nothing. */
    fun replace(snapshot: BackupSnapshot) {
        state.value = snapshot.withIds()
        bestRanks.value = null
    }

    private fun <T> observe(part: (BackupSnapshot) -> T): Flow<T> = state.map(part).distinctUntilChanged()

    override val ranks: StateFlow<BestRanks?> = bestRanks

    override suspend fun save(ranks: BestRanks) {
        bestRanks.value = ranks
    }

    override val profile = observe { it.profile }

    override suspend fun save(profile: UserProfile) = state.update { it.copy(profile = profile) }

    override val settings: StateFlow<TrainingSettings> = trainingSettings

    override suspend fun save(settings: TrainingSettings) {
        trainingSettings.value = settings
    }

    // Exercises and routines

    override val exercises = observe { it.customExercises }.map { custom -> (ExerciseCatalog.exercises + custom).sortedBy { it.name } }

    override val drills: Flow<List<MobilityDrill>> = flowOf(MobilityCatalog.drills)

    override suspend fun save(exercise: Exercise) = state.update { data ->
        data.copy(customExercises = data.customExercises.filter { it.id != exercise.id } + exercise)
    }

    override suspend fun delete(id: String) = state.update { data ->
        data.copy(
            customExercises = data.customExercises.filter { it.id != id },
            routines = data.routines.map { routine -> routine.copy(exercises = routine.exercises.filter { it.exerciseId != id }) },
        )
    }

    override val routines = observe { it.routines }.map { all -> all.sortedWith(compareBy({ it.name }, { it.id })) }

    override suspend fun save(routine: Routine): Long {
        val id = if (routine.id == Routine.NEW_ID) nextId(state.value.routines) { it.id } else routine.id
        state.update { data -> data.copy(routines = data.routines.filter { it.id != id } + routine.copy(id = id)) }
        return id
    }

    override suspend fun delete(id: Long) = state.update { data -> data.copy(routines = data.routines.filter { it.id != id }) }

    // Sessions

    override val activeSession = observe { data -> data.sessions.lastOrNull { it.endedAt == null } }

    override fun setsSince(since: Instant): Flow<List<PerformedSet>> = observe { it.sets }
        .map { all -> all.filter { it.completedAt >= since }.sortedBy { it.completedAt } }
        .distinctUntilChanged()

    private fun startsOf(condition: (WorkoutSession) -> Boolean) =
        observe { data -> data.sessions.filter { it.endedAt != null && condition(it) }.map { it.startedAt }.sorted() }

    override val verifiedStarts = startsOf { it.checkInId != null }

    override val finishedStarts = startsOf { true }

    override suspend fun setsBefore(session: WorkoutSession, exerciseIds: Set<String>): List<PerformedSet> = state.value.sets
        .filter { it.exerciseId in exerciseIds && it.sessionId != session.id && it.completedAt < session.startedAt }
        .sortedBy { it.completedAt }

    override suspend fun setsOf(exerciseId: String): List<PerformedSet> =
        state.value.sets.filter { it.exerciseId == exerciseId }.sortedBy { it.completedAt }

    override suspend fun finishedSession(id: Long): FinishedSession? = with(state.value) {
        sessions.firstOrNull { it.id == id && it.endedAt != null }?.let { session ->
            FinishedSession(session, sets.filter { it.sessionId == id }, checkIns.firstOrNull { it.id == session.checkInId })
        }
    }

    override suspend fun startSession(startedAt: Instant, checkInId: Long?, workout: Workout): Long {
        state.value.sessions.lastOrNull { it.endedAt == null }?.let { return it.id }
        val session = WorkoutSession(nextId(state.value.sessions) { it.id }, startedAt, null, checkInId, workout.title, workout.exercises)
        state.update { it.copy(sessions = it.sessions + session) }
        return session.id
    }

    private fun changeSession(id: Long, change: (WorkoutSession) -> WorkoutSession) = state.update { data ->
        data.copy(sessions = data.sessions.map { if (it.id == id && it.endedAt == null) change(it) else it })
    }

    override suspend fun updateExercises(sessionId: Long, exercises: List<RoutineExercise>) =
        changeSession(sessionId) { it.copy(exercises = exercises) }

    override suspend fun finishSession(id: Long, endedAt: Instant) = changeSession(id) { it.copy(endedAt = maxOf(it.startedAt, endedAt)) }

    override suspend fun discardSession(id: Long) = state.update { data ->
        data.copy(sessions = data.sessions.filter { it.id != id }, sets = data.sets.filter { it.sessionId != id })
    }

    override suspend fun add(sets: List<PerformedSet>) = state.update { it.copy(sets = it.sets + sets) }

    override suspend fun deleteLastSet(sessionId: Long, exerciseId: String) = state.update { data ->
        val last = data.sets.indexOfLast { it.sessionId == sessionId && it.exerciseId == exerciseId }
        data.copy(sets = data.sets.filterIndexed { index, _ -> index != last })
    }

    // Coach and gyms

    override val marks = observe { it.marks }

    override suspend fun saveMark(mark: BaselineMark) = state.update { data ->
        data.copy(marks = data.marks.filter { it.exerciseId != mark.exerciseId } + mark)
    }

    override suspend fun deleteMark(exerciseId: String) = state.update { data ->
        data.copy(marks = data.marks.filter { it.exerciseId != exerciseId })
    }

    override val coachSettings = observe { it.coach }

    override suspend fun save(settings: CoachSettings) = state.update { it.copy(coach = settings) }

    /** Built-in gyms come from the code unless the user has changed them. */
    private fun gymsOf(saved: List<GymProfile>): List<GymProfile> {
        val builtIn = GymCatalog.gyms.map { gym -> saved.firstOrNull { it.id == gym.id } ?: gym }
        return builtIn + saved.filter { gym -> builtIn.none { it.id == gym.id } }.sortedBy { it.name }
    }

    override val gyms = observe { it.gyms }.map(::gymsOf)

    override val activeGym = observe { it.gyms to it.activeGymId }.map { (saved, id) ->
        gymsOf(saved).let { all -> all.firstOrNull { it.id == id } ?: all.first() }
    }.distinctUntilChanged()

    override val occupancyReports = observe { it.occupancy }

    override val sharedOccupancy: Flow<List<SharedOccupancy>> = flowOf(emptyList())

    override suspend fun saveGym(gym: GymProfile) = state.update { data -> data.copy(gyms = data.gyms.filter { it.id != gym.id } + gym) }

    override suspend fun deleteGym(id: String) = state.update { data -> data.copy(gyms = data.gyms.filter { it.id != id }) }

    override suspend fun selectGym(id: String) = state.update { it.copy(activeGymId = id) }

    override suspend fun addReport(report: OccupancyReport) = state.update { it.copy(occupancy = it.occupancy + report) }

    // Food

    override val foods = observe { it.customFoods }.map { FoodCatalog.foods + it }

    override suspend fun search(query: String, limit: Int): List<Food> =
        FoodSearch.search(FoodCatalog.foods + state.value.customFoods, query, limit)

    override suspend fun recentFoods(limit: Int): List<Food> {
        val custom = state.value.customFoods.associateBy { it.id }
        return state.value.foodEntries.sortedByDescending { it.loggedAt }
            .mapNotNull { it.foodId }.distinct()
            .mapNotNull { custom[it] ?: FoodCatalog.byId[it] }
            .take(limit)
    }

    override suspend fun saveFood(food: Food) = state.update { data ->
        data.copy(customFoods = data.customFoods.filter { it.id != food.id } + food)
    }

    override suspend fun deleteFood(id: String) = state.update { data ->
        data.copy(
            customFoods = data.customFoods.filter { it.id != id },
            foodEntries = data.foodEntries.map { if (it.foodId == id) it.copy(foodId = null) else it },
            meals = data.meals.mapNotNull { meal ->
                meal.items.filter { it.foodId != id }.takeIf { it.isNotEmpty() }?.let { meal.copy(items = it) }
            },
        )
    }

    override fun entriesOn(date: LocalDate): Flow<List<FoodEntry>> = observe { data -> data.foodEntries.filter { it.date == date } }

    override suspend fun log(entries: List<FoodEntry>) = state.update { data ->
        val first = nextId(data.foodEntries) { it.id }
        data.copy(foodEntries = data.foodEntries + entries.mapIndexed { index, entry -> entry.copy(id = first + index) })
    }

    override suspend fun deleteEntry(id: Long) = state.update { data -> data.copy(foodEntries = data.foodEntries.filter { it.id != id }) }

    override val meals = observe { it.meals }

    override suspend fun saveMeal(meal: SavedMeal) = state.update { data ->
        val id = if (meal.id == FoodEntry.NEW_ID) nextId(data.meals) { it.id } else meal.id
        data.copy(meals = data.meals.filter { it.id != id } + meal.copy(id = id))
    }

    override suspend fun deleteMeal(id: Long) = state.update { data -> data.copy(meals = data.meals.filter { it.id != id }) }

    override fun waterOn(date: LocalDate): Flow<Int> =
        observe { data -> data.water.filter { it.date == date }.sumOf { it.milliliters } }

    override suspend fun addWater(entry: WaterEntry) = state.update { it.copy(water = it.water + entry) }

    override suspend fun undoWater(date: LocalDate) = state.update { data ->
        val last = data.water.indexOfLast { it.date == date }
        data.copy(water = data.water.filterIndexed { index, _ -> index != last })
    }

    override val waterAdjustmentMl = observe { it.waterAdjustmentMl }

    override suspend fun saveWaterAdjustment(milliliters: Int) = state.update { it.copy(waterAdjustmentMl = milliliters) }

    companion object {
        val EMPTY = BackupSnapshot(
            profile = null, usualGym = null, customExercises = emptyList(), routines = emptyList(), checkIns = emptyList(),
            sessions = emptyList(), sets = emptyList(),
        )

        private fun <T> nextId(items: List<T>, idOf: (T) -> Long): Long = (items.maxOfOrNull(idOf) ?: 0) + 1

        private fun BackupSnapshot.withIds() = copy(
            meals = meals.mapIndexed { index, meal -> meal.copy(id = index + 1L) },
            foodEntries = foodEntries.mapIndexed { index, entry -> entry.copy(id = index + 1L) },
        )
    }
}
