package io.github.danix29.irontier.web

import io.github.danix29.irontier.data.backup.BackupCodec
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The script that is deployed, run by Node, has to give the same results as the JVM that Android uses. */
class EngineReportTest {
    private val fromScript = File(System.getProperty("engineReport")).readText().lines()
    private val fromJvm = runBlocking { withTimeout(60_000) { EngineReport().write() } }.lines()

    @Test
    fun `gives the same formats, plans, loads, tiers and recipes`() {
        assertEquals(fromJvm.dropLast(1).joinToString("\n"), fromScript.dropLast(1).joinToString("\n"))
    }

    @Test
    fun `writes a backup that Android reads with the same content`() {
        // Written differently (80 instead of 80.0), so what has to match is what is read.
        assertEquals(BackupCodec.decode(fromJvm.last()), BackupCodec.decode(fromScript.last()))
    }
}
