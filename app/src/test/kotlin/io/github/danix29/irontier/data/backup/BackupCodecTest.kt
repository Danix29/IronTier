package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.data.CHECK_IN
import io.github.danix29.irontier.data.CUSTOM_EXERCISE
import io.github.danix29.irontier.data.GYM
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.data.routineExercise
import io.github.danix29.irontier.domain.model.MainLift
import io.github.danix29.irontier.domain.model.StrengthStandard
import io.github.danix29.irontier.domain.model.WorkoutSession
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

class BackupCodecTest {
    private val golden = checkNotNull(javaClass.getResource("/backup-v1.json")).readText()

    @Test
    fun `a file written by version 1 can always be read`() {
        assertEquals(SNAPSHOT, BackupCodec.decode(golden))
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
        val newer = """{ "format": "irontier-backup", "version": 2, "sets": "otra cosa" }"""

        assertEquals(2, assertThrows<UnsupportedBackupVersionException> { BackupCodec.decode(newer) }.version)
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
