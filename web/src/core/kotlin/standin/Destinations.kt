@file:Suppress("PackageDirectoryMismatch")

package io.github.danix29.irontier.presentation.nav

import androidx.lifecycle.SavedStateHandle

// The destinations with arguments that the view models of the app read.

data class FoodDestination(val epochDay: Long, val slot: String) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.destination as FoodDestination
    }
}

data class RecipesDestination(val epochDay: Long, val slot: String) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.destination as RecipesDestination
    }
}

data class RoutineEditorDestination(val routineId: Long) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.destination as RoutineEditorDestination
    }
}
