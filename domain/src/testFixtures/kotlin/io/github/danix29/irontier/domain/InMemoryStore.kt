package io.github.danix29.irontier.domain

import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.checkin.LocationFix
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
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.FoodRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.settings.TrainingSettings
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class InMemoryStore(
    profile: UserProfile?,
    exercises: Collection<Exercise>,
) : ProfileRepository,
    ExerciseRepository,
    WorkoutRepository,
    MobilityRepository,
    GymRepository,
    CheckInRepository,
    RoutineRepository,
    SettingsRepository,
    BaselineRepository,
    CoachRepository,
    GymProfileRepository,
    FoodRepository,
    DiaryRepository {
    val sets = MutableStateFlow(emptyList<PerformedSet>())
    override val profile = MutableStateFlow(profile)
    override val exercises = MutableStateFlow(exercises.toList())
    override val drills = MutableStateFlow(MobilityCatalog.drills)
    override val activeSession = MutableStateFlow<WorkoutSession?>(null)
    override val usualGym = MutableStateFlow<GeoPoint?>(null)
    override val checkIns = MutableStateFlow(emptyList<CheckIn>())
    override val routines = MutableStateFlow(emptyList<Routine>())
    override val settings = MutableStateFlow(TrainingSettings())

    override val marks = MutableStateFlow(emptyList<BaselineMark>())
    override val coachSettings = MutableStateFlow(CoachSettings())
    override val gyms = MutableStateFlow(GymCatalog.gyms)
    override val activeGym = MutableStateFlow(GymCatalog.BASIC_FIT_HILADOS)
    override val occupancyReports = MutableStateFlow(emptyList<OccupancyReport>())
    override val sharedOccupancy = MutableStateFlow(emptyList<SharedOccupancy>())

    override val foods = MutableStateFlow(FoodCatalog.foods)
    val entries = MutableStateFlow(emptyList<FoodEntry>())
    override val meals = MutableStateFlow(emptyList<SavedMeal>())
    val water = MutableStateFlow(emptyList<WaterEntry>())
    override val waterAdjustmentMl = MutableStateFlow(0)

    override suspend fun search(query: String, limit: Int): List<Food> = FoodSearch.search(foods.value, query, limit)

    override suspend fun recentFoods(limit: Int): List<Food> = entries.value.asReversed()
        .mapNotNull { entry -> foods.value.firstOrNull { it.id == entry.foodId } }.distinct().take(limit)

    override suspend fun saveFood(food: Food) {
        foods.value = foods.value.filter { it.id != food.id } + food
    }

    override suspend fun deleteFood(id: String) {
        foods.value = foods.value.filter { it.id != id }
    }

    override fun entriesOn(date: LocalDate): Flow<List<FoodEntry>> = entries.map { all -> all.filter { it.date == date } }

    override suspend fun log(entries: List<FoodEntry>) {
        val first = this.entries.value.size + 1L
        this.entries.value += entries.mapIndexed { index, entry -> entry.copy(id = first + index) }
    }

    override suspend fun deleteEntry(id: Long) {
        entries.value = entries.value.filter { it.id != id }
    }

    override suspend fun saveMeal(meal: SavedMeal) {
        val id = if (meal.id == FoodEntry.NEW_ID) meals.value.size + 1L else meal.id
        meals.value = meals.value.filter { it.id != id } + meal.copy(id = id)
    }

    override suspend fun deleteMeal(id: Long) {
        meals.value = meals.value.filter { it.id != id }
    }

    override fun waterOn(date: LocalDate): Flow<Int> = water.map { all -> all.filter { it.date == date }.sumOf { it.milliliters } }

    override suspend fun addWater(entry: WaterEntry) {
        water.value += entry
    }

    override suspend fun undoWater(date: LocalDate) {
        water.value.lastOrNull { it.date == date }?.let { water.value -= it }
    }

    override suspend fun saveWaterAdjustment(milliliters: Int) {
        waterAdjustmentMl.value = milliliters
    }

    override suspend fun saveMark(mark: BaselineMark) {
        marks.value = marks.value.filter { it.exerciseId != mark.exerciseId } + mark
    }

    override suspend fun deleteMark(exerciseId: String) {
        marks.value = marks.value.filter { it.exerciseId != exerciseId }
    }

    override suspend fun save(settings: CoachSettings) {
        coachSettings.value = settings
    }

    override suspend fun saveGym(gym: GymProfile) {
        gyms.value = gyms.value.filter { it.id != gym.id } + gym
        if (activeGym.value.id == gym.id) activeGym.value = gym
    }

    override suspend fun deleteGym(id: String) {
        gyms.value = gyms.value.filter { it.id != id }
    }

    override suspend fun selectGym(id: String) {
        activeGym.value = gyms.value.first { it.id == id }
    }

    override suspend fun addReport(report: OccupancyReport) {
        occupancyReports.value += report
    }

    override suspend fun save(profile: UserProfile) {
        this.profile.value = profile
    }

    override suspend fun save(exercise: Exercise) {
        exercises.value += exercise
    }

    override suspend fun delete(id: String) {
        exercises.value = exercises.value.filter { it.id != id }
    }

    override fun setsSince(since: Instant): Flow<List<PerformedSet>> =
        sets.map { all -> all.filter { it.completedAt >= since } }

    val finished = MutableStateFlow(emptyList<WorkoutSession>())

    override val verifiedStarts: Flow<List<Instant>> =
        finished.map { sessions -> sessions.filter { it.checkInId != null }.map { it.startedAt } }

    override val finishedStarts: Flow<List<Instant>> = finished.map { sessions -> sessions.map { it.startedAt }.sorted() }

    override suspend fun setsBefore(session: WorkoutSession, exerciseIds: Set<String>): List<PerformedSet> =
        sets.value.filter { it.exerciseId in exerciseIds && it.sessionId != session.id && it.completedAt < session.startedAt }

    override suspend fun setsOf(exerciseId: String): List<PerformedSet> = sets.value.filter { it.exerciseId == exerciseId }

    override suspend fun finishedSession(id: Long): FinishedSession? = finished.value.firstOrNull { it.id == id }?.let { session ->
        FinishedSession(session, sets.value.filter { it.sessionId == id }, checkIns.value.firstOrNull { it.id == session.checkInId })
    }

    override suspend fun add(sets: List<PerformedSet>) {
        this.sets.value += sets
    }

    override suspend fun deleteLastSet(sessionId: Long, exerciseId: String) {
        sets.value -= sets.value.last { it.sessionId == sessionId && it.exerciseId == exerciseId }
    }

    override suspend fun startSession(startedAt: Instant, checkInId: Long?, workout: Workout): Long {
        activeSession.value?.let { return it.id }
        activeSession.value = WorkoutSession(startedAt.epochSecond, startedAt, null, checkInId, workout.title, workout.exercises)
        return startedAt.epochSecond
    }

    override suspend fun updateExercises(sessionId: Long, exercises: List<RoutineExercise>) {
        activeSession.value = activeSession.value?.copy(exercises = exercises)
    }

    override suspend fun finishSession(id: Long, endedAt: Instant) {
        activeSession.value?.let { finished.value += it.copy(endedAt = endedAt) }
        activeSession.value = null
    }

    override suspend fun discardSession(id: Long) {
        activeSession.value = null
        sets.value = sets.value.filter { it.sessionId != id }
    }

    override suspend fun saveUsualGym(point: GeoPoint) {
        usualGym.value = point
    }

    override suspend fun clearUsualGym() {
        usualGym.value = null
    }

    override suspend fun add(fix: LocationFix, photo: ByteArray): Long {
        val id = checkIns.value.size + 1L
        checkIns.value += CheckIn(fix.point, fix.accuracyMeters, fix.capturedAt, "photo.webp", id)
        return id
    }

    override suspend fun delete(checkIn: CheckIn) {
        checkIns.value -= checkIn
    }

    override fun photoOf(checkIn: CheckIn) = File(checkIn.photoFileName)

    override suspend fun save(routine: Routine): Long {
        val id = if (routine.id == Routine.NEW_ID) (routines.value.maxOfOrNull { it.id } ?: 0) + 1 else routine.id
        routines.value = routines.value.filter { it.id != id } + routine.copy(id = id)
        return id
    }

    override suspend fun delete(id: Long) {
        routines.value = routines.value.filter { it.id != id }
    }

    override suspend fun save(settings: TrainingSettings) {
        this.settings.value = settings
    }
}
