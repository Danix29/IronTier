package io.github.danix29.irontier.web

import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.settings.TrainingSettings
import io.github.danix29.irontier.domain.tier.BestRanks
import io.github.danix29.irontier.domain.tier.Tier
import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PreferencesTest {
    @Test
    fun `settings and rest survive being written and read again`() {
        val rest = RestPeriod(Instant.parse("2026-12-28T18:01:30Z"), Duration.ofSeconds(90))
        val written = Preferences(TrainingSettings(restSound = false, restVibration = true, equipment = setOf(Equipment.BARBELL)), rest)
        assertEquals(written, Preferences.decode(written.encode()))
        val celebrated = written.copy(ranks = BestRanks(mapOf(MuscleGroup.CHEST to Tier.GOLD, MuscleGroup.CORE to Tier.UNRANKED), Tier.SILVER))
        assertEquals(celebrated, Preferences.decode(celebrated.encode()))
        assertEquals(Preferences(), Preferences.decode(Preferences().encode()))
    }

    @Test
    fun `anything unreadable gives the default settings`() {
        listOf(null, "", "{", "[]", """{"sound":"loud"}""").forEach { assertEquals(Preferences(), Preferences.decode(it), "$it") }
    }

    @Test
    fun `equipment that no longer exists is ignored`() {
        val json = """{"sound":true,"vibration":true,"equipment":["CABLE","JETPACK"]}"""
        assertEquals(setOf(Equipment.CABLE), Preferences.decode(json).settings.equipment)
    }
}
