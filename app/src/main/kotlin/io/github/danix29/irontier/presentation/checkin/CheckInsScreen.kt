package io.github.danix29.irontier.presentation.checkin

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.formatDate
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.theme.IronColors
import java.io.File
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class CheckInsViewModel @Inject constructor(private val repository: CheckInRepository) : ViewModel() {
    val checkIns: StateFlow<List<CheckIn>?> =
        repository.checkIns.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun photoOf(checkIn: CheckIn): File = repository.photoOf(checkIn)

    fun delete(checkIn: CheckIn) {
        viewModelScope.launch { repository.delete(checkIn) }
    }
}

@Composable
fun CheckInsRoute(onBack: () -> Unit, viewModel: CheckInsViewModel = hiltViewModel()) {
    val checkIns by viewModel.checkIns.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<CheckIn?>(null) }
    val current = checkIns ?: return Loading()

    IronScreen(title = stringResource(R.string.check_ins), onBack = onBack) {
        if (current.isEmpty()) item { Hint(stringResource(R.string.check_ins_empty)) }
        items(current, key = { it.id }) { checkIn ->
            Panel {
                Thumbnail(viewModel.photoOf(checkIn))
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(formatDate(checkIn.capturedAt), style = MaterialTheme.typography.titleMedium)
                        Hint(stringResource(R.string.accuracy, formatWhole(checkIn.accuracyMeters.roundToInt())))
                    }
                    QuietButton(stringResource(R.string.delete), { toDelete = checkIn }, color = IronColors.Error)
                }
            }
        }
    }
    toDelete?.let { checkIn ->
        ConfirmDialog(
            title = stringResource(R.string.check_in_delete_title),
            text = stringResource(R.string.check_in_delete_text),
            confirm = stringResource(R.string.delete),
            onConfirm = { viewModel.delete(checkIn) },
            onDismiss = { toDelete = null },
            isDestructive = true,
        )
    }
}

@Composable
private fun Thumbnail(file: File) {
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(ButtonShape).background(IronColors.RaisedHigh),
        contentAlignment = Alignment.Center,
    ) {
        val photo = image
        if (photo == null) {
            Hint(stringResource(R.string.photo_missing))
        } else {
            Image(photo, stringResource(R.string.check_in_photo), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
