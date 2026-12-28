package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.data.CHECK_IN
import io.github.danix29.irontier.data.CUSTOM_EXERCISE
import io.github.danix29.irontier.data.CUSTOM_FOOD
import io.github.danix29.irontier.data.DAY
import io.github.danix29.irontier.data.DETAILED_EXERCISE
import io.github.danix29.irontier.data.FOOD_ENTRY
import io.github.danix29.irontier.data.GYM
import io.github.danix29.irontier.data.MY_GYM
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.PULL_UP_MARK
import io.github.danix29.irontier.data.REPORT
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.data.routineExercise
import io.github.danix29.irontier.domain.body.BodyMeasurements
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.model.MainLift
import io.github.danix29.irontier.domain.model.StrengthStandard
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.nutrition.MealItem
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.routine.Routine
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

internal val SNAPSHOT = BackupSnapshot(
    profile = PROFILE,
    usualGym = GYM,
    customExercises = listOf(CUSTOM_EXERCISE),
    routines = listOf(Routine("Brazo", listOf(routineExercise("custom_1")), id = 3)),
    checkIns = listOf(CHECK_IN.copy(id = 5)),
    sessions = listOf(WorkoutSession(7, NOW, NOW.plusSeconds(3600), checkInId = 5)),
    sets = listOf(performedSet(session = 7)),
)

/** Everything a version 2 file can carry. */
internal val FULL_SNAPSHOT = SNAPSHOT.copy(
    profile = PROFILE.copy(bodyFatPercent = 22.5, measurements = BodyMeasurements(33.0, 70.0, 96.0)),
    routines = SNAPSHOT.routines + Routine("Detallada", listOf(DETAILED_EXERCISE), id = 4),
    marks = listOf(PULL_UP_MARK),
    gyms = listOf(MY_GYM),
    activeGymId = MY_GYM.id,
    occupancy = listOf(REPORT),
    coach = CoachSettings(setOf(Joint.SHOULDER), sessionMinutes = 45),
    customFoods = listOf(CUSTOM_FOOD),
    meals = listOf(SavedMeal("Merienda", listOf(MealItem(CUSTOM_FOOD.id, 80.0)))),
    foodEntries = listOf(FOOD_ENTRY),
    water = listOf(WaterEntry(DAY, 500, NOW)),
    waterAdjustmentMl = 250,
)

class BackupCodecTest {
    private val golden2 = checkNotNull(javaClass.getResource("/backup-v2.json")).readText()

    private val golden = checkNotNull(javaClass.getResource("/backup-v1.json")).readText()

    @Test
    fun `a file written by version 1 can always be read`() {
        assertEquals(SNAPSHOT, BackupCodec.decode(golden))
    }

    @Test
    fun `a file written by version 2 can always be read`() {
        assertEquals(FULL_SNAPSHOT, BackupCodec.decode(golden2))
        assertEquals(FULL_SNAPSHOT, BackupCodec.decode(BackupCodec.encode(FULL_SNAPSHOT, NOW)))
    }

    @ParameterizedTest(name = "{2}")
    @CsvSource(
        delimiter = '|',
        value = [
            "\"foodId\": \"custom_food_1\", \"grams\": 80.0 } | \"foodId\": \"nope\", \"grams\": 80.0 } | meal with a missing food",
            "\"3-1-1-0\" | \"rápido\" | unreadable tempo",
            "\"variant\": \"PULL_UP_WEIGHTED\" | \"variant\": \"DIP_STRICT\" | variant of another exercise",
            "\"hour\": 19 | \"hour\": 24 | impossible hour",
            "\"bodyFatPercent\": 22.5 | \"bodyFatPercent\": 0.5 | impossible body fat",
            "\"barKg\": 15.0 | \"barKg\": -1.0 | impossible bar",
            "\"date\": \"2026-12-28\" | \"date\": \"2026-13-28\" | impossible day",
        ],
    )
    fun `damaged content of version 2 is rejected`(original: String, damaged: String, case: String) {
        val content = golden2.replace(original, damaged)

        assertFalse(content == golden2, "the replacement for '$case' did not match")
        assertThrows<InvalidBackupException> { BackupCodec.decode(content) }
    }

    @Test
    fun `what is written can be read back`() {
        assertEquals(SNAPSHOT, BackupCodec.decode(BackupCodec.encode(SNAPSHOT, NOW)))
    }

    @Test
    fun `every kind of standard survives`() {
        val standards = listOf(
            StrengthStandard.RelativeLoad(MainLift.SQUAT, 0.8),
            StrengthStandard.Repetitions(20, 15),
            StrengthStandard.HoldTime(90),
            null,
        )
        val exercises = standards.mapIndexed { index, it -> CUSTOM_EXERCISE.copy(id = "c$index", standard = it) }
        val snapshot = SNAPSHOT.copy(customExercises = exercises, routines = emptyList())

        assertEquals(snapshot, BackupCodec.decode(BackupCodec.encode(snapshot, NOW)))
    }

    @Test
    fun `an empty app can be exported`() {
        val empty = BackupSnapshot(null, null, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

        assertEquals(empty, BackupCodec.decode(BackupCodec.encode(empty, NOW)))
    }

    @Test
    fun `unknown fields are ignored`() {
        assertEquals(SNAPSHOT, BackupCodec.decode(golden.replaceFirst("{", "{ \"future\": [1, 2],")))
    }

    @Test
    fun `a newer version is reported as such even if its content changed`() {
        val newer = """{ "format": "irontier-backup", "version": 3, "sets": "otra cosa" }"""

        assertEquals(3, assertThrows<UnsupportedBackupVersionException> { BackupCodec.decode(newer) }.version)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "hola", "[]", "null", "{}", "{ \"version\": 1 }",
            "{ \"format\": \"otra-app\", \"version\": 1 }",
            "{ \"format\": \"irontier-backup\", \"version\": 0 }",
            "{ \"format\": \"irontier-backup\", \"version\": \"x\" }",
            "{ \"format\": \"irontier-backup\", \"version\": 1 }",
        ],
    )
    fun `files that are not a backup are rejected`(content: String) {
        assertThrows<InvalidBackupException> { BackupCodec.decode(content) }
    }

    @ParameterizedTest(name = "{2}")
    @CsvSource(
        delimiter = '|',
        value = [
            "\"weightKg\": 61.5, \"heightCm\" | \"weightKg\": -5, \"heightCm\" | impossible weight",
            "2000-02-29 | 2001-02-29 | impossible date",
            "\"sex\": \"FEMALE\" | \"sex\": \"OTHER\" | unknown enum value",
            "checkin_1.webp | ../../databases/irontier.webp | path traversal in a photo",
            "\"latitude\": 40.4168, \"longitude\": -3.7038 } | \"latitude\": 95, \"longitude\": 0 } | impossible coordinates",
            "\"targetMin\": 6 | \"targetMin\": 11 | inverted range",
            "\"endedAt\": 1798462800000 | \"endedAt\": 1 | session ending before it starts",
            "\"sessionId\": 7 | \"sessionId\": 8 | set of a missing session",
            "\"checkInId\": 5 | \"checkInId\": 6 | session of a missing check-in",
            "\"exerciseId\": \"custom_1\" | \"exerciseId\": \"nope\" | routine with a missing exercise",
            "\"id\": \"custom_1\" | \"id\": \"bench_press\" | custom exercise replacing a built-in one",
            "\"id\": 7 | \"id\": 0 | reserved identifier",
        ],
    )
    fun `damaged content is rejected`(original: String, damaged: String, case: String) {
        val content = golden.replace(original, damaged)

        assertFalse(content == golden, "the replacement for '$case' did not match")
        assertThrows<InvalidBackupException> { BackupCodec.decode(content) }
    }

    @Test
    fun `duplicated identifiers are rejected`() {
        val duplicated = SNAPSHOT.copy(sessions = SNAPSHOT.sessions + SNAPSHOT.sessions)

        assertThrows<InvalidBackupException> { BackupCodec.decode(BackupCodec.encode(duplicated, NOW)) }
    }

    @Test
    fun `at most one session can be in progress`() {
        val open = WorkoutSession(8, NOW)
        val one = SNAPSHOT.copy(sessions = SNAPSHOT.sessions + open)
        val two = one.copy(sessions = one.sessions + open.copy(id = 9))

        assertEquals(one, BackupCodec.decode(BackupCodec.encode(one, NOW)))
        assertThrows<InvalidBackupException> { BackupCodec.decode(BackupCodec.encode(two, NOW)) }
    }

    @Test
    fun `history of deleted exercises is still valid`() {
        val orphan = SNAPSHOT.copy(sets = listOf(performedSet(session = 7, exercise = "deleted")))

        assertEquals(orphan, BackupCodec.decode(BackupCodec.encode(orphan, NOW)))
    }
}
