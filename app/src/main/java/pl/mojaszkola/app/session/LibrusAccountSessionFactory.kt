package pl.mojaszkola.app.session

import android.content.Context
import pl.mojaszkola.app.data.LibrusAccountId
import pl.mojaszkola.app.protocol.LibrusCookieJar

/** Independent in-memory cookies and encrypted persisted session for one Librus account. */
data class LibrusAccountSessionRuntime(
    val accountId: LibrusAccountId,
    val cookieJar: LibrusCookieJar,
    val persistence: LibrusSessionPersistence
) {
    fun clear() = persistence.clear()
}

/**
 * Creates isolated session state. Each account gets a separate private preferences file
 * and account-bound AES-GCM additional authenticated data.
 */
class LibrusAccountSessionFactory(
    private val context: Context,
    private val cipherFactory: (LibrusAccountId) -> SessionCipher = { AndroidKeystoreSessionCipher(it) },
    private val codecFactory: () -> LibrusCookieSnapshotCodec = { LibrusCookieSnapshotCodec() }
) {
    fun create(accountId: LibrusAccountId): LibrusAccountSessionRuntime {
        val cookieJar = LibrusCookieJar()
        val store = EncryptedSessionStore(
            storage = SharedPreferencesEncryptedValueStorage(
                context = context,
                preferencesName = accountId.sessionPreferencesName
            ),
            cipher = cipherFactory(accountId)
        )
        return LibrusAccountSessionRuntime(
            accountId = accountId,
            cookieJar = cookieJar,
            persistence = LibrusSessionPersistence(store, codecFactory(), cookieJar)
        )
    }
}
