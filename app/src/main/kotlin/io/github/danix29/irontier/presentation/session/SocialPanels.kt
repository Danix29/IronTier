package io.github.danix29.irontier.presentation.session

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.social.GhostDelta
import io.github.danix29.irontier.domain.social.GhostSet
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.setText
import io.github.danix29.irontier.presentation.theme.color
import kotlin.math.abs
import kotlin.math.roundToInt

/** The ghost's next set and how the one being written compares with it. */
@Composable
fun GhostPanel(race: GhostRace) {
    Panel {
        Text(stringResource(R.string.ghost_of, race.name), style = MaterialTheme.typography.titleSmall)
        val reference = race.reference
        if (reference == null) {
            Hint(stringResource(R.string.ghost_no_set))
        } else {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(setText(reference.weightKg, reference.reps, reference.seconds), style = MaterialTheme.typography.headlineSmall)
                race.next?.let { Text(deltaText(it), style = MaterialTheme.typography.titleLarge, color = it.lead.color) }
            }
            Hint(effortText(reference))
        }
    }
}

@Composable
private fun effortText(set: GhostSet): String {
    val rir = stringResource(R.string.rir_value, set.rir)
    val max = set.oneRepMaxKg ?: return rir
    return stringResource(R.string.ghost_effort, rir, formatDecimal((max * 10).roundToInt() / 10.0))
}

/** "+2,5 kg, +1 rep". */
@Composable
fun deltaText(delta: GhostDelta): String {
    val parts = listOfNotNull(
        delta.weightKg.takeIf { abs(it) >= 0.005 }?.let { stringResource(R.string.kilograms, signed(it)) },
        delta.reps.takeIf { it != 0 }?.let { pluralStringResource(R.plurals.delta_reps, abs(it), signed(it.toDouble())) },
        delta.seconds.takeIf { it != 0 }?.let { stringResource(R.string.amount_seconds, signed(it.toDouble())) },
    )
    return if (parts.isEmpty()) stringResource(R.string.ghost_level) else parts.joinToString()
}

private fun signed(value: Double): String = (if (value > 0) "+" else "−") + formatDecimal(abs(value))

@Composable
fun RoomLine(room: RoomState.Open, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(ButtonShape).clickable(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Hint(roomSummary(room), Modifier.weight(1f))
        Icon(IronIcons.Forward, contentDescription = null)
    }
}

@Composable
fun roomSummary(room: RoomState.Open): String {
    val people = room.room.members.size
    return if (room.isConnected) {
        pluralStringResource(R.plurals.room_summary, people, room.code.value, people)
    } else {
        stringResource(R.string.room_reconnecting, room.code.value)
    }
}
