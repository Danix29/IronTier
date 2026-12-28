package io.github.danix29.irontier.presentation.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.catalog.TechniqueCatalog
import io.github.danix29.irontier.domain.coach.Breathing
import io.github.danix29.irontier.domain.coach.CoachItem
import io.github.danix29.irontier.domain.coach.LoadText
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronSheet
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.label

/** Equivalents for a busy station, with the load each one needs. */
@Composable
fun SubstituteSheet(
    exercise: Exercise,
    options: List<CoachItem>,
    bodyWeightKg: Double,
    onPick: (CoachItem) -> Unit,
    onDismiss: () -> Unit,
) {
    IronSheet(onDismiss) {
        item {
            Text(stringResource(R.string.substitutes), style = MaterialTheme.typography.headlineSmall)
            Hint(stringResource(if (options.isEmpty()) R.string.substitutes_empty else R.string.substitutes_detail, exercise.name))
        }
        items(options, key = { it.exercise.id }) { option ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(ButtonShape)
                    .clickable {
                        onDismiss()
                        onPick(option)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(option.exercise.name, style = MaterialTheme.typography.titleMedium)
                    Hint(option.traits.station.label)
                }
                Text(LoadText.of(option.exercise, option.loadKg, bodyWeightKg), style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
fun TechniqueSheet(
    exercise: Exercise,
    onDismiss: () -> Unit,
    breathing: Breathing = if (exercise.loadType == LoadType.DURATION) Breathing.STEADY else Breathing.EXHALE_ON_EFFORT,
) {
    val technique = remember(exercise.id) { TechniqueCatalog.of(exercise) }
    IronSheet(onDismiss) {
        item {
            Text(exercise.name, style = MaterialTheme.typography.headlineSmall)
            if (!technique.isSpecific) Hint(stringResource(R.string.technique_similar))
        }
        item { Part(R.string.technique_setup, technique.setup) }
        item { Part(R.string.technique_execution, technique.execution.mapIndexed { i, step -> "${i + 1}. $step" }.joinToString("\n")) }
        item { Part(R.string.technique_breathing, stringResource(breathing.label)) }
        item { Part(R.string.technique_mistakes, technique.mistakes.joinToString("\n")) }
        item { Part(R.string.technique_internal, technique.internalCue) }
        item { Part(R.string.technique_external, technique.externalCue) }
        item { Part(R.string.technique_safety, technique.safety) }
    }
}

@Composable
private fun Part(title: Int, text: String) {
    SectionTitle(stringResource(title))
    Text(text, style = MaterialTheme.typography.bodyMedium)
}
