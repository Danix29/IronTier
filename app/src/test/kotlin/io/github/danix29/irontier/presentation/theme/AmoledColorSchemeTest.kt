package io.github.danix29.irontier.presentation.theme

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AmoledColorSchemeTest {
    @Test
    fun `full-screen roles are pure black`() {
        val fullScreenRoles = with(AmoledColorScheme) {
            mapOf("background" to background, "surface" to surface, "surfaceDim" to surfaceDim)
        }

        fullScreenRoles.forEach { (role, color) -> assertEquals(Color(0xFF000000), color, role) }
    }
}
