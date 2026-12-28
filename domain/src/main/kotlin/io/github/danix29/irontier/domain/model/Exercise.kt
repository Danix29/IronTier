package io.github.danix29.irontier.domain.model

enum class Mechanic { COMPOUND, ISOLATION }

enum class Equipment { BARBELL, DUMBBELL, MACHINE, CABLE, BODYWEIGHT }

enum class LoadType { EXTERNAL, BODYWEIGHT, DURATION }

/**
 * @property stimulus share of a hard set each muscle receives: 1.0 for primary muscles, less for secondary ones.
 * @property minExperience lowest level the generator proposes it to. Users can still add it by hand at any level.
 * @property bodyweightFraction share of body weight lifted on top of the external load (1.0 in a pull-up, more when a single
 *   limb does the work of two).
 */
data class Exercise(
    val id: String,
    val name: String,
    val mechanic: Mechanic,
    val equipment: Equipment,
    val loadType: LoadType,
    val stimulus: Map<MuscleGroup, Double>,
    val bodyweightFraction: Double = 0.0,
    val standard: StrengthStandard? = null,
    val minExperience: ExperienceLevel = ExperienceLevel.BEGINNER,
    val isCustom: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(name.isNotBlank()) { "name must not be blank" }
        require(stimulus.values.all { it > 0.0 && it <= PRIMARY_STIMULUS }) { "stimulus must be in (0, 1]: $stimulus" }
        require(stimulus.containsValue(PRIMARY_STIMULUS)) { "at least one muscle must be primary: $stimulus" }
        require(bodyweightFraction in 0.0..2.0) { "bodyweightFraction must be in 0..2, was $bodyweightFraction" }
    }

    val primaryMuscles: Set<MuscleGroup>
        get() = stimulus.filterValues { it == PRIMARY_STIMULUS }.keys

    companion object {
        const val PRIMARY_STIMULUS = 1.0
        const val SECONDARY_STIMULUS = 0.5
    }
}
