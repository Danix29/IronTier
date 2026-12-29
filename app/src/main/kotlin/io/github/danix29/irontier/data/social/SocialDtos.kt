@file:OptIn(ExperimentalSerializationApi::class)

package io.github.danix29.irontier.data.social

import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.social.Circle
import io.github.danix29.irontier.domain.social.FeedEntry
import io.github.danix29.irontier.domain.social.Friend
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.FriendInvitation
import io.github.danix29.irontier.domain.social.GhostExercise
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.GhostSet
import io.github.danix29.irontier.domain.social.GhostWorkout
import io.github.danix29.irontier.domain.social.LiveEvent
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.SharedSession
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialPrivacy
import io.github.danix29.irontier.domain.social.SocialSnapshot
import io.github.danix29.irontier.domain.social.Streak
import io.github.danix29.irontier.domain.social.StrengthRecord
import io.github.danix29.irontier.domain.social.WeakPoint
import io.github.danix29.irontier.domain.social.WeeklyChallenge
import io.github.danix29.irontier.domain.social.visible
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

// The contract with /backend: see docs/backend.md. Limits are the ones of backend/src/schemas.ts.

private const val MAX_TITLE = 60
private const val MAX_EXERCISES = 40
private const val MAX_SETS = 50
private const val MAX_SECONDS = 7_200
private const val MAX_REPS = 1_000
private const val MAX_SESSION_SECONDS = 86_400
private const val MAX_WEEKLY_SETS = 500.0
private const val MAX_SCORE = 5.0

@Serializable
internal data class ErrorDto(val error: String, val now: Long? = null)

/** Without a [name] the server only looks for the account. [previous] is the key of the first version that had it. */
@Serializable
internal data class RegistrationDto(
    val publicKey: String,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val name: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val previous: PreviousKeyDto? = null,
)

@Serializable
internal data class PreviousKeyDto(val publicKey: String, val signature: String)

@Serializable
internal data class AccountDto(val id: String, val friendCode: String, val name: String, val privacy: PrivacyDto) {
    fun toDomain() = SocialAccount(id, name, FriendCode(friendCode))
}

@Serializable
internal data class PrivacyDto(
    val hideBodyWeight: Boolean,
    val hideLocation: Boolean,
    val sharePhotos: Boolean,
    val invisible: Boolean,
) {
    constructor(privacy: SocialPrivacy) : this(privacy.hideBodyWeight, privacy.hideLocation, privacy.sharePhotos, privacy.invisible)

    fun toDomain() = SocialPrivacy(hideBodyWeight, hideLocation, sharePhotos, invisible)
}

@Serializable
internal data class SettingsDto(val name: String, val privacy: PrivacyDto) {
    constructor(name: String, privacy: SocialPrivacy) : this(name, PrivacyDto(privacy))
}

@Serializable
internal data class StreakDto(val weeks: Int, val days: Int, val target: Int)

@Serializable
internal data class RecordDto(val exerciseId: String, val score: Double, val achievedAt: Long)

@Serializable
internal data class SummaryDto(
    val globalScore: Double?,
    val muscleScores: Map<String, Double>,
    val weeklySets: Map<String, Double>,
    val weekStart: String,
    val streak: StreakDto,
    val bodyWeightKg: Double?,
    val records: List<RecordDto>,
) {
    constructor(snapshot: SocialSnapshot) : this(
        globalScore = snapshot.globalScore?.coerceAtMost(MAX_SCORE),
        muscleScores = snapshot.muscleScores.entries.associate { it.key.name to it.value.coerceAtMost(MAX_SCORE) },
        weeklySets = snapshot.weeklySets.entries.associate { it.key.name to it.value.coerceAtMost(MAX_WEEKLY_SETS) },
        weekStart = snapshot.weekStart.toString(),
        streak = StreakDto(snapshot.streak.weeks, snapshot.streak.daysThisWeek, snapshot.streak.target),
        bodyWeightKg = snapshot.bodyWeightKg,
        records = snapshot.records.map {
            RecordDto(it.exerciseId, it.score.coerceAtMost(MAX_SCORE), it.achievedAt.toEpochMilli())
        },
    )
}

@Serializable
internal data class FriendSummaryDto(
    val globalScore: Double?,
    val muscleScores: Map<String, Double>,
    val weeklySets: Map<String, Double>,
    val weekStart: String,
    val streak: StreakDto,
    val bodyWeightKg: Double?,
    val records: List<RecordDto>,
    val updatedAt: Long,
) {
    fun toDomain() = SocialSnapshot(
        globalScore = globalScore,
        muscleScores = muscleScores.byMuscle(),
        weeklySets = weeklySets.byMuscle(),
        weekStart = LocalDate.parse(weekStart),
        streak = Streak(streak.weeks, streak.days, streak.target),
        records = records.map { StrengthRecord(it.exerciseId, it.score, Instant.ofEpochMilli(it.achievedAt)) },
        bodyWeightKg = bodyWeightKg,
    )

    /** A newer app may know muscles that this one does not. */
    private fun Map<String, Double>.byMuscle(): Map<MuscleGroup, Double> =
        MuscleGroup.entries.mapNotNull { muscle -> this[muscle.name]?.let { muscle to it } }.toMap()
}

@Serializable
internal data class FriendDto(val id: String, val name: String?, val friendCode: String, val summary: FriendSummaryDto? = null) {
    fun toFriend() = Friend(
        id = id,
        name = name.orEmpty(),
        code = FriendCode(friendCode),
        snapshot = summary?.toDomain(),
        updatedAt = summary?.updatedAt?.let(Instant::ofEpochMilli),
    )

    fun toInvitation() = FriendInvitation(id, name, FriendCode(friendCode))
}

@Serializable
internal data class FriendsDto(val friends: List<FriendDto>, val incoming: List<FriendDto>, val outgoing: List<FriendDto>) {
    fun toDomain() = Circle(friends.map { it.toFriend() }, incoming.map { it.toInvitation() }, outgoing.map { it.toInvitation() })
}

@Serializable
internal data class FriendRequestDto(val code: String)

@Serializable
internal data class PointDto(val latitude: Double, val longitude: Double) {
    constructor(point: GeoPoint) : this(point.latitude, point.longitude)

    fun toDomain() = GeoPoint(latitude, longitude)
}

@Serializable
internal data class GhostSetDto(val weightKg: Double, val reps: Int, val seconds: Int, val rir: Int, val oneRepMaxKg: Double?)

@Serializable
internal data class GhostExerciseDto(val exerciseId: String, val name: String, val sets: List<GhostSetDto>)

private fun GhostWorkout.toExerciseDtos(): List<GhostExerciseDto> = exercises.take(MAX_EXERCISES).map { exercise ->
    GhostExerciseDto(
        exercise.exerciseId,
        exercise.name.visible(MAX_TITLE).ifEmpty { exercise.exerciseId.take(MAX_TITLE) },
        exercise.sets.take(MAX_SETS).map {
            GhostSetDto(it.weightKg, it.reps.coerceAtMost(MAX_REPS), it.seconds.coerceAtMost(MAX_SECONDS), it.rir, it.oneRepMaxKg)
        },
    )
}

@Serializable
internal data class GhostDto(val title: String, val completedAt: Long, val exercises: List<GhostExerciseDto>, val name: String = "") {
    fun toDomain() = GhostRival(
        name,
        GhostWorkout(
            title,
            Instant.ofEpochMilli(completedAt),
            exercises.map { exercise ->
                GhostExercise(
                    exercise.exerciseId,
                    exercise.name,
                    exercise.sets.map { GhostSet(it.weightKg, it.reps, it.seconds, it.rir, it.oneRepMaxKg) },
                )
            },
        ),
    )
}

@Serializable
internal data class SessionDto(
    val id: Long,
    val title: String,
    val completedAt: Long,
    val durationSeconds: Int,
    val sets: Int,
    val volumeKg: Double,
    val records: Int,
    val gymVerified: Boolean,
    val location: PointDto?,
    val exercises: List<GhostExerciseDto>,
) {
    constructor(session: SharedSession) : this(
        id = session.id,
        title = session.workout.title.visible(MAX_TITLE),
        completedAt = session.workout.completedAt.toEpochMilli(),
        durationSeconds = session.durationSeconds.coerceIn(0, MAX_SESSION_SECONDS),
        sets = session.sets,
        volumeKg = session.volumeKg,
        records = session.records,
        gymVerified = session.isGymVerified,
        location = session.location?.let(::PointDto),
        exercises = session.workout.toExerciseDtos(),
    )
}

@Serializable
internal data class FeedEntryDto(
    val userId: String,
    val name: String,
    val id: Long,
    val title: String,
    val completedAt: Long,
    val durationSeconds: Int,
    val sets: Int,
    val volumeKg: Double,
    val records: Int,
    val gymVerified: Boolean,
    val location: PointDto?,
    val hasPhoto: Boolean,
) {
    fun toDomain() = FeedEntry(
        userId = userId,
        name = name,
        sessionId = id,
        title = title,
        completedAt = Instant.ofEpochMilli(completedAt),
        durationSeconds = durationSeconds,
        sets = sets,
        volumeKg = volumeKg,
        records = records,
        isGymVerified = gymVerified,
        location = location?.toDomain(),
        hasPhoto = hasPhoto,
    )
}

@Serializable
internal data class FeedDto(val sessions: List<FeedEntryDto>)

/** Only stored on the phone. */
@Serializable
internal data class ChallengeDto(val weekStart: String, val muscle: MuscleGroup, val weeklySets: Int) {
    constructor(challenge: WeeklyChallenge) :
        this(challenge.weekStart.toString(), challenge.goal.muscle, challenge.goal.weeklySets)

    fun toDomain() = WeeklyChallenge(LocalDate.parse(weekStart), WeakPoint(muscle, weeklySets))
}

@Serializable
internal data class RoomDto(val code: String)

/** Messages of a live room, with short names because they travel once per set to everyone. */
@Serializable
@JsonClassDiscriminator("t")
internal sealed interface RoomMessage {
    /** Sent without [u]; the server adds who it is from. */
    @Serializable
    @SerialName("set")
    data class SetDone(
        val ex: String,
        val w: Double,
        val r: Int,
        val rir: Int,
        val pr: Boolean,
        @EncodeDefault(EncodeDefault.Mode.NEVER) val u: String? = null,
    ) : RoomMessage {
        constructor(set: LiveSet) :
            this(set.exerciseId, set.weightKg, set.amount.coerceIn(0, MAX_SECONDS), set.rir, set.isRecord)
    }

    @Serializable
    @SerialName("rest")
    data class Rest(val s: Int, @EncodeDefault(EncodeDefault.Mode.NEVER) val u: String? = null) : RoomMessage

    /** @property m pairs of id and name. */
    @Serializable
    @SerialName("here")
    data class Here(val m: List<List<String>>) : RoomMessage

    @Serializable
    @SerialName("join")
    data class Joined(val u: String, val n: String) : RoomMessage

    @Serializable
    @SerialName("left")
    data class Left(val u: String) : RoomMessage

    fun toEvent(): LiveEvent? = when (this) {
        is SetDone -> u?.let { LiveEvent.SetDone(it, LiveSet(ex, w, r, rir, pr)) }
        is Rest -> u?.let { LiveEvent.Rest(it, s) }
        is Here -> LiveEvent.Present(m.filter { it.size == 2 }.associate { (id, name) -> id to name })
        is Joined -> LiveEvent.Joined(u, n)
        is Left -> LiveEvent.Left(u)
    }
}
