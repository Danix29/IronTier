package io.github.danix29.irontier.domain.catalog

import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MainLift
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.StrengthStandard

enum class MovementPattern {
    HORIZONTAL_PUSH,
    VERTICAL_PUSH,
    HORIZONTAL_PULL,
    VERTICAL_PULL,
    SQUAT,
    SINGLE_LEG,
    HINGE,
    CHEST_FLY,
    LATERAL_RAISE,
    REAR_DELT,
    SHRUG,
    ELBOW_FLEXION,
    ELBOW_EXTENSION,
    GRIP,
    TRUNK_FLEXION,
    TRUNK_EXTENSION,
    KNEE_EXTENSION,
    KNEE_FLEXION,
    HIP_EXTENSION,
    CALF,
    ;

    val isPush: Boolean get() = this == HORIZONTAL_PUSH || this == VERTICAL_PUSH
    val isPull: Boolean get() = this == HORIZONTAL_PULL || this == VERTICAL_PULL
}

/** Muscle length at which the exercise is hardest. */
enum class ResistanceProfile { LENGTHENED, MIDDLE, SHORTENED }

enum class Joint { SHOULDER, ELBOW, WRIST, LOWER_BACK, HIP, KNEE }

/**
 * How an exercise compares with a main lift, to translate loads between exercises.
 * Where it differs from [StrengthStandard], it is because machines have a ratio but no comparable standard.
 */
data class LoadRatio(val anchor: MainLift, val proportion: Double)

/**
 * What the coach needs to know about an exercise. All of it is own judgement, not published data.
 *
 * @property neuralDemand 1 (a wrist curl) to 5 (a deadlift).
 * @property isAxial it loads the spine.
 * @property stressed joints that work close to their limit.
 */
data class ExerciseTraits(
    val pattern: MovementPattern,
    val profile: ResistanceProfile,
    val station: Station,
    val ratio: LoadRatio?,
    val neuralDemand: Int,
    val isAxial: Boolean = false,
    val isUnilateral: Boolean = false,
    val stressed: Set<Joint> = emptySet(),
) {
    companion object {
        /** Steps of a calisthenics progression. The generator picks the base exercise and the coach the step. */
        val LADDER_STEPS = setOf(
            "knee_push_up", "incline_push_up", "diamond_push_up", "decline_push_up", "archer_push_up",
            "assisted_pull_up", "assisted_dip", "pistol_squat",
        )

        fun of(exercise: Exercise): ExerciseTraits = TABLE[exercise.id] ?: guess(exercise)

        // id: pattern, profile, station, ratio to B(ench) S(quat) D(eadlift), neural demand, A(xial) U(nilateral), joints
        private val TABLE: Map<String, ExerciseTraits> = """
            bench_press HORIZONTAL_PUSH LENGTHENED BENCH B1.0 4 - SHOULDER,WRIST
            incline_dumbbell_press HORIZONTAL_PUSH LENGTHENED DUMBBELLS B0.75 3 - SHOULDER
            dumbbell_bench_press HORIZONTAL_PUSH LENGTHENED DUMBBELLS B0.8 3 - -
            machine_chest_press HORIZONTAL_PUSH MIDDLE CHEST_PRESS B0.9 2 - -
            cable_fly CHEST_FLY MIDDLE CABLES B0.3 1 - SHOULDER
            pec_deck CHEST_FLY MIDDLE PEC_DECK B0.45 1 - SHOULDER
            push_up HORIZONTAL_PUSH LENGTHENED MATS - 2 - WRIST
            knee_push_up HORIZONTAL_PUSH LENGTHENED MATS - 1 - WRIST
            incline_push_up HORIZONTAL_PUSH LENGTHENED MATS - 1 - -
            diamond_push_up HORIZONTAL_PUSH LENGTHENED MATS - 2 - WRIST,ELBOW
            decline_push_up HORIZONTAL_PUSH LENGTHENED MATS - 2 - WRIST,SHOULDER
            archer_push_up HORIZONTAL_PUSH LENGTHENED MATS - 3 U WRIST,SHOULDER
            pull_up VERTICAL_PULL LENGTHENED PULL_UP_BAR B0.9 4 - ELBOW,SHOULDER
            assisted_pull_up VERTICAL_PULL LENGTHENED ASSISTED_MACHINE B0.9 3 - -
            inverted_row HORIZONTAL_PULL SHORTENED RACK - 2 - -
            barbell_row HORIZONTAL_PULL SHORTENED PLATFORM B0.9 4 A LOWER_BACK
            dumbbell_row HORIZONTAL_PULL SHORTENED DUMBBELLS B0.42 2 U -
            lat_pulldown VERTICAL_PULL LENGTHENED LAT_PULLDOWN B0.8 2 - -
            seated_cable_row HORIZONTAL_PULL MIDDLE CABLES B0.8 2 - -
            machine_row HORIZONTAL_PULL MIDDLE ROW_MACHINE B0.85 2 - -
            barbell_shrug SHRUG SHORTENED PLATFORM D0.75 2 A -
            dumbbell_shrug SHRUG SHORTENED DUMBBELLS D0.6 1 - -
            prone_y_raise REAR_DELT SHORTENED MATS - 1 - -
            overhead_press VERTICAL_PUSH LENGTHENED RACK B0.62 4 A SHOULDER,LOWER_BACK
            dumbbell_shoulder_press VERTICAL_PUSH LENGTHENED DUMBBELLS B0.55 3 - SHOULDER
            machine_shoulder_press VERTICAL_PUSH MIDDLE SHOULDER_PRESS B0.55 2 - -
            pike_push_up VERTICAL_PUSH LENGTHENED MATS - 3 - SHOULDER,WRIST
            lateral_raise LATERAL_RAISE SHORTENED DUMBBELLS B0.2 1 - -
            cable_lateral_raise LATERAL_RAISE LENGTHENED CABLES B0.09 1 U -
            reverse_fly REAR_DELT SHORTENED DUMBBELLS B0.2 1 - -
            face_pull REAR_DELT SHORTENED CABLES B0.35 1 - -
            chin_up VERTICAL_PULL LENGTHENED PULL_UP_BAR B0.95 4 - ELBOW,SHOULDER
            barbell_curl ELBOW_FLEXION MIDDLE PLATFORM B0.4 1 - WRIST,ELBOW
            dumbbell_curl ELBOW_FLEXION MIDDLE DUMBBELLS B0.36 1 - -
            cable_curl ELBOW_FLEXION MIDDLE CABLES B0.36 1 - -
            dip HORIZONTAL_PUSH LENGTHENED DIP_STATION B1.05 4 - SHOULDER,ELBOW
            assisted_dip HORIZONTAL_PUSH LENGTHENED ASSISTED_MACHINE B1.05 3 - SHOULDER
            close_grip_bench_press HORIZONTAL_PUSH MIDDLE BENCH B0.85 3 - ELBOW,WRIST
            overhead_triceps_extension ELBOW_EXTENSION LENGTHENED DUMBBELLS B0.3 1 - ELBOW
            triceps_pushdown ELBOW_EXTENSION SHORTENED CABLES B0.4 1 - -
            reverse_curl GRIP MIDDLE PLATFORM B0.28 1 - WRIST
            wrist_curl GRIP LENGTHENED DUMBBELLS B0.3 1 - WRIST
            dead_hang GRIP LENGTHENED PULL_UP_BAR - 1 - SHOULDER
            plank TRUNK_FLEXION MIDDLE MATS - 1 - -
            hanging_leg_raise TRUNK_FLEXION SHORTENED PULL_UP_BAR - 2 - SHOULDER
            cable_crunch TRUNK_FLEXION MIDDLE CABLES B0.6 1 - -
            deadlift HINGE LENGTHENED PLATFORM D1.0 5 A LOWER_BACK,HIP
            back_extension_machine TRUNK_EXTENSION SHORTENED BACK_EXTENSION D0.35 1 - LOWER_BACK
            superman_hold TRUNK_EXTENSION SHORTENED MATS - 1 - -
            back_squat SQUAT LENGTHENED RACK S1.0 5 A LOWER_BACK,KNEE
            front_squat SQUAT LENGTHENED RACK S0.82 5 A KNEE,WRIST
            goblet_squat SQUAT LENGTHENED DUMBBELLS S0.35 2 - -
            leg_press SQUAT LENGTHENED LEG_PRESS S1.7 3 - -
            bulgarian_split_squat SINGLE_LEG LENGTHENED DUMBBELLS S0.4 3 U KNEE
            split_squat SINGLE_LEG LENGTHENED MATS - 2 U -
            pistol_squat SINGLE_LEG LENGTHENED MATS - 3 U KNEE,HIP
            dumbbell_lunge SINGLE_LEG LENGTHENED DUMBBELLS S0.4 3 U KNEE
            leg_extension KNEE_EXTENSION SHORTENED LEG_EXTENSION S0.45 1 - KNEE
            romanian_deadlift HINGE LENGTHENED PLATFORM D0.75 4 A LOWER_BACK
            dumbbell_romanian_deadlift HINGE LENGTHENED DUMBBELLS D0.6 3 - -
            leg_curl KNEE_FLEXION MIDDLE LEG_CURL S0.35 1 - -
            nordic_curl KNEE_FLEXION LENGTHENED MATS - 2 - KNEE
            hip_thrust HIP_EXTENSION SHORTENED PLATFORM S1.15 3 - -
            single_leg_glute_bridge HIP_EXTENSION SHORTENED MATS - 1 U -
            single_leg_calf_raise CALF LENGTHENED MATS - 1 U -
            machine_calf_raise CALF LENGTHENED CALF_MACHINE S0.8 1 - -
        """.trim().lines().associate { line ->
            val field = line.trim().split(' ')
            field[0] to ExerciseTraits(
                pattern = MovementPattern.valueOf(field[1]),
                profile = ResistanceProfile.valueOf(field[2]),
                station = Station.valueOf(field[3]),
                ratio = ratioOf(field[4]),
                neuralDemand = field[5].toInt(),
                isAxial = 'A' in field[6],
                isUnilateral = 'U' in field[6],
                stressed = if (field[7] == "-") emptySet() else field[7].split(',').map(Joint::valueOf).toSet(),
            )
        }

        private fun ratioOf(text: String): LoadRatio? {
            val anchor = when (text.first()) {
                'B' -> MainLift.BENCH_PRESS
                'S' -> MainLift.SQUAT
                'D' -> MainLift.DEADLIFT
                else -> return null
            }
            return LoadRatio(anchor, text.drop(1).toDouble())
        }

        /** Custom exercises only have muscles and equipment, so the rest is deduced from them. */
        private fun guess(exercise: Exercise): ExerciseTraits {
            val isCompound = exercise.mechanic == Mechanic.COMPOUND
            return ExerciseTraits(
                pattern = patternOf(exercise.primaryMuscles.minBy { it.ordinal }, isCompound),
                profile = ResistanceProfile.MIDDLE,
                station = when (exercise.equipment) {
                    Equipment.BARBELL -> Station.PLATFORM
                    Equipment.DUMBBELL -> Station.DUMBBELLS
                    Equipment.MACHINE -> Station.OTHER_MACHINE
                    Equipment.CABLE -> Station.CABLES
                    Equipment.BODYWEIGHT -> Station.MATS
                },
                ratio = (exercise.standard as? StrengthStandard.RelativeLoad)?.let { LoadRatio(it.anchor, it.proportion) },
                neuralDemand = if (isCompound) 3 else 1,
            )
        }

        private fun patternOf(muscle: MuscleGroup, isCompound: Boolean): MovementPattern = when (muscle) {
            MuscleGroup.CHEST -> if (isCompound) MovementPattern.HORIZONTAL_PUSH else MovementPattern.CHEST_FLY
            MuscleGroup.LATS -> if (isCompound) MovementPattern.HORIZONTAL_PULL else MovementPattern.VERTICAL_PULL
            MuscleGroup.TRAPS -> MovementPattern.SHRUG
            MuscleGroup.DELTS_ANTERIOR -> MovementPattern.VERTICAL_PUSH
            MuscleGroup.DELTS_LATERAL -> MovementPattern.LATERAL_RAISE
            MuscleGroup.DELTS_POSTERIOR -> MovementPattern.REAR_DELT
            MuscleGroup.BICEPS -> MovementPattern.ELBOW_FLEXION
            MuscleGroup.TRICEPS -> MovementPattern.ELBOW_EXTENSION
            MuscleGroup.FOREARMS -> MovementPattern.GRIP
            MuscleGroup.CORE -> MovementPattern.TRUNK_FLEXION
            MuscleGroup.LOWER_BACK -> MovementPattern.TRUNK_EXTENSION
            MuscleGroup.QUADS -> if (isCompound) MovementPattern.SQUAT else MovementPattern.KNEE_EXTENSION
            MuscleGroup.HAMSTRINGS -> if (isCompound) MovementPattern.HINGE else MovementPattern.KNEE_FLEXION
            MuscleGroup.GLUTES -> MovementPattern.HIP_EXTENSION
            MuscleGroup.CALVES -> MovementPattern.CALF
        }
    }
}
