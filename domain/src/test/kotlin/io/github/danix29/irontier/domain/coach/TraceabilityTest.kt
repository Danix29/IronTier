package io.github.danix29.irontier.domain.coach

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** Keeps docs/rutinas-100-mejoras.md honest: every rule has a class that names it and a test that runs. */
class TraceabilityTest {
    private data class Row(val id: String, val engine: String, val testClass: String, val testName: String)

    private val rows = File("../docs/rutinas-100-mejoras.md").readLines().mapNotNull { line ->
        ROW.matchEntire(line)?.destructured?.let { (id, engine, testClass, testName) -> Row(id, engine, testClass, testName) }
    }

    @Test
    fun `the document has the hundred rules in order`() {
        assertEquals((1..100).map { "R%03d".format(it) }, rows.map { it.id })
    }

    @Test
    fun `every rule is implemented in the class the document says`() {
        val sources = File("src/main/kotlin").walk().filter { it.extension == "kt" }.map { it.readText() }.toList()
        val missing = rows.filter { row ->
            val declaration = Regex("(class|object) ${row.engine}\\b")
            sources.none { declaration.containsMatchIn(it) && row.id in it }
        }
        assertTrue(missing.isEmpty(), "without implementation: ${missing.map { "${it.id} in ${it.engine}" }}")
    }

    @Test
    fun `every rule has the test the document says`() {
        val missing = rows.filter { row ->
            val type = runCatching { Class.forName("$PACKAGE.${row.testClass}") }.getOrNull()
            type?.declaredMethods?.none { it.name == row.testName && it.isAnnotationPresent(Test::class.java) } ?: true
        }
        assertTrue(missing.isEmpty(), "without test: ${missing.map { it.id }}")
    }

    private companion object {
        const val PACKAGE = "io.github.danix29.irontier.domain.coach"
        val ROW = Regex("""\| (R\d{3}) \| .+ \| `(\w+)` \| `(\w+)` · (.+) \|""")
    }
}
