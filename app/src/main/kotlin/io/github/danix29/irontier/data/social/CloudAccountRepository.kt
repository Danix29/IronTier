package io.github.danix29.irontier.data.social

import io.github.danix29.irontier.data.local.SocialDao
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.RecoveryKey
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialAccountRepository
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import io.github.danix29.irontier.domain.social.SocialPrivacy
import io.github.danix29.irontier.domain.social.visibleName
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

internal class CloudAccountRepository @Inject constructor(
    private val preferences: SocialPreferences,
    private val vault: IdentityVault,
    private val api: SocialApi,
    private val dao: SocialDao,
    private val sender: SocialSender,
    private val rooms: LiveRooms,
) : SocialAccountRepository {
    override val account: Flow<SocialAccount?> = preferences.account
    override val privacy: Flow<SocialPrivacy> = preferences.privacy

    override suspend fun join(name: String) = register(vault.newKey(), name, isRestored = false)

    override suspend fun restore(key: RecoveryKey, name: String) = register(key, name, isRestored = true)

    override suspend fun recoveryKey(): RecoveryKey = vault.key()

    /**
     * The server gives back the existing account when it already knows the key, and creates it with everything private
     * otherwise. A key written down may be of the first version, so it also proves that one is of the user. The server
     * is always the one who knows the privacy: sending the one of this phone would replace it.
     */
    private suspend fun register(key: RecoveryKey, name: String, isRestored: Boolean) {
        val visible = nameOrThrow(name)
        val (identity, previous) = withContext(Dispatchers.Default) {
            val identity = HybridIdentity(key.seed)
            identity to if (isRestored) ClassicIdentity(key.seed).handOver(identity.publicKey) else null
        }
        val account = api.register(identity, RegistrationDto(identity.publicKey, visible, previous))
        vault.keep(key, account.toDomain(), account.privacy.toDomain())
    }

    /** One the server refuses would stay pending and stop every later sync. */
    private fun nameOrThrow(name: String): String =
        visibleName(name).ifEmpty { throw SocialException(SocialError.REJECTED) }

    override suspend fun save(privacy: SocialPrivacy) {
        preferences.save(privacy)
        if (privacy.invisible) rooms.leave()
        sender.exclusively { sendSettings() }
    }

    override suspend fun rename(name: String) {
        preferences.rename(nameOrThrow(name))
        sender.exclusively { sendSettings() }
    }

    override suspend fun leave() {
        rooms.leave()
        sender.exclusively {
            try {
                upgradeIdentity() // The server may have accepted the new key without this phone hearing it.
                api.send(vault.identity(), "DELETE", "/v1/me")
            } catch (error: SocialException) {
                // Nothing left to delete with a key that is lost or that the server does not know.
                if (error.error != SocialError.IDENTITY_LOST) throw error
            }
            dao.clearOutbox()
            dao.clearCache()
            vault.forget()
        }
    }
}
