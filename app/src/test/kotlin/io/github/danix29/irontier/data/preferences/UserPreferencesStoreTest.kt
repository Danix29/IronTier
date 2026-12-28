package io.github.danix29.irontier.data.preferences

import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.danix29.irontier.data.GYM
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.dataStoreIn
import io.github.danix29.irontier.domain.body.BodyMeasurements
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.settings.TrainingSettings
import io.github.danix29.irontier.domain.tier.BestRanks
import io.github.danix29.irontier.domain.tier.Tier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UserPreferencesStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dataStore by lazy { dataStoreIn(folder.root) }
    private val store by lazy { UserPreferencesStore(dataStore) }

    @Test
    fun `a new install has no profile and no gym`() = runTest {
        assertNull(store.profile.first())
        assertNull(store.usualGym.first())
    }

    @Test
    fun `the profile is saved whole and can be replaced`() = runTest {
        store.save(PROFILE)
        assertEquals(PROFILE, store.profile.first())

        store.save(PROFILE.copy(weightKg = 60.0))
        assertEquals(60.0, store.profile.first()!!.weightKg, 0.0)
    }

    @Test
    fun `the gym can be saved and cleared without touching the profile`() = runTest {
        store.save(PROFILE)
        store.saveUsualGym(GYM)
        assertEquals(GYM, store.usualGym.first())

        store.clearUsualGym()
        assertNull(store.usualGym.first())
        assertEquals(PROFILE, store.profile.first())
    }

    @Test
    fun `the celebrated tiers survive, and start again with other data`() = runTest {
        assertNull(store.ranks.first())
        val ranks = BestRanks(MuscleGroup.entries.associateWith { Tier.UNRANKED } + (MuscleGroup.CHEST to Tier.GOLD), Tier.SILVER)
        store.save(ranks)
        assertEquals(ranks, store.ranks.first())

        dataStore.edit { it[stringSetPreferencesKey("best_tiers")] = setOf("CHEST=GOLD", "TAIL=GOLD", "BICEPS=WOOD", "?") }
        assertEquals(BestRanks(mapOf(MuscleGroup.CHEST to Tier.GOLD), Tier.SILVER), store.ranks.first())

        store.replaceAll(PROFILE, usualGym = null)
        assertNull(store.ranks.first())
    }

    @Test
    fun `a gym on the equator and prime meridian is a real place`() = runTest {
        store.saveUsualGym(GeoPoint(0.0, 0.0))

        assertEquals(GeoPoint(0.0, 0.0), store.usualGym.first())
    }

    @Test
    fun `damaged values read as missing instead of crashing`() = runTest {
        store.save(PROFILE)
        store.saveUsualGym(GYM)
        dataStore.edit {
            it[stringPreferencesKey("birth_date")] = "ayer"
            it[doublePreferencesKey("gym_latitude")] = 500.0
        }

        assertNull(store.profile.first())
        assertNull(store.usualGym.first())
    }

    @Test
    fun `an incomplete profile reads as missing`() = runTest {
        store.save(PROFILE)
        dataStore.edit { it.remove(stringPreferencesKey("goal")) }

        assertNull(store.profile.first())
    }

    @Test
    fun `body composition is optional and can be taken away`() = runTest {
        val measured = PROFILE.copy(bodyFatPercent = 22.5, measurements = BodyMeasurements(33.0, 70.0, 96.0))
        store.save(measured)
        assertEquals(measured, store.profile.first())

        store.save(PROFILE)
        assertEquals(PROFILE, store.profile.first())
    }

    @Test
    fun `coach settings are remembered and restored with the rest`() = runTest {
        assertEquals(CoachSettings(), store.coachSettings.first())
        val careful = CoachSettings(setOf(Joint.SHOULDER), sessionMinutes = 45)
        store.save(careful)
        assertEquals(careful, store.coachSettings.first())

        store.save(CoachSettings())
        assertEquals(CoachSettings(), store.coachSettings.first())

        store.replaceAll(PROFILE, GYM, careful, activeGymId = "my_gym", waterAdjustmentMl = 250)
        assertEquals(careful, store.coachSettings.first())
        assertEquals("my_gym", store.activeGymId.first())
        assertEquals(250, store.waterAdjustmentMl.first())
    }

    @Test
    fun `settings have defaults and survive an import`() = runTest {
        assertEquals(TrainingSettings(), store.settings.first())
        val changed = TrainingSettings(restSound = false, restVibration = true, equipment = setOf(Equipment.DUMBBELL))
        store.save(changed)

        store.replaceAll(PROFILE, GYM)

        assertEquals(changed, store.settings.first())
    }

    @Test
    fun `replacing everything clears what is absent`() = runTest {
        store.save(PROFILE)
        store.saveUsualGym(GYM)

        store.replaceAll(profile = null, usualGym = null)

        assertNull(store.profile.first())
        assertNull(store.usualGym.first())
    }
}
