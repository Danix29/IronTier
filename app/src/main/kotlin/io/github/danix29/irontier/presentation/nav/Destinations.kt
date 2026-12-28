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

/** @property slot name of the meal. */
@Serializable
data class FoodDestination(val epochDay: Long, val slot: String) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.toRoute<FoodDestination>()
    }
}

/** @property slot name of the meal. */
@Serializable
data class RecipesDestination(val epochDay: Long, val slot: String) {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.toRoute<RecipesDestination>()
    }
}

@Serializable
data object ProfileDestination

@Serializable
data object MarksDestination

@Serializable
data object ShareAppDestination

@Serializable
data object GymDestination

@Serializable
data object CustomExercisesDestination

@Serializable
data object CheckInsDestination

/** @property plan what to train after the check-in, written by [PlanCodec]. Empty in a free session. */
@Serializable
data class CheckInDestination(val title: String, val plan: String = "") {
    companion object {
        fun from(savedState: SavedStateHandle) = savedState.toRoute<CheckInDestination>()
    }
}

/** A saved routine detailed for today. */
@Serializable
data class RoutineDestination(val routineId: Long)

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
