package io.github.danix29.irontier.domain.settings

import io.github.danix29.irontier.domain.model.Equipment

data class TrainingSettings(
    val restSound: Boolean = true,
    val restVibration: Boolean = true,
    val equipment: Set<Equipment> = Equipment.entries.toSet(),
)
