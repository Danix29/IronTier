package io.github.danix29.irontier.presentation.social

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.social.Crown
import io.github.danix29.irontier.domain.social.FeedEntry
import io.github.danix29.irontier.domain.social.Friend
import io.github.danix29.irontier.domain.social.FriendInvitation
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.Streak
import io.github.danix29.irontier.domain.social.visibleName
import io.github.danix29.irontier.domain.tier.TierRank
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IconAction
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.Meter
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.PanelShape
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.formatDate
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.components.points
import io.github.danix29.irontier.presentation.components.rememberPhoto
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import kotlin.math.roundToInt

class CircleNavigation(
    val friend: (String) -> Unit = {},
    val addFriend: () -> Unit = {},
    val room: () -> Unit = {},
)

enum class CircleTab { ACTIVITY, CROWNS, FRIENDS }

class CircleActions(
    val sync: () -> Unit = {},
    val accept: (String) -> Unit = {},
    val remove: (String) -> Unit = {},
    val openPhoto: (FeedEntry) -> Unit = {},
    val race: (FeedEntry) -> Unit = {},
    val dismissGhost: () -> Unit = {},
)

@Composable
fun CircleRoute(navigation: CircleNavigation, viewModel: CircleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onOpened()
        onStopOrDispose {}
    }
    val actions = remember(viewModel) {
        CircleActions(
            sync = viewModel::sync,
            accept = viewModel::accept,
            remove = viewModel::remove,
            openPhoto = viewModel::openPhoto,
            race = viewModel::race,
            dismissGhost = viewModel::dismissGhost,
        )
    }
    WithMessages(viewModel.messages) {
        when (val current = state) {
            CircleState.Loading -> Loading()
            CircleState.Off -> JoinScreen(isBusy, viewModel::join, viewModel::restore)
            is CircleState.On -> CircleScreen(current, isBusy, photos, actions, navigation)
        }
    }
}

@Composable
fun JoinScreen(isBusy: Boolean, onJoin: (String) -> Unit, onRestore: (key: String, name: String) -> Boolean) {
    var name by rememberSaveable { mutableStateOf("") }
    var isRestoring by rememberSaveable { mutableStateOf(false) }
    IronScreen(
        Modifier.imePadding(),
        title = stringResource(R.string.circle_join_title),
        isTopLevel = true,
        actions = {
            NameField(name, stringResource(R.string.circle_name), { name = it })
            QuietButton(stringResource(R.string.circle_restore), { isRestoring = true }, Modifier.fillMaxWidth(), enabled = !isBusy)
            MainButton(stringResource(R.string.circle_join), { onJoin(name.trim()) }, enabled = !isBusy && visibleName(name).isNotEmpty())
        },
    ) {
        item { Text(stringResource(R.string.circle_join_text), style = MaterialTheme.typography.bodyLarge) }
        item { Hint(stringResource(R.string.circle_join_shared)) }
        item { Hint(stringResource(R.string.circle_join_offline)) }
    }
    if (isRestoring) RestoreDialog(isBusy, { onRestore(it, visibleName(name).ifEmpty { DEFAULT_NAME }) }, { isRestoring = false })
}

/** Names go to the server, which accepts 24 characters. */
@Composable
fun NameField(name: String, label: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        name,
        { onChange(it.take(SocialAccount.MAX_NAME)) },
        modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        shape = ButtonShape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
    )
}

@Composable
private fun RestoreDialog(isBusy: Boolean, onRestore: (String) -> Boolean, onDismiss: () -> Unit) {
    // Not saveable: the key must not end up in the saved state of the system.
    var key by remember { mutableStateOf("") }
    var isWrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PanelShape,
        title = { Text(stringResource(R.string.restore_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.restore_text))
                OutlinedTextField(
                    key,
                    {
                        key = it
                        isWrong = false
                    },
                    label = { Text(stringResource(R.string.restore_key)) },
                    isError = isWrong,
                    supportingText = if (isWrong) ({ Text(stringResource(R.string.restore_invalid)) }) else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                )
            }
        },
        confirmButton = {
            TextButton({ if (onRestore(key)) onDismiss() else isWrong = true }, enabled = !isBusy && key.isNotBlank()) {
                Text(stringResource(R.string.restore))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = IronColors.ChalkMuted) } },
    )
}

@Composable
fun CircleScreen(
    state: CircleState.On,
    isBusy: Boolean,
    photos: Map<Pair<String, Long>, ByteArray>,
    actions: CircleActions,
    navigation: CircleNavigation,
) {
    var tab by rememberSaveable { mutableStateOf(CircleTab.ACTIVITY) }
    IronScreen(
        title = stringResource(R.string.nav_circle),
        isTopLevel = true,
        headerAction = { IconAction(IronIcons.Sync, stringResource(R.string.sync), actions.sync, enabled = !isBusy) },
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuietButton(stringResource(R.string.add_friend), navigation.addFriend, Modifier.weight(1f))
                QuietButton(stringResource(R.string.live_room), navigation.room, Modifier.weight(1f))
            }
            Segmented(CircleTab.entries, tab, { stringResource(it.label) }, { tab = it })
        },
    ) {
        item {
            Hint(state.lastSync?.let { stringResource(R.string.synced_at, formatDate(it)) } ?: stringResource(R.string.synced_never))
            if (state.isInvisible) Hint(stringResource(R.string.circle_invisible), Modifier.padding(top = 4.dp), IronColors.Recovering)
        }
        when (tab) {
            CircleTab.ACTIVITY -> activity(state, isBusy, photos, actions)
            CircleTab.CROWNS -> crowns(state)
            CircleTab.FRIENDS -> friends(state, isBusy, actions, navigation)
        }
    }
}

private val CircleTab.label: Int
    get() = when (this) {
        CircleTab.ACTIVITY -> R.string.tab_activity
        CircleTab.CROWNS -> R.string.tab_crowns
        CircleTab.FRIENDS -> R.string.tab_friends
    }

private fun LazyListScope.activity(
    state: CircleState.On,
    isBusy: Boolean,
    photos: Map<Pair<String, Long>, ByteArray>,
    actions: CircleActions,
) {
    state.rival?.let { rival -> item { ArmedGhost(rival, actions.dismissGhost) } }
    state.challenge?.let { challenge -> item { Challenge(challenge, state.account.id) } }
    if (state.feed.isEmpty()) item { Hint(stringResource(R.string.feed_empty)) }
    items(state.feed, key = { "${it.userId}:${it.sessionId}" }) { entry ->
        FeedPanel(entry, entry.userId == state.account.id, isBusy, photos[entry.userId to entry.sessionId], actions)
    }
}

@Composable
private fun ArmedGhost(rival: GhostRival, onDismiss: () -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val title = rival.workout.title.ifEmpty { stringResource(R.string.free_workout) }
                Text(
                    stringResource(R.string.ghost_of, stringResource(R.string.ghost_armed, rival.name, title)),
                    style = MaterialTheme.typography.titleMedium,
                )
                Hint(stringResource(R.string.ghost_armed_detail))
            }
            IconAction(IronIcons.Close, stringResource(R.string.remove), onDismiss)
        }
    }
}

@Composable
private fun Challenge(challenge: ChallengeState, ownId: String) {
    Panel {
        Text(
            stringResource(R.string.challenge_title, stringResource(challenge.muscle.label)),
            style = MaterialTheme.typography.titleMedium,
        )
        Hint(pluralStringResource(R.plurals.challenge_detail, challenge.target, challenge.target))
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            challenge.progress.forEach { member ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text(
                            if (member.id == ownId) stringResource(R.string.you) else member.name,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        val sets = formatDecimal((member.sets * 10).roundToInt() / 10.0)
                        Hint(stringResource(R.string.challenge_sets, sets, challenge.target))
                    }
                    val share = (member.sets / challenge.target).toFloat()
                    Meter(share, color = if (share >= 1f) IronColors.Ahead else IronColors.Chalk)
                }
            }
        }
    }
}

@Composable
private fun FeedPanel(entry: FeedEntry, isOwn: Boolean, isBusy: Boolean, photo: ByteArray?, actions: CircleActions) {
    val context = LocalContext.current
    Panel {
        val name = if (isOwn) stringResource(R.string.you) else entry.name
        val title = entry.title.ifEmpty { stringResource(R.string.free_workout) }
        Text(stringResource(R.string.feed_title, name, title), style = MaterialTheme.typography.titleMedium)
        Hint(formatDate(entry.completedAt))
        Text(
            pluralStringResource(
                R.plurals.feed_totals,
                entry.sets,
                entry.sets,
                formatWhole(entry.volumeKg.roundToInt()),
                entry.durationSeconds / 60,
            ),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
        if (entry.records > 0) {
            Text(
                pluralStringResource(R.plurals.feed_records, entry.records, entry.records),
                style = MaterialTheme.typography.titleSmall,
                color = IronColors.Ahead,
            )
        }
        if (entry.isGymVerified) Hint(stringResource(R.string.feed_verified))
        if (photo != null) SharedPhoto(photo, name)
        FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            QuietButton(stringResource(R.string.feed_race), { actions.race(entry) }, enabled = !isBusy)
            if (entry.hasPhoto && photo == null) {
                QuietButton(stringResource(R.string.feed_photo), { actions.openPhoto(entry) }, enabled = !isBusy)
            }
            entry.location?.let { QuietButton(stringResource(R.string.feed_map), { openMap(context, it) }) }
        }
    }
}

private fun openMap(context: Context, point: GeoPoint) {
    val place = "${point.latitude},${point.longitude}"
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, "geo:$place?q=$place".toUri()))
    } catch (_: ActivityNotFoundException) {
        // Without a maps app there is nowhere to show it.
    }
}

@Composable
private fun SharedPhoto(webp: ByteArray, name: String) {
    val photo = rememberPhoto(webp)
    if (photo != null && photo.image == null) return Hint(stringResource(R.string.photo_missing))
    // Its place is reserved while it loads, so the list does not jump.
    Box(Modifier.padding(top = 12.dp).fillMaxWidth().aspectRatio(4f / 3f).clip(ButtonShape).background(IronColors.RaisedHigh)) {
        photo?.image?.let {
            Image(it, stringResource(R.string.feed_photo_of, name), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

private fun LazyListScope.crowns(state: CircleState.On) {
    if (state.crowns.isEmpty()) {
        item { Hint(stringResource(R.string.crowns_empty)) }
        return
    }
    item { Hint(stringResource(R.string.crowns_note)) }
    items(state.crowns, key = { it.exerciseId }) { crown ->
        CrownPanel(crown, state.exerciseNames[crown.exerciseId].orEmpty(), state.account.id)
    }
}

@Composable
private fun CrownPanel(crown: Crown, exercise: String, ownId: String) {
    Panel {
        Hint(exercise)
        crown.ranking.forEachIndexed { index, entry ->
            val isLeader = index == 0
            val tier = TierRank.ofScore(entry.record.score).tier
            Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.crown_position, index + 1),
                    Modifier.width(36.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (isLeader) IronColors.Chalk else IronColors.ChalkMuted,
                )
                Text(
                    if (entry.id == ownId) stringResource(R.string.you) else entry.name,
                    Modifier.weight(1f),
                    style = if (isLeader) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                )
                Text(
                    points(entry.record.score).let { pluralStringResource(R.plurals.crown_points, it, it) },
                    style = MaterialTheme.typography.titleLarge,
                    color = tier.color,
                )
            }
        }
    }
}

private fun LazyListScope.friends(
    state: CircleState.On,
    isBusy: Boolean,
    actions: CircleActions,
    navigation: CircleNavigation,
) {
    val circle = state.circle
    item {
        Panel {
            Text(state.account.name, style = MaterialTheme.typography.titleMedium)
            StreakText(state.snapshot.streak)
        }
    }
    if (circle.incoming.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.friends_incoming)) }
        items(circle.incoming, key = { it.id }) { request ->
            InvitationRow(request) {
                QuietButton(stringResource(R.string.reject_friend), { actions.remove(request.id) }, enabled = !isBusy)
                QuietButton(stringResource(R.string.accept_friend), { actions.accept(request.id) }, enabled = !isBusy)
            }
        }
    }
    if (circle.friends.isEmpty()) item { Hint(stringResource(R.string.friends_empty)) }
    items(circle.friends, key = { it.id }) { FriendPanel(it) { navigation.friend(it.id) } }
    if (circle.outgoing.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.friends_outgoing)) }
        items(circle.outgoing, key = { it.id }) { request ->
            InvitationRow(request) {
                QuietButton(stringResource(R.string.cancel_request), { actions.remove(request.id) }, enabled = !isBusy)
            }
        }
    }
}

@Composable
private fun InvitationRow(request: FriendInvitation, buttons: @Composable ColumnScope.() -> Unit) {
    Panel {
        Text(request.name ?: request.code.value, style = MaterialTheme.typography.titleMedium)
        if (request.name != null) Hint(request.code.value)
        Column(Modifier.padding(top = 8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { this@Column.buttons() }
        }
    }
}

@Composable
private fun FriendPanel(friend: Friend, onOpen: () -> Unit) {
    val snapshot = friend.snapshot
    Panel(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(friend.name, style = MaterialTheme.typography.titleMedium)
                if (snapshot == null) Hint(stringResource(R.string.friend_waiting)) else StreakText(snapshot.streak)
            }
            if (snapshot != null) {
                val tier = TierRank.ofScore(snapshot.globalScore).tier
                Text(
                    stringResource(tier.label),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (snapshot.globalScore == null) IronColors.ChalkMuted else tier.color,
                )
            }
        }
    }
}

@Composable
fun StreakText(streak: Streak, modifier: Modifier = Modifier) {
    val progress = pluralStringResource(R.plurals.streak_progress, streak.target, streak.daysThisWeek, streak.target)
    Hint(
        if (streak.weeks == 0) {
            progress
        } else {
            stringResource(R.string.friend_line, pluralStringResource(R.plurals.streak_weeks, streak.weeks, streak.weeks), progress)
        },
        modifier,
    )
}


/** Only used when the server does not remember the restored account. */
private const val DEFAULT_NAME = "Atleta"
