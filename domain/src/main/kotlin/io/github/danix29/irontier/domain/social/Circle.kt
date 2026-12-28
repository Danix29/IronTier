package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.checkin.GeoPoint
import java.time.Instant
import java.time.LocalDate

data class SocialAccount(val id: String, val name: String, val code: FriendCode) {
    companion object {
        const val MAX_NAME = 24
    }
}

/** @property snapshot null while the friend is invisible or has not synced yet. */
data class Friend(
    val id: String,
    val name: String,
    val code: FriendCode,
    val snapshot: SocialSnapshot?,
    val updatedAt: Instant?,
)

/** @property name null in requests sent: the name is only known once accepted. */
data class FriendInvitation(val id: String, val name: String?, val code: FriendCode)

/** The user's friends, which is also the group for crowns and challenges. */
data class Circle(
    val friends: List<Friend> = emptyList(),
    val incoming: List<FriendInvitation> = emptyList(),
    val outgoing: List<FriendInvitation> = emptyList(),
) {
    fun crowns(account: SocialAccount, mine: SocialSnapshot): List<Crown> = crownsOf(
        listOf(Contender(account.id, account.name, mine.records)) +
            friends.mapNotNull { friend -> friend.snapshot?.let { Contender(friend.id, friend.name, it.records) } },
    )

    /** Null without friends to train with. */
    fun weakPoint(mine: SocialSnapshot): WeakPoint? {
        val others = friends.mapNotNull { it.snapshot?.muscleScores }
        return if (others.isEmpty()) null else WeakPoint.detect(others + mine.muscleScores)
    }
}

data class ChallengeProgress(val id: String, val name: String, val sets: Double)

/** Chosen once per week, so that it does not change while the group works on it. */
data class WeeklyChallenge(val weekStart: LocalDate, val goal: WeakPoint) {
    fun isCurrent(today: LocalDate): Boolean = today.weekStart() == weekStart

    /** Most sets first. */
    fun progress(account: SocialAccount, mine: SocialSnapshot, circle: Circle): List<ChallengeProgress> {
        fun setsIn(snapshot: SocialSnapshot) =
            if (snapshot.weekStart == weekStart) snapshot.weeklySets[goal.muscle] ?: 0.0 else 0.0
        val others = circle.friends.mapNotNull { friend ->
            friend.snapshot?.let { ChallengeProgress(friend.id, friend.name, setsIn(it)) }
        }
        return (others + ChallengeProgress(account.id, account.name, setsIn(mine))).sortedByDescending { it.sets }
    }
}

/** A finished session as it appears in the feed: text only. The photo is downloaded on request. */
data class FeedEntry(
    val userId: String,
    val name: String,
    val sessionId: Long,
    val title: String,
    val completedAt: Instant,
    val durationSeconds: Int,
    val sets: Int,
    val volumeKg: Double,
    val records: Int,
    val isGymVerified: Boolean,
    val location: GeoPoint?,
    val hasPhoto: Boolean,
)

/** A ghost ready to race against, stored on the phone. */
data class GhostRival(val name: String, val workout: GhostWorkout)
