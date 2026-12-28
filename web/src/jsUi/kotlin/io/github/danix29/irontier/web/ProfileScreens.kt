package io.github.danix29.irontier.web

import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.BodyComposition
import io.github.danix29.irontier.domain.body.BodyFatSource
import io.github.danix29.irontier.domain.body.CalisthenicsVariant
import io.github.danix29.irontier.domain.body.VariantLoad
import io.github.danix29.irontier.domain.coach.LoadMath
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.components.setText
import io.github.danix29.irontier.presentation.marks.MarkForm
import io.github.danix29.irontier.presentation.marks.MarkRow
import io.github.danix29.irontier.presentation.marks.MarksViewModel
import io.github.danix29.irontier.presentation.profile.BodyFatInput
import io.github.danix29.irontier.presentation.profile.ProfileForm
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.LocalDate
import kotlin.math.roundToInt

/** @param onBack null on the first run, when there is nowhere to go back to. */
internal fun Ui.profileScreen(graph: Graph, onBack: (() -> Unit)?, onSaved: () -> Unit) = scope("profile") {
    val profile = model { graph.profile() }
    val form = profile.form.observed()
    val today = profile.today()
    val change = { changed: ProfileForm -> profile.change(changed) }
    page(
        t(if (onBack == null) R.string.profile_welcome else R.string.profile),
        onBack,
        actions = { mainButton(t(R.string.save), form.toProfile(today) != null) { profile.save(onSaved) } },
    ) {
        if (onBack == null) hint(t(R.string.profile_intro))
        sectionTitle(t(R.string.sex))
        choices(BiologicalSex.entries, { it == form.sex }, { t(it.label) }) { change(form.copy(sex = it)) }
        sectionTitle(t(R.string.birth_date))
        val isWrong = form.isBirthDateWritten && !form.isBirthDateValid(today)
        row("thirds") {
            numberField(form.day, R.string.day, { change(form.copy(day = it)) }, 2, isWrong)
            numberField(form.month, R.string.month, { change(form.copy(month = it)) }, 2, isWrong)
            numberField(form.year, R.string.year, { change(form.copy(year = it)) }, 4, isWrong)
        }
        if (isWrong) hint(t(R.string.birth_date_error), IronColors.Error)
        row("halves") {
            numberField(form.weight, R.string.body_weight, { change(form.copy(weight = it)) }, 5, form.weight.length > 1 && !form.isWeightValid, true)
            numberField(form.height, R.string.height, { change(form.copy(height = it)) }, 5, form.height.length > 2 && !form.isHeightValid, true)
        }
        sectionTitle(t(R.string.body_fat))
        bodyFat(form, today, change)
        sectionTitle(t(R.string.goal))
        segmented(TrainingGoal.entries, form.goal, { t(it.label) }) { change(form.copy(goal = it)) }
        sectionTitle(t(R.string.experience))
        segmented(ExperienceLevel.entries, form.experience, { t(it.label) }) { change(form.copy(experience = it)) }
        sectionTitle(t(R.string.training_days))
        choices(UserProfile.TRAINING_DAYS_RANGE.toList(), { it == form.trainingDays }, { it.toString() }) { change(form.copy(trainingDays = it)) }
        sectionTitle(t(R.string.activity))
        choices(ActivityLevel.entries, { it == form.activity }, { t(it.label) }) { change(form.copy(activity = it)) }
        hint(WebTexts.PRIVACY)
        if (onBack == null) restoreButton(graph)
    }
}

/** Lean mass sharpens the calories and compares strength more fairly, so it is worth asking, but it is optional. */
private fun Ui.bodyFat(form: ProfileForm, today: LocalDate, change: (ProfileForm) -> Unit) {
    segmented(BodyFatInput.entries, form.bodyFatInput, { t(it.label) }) { change(form.copy(bodyFatInput = it)) }
    when (form.bodyFatInput) {
        BodyFatInput.UNKNOWN -> hint(t(R.string.body_fat_why))
        BodyFatInput.KNOWN ->
            numberField(form.bodyFat, R.string.body_fat_percent, { change(form.copy(bodyFat = it)) }, 4, form.bodyFat.length > 1 && !form.isBodyFatValid, true)
        BodyFatInput.TAPE -> {
            val isFemale = form.sex == BiologicalSex.FEMALE
            hint(t(if (isFemale) R.string.tape_how_female else R.string.tape_how_male))
            row("thirds") {
                numberField(form.neck, R.string.neck, { change(form.copy(neck = it)) }, 5, form.neck.length > 1 && !form.isNeckValid, isDecimal = true)
                numberField(form.waist, R.string.waist, { change(form.copy(waist = it)) }, 5, form.waist.length > 1 && !form.isWaistValid || form.isWaistTooSmall, isDecimal = true)
                if (isFemale) numberField(form.hip, R.string.hip, { change(form.copy(hip = it)) }, 5, form.hip.length > 1 && !form.isHipValid, isDecimal = true)
            }
            if (form.isWaistTooSmall) hint(t(R.string.waist_too_small))
        }
    }
    form.composition(today)?.let { composition(it) }
}

private fun Ui.composition(composition: BodyComposition) = panel {
    // One decimal: more would pretend a precision that no method has.
    fun rounded(value: Double) = formatDecimal((value * 10).roundToInt() / 10.0)
    val title = if (composition.source == BodyFatSource.NAVY) R.string.body_fat_estimated else R.string.body_fat_measured
    text(t(title, rounded(composition.bodyFatPercent)), "title")
    hint(t(R.string.lean_mass, rounded(composition.leanMassKg), rounded(composition.ffmi), rounded(composition.normalizedFfmi)))
    if (!composition.isReliable) hint(t(R.string.body_fat_unreliable))
}

/** @param onContinue on the first run, the way into the app; null when it was opened from the settings. */
internal fun Ui.marksScreen(graph: Graph, onBack: (() -> Unit)?, onContinue: (() -> Unit)? = null) = scope("marks") {
    val marks = model { graph.marks() }
    val rows = marks.rows.observed() ?: return@scope loading()
    var isPicking by state(false)
    var editing by state<Exercise?>(null)
    if (isPicking) {
        return@scope exercisePicker(graph, { isPicking = false }) {
            editing = it
            isPicking = false
        }
    }
    page(
        t(if (onContinue == null) R.string.marks else R.string.marks_welcome),
        onBack,
        actions = {
            quietButton(t(R.string.mark_other)) { isPicking = true }
            if (onContinue != null) mainButton(t(R.string.continue_action), onClick = onContinue)
        },
    ) {
        hint(t(R.string.marks_intro))
        rows.forEach { row ->
            panel({ editing = row.exercise }) {
                row {
                    column("grow tight") {
                        text(row.exercise.name, "title", "h2")
                        row.oneRepMaxKg?.let { hint(t(R.string.mark_max, formatDecimal((it * 2).roundToInt() / 2.0))) }
                        row.mark?.variant?.let { hint(it.label) }
                    }
                    row.mark?.let { text(markText(it), "figure-text") } ?: hint(t(R.string.mark_none))
                }
            }
        }
        hint(t(R.string.marks_note))
    }
    editing?.let { exercise -> markSheet(rows.firstOrNull { it.exercise.id == exercise.id } ?: MarkRow(exercise, null, null), marks) { editing = null } }
}

private fun markText(mark: BaselineMark): String =
    if (mark.variant?.load == VariantLoad.ASSISTANCE) {
        t(R.string.mark_assisted, mark.reps.toString(), formatDecimal(mark.weightKg))
    } else {
        setText(mark.weightKg, mark.reps, mark.durationSeconds)
    }

private fun Ui.markSheet(row: MarkRow, marks: MarksViewModel, onDismiss: () -> Unit) = sheet(onDismiss) {
    var form by state(MarkForm.of(row.exercise, row.mark))
    val mark = form.toMark(marks.now())
    val variants = CalisthenicsVariant.of(row.exercise.id)
    text(row.exercise.name, "headline", "h2")
    if (variants.isNotEmpty()) choices(variants, { it == form.variant }, { it.label }) { form = form.copy(variant = it) }
    row("halves") {
        if (form.asksWeight) numberField(form.weight, form.weightLabel, { form = form.copy(weight = it) }, isDecimal = true)
        numberField(form.amount, if (form.isTimed) R.string.seconds else R.string.reps, { form = form.copy(amount = it) }, 4)
    }
    mainButton(t(R.string.save), mark != null) {
        onDismiss()
        mark?.let(marks::save)
    }
    if (row.mark != null) {
        quietButton(t(R.string.mark_delete), isDestructive = true) {
            onDismiss()
            marks.delete(row.exercise.id)
        }
    }
}

private val MarkForm.weightLabel: Int
    get() = when {
        variant?.load == VariantLoad.ASSISTANCE -> R.string.mark_assistance
        variant != null -> R.string.mark_added
        LoadMath.dumbbells(exercise) == 2 -> R.string.mark_weight_both
        else -> R.string.mark_weight
    }
