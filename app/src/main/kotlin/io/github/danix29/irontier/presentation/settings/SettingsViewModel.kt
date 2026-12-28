package io.github.danix29.irontier.presentation.settings

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.backup.ImportResult
import io.github.danix29.irontier.domain.repository.BackupRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.session.RestTimer
import io.github.danix29.irontier.domain.settings.TrainingSettings
import io.github.danix29.irontier.domain.social.GhostRepository
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.presentation.components.forgetPhotos
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsState(val settings: TrainingSettings, val hasGym: Boolean)

/** Result of a file operation, shown once. */
data class FileMessage(@param:StringRes val text: Int, val count: Int? = null)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val gym: GymRepository,
    private val backup: BackupRepository,
    private val restTimer: RestTimer,
    private val rooms: LiveRooms,
    private val ghosts: GhostRepository,
    private val clock: Clock,
) : ViewModel() {
    val state: StateFlow<SettingsState?> = combine(
        settings.settings,
        gym.usualGym,
    ) { settings, gym -> SettingsState(settings, gym != null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val mutableIsBusy = MutableStateFlow(false)

    /** Two operations at once could export half of what the other one is replacing. */
    val isBusy: StateFlow<Boolean> = mutableIsBusy.asStateFlow()

    private val messageChannel = Channel<FileMessage>(Channel.BUFFERED)
    val messages: Flow<FileMessage> = messageChannel.receiveAsFlow()

    fun fileName(extension: String): String =
        "irontier-${LocalDate.now(clock.withZone(ZoneId.systemDefault()))}.$extension"

    fun save(changed: TrainingSettings) {
        viewModelScope.launch { settings.save(changed) }
    }

    fun forgetGym() {
        viewModelScope.launch { gym.clearUsualGym() }
    }

    fun exportBackup(uri: Uri) = fileOperation(R.string.export_failed) {
        val summary = open(context.contentResolver.openOutputStream(uri, "wt")).use { backup.export(it) }
        FileMessage(R.string.export_done, summary.sets)
    }

    fun exportCsv(uri: Uri) = fileOperation(R.string.export_failed) {
        FileMessage(R.string.export_done, open(context.contentResolver.openOutputStream(uri, "wt")).use { backup.exportCsv(it) })
    }

    fun exportDiary(uri: Uri) = fileOperation(R.string.export_failed) {
        FileMessage(R.string.export_diary_done, open(context.contentResolver.openOutputStream(uri, "wt")).use { backup.exportDiaryCsv(it) })
    }

    fun importBackup(uri: Uri) = fileOperation(R.string.import_failed) {
        when (val result = open(context.contentResolver.openInputStream(uri)).use { backup.import(it) }) {
            is ImportResult.Success -> {
                // All of it belonged to the data just replaced. Without a profile this screen is already closing.
                withContext(NonCancellable) {
                    restTimer.stop()
                    rooms.leave()
                    ghosts.dismiss()
                }
                forgetPhotos()
                FileMessage(R.string.import_done, result.summary.sets)
            }
            is ImportResult.UnsupportedVersion -> FileMessage(R.string.import_newer)
            is ImportResult.InvalidFile -> FileMessage(R.string.import_invalid)
        }
    }

    private fun <T : Any> open(stream: T?): T = stream ?: throw IOException("the file could not be opened")

    /** File providers are other apps and may throw anything, and the phone may be full. */
    private fun fileOperation(@StringRes failure: Int, operation: suspend () -> FileMessage) {
        if (!mutableIsBusy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            val message = try {
                withContext(Dispatchers.IO) { operation() }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "file operation failed", error)
                FileMessage(failure)
            } finally {
                mutableIsBusy.value = false
            }
            messageChannel.send(message)
        }
    }

    private companion object {
        const val TAG = "SettingsViewModel"
    }
}
