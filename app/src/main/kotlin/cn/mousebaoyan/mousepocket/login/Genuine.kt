package cn.mousebaoyan.mousepocket.login

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.data.Keys
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.KeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl

private const val STORE = "AndroidKeyStore"
private const val KEY = "genuine"
/** What didn't come of it today may tomorrow: some phones are only sent what it takes once they have a network. */
private const val AGAIN = 86_400L
/** One at a time, as it is always the same key. */
private val proving = Mutex()

/**
 * Has the phone tell the forum that this login is in the app itself, which then lets someone read on faster than a browser may (docs/design.md §6).
 * The app could only say so by what anyone can read out of its package. A key in the phone's secure hardware comes with certificates that name the app
 * it was made for, and carry what the app asked for it with: the login's token, so that they are good for no other.
 */
suspend fun Pocket.proveGenuine() = proving.withLock {
    if (account.me.value == null || store.get(Keys.proof)?.value == true || store.isFresh(Keys.proof, AGAIN)) return@withLock
    // Tried, whatever comes of it: a key isn't made each time the app is opened without a network.
    store.put(Keys.proof, false)
    val token = sessions.of(BuildConfig.FORUM.toHttpUrl()).find { it.name == "session" }?.value ?: return@withLock
    val certificates = withContext(Dispatchers.IO) { certified(token.toByteArray()) }
    val said = try {
        if (certificates == null) "no_key" else (account.prove(certificates) ?: return@withLock).refused ?: "yes"
    } catch (e: IOException) {
        return@withLock Journal.failed("genuine: not told", e)
    } catch (e: ApiException) {
        // Nobody asked for it, so nobody is told either.
        return@withLock Journal.failed("genuine: not told", e)
    }
    Journal.say("genuine: $said")
    usage.count("genuine.$said")
}

/** The certificates of a key made for the app, its own first and each signed by the next; null where the phone makes none. */
private fun certified(challenge: ByteArray): List<String>? = try {
    val asked = KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_SIGN).setDigests(KeyProperties.DIGEST_SHA256).setAttestationChallenge(challenge).build()
    KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).apply { initialize(asked) }.generateKeyPair()
    val keys = KeyStore.getInstance(STORE).apply { load(null) }
    val chain = keys.getCertificateChain(KEY).map { Base64.encodeToString(it.encoded, Base64.NO_WRAP) }
    // It was made for nothing else.
    keys.deleteEntry(KEY)
    chain
} catch (e: Exception) {
    // Makers' key stores fail in ways of their own, some with what no method says it throws; the app is as good without.
    Journal.failed("genuine: no key", e)
    null
}
