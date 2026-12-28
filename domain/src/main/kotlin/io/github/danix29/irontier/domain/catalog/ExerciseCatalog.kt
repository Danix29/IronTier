package io.github.danix29.irontier.domain.catalog

import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Equipment.BARBELL
import io.github.danix29.irontier.domain.model.Equipment.BODYWEIGHT
import io.github.danix29.irontier.domain.model.Equipment.CABLE
import io.github.danix29.irontier.domain.model.Equipment.DUMBBELL
import io.github.danix29.irontier.domain.model.Equipment.MACHINE
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.ExperienceLevel.ADVANCED
import io.github.danix29.irontier.domain.model.ExperienceLevel.BEGINNER
import io.github.danix29.irontier.domain.model.ExperienceLevel.INTERMEDIATE
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.MainLift
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.Mechanic.COMPOUND
import io.github.danix29.irontier.domain.model.Mechanic.ISOLATION
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.MuscleGroup.BICEPS
import io.github.danix29.irontier.domain.model.MuscleGroup.CALVES
import io.github.danix29.irontier.domain.model.MuscleGroup.CHEST
import io.github.danix29.irontier.domain.model.MuscleGroup.CORE
import io.github.danix29.irontier.domain.model.MuscleGroup.DELTS_ANTERIOR
import io.github.danix29.irontier.domain.model.MuscleGroup.DELTS_LATERAL
import io.github.danix29.irontier.domain.model.MuscleGroup.DELTS_POSTERIOR
import io.github.danix29.irontier.domain.model.MuscleGroup.FOREARMS
import io.github.danix29.irontier.domain.model.MuscleGroup.GLUTES
import io.github.danix29.irontier.domain.model.MuscleGroup.HAMSTRINGS
import io.github.danix29.irontier.domain.model.MuscleGroup.LATS
import io.github.danix29.irontier.domain.model.MuscleGroup.LOWER_BACK
import io.github.danix29.irontier.domain.model.MuscleGroup.QUADS
import io.github.danix29.irontier.domain.model.MuscleGroup.TRAPS
import io.github.danix29.irontier.domain.model.MuscleGroup.TRICEPS
import io.github.danix29.irontier.domain.model.StrengthStandard
import io.github.danix29.irontier.domain.model.StrengthStandard.HoldTime
import io.github.danix29.irontier.domain.model.StrengthStandard.RelativeLoad
import io.github.danix29.irontier.domain.model.StrengthStandard.Repetitions

/**
 * Built-in exercises. Names are user-facing data, hence in Spanish.
 *
 * Strength standards:
 * - Squat, bench press and deadlift use published norms (see [MainLift]).
 * - Single-leg heel raise is anchored on published medians (24 repetitions in men, 21 in women; Hébert-Losier
 *   et al., 2017, https://pubmed.ncbi.nlm.nih.gov/28886865/), placed at GOLD. MASTER at twice that is an own estimate.
 * - EVERY OTHER proportion, repetition count and hold time is an OWN ESTIMATE, not a published norm.
 * - Machines and cables have none: pulleys and levers make their loads impossible to compare between gyms.
 *
 * Minimum level (own judgement): lifting most of the body weight or a demanding technique needs INTERMEDIATE.
 */
object ExerciseCatalog {
    val exercises: List<Exercise> = listOf(
        // Chest
        loaded("bench_press", "Press de banca", COMPOUND, BARBELL, listOf(CHEST), listOf(TRICEPS, DELTS_ANTERIOR), bench(1.0)),
        loaded("incline_dumbbell_press", "Press inclinado con mancuernas", COMPOUND, DUMBBELL, listOf(CHEST), listOf(DELTS_ANTERIOR, TRICEPS), bench(0.75)),
        loaded("dumbbell_bench_press", "Press plano con mancuernas", COMPOUND, DUMBBELL, listOf(CHEST), listOf(TRICEPS, DELTS_ANTERIOR), bench(0.8)),
        loaded("machine_chest_press", "Press de pecho en máquina", COMPOUND, MACHINE, listOf(CHEST), listOf(TRICEPS, DELTS_ANTERIOR)),
        loaded("cable_fly", "Cruce de poleas", ISOLATION, CABLE, listOf(CHEST)),
        loaded("pec_deck", "Contractora de pecho", ISOLATION, MACHINE, listOf(CHEST)),
        bodyweight("push_up", "Flexiones", COMPOUND, 0.64, listOf(CHEST), listOf(TRICEPS, DELTS_ANTERIOR), Repetitions(60, 35)),
        // Steps of the push-up ladder. Their repetitions ask for the same strength as the 60 and 35 of the strict one.
        bodyweight("knee_push_up", "Flexiones con rodillas", COMPOUND, 0.49, listOf(CHEST), listOf(TRICEPS, DELTS_ANTERIOR), Repetitions(88, 55)),
        bodyweight("incline_push_up", "Flexiones inclinadas", COMPOUND, 0.55, listOf(CHEST), listOf(TRICEPS, DELTS_ANTERIOR), Repetitions(75, 46)),
        bodyweight("diamond_push_up", "Flexiones diamante", COMPOUND, 0.68, listOf(TRICEPS, CHEST), listOf(DELTS_ANTERIOR), Repetitions(55, 31), level = INTERMEDIATE),
        bodyweight("decline_push_up", "Flexiones declinadas", COMPOUND, 0.7, listOf(CHEST), listOf(TRICEPS, DELTS_ANTERIOR), Repetitions(52, 29), level = INTERMEDIATE),
        bodyweight("archer_push_up", "Flexiones arquero", COMPOUND, 0.9, listOf(CHEST), listOf(TRICEPS, DELTS_ANTERIOR), Repetitions(34, 16), level = ADVANCED),
        // Back
        bodyweight("pull_up", "Dominadas", COMPOUND, 1.0, listOf(LATS), listOf(BICEPS, FOREARMS, DELTS_POSTERIOR), bench(0.9), level = INTERMEDIATE),
        // The load of the assisted versions is what is really lifted: body weight minus assistance.
        loaded("assisted_pull_up", "Dominadas asistidas en máquina", COMPOUND, MACHINE, listOf(LATS), listOf(BICEPS, FOREARMS, DELTS_POSTERIOR), bench(0.9)),
        bodyweight("inverted_row", "Remo invertido", COMPOUND, 0.6, listOf(LATS), listOf(TRAPS, BICEPS, DELTS_POSTERIOR), Repetitions(40, 25)),
        loaded("barbell_row", "Remo con barra", COMPOUND, BARBELL, listOf(LATS), listOf(TRAPS, BICEPS, DELTS_POSTERIOR), bench(0.9)),
        loaded("dumbbell_row", "Remo con mancuerna", COMPOUND, DUMBBELL, listOf(LATS), listOf(TRAPS, BICEPS, DELTS_POSTERIOR)),
        loaded("lat_pulldown", "Jalón al pecho", COMPOUND, CABLE, listOf(LATS), listOf(BICEPS, FOREARMS)),
        loaded("seated_cable_row", "Remo sentado en polea", COMPOUND, CABLE, listOf(LATS), listOf(TRAPS, BICEPS, DELTS_POSTERIOR)),
        loaded("machine_row", "Remo en máquina", COMPOUND, MACHINE, listOf(LATS), listOf(TRAPS, BICEPS, DELTS_POSTERIOR)),
        loaded("barbell_shrug", "Encogimientos con barra", ISOLATION, BARBELL, listOf(TRAPS), listOf(FOREARMS), deadlift(0.75)),
        loaded("dumbbell_shrug", "Encogimientos con mancuernas", ISOLATION, DUMBBELL, listOf(TRAPS), listOf(FOREARMS), deadlift(0.6)),
        bodyweight("prone_y_raise", "Elevación en Y tumbado", ISOLATION, 0.1, listOf(TRAPS, DELTS_POSTERIOR), standard = Repetitions(40, 40)),
        // Shoulders
        loaded("overhead_press", "Press militar", COMPOUND, BARBELL, listOf(DELTS_ANTERIOR), listOf(TRICEPS, DELTS_LATERAL), bench(0.62)),
        loaded("dumbbell_shoulder_press", "Press de hombros con mancuernas", COMPOUND, DUMBBELL, listOf(DELTS_ANTERIOR), listOf(TRICEPS, DELTS_LATERAL), bench(0.55)),
        loaded("machine_shoulder_press", "Press de hombros en máquina", COMPOUND, MACHINE, listOf(DELTS_ANTERIOR), listOf(TRICEPS, DELTS_LATERAL)),
        bodyweight("pike_push_up", "Flexiones en pica", COMPOUND, 0.7, listOf(DELTS_ANTERIOR), listOf(TRICEPS, DELTS_LATERAL), Repetitions(30, 18), level = INTERMEDIATE),
        loaded("lateral_raise", "Elevaciones laterales", ISOLATION, DUMBBELL, listOf(DELTS_LATERAL), standard = bench(0.2)),
        loaded("cable_lateral_raise", "Elevaciones laterales en polea", ISOLATION, CABLE, listOf(DELTS_LATERAL)),
        loaded("reverse_fly", "Pájaros con mancuernas", ISOLATION, DUMBBELL, listOf(DELTS_POSTERIOR), standard = bench(0.2)),
        loaded("face_pull", "Face pull", ISOLATION, CABLE, listOf(DELTS_POSTERIOR), listOf(TRAPS)),
        // Arms
        bodyweight("chin_up", "Dominadas supinas", COMPOUND, 1.0, listOf(LATS, BICEPS), listOf(FOREARMS), bench(0.95), level = INTERMEDIATE),
        loaded("barbell_curl", "Curl con barra", ISOLATION, BARBELL, listOf(BICEPS), listOf(FOREARMS), bench(0.4)),
        loaded("dumbbell_curl", "Curl con mancuernas", ISOLATION, DUMBBELL, listOf(BICEPS), listOf(FOREARMS), bench(0.36)),
        loaded("cable_curl", "Curl en polea", ISOLATION, CABLE, listOf(BICEPS), listOf(FOREARMS)),
        bodyweight("dip", "Fondos en paralelas", COMPOUND, 1.0, listOf(TRICEPS, CHEST), listOf(DELTS_ANTERIOR), bench(1.05), level = INTERMEDIATE),
        loaded("assisted_dip", "Fondos asistidos en máquina", COMPOUND, MACHINE, listOf(TRICEPS, CHEST), listOf(DELTS_ANTERIOR), bench(1.05)),
        loaded("close_grip_bench_press", "Press de banca con agarre cerrado", COMPOUND, BARBELL, listOf(TRICEPS), listOf(CHEST, DELTS_ANTERIOR), bench(0.85)),
        loaded("overhead_triceps_extension", "Extensión de tríceps sobre la cabeza", ISOLATION, DUMBBELL, listOf(TRICEPS), standard = bench(0.3)),
        loaded("triceps_pushdown", "Extensión de tríceps en polea", ISOLATION, CABLE, listOf(TRICEPS)),
        loaded("reverse_curl", "Curl inverso", ISOLATION, BARBELL, listOf(FOREARMS), listOf(BICEPS), bench(0.28)),
        loaded("wrist_curl", "Curl de muñeca", ISOLATION, DUMBBELL, listOf(FOREARMS), standard = bench(0.3)),
        timed("dead_hang", "Suspensión en barra", listOf(FOREARMS), HoldTime(180)),
        // Trunk
        timed("plank", "Plancha", listOf(CORE), HoldTime(300)),
        bodyweight("hanging_leg_raise", "Elevación de piernas colgado", ISOLATION, 0.4, listOf(CORE), listOf(FOREARMS), Repetitions(25, 18), level = INTERMEDIATE),
        loaded("cable_crunch", "Crunch en polea", ISOLATION, CABLE, listOf(CORE)),
        loaded("deadlift", "Peso muerto", COMPOUND, BARBELL, listOf(LOWER_BACK, HAMSTRINGS, GLUTES), listOf(QUADS, TRAPS, FOREARMS), deadlift(1.0)),
        loaded("back_extension_machine", "Extensión lumbar en máquina", ISOLATION, MACHINE, listOf(LOWER_BACK)),
        timed("superman_hold", "Superman isométrico", listOf(LOWER_BACK), HoldTime(180)),
        // Legs
        loaded("back_squat", "Sentadilla trasera", COMPOUND, BARBELL, listOf(QUADS, GLUTES), listOf(LOWER_BACK), squat(1.0)),
        loaded("front_squat", "Sentadilla frontal", COMPOUND, BARBELL, listOf(QUADS), listOf(GLUTES, CORE), squat(0.82), level = INTERMEDIATE),
        loaded("goblet_squat", "Sentadilla goblet", COMPOUND, DUMBBELL, listOf(QUADS), listOf(GLUTES, CORE)),
        loaded("bulgarian_split_squat", "Sentadilla búlgara", COMPOUND, DUMBBELL, listOf(QUADS, GLUTES), level = INTERMEDIATE),
        loaded("leg_press", "Prensa de piernas", COMPOUND, MACHINE, listOf(QUADS), listOf(GLUTES)),
        loaded("leg_extension", "Extensión de cuádriceps", ISOLATION, MACHINE, listOf(QUADS)),
        bodyweight("split_squat", "Zancada estática", COMPOUND, 0.8, listOf(QUADS), listOf(GLUTES), Repetitions(50, 45)),
        bodyweight("pistol_squat", "Sentadilla a una pierna (pistol)", COMPOUND, 1.45, listOf(QUADS, GLUTES), standard = Repetitions(14, 11), level = ADVANCED),
        loaded("dumbbell_lunge", "Zancadas con mancuernas", COMPOUND, DUMBBELL, listOf(QUADS, GLUTES), listOf(HAMSTRINGS)),
        loaded("romanian_deadlift", "Peso muerto rumano", COMPOUND, BARBELL, listOf(HAMSTRINGS), listOf(GLUTES, LOWER_BACK), deadlift(0.75)),
        loaded("dumbbell_romanian_deadlift", "Peso muerto rumano con mancuernas", COMPOUND, DUMBBELL, listOf(HAMSTRINGS), listOf(GLUTES, LOWER_BACK), deadlift(0.6)),
        loaded("leg_curl", "Curl femoral", ISOLATION, MACHINE, listOf(HAMSTRINGS)),
        bodyweight("nordic_curl", "Curl nórdico", ISOLATION, 0.8, listOf(HAMSTRINGS), standard = Repetitions(12, 8), level = ADVANCED),
        loaded("hip_thrust", "Hip thrust", COMPOUND, BARBELL, listOf(GLUTES), listOf(HAMSTRINGS), squat(1.15)),
        bodyweight("single_leg_glute_bridge", "Puente de glúteo a una pierna", ISOLATION, 0.5, listOf(GLUTES), listOf(HAMSTRINGS), Repetitions(40, 40)),
        bodyweight("single_leg_calf_raise", "Elevación de talón a una pierna", ISOLATION, 1.0, listOf(CALVES), standard = Repetitions(48, 42)),
        loaded("machine_calf_raise", "Elevación de talones en máquina", ISOLATION, MACHINE, listOf(CALVES)),
    )

    private fun bench(proportion: Double) = RelativeLoad(MainLift.BENCH_PRESS, proportion)

    private fun squat(proportion: Double) = RelativeLoad(MainLift.SQUAT, proportion)

    private fun deadlift(proportion: Double) = RelativeLoad(MainLift.DEADLIFT, proportion)

    private fun loaded(
        id: String,
        name: String,
        mechanic: Mechanic,
        equipment: Equipment,
        primary: List<MuscleGroup>,
        secondary: List<MuscleGroup> = emptyList(),
        standard: StrengthStandard? = null,
        level: ExperienceLevel = BEGINNER,
    ) = Exercise(id, name, mechanic, equipment, LoadType.EXTERNAL, stimulus(primary, secondary), standard = standard, minExperience = level)

    private fun bodyweight(
        id: String,
        name: String,
        mechanic: Mechanic,
        fraction: Double,
        primary: List<MuscleGroup>,
        secondary: List<MuscleGroup> = emptyList(),
        standard: StrengthStandard,
        level: ExperienceLevel = BEGINNER,
    ) = Exercise(id, name, mechanic, BODYWEIGHT, LoadType.BODYWEIGHT, stimulus(primary, secondary), fraction, standard, level)

    private fun timed(id: String, name: String, primary: List<MuscleGroup>, standard: HoldTime) =
        Exercise(id, name, ISOLATION, BODYWEIGHT, LoadType.DURATION, stimulus(primary, emptyList()), standard = standard)

    private fun stimulus(primary: List<MuscleGroup>, secondary: List<MuscleGroup>): Map<MuscleGroup, Double> =
        primary.associateWith { Exercise.PRIMARY_STIMULUS } + secondary.associateWith { Exercise.SECONDARY_STIMULUS }
}
