package io.github.danix29.irontier.domain.repository

import io.github.danix29.irontier.domain.backup.BackupSummary
import io.github.danix29.irontier.domain.backup.ImportResult
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.checkin.LocationFix
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.SharedOccupancy
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.FinishedSession
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.settings.TrainingSettings
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    /** Emits null until the user completes their profile. */
    val profile: Flow<UserProfile?>

    suspend fun save(profile: UserProfile)
}

interface GymRepository {
    /** Emits null when the user has not saved a usual gym. */
    val usualGym: Flow<GeoPoint?>

    suspend fun saveUsualGym(point: GeoPoint)

    suspend fun clearUsualGym()
}

interface BaselineRepository {
    /** At most one per exercise. */
    val marks: Flow<List<BaselineMark>>

    /** Creates or replaces the mark of its exercise. */
    suspend fun saveMark(mark: BaselineMark)

    suspend fun deleteMark(exerciseId: String)
}

interface CoachRepository {
    val coachSettings: Flow<CoachSettings>

    suspend fun save(settings: CoachSettings)
}

/** Gyms described by their equipment. Where the usual one is for check-ins belongs to [GymRepository]. */
interface GymProfileRepository {
    val gyms: Flow<List<GymProfile>>

    val activeGym: Flow<GymProfile>

    val occupancyReports: Flow<List<OccupancyReport>>

    /** What others have reported. Empty unless the online mode is on. */
    val sharedOccupancy: Flow<List<SharedOccupancy>>

    /** Creates or updates a gym. Built-in ones can be edited too. */
    suspend fun saveGym(gym: GymProfile)

    /** Deletes a gym created by the user, or puts a built-in one back as it came. */
    suspend fun deleteGym(id: String)

    suspend fun selectGym(id: String)

    /** Kept on the phone. With the online mode on it is also added, without a name, to the shared one. */
    suspend fun addReport(report: OccupancyReport)
}

/** Foods of the catalog and those created by the user. Never leaves the phone. */
interface FoodRepository {
    val foods: Flow<List<Food>>

    suspend fun search(query: String, limit: Int): List<Food>

    /** The last ones logged, newest first. */
    suspend fun recentFoods(limit: Int): List<Food>

    /** Creates or updates a custom food. Built-in ones are read-only. */
    suspend fun saveFood(food: Food)

    /** Deletes a custom food and takes it out of the favourite meals. What was logged is kept. */
    suspend fun deleteFood(id: String)
}

interface DiaryRepository {
    fun entriesOn(date: LocalDate): Flow<List<FoodEntry>>

    suspend fun log(entries: List<FoodEntry>)

    suspend fun deleteEntry(id: Long)

    val meals: Flow<List<SavedMeal>>

    suspend fun saveMeal(meal: SavedMeal)

    suspend fun deleteMeal(id: Long)

    /** Millilitres drunk that day. */
    fun waterOn(date: LocalDate): Flow<Int>

    suspend fun addWater(entry: WaterEntry)

    /** Takes back the last drink of the day, if any. */
    suspend fun undoWater(date: LocalDate)

    /** What the user adds to or takes off the calculated goal. */
    val waterAdjustmentMl: Flow<Int>

    suspend fun saveWaterAdjustment(milliliters: Int)
}

interface SettingsRepository {
    val settings: Flow<TrainingSettings>

    suspend fun save(settings: TrainingSettings)
}

interface ExerciseRepository {
    val exercises: Flow<List<Exercise>>

    /** Creates or updates a custom exercise. Built-in ones are read-only. */
    suspend fun save(exercise: Exercise)

    /** Deletes a custom exercise and removes it from routines. Its past sets are kept. */
    suspend fun delete(id: String)
}

interface MobilityRepository {
    val drills: Flow<List<MobilityDrill>>
}

interface RoutineRepository {
    val routines: Flow<List<Routine>>

    /** Creates the routine when its id is [Routine.NEW_ID], otherwise replaces it. Returns its id. */
    suspend fun save(routine: Routine): Long

    suspend fun delete(id: Long)
}

interface WorkoutRepository {
    /** The session in progress, or null. */
    val activeSession: Flow<WorkoutSession?>

    fun setsSince(since: Instant): Flow<List<PerformedSet>>

    /** Start of every finished session opened by a check-in that still exists. */
    val verifiedStarts: Flow<List<Instant>>

    /** Start of every finished session, oldest first. */
    val finishedStarts: Flow<List<Instant>>

    /** The whole history of an exercise, oldest first. */
    suspend fun setsOf(exerciseId: String): List<PerformedSet>

    /** What was done of those exercises before [session] started, oldest first. */
    suspend fun setsBefore(session: WorkoutSession, exerciseIds: Set<String>): List<PerformedSet>

    /** Null while it is in progress or when it no longer exists. */
    suspend fun finishedSession(id: Long): FinishedSession?

    /** Returns the session already in progress, if any, so a double tap never opens two. */
    suspend fun startSession(startedAt: Instant, checkInId: Long?, workout: Workout): Long

    /** Changes the plan of a session in progress. */
    suspend fun updateExercises(sessionId: Long, exercises: List<RoutineExercise>)

    suspend fun finishSession(id: Long, endedAt: Instant)

    /** Deletes a session together with its sets. */
    suspend fun discardSession(id: Long)

    suspend fun add(sets: List<PerformedSet>)

    suspend fun deleteLastSet(sessionId: Long, exerciseId: String)
}

interface CheckInRepository {
    /** Newest first. */
    val checkIns: Flow<List<CheckIn>>

    /** @param photo WebP image, kept in private storage. */
    suspend fun add(fix: LocationFix, photo: ByteArray): Long

    /** Deletes the record and its photo. The session it opened is kept. */
    suspend fun delete(checkIn: CheckIn)

    /** The file may be missing, for example after importing a backup from another phone. */
    fun photoOf(checkIn: CheckIn): File
}

/** Local files only. Callers own the streams and handle their IOExceptions. */
interface BackupRepository {
    /** Writes everything except the check-in photos. */
    suspend fun export(output: OutputStream): BackupSummary

    /** Writes one row per set, for spreadsheets. It cannot be imported back. Returns the number of sets. */
    suspend fun exportCsv(output: OutputStream): Int

    /** Writes one row per food or drink logged. Returns how many. */
    suspend fun exportDiaryCsv(output: OutputStream): Int

    /** Replaces all user data, or changes nothing if the file is not valid. */
    suspend fun import(input: InputStream): ImportResult
}
