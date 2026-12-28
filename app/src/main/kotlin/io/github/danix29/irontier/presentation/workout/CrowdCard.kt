package io.github.danix29.irontier.presentation.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.HourOutlook
import io.github.danix29.irontier.domain.gym.TimeAdvice
import io.github.danix29.irontier.domain.gym.TimeVerdict
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.ToggleRow
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.color

/** Whether now is a good moment for this routine in this gym, and when is better. */
@Composable
fun CrowdCard(gym: GymProfile, advice: TimeAdvice, isPeakMode: Boolean, onPeakMode: (Boolean) -> Unit) {
    Panel {
        Text(stringResource(R.string.crowd_question), style = MaterialTheme.typography.titleSmall)
        val now = advice.now
        if (now != null) {
            Text(stringResource(now.verdict.label), style = MaterialTheme.typography.displaySmall, color = now.verdict.color)
            val queues = when (now.verdict) {
                TimeVerdict.OPTIMAL -> R.string.crowd_optimal
                TimeVerdict.MODERATE -> R.string.crowd_moderate
                TimeVerdict.SATURATED -> R.string.crowd_saturated
            }
            Hint(stringResource(queues, now.occupancy, gym.name))
        } else {
            val text = when {
                gym.crowd.isEmpty() -> R.string.crowd_unknown
                advice.hours.isEmpty() -> R.string.crowd_closed
                else -> R.string.crowd_not_open
            }
            Hint(stringResource(text, gym.name))
        }
        if (advice.hours.size > 1) HourBars(advice.hours)
        if (advice.best.isNotEmpty()) {
            Text(
                stringResource(R.string.crowd_best, advice.best.joinToString { hourText(it.hour) }),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        advice.bottleneck?.let { Hint(stringResource(R.string.crowd_bottleneck, it.label)) }
        ToggleRow(stringResource(R.string.peak_mode), stringResource(R.string.peak_mode_detail), isPeakMode, onPeakMode, Modifier.padding(top = 8.dp))
    }
}

/** One bar for each hour left today; its colour is the verdict for this routine. */
@Composable
private fun HourBars(hours: List<HourOutlook>) {
    Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(44.dp)) {
        val gap = 3.dp.toPx()
        val width = (size.width - gap * (hours.size - 1)) / hours.size
        hours.forEachIndexed { index, hour ->
            val height = size.height * hour.occupancy.coerceAtLeast(MIN_BAR) / 100f
            drawRoundRect(
                hour.verdict.color,
                topLeft = Offset(index * (width + gap), size.height - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Hint(hourText(hours.first().hour), Modifier.weight(1f))
        Hint(hourText(hours.last().hour + 1))
    }
}

private fun hourText(hour: Int): String = "$hour:00"

private const val MIN_BAR = 6
