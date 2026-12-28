package io.github.danix29.irontier.presentation.social

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.social.ChallengeProgress
import io.github.danix29.irontier.domain.social.Circle
import io.github.danix29.irontier.domain.social.CircleRepository
import io.github.danix29.irontier.domain.social.Crown
import io.github.danix29.irontier.domain.social.FeedEntry
import io.github.danix29.irontier.domain.social.GhostRepository
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.RecoveryKey
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialAccountRepository
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import io.github.danix29.irontier.domain.social.SocialSnapshot
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

sealed interface CircleState {
    data object Loading : CircleState

    /** Online mode has never been turned on, or was turned off. */
    data object Off : CircleState

    /** @property exerciseNames names of the crown exercises by id. */
    data class On(
        val account: SocialAccount,
        val circle: Circle,
        val feed: List<FeedEntry>,
        val snapshot: SocialSnapshot,
        val challenge: ChallengeState?,
        val crowns: List<Crown>,
        val exerciseNames: Map<String, String>,
        val rival: GhostRival?,
        val lastSync: Instant?,
        val isInvisible: Boolean,
    ) : CircleState
}

data class ChallengeState(val muscle: MuscleGroup, val target: Int, val progress: List<ChallengeProgress>)

@HiltViewModel
class CircleViewModel @Inject constructor(
    private val accounts: SocialAccountRepository,
    private val repository: CircleRepository,
    private val ghosts: GhostRepository,
    exercises: ExerciseRepository,
    private val clock: Clock,
) : SocialViewModel() {
    private data class Mine(
        val account: SocialAccount?,
        val snapshot: SocialSnapshot?,
        val rival: GhostRival?,
        val isInvisible: Boolean,
        val names: Map<String, String>,
    )

    private val mine = combine(
        accounts.account,
        repository.snapshot,
        ghosts.rival,
        accounts.privacy,
        exercises.exercises,
    ) { account, snapshot, rival, privacy, catalog ->
        Mine(account, snapshot, rival, privacy.invisible, catalog.associate { it.id to it.name })
    }

    val state: StateFlow<CircleState> = combine(
        mine,
        repository.circle,
        repository.feed,
        repository.challenge,
        repository.lastSync,
    ) { mine, circle, feed, challenge, lastSync ->
        if (mine.account == null) return@combine CircleState.Off
        val snapshot = mine.snapshot ?: return@combine CircleState.Loading
        CircleState.On(
            account = mine.account,
            circle = circle,
            feed = feed,
            snapshot = snapshot,
            challenge = challenge?.let {
                ChallengeState(it.goal.muscle, it.goal.weeklySets, it.progress(mine.account, snapshot, circle))
            },
            crowns = circle.crowns(mine.account, snapshot),
            exerciseNames = mine.names,
            rival = mine.rival,
            lastSync = lastSync,
            isInvisible = mine.isInvisible,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CircleState.Loading)

    private val mutablePhotos = MutableStateFlow(emptyMap<Pair<String, Long>, ByteArray>())

    /** Photos opened during this visit, by user and session. They are never stored. */
    val photos: StateFlow<Map<Pair<String, Long>, ByteArray>> = mutablePhotos.asStateFlow()

    /** Opening the view refreshes it, unless it was just done. Being offline is normal, so it is not announced. */
    fun onOpened() = attempt {
        val last = repository.lastSync.first()
        if (accounts.account.first() == null) return@attempt
        if (last != null && Duration.between(last, clock.instant()) < FRESH) return@attempt
        try {
            repository.sync()
        } catch (error: SocialException) {
            if (error.error != SocialError.OFFLINE) throw error
        }
    }

    fun sync() = attempt { repository.sync() }

    fun join(name: String) = attempt {
        accounts.join(name)
        repository.sync()
    }

    /** Returns whether the key is well formed. */
    fun restore(key: String, name: String): Boolean {
        val parsed = RecoveryKey.parse(key) ?: return false
        attempt {
            accounts.restore(parsed, name)
            repository.sync()
        }
        return true
    }

    fun accept(id: String) = attempt {
        repository.accept(id)
        repository.sync()
    }

    fun remove(id: String) = attempt { repository.remove(id) }

    fun openPhoto(entry: FeedEntry) = attempt {
        val photo = repository.photo(entry)
        mutablePhotos.update { it + (entry.userId to entry.sessionId to photo) }
    }

    fun race(entry: FeedEntry) = attempt(R.string.ghost_ready) { ghosts.challenge(entry) }

    fun dismissGhost() = attempt { ghosts.dismiss() }

    private companion object {
        val FRESH: Duration = Duration.ofMinutes(1)
    }
}
