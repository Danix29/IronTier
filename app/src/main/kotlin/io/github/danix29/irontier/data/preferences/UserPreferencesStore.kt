package io.github.danix29.irontier.data.preferences

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.danix29.irontier.domain.body.BodyMeasurements
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.nutrition.HydrationPlanner
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.settings.TrainingSettings
import io.github.danix29.irontier.domain.tier.BestRanks
import io.github.danix29.irontier.domain.tier.RankMemory
import io.github.danix29.irontier.domain.tier.Tier
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Damaged or incomplete values read as missing, so the user is asked again instead of the app crashing. */
@Singleton
internal class UserPreferencesStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ProfileRepository, GymRepository, SettingsRepository, CoachRepository, RankMemory {
    private val preferences: Flow<Preferences> = dataStore.data.catch { error ->
        if (error !is IOException) throw error
        Log.w(TAG, "preferences could not be read", error)
        emit(emptyPreferences())
    }

    override val profile: Flow<UserProfile?> = preferences.map(::readProfile).distinctUntilChanged()

    override val usualGym: Flow<GeoPoint?> = preferences.map(::readGym).distinctUntilChanged()

    override val settings: Flow<TrainingSettings> = preferences.map(::readSettings).distinctUntilChanged()

    override val coachSettings: Flow<CoachSettings> = preferences.map(::readCoach).distinctUntilChanged()

    /** Null until the user chooses one. */
    val activeGymId: Flow<String?> = preferences.map { it[ACTIVE_GYM] }.distinctUntilChanged()

    val waterAdjustmentMl: Flow<Int> = preferences.map { it[WATER_ADJUSTMENT] ?: 0 }.distinctUntilChanged()

    /** The celebrated tiers are not in backups: after importing one, they start again from what it brings. */
    override val ranks: Flow<BestRanks?> = preferences.map(::readRanks).distinctUntilChanged()

    override suspend fun save(ranks: BestRanks) {
        dataStore.edit {
            it[GLOBAL_TIER] = ranks.global.name
            it[BEST_TIERS] = ranks.muscles.mapTo(mutableSetOf()) { (muscle, tier) -> "${muscle.name}=${tier.name}" }
        }
    }

    override suspend fun save(settings: CoachSettings) {
        dataStore.edit { it.write(settings) }
    }

    suspend fun saveActiveGym(id: String) {
        dataStore.edit { it[ACTIVE_GYM] = id }
    }

    suspend fun saveWaterAdjustment(milliliters: Int) {
        dataStore.edit { it[WATER_ADJUSTMENT] = milliliters.coerceIn(HydrationPlanner.ADJUSTMENT_RANGE_ML) }
    }

    override suspend fun save(settings: TrainingSettings) {
        dataStore.edit {
            it[REST_SOUND] = settings.restSound
            it[REST_VIBRATION] = settings.restVibration
            it[EQUIPMENT] = settings.equipment.mapTo(mutableSetOf()) { item -> item.name }
        }
    }

    override suspend fun save(profile: UserProfile) {
        dataStore.edit { it.write(profile) }
    }

    override suspend fun saveUsualGym(point: GeoPoint) {
        dataStore.edit { it.write(point) }
    }

    override suspend fun clearUsualGym() {
        dataStore.edit {
            it.remove(GYM_LATITUDE)
            it.remove(GYM_LONGITUDE)
        }
    }

    /** Replaces everything in one atomic write; null clears it. Settings belong to the phone and stay. */
    suspend fun replaceAll(
        profile: UserProfile?,
        usualGym: GeoPoint?,
        coach: CoachSettings = CoachSettings(),
        activeGymId: String? = null,
        waterAdjustmentMl: Int = 0,
    ) {
        dataStore.edit {
            USER_KEYS.forEach { key -> it.remove(key) }
            if (profile != null) it.write(profile)
            if (usualGym != null) it.write(usualGym)
            it.write(coach)
            if (activeGymId != null) it[ACTIVE_GYM] = activeGymId
            it[WATER_ADJUSTMENT] = waterAdjustmentMl.coerceIn(HydrationPlanner.ADJUSTMENT_RANGE_ML)
        }
    }

    private fun MutablePreferences.write(profile: UserProfile) {
        this[SEX] = profile.sex.name
        this[BIRTH_DATE] = profile.birthDate.toString()
        this[WEIGHT_KG] = profile.weightKg
        this[HEIGHT_CM] = profile.heightCm
        this[EXPERIENCE] = profile.experience.name
        this[GOAL] = profile.goal.name
        this[ACTIVITY] = profile.activity.name
        this[TRAINING_DAYS] = profile.trainingDaysPerWeek
        writeOrRemove(BODY_FAT, profile.bodyFatPercent)
        writeOrRemove(NECK_CM, profile.measurements?.neckCm)
        writeOrRemove(WAIST_CM, profile.measurements?.waistCm)
        writeOrRemove(HIP_CM, profile.measurements?.hipCm)
    }

    private fun <T : Any> MutablePreferences.writeOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun MutablePreferences.write(coach: CoachSettings) {
        this[DISCOMFORT] = coach.discomfort.mapTo(mutableSetOf()) { it.name }
        writeOrRemove(SESSION_MINUTES, coach.sessionMinutes)
    }

    private fun MutablePreferences.write(gym: GeoPoint) {
        this[GYM_LATITUDE] = gym.latitude
        this[GYM_LONGITUDE] = gym.longitude
    }

    private fun readProfile(preferences: Preferences): UserProfile? = readOrNull("profile") {
        UserProfile(
            sex = BiologicalSex.valueOf(preferences[SEX] ?: return null),
            birthDate = LocalDate.parse(preferences[BIRTH_DATE] ?: return null),
            weightKg = preferences[WEIGHT_KG] ?: return null,
            heightCm = preferences[HEIGHT_CM] ?: return null,
            experience = ExperienceLevel.valueOf(preferences[EXPERIENCE] ?: return null),
            goal = TrainingGoal.valueOf(preferences[GOAL] ?: return null),
            activity = ActivityLevel.valueOf(preferences[ACTIVITY] ?: return null),
            trainingDaysPerWeek = preferences[TRAINING_DAYS] ?: return null,
            bodyFatPercent = preferences[BODY_FAT],
            measurements = readMeasurements(preferences),
        )
    }

    private fun readMeasurements(preferences: Preferences): BodyMeasurements? = BodyMeasurements(
        neckCm = preferences[NECK_CM] ?: return null,
        waistCm = preferences[WAIST_CM] ?: return null,
        hipCm = preferences[HIP_CM],
    )

    private fun readCoach(preferences: Preferences) = CoachSettings(
        discomfort = Joint.entries.filterTo(mutableSetOf()) { it.name in preferences[DISCOMFORT].orEmpty() },
        sessionMinutes = preferences[SESSION_MINUTES]?.takeIf { it in CoachSettings.MINUTES_RANGE },
    )

    private fun readGym(preferences: Preferences): GeoPoint? = readOrNull("usual gym") {
        GeoPoint(
            latitude = preferences[GYM_LATITUDE] ?: return null,
            longitude = preferences[GYM_LONGITUDE] ?: return null,
        )
    }

    /** What a newer version wrote and this one does not know is ignored. */
    private fun readRanks(preferences: Preferences): BestRanks? {
        fun tier(name: String?) = Tier.entries.firstOrNull { it.name == name }
        val best = preferences[BEST_TIERS].orEmpty().associate { it.substringBefore('=') to tier(it.substringAfter('=')) }
        return BestRanks(
            muscles = MuscleGroup.entries.mapNotNull { muscle -> best[muscle.name]?.let { muscle to it } }.toMap(),
            global = tier(preferences[GLOBAL_TIER]) ?: return null,
        )
    }

    /** Unknown equipment names, for example from a newer version, are ignored. */
    private fun readSettings(preferences: Preferences): TrainingSettings {
        val default = TrainingSettings()
        return TrainingSettings(
            restSound = preferences[REST_SOUND] ?: default.restSound,
            restVibration = preferences[REST_VIBRATION] ?: default.restVibration,
            equipment = preferences[EQUIPMENT]
                ?.let { names -> Equipment.entries.filterTo(mutableSetOf()) { it.name in names } }
                ?: default.equipment,
        )
    }

    private inline fun <T> readOrNull(what: String, read: () -> T): T? = try {
        read()
    } catch (error: IllegalArgumentException) {
        logDamaged(what, error)
    } catch (error: DateTimeException) {
        logDamaged(what, error)
    }

    /** Logs only the error type: messages could contain personal data. */
    private fun logDamaged(what: String, error: Exception): Nothing? {
        Log.w(TAG, "stored $what is damaged: ${error.javaClass.simpleName}")
        return null
    }

    companion object {
        const val FILE_NAME = "user"
        private const val TAG = "UserPreferencesStore"
        private val SEX = stringPreferencesKey("sex")
        private val BIRTH_DATE = stringPreferencesKey("birth_date")
        private val WEIGHT_KG = doublePreferencesKey("weight_kg")
        private val HEIGHT_CM = doublePreferencesKey("height_cm")
        private val EXPERIENCE = stringPreferencesKey("experience")
        private val GOAL = stringPreferencesKey("goal")
        private val ACTIVITY = stringPreferencesKey("activity")
        private val TRAINING_DAYS = intPreferencesKey("training_days")
        private val GYM_LATITUDE = doublePreferencesKey("gym_latitude")
        private val GYM_LONGITUDE = doublePreferencesKey("gym_longitude")
        private val BODY_FAT = doublePreferencesKey("body_fat_percent")
        private val NECK_CM = doublePreferencesKey("neck_cm")
        private val WAIST_CM = doublePreferencesKey("waist_cm")
        private val HIP_CM = doublePreferencesKey("hip_cm")
        private val DISCOMFORT = stringSetPreferencesKey("discomfort")
        private val SESSION_MINUTES = intPreferencesKey("session_minutes")
        private val ACTIVE_GYM = stringPreferencesKey("active_gym")
        private val WATER_ADJUSTMENT = intPreferencesKey("water_adjustment_ml")
        private val GLOBAL_TIER = stringPreferencesKey("global_tier")
        private val BEST_TIERS = stringSetPreferencesKey("best_tiers")
        private val USER_KEYS = listOf(
            SEX, BIRTH_DATE, WEIGHT_KG, HEIGHT_CM, EXPERIENCE, GOAL, ACTIVITY, TRAINING_DAYS, GYM_LATITUDE, GYM_LONGITUDE,
            BODY_FAT, NECK_CM, WAIST_CM, HIP_CM, DISCOMFORT, SESSION_MINUTES, ACTIVE_GYM, WATER_ADJUSTMENT,
            GLOBAL_TIER, BEST_TIERS,
        )
        private val REST_SOUND = booleanPreferencesKey("rest_sound")
        private val REST_VIBRATION = booleanPreferencesKey("rest_vibration")
        private val EQUIPMENT = stringSetPreferencesKey("equipment")
    }
}
