package io.github.danix29.irontier.domain

import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** Guards the Clean Architecture boundary: the domain must stay runnable on a plain JVM. */
class DomainPurityTest {
    @ParameterizedTest
    @ValueSource(
        strings = [
            "android.content.Context",
            "androidx.compose.runtime.Composer",
            "androidx.room.RoomDatabase",
            "dagger.hilt.android.HiltAndroidApp",
        ],
    )
    fun `framework classes are absent from the domain classpath`(className: String) {
        assertThrows<ClassNotFoundException> { Class.forName(className) }
    }
}
