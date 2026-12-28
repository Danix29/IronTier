package io.github.danix29.irontier.presentation.nav

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

@Serializable
data object BodyDestination

@Serializable
data object TrainDestination

@Serializable
data object NutritionDestination

@Serializable
data object SettingsDestination

@Serializable
data object CircleDestination

@Serializable
data object AddFriendDestination

@Serializable
data object RoomDestination

@Serializable
data object OnlineDestination

@Serializable
data class FriendDestination(val friendId: String) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.toRoute<FriendDestination>()
    }
}

@Serializable
data object SessionDestination

@Serializable
data object ProfileDestination

@Serializable
data object CustomExercisesDestination

@Serializable
data object CheckInsDestination

/** What to train after the check-in: a day of the plan, a saved routine or, with neither, a free session. */
@Serializable
data class CheckInDestination(val title: String, val planDay: Int? = null, val routineId: Long? = null) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.toRoute<CheckInDestination>()
    }
}

@Serializable
data class RoutineEditorDestination(val routineId: Long) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.toRoute<RoutineEditorDestination>()
    }
}

@Serializable
data class ExerciseEditorDestination(val exerciseId: String? = null) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.toRoute<ExerciseEditorDestination>()
    }
}
