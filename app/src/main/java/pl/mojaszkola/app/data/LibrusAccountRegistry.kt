package pl.mojaszkola.app.data

import kotlinx.serialization.Serializable

/**
 * Non-sensitive account metadata. The login and password are deliberately not retained.
 */
@Serializable
data class LibrusAccountEntry(
    val accountId: String,
    val displayName: String
)

@Serializable
data class LibrusAccountRegistrySnapshot(
    val accounts: List<LibrusAccountEntry> = emptyList(),
    val activeAccountId: String? = null
)

interface LibrusAccountRegistryStorage {
    fun read(): LibrusAccountRegistrySnapshot
    fun write(snapshot: LibrusAccountRegistrySnapshot)
}

/**
 * Keeps at most three independent Librus account references and one active selection.
 * Session cookies and module data are stored elsewhere, scoped by accountId.
 */
class LibrusAccountRegistry(
    private val storage: LibrusAccountRegistryStorage,
    private val maxAccounts: Int = DEFAULT_MAX_ACCOUNTS
) {
    init {
        require(maxAccounts in 1..DEFAULT_MAX_ACCOUNTS)
    }

    fun snapshot(): LibrusAccountRegistrySnapshot = normalized(storage.read())

    /** Adds or refreshes an account derived from the entered login and makes it active. */
    fun add(login: String, displayName: String = ""): LibrusAccountRegistrySnapshot {
        val id = LibrusAccountId.fromLogin(login).value
        val current = snapshot()
        val existing = current.accounts.indexOfFirst { it.accountId == id }
        val updated = if (existing >= 0) {
            current.accounts.toMutableList().also {
                it[existing] = it[existing].copy(
                    displayName = displayName.trim().ifBlank { it[existing].displayName }
                )
            }
        } else {
            check(current.accounts.size < maxAccounts) { "Maximum number of Librus accounts reached" }
            current.accounts + LibrusAccountEntry(id, displayName.trim())
        }
        return persist(LibrusAccountRegistrySnapshot(updated, id))
    }

    fun select(accountId: String): LibrusAccountRegistrySnapshot {
        val current = snapshot()
        require(current.accounts.any { it.accountId == accountId }) { "Unknown Librus account" }
        return persist(current.copy(activeAccountId = accountId))
    }

    fun updateDisplayName(accountId: String, displayName: String): LibrusAccountRegistrySnapshot {
        val current = snapshot()
        require(current.accounts.any { it.accountId == accountId }) { "Unknown Librus account" }
        return persist(current.copy(accounts = current.accounts.map {
            if (it.accountId == accountId) it.copy(displayName = displayName.trim()) else it
        }))
    }

    fun remove(accountId: String): LibrusAccountRegistrySnapshot {
        val current = snapshot()
        val remaining = current.accounts.filterNot { it.accountId == accountId }
        if (remaining.size == current.accounts.size) return current
        val active = if (current.activeAccountId == accountId) remaining.firstOrNull()?.accountId
            else current.activeAccountId
        return persist(LibrusAccountRegistrySnapshot(remaining, active))
    }

    private fun persist(snapshot: LibrusAccountRegistrySnapshot): LibrusAccountRegistrySnapshot {
        val normalized = normalized(snapshot)
        storage.write(normalized)
        return normalized
    }

    private fun normalized(snapshot: LibrusAccountRegistrySnapshot): LibrusAccountRegistrySnapshot {
        val accounts = snapshot.accounts
            .filter { it.accountId.matches(ACCOUNT_ID_PATTERN) }
            .distinctBy { it.accountId }
            .take(maxAccounts)
        val active = snapshot.activeAccountId?.takeIf { id -> accounts.any { it.accountId == id } }
            ?: accounts.firstOrNull()?.accountId
        return LibrusAccountRegistrySnapshot(accounts, active)
    }

    private companion object {
        const val DEFAULT_MAX_ACCOUNTS = 3
        val ACCOUNT_ID_PATTERN = Regex("[a-f0-9]{64}")
    }
}
