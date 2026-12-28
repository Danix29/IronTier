package io.github.danix29.irontier.domain.catalog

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

/** @property prescription user-facing amount, in Spanish like the rest of the catalog data. */
data class MobilityDrill(
    val id: String,
    val name: String,
    val prescription: String,
    val muscles: Set<MuscleGroup>,
)

/** Dynamic drills only: long static stretching right before lifting is deliberately left out. */
object MobilityCatalog {
    val drills: List<MobilityDrill> = listOf(
        MobilityDrill("band_pull_apart", "Aperturas con goma", "15 repeticiones", setOf(DELTS_POSTERIOR, TRAPS, DELTS_LATERAL)),
        MobilityDrill("scapular_push_up", "Flexiones escapulares", "10 repeticiones", setOf(CHEST, DELTS_ANTERIOR, TRICEPS)),
        MobilityDrill("scapular_pull_up", "Dominadas escapulares", "8 repeticiones", setOf(LATS, TRAPS, FOREARMS)),
        MobilityDrill("arm_circles", "Círculos de brazos", "10 por sentido", setOf(DELTS_ANTERIOR, DELTS_LATERAL, DELTS_POSTERIOR)),
        MobilityDrill("thoracic_rotation", "Rotación torácica en cuadrupedia", "8 por lado", setOf(LATS, CORE, TRAPS)),
        MobilityDrill("wrist_circles", "Círculos de muñeca y codo", "10 por sentido", setOf(FOREARMS, BICEPS, TRICEPS)),
        MobilityDrill("cat_camel", "Gato-camello", "8 repeticiones", setOf(LOWER_BACK, CORE)),
        MobilityDrill("bird_dog", "Bird dog", "6 por lado", setOf(CORE, LOWER_BACK, GLUTES)),
        MobilityDrill("bodyweight_squat", "Sentadilla profunda sin peso", "10 repeticiones", setOf(QUADS, GLUTES)),
        MobilityDrill("hip_hinge", "Bisagra de cadera sin peso", "10 repeticiones", setOf(HAMSTRINGS, GLUTES, LOWER_BACK)),
        MobilityDrill("leg_swings", "Balanceos de pierna", "10 por lado", setOf(HAMSTRINGS, QUADS)),
        MobilityDrill("ankle_rocks", "Movilidad de tobillo en rodilla", "10 por lado", setOf(CALVES)),
    )
}
