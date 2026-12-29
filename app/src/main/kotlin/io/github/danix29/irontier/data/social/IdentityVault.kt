package io.github.danix29.irontier.data.social

import io.github.danix29.irontier.domain.social.RecoveryKey
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import io.github.danix29.irontier.domain.social.SocialPrivacy
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Creates, keeps and forgets the key pair of the user. */
@Singleton
internal class IdentityVault @Inject constructor(
    private val preferences: SocialPreferences,
    private val cipher: SeedCipher,
) {
    @Volatile
    private var current: Identity? = null

    fun newKey() = RecoveryKey(ByteArray(SEED_BYTES).also(SecureRandom()::nextBytes))

    /** Keeps an identity that the server has already accepted, with the privacy it has there. */
    suspend fun keep(key: RecoveryKey, account: SocialAccount, privacy: SocialPrivacy = SocialPrivacy()) {
        val sealed = withContext(Dispatchers.IO) { guarded { cipher.encrypt(key.seed) } }
        preferences.open(account, privacy, sealed)
        current = identityOf(key, account.id)
    }

    suspend fun identity(): Identity = current ?: open().also { current = it }

    private suspend fun open(): Identity {
        val key = key()
        val id = preferences.account.first()?.id
        return if (id != null && preferences.isHybrid()) identityOf(key, id) else ClassicIdentity(key.seed)
    }

    /** The server has accepted the hybrid key of an account of the first version, which keeps its id. */
    suspend fun upgraded(id: String) {
        val identity = identityOf(key(), id)
        preferences.upgraded()
        current = identity
    }

    /** Deriving the keys takes a few milliseconds. */
    private suspend fun identityOf(key: RecoveryKey, id: String) =
        withContext(Dispatchers.Default) { HybridIdentity(key.seed, id) }

    suspend fun key(): RecoveryKey {
        val sealed = preferences.sealedSeed() ?: throw SocialException(SocialError.IDENTITY_LOST)
        return withContext(Dispatchers.IO) { RecoveryKey(guarded { cipher.decrypt(sealed) }) }
    }

    suspend fun forget() {
        current = null
        preferences.close()
        withContext(Dispatchers.IO) { guarded { cipher.forget() } }
    }

    private inline fun <T> guarded(action: () -> T): T = try {
        action()
    } catch (error: GeneralSecurityException) {
        throw SocialException(SocialError.IDENTITY_LOST, error)
    } catch (error: ProviderException) { // How Keystore reports its own failures.
        throw SocialException(SocialError.IDENTITY_LOST, error)
    }
}
