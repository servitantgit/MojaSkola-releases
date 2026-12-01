package pl.mojaszkola.app

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import androidx.room.Room
import pl.mojaszkola.app.data.AccountScopedModuleCache
import pl.mojaszkola.app.data.LibrusAccountId
import pl.mojaszkola.app.data.LibrusAccountRegistry
import pl.mojaszkola.app.data.SharedPreferencesLibrusAccountRegistryStorage
import pl.mojaszkola.app.data.AndroidKeystoreCacheCipher
import pl.mojaszkola.app.data.EncryptedModuleCache
import pl.mojaszkola.app.data.MojaSzkolaCacheDatabase
import pl.mojaszkola.app.data.RoomModuleCacheStorage
import java.io.File
import pl.mojaszkola.app.protocol.FileCatalogCache
import pl.mojaszkola.app.protocol.LibrusAuthenticationCoordinator
import pl.mojaszkola.app.protocol.LibrusAuthenticationTransport
import pl.mojaszkola.app.protocol.LibrusClassRepository
import pl.mojaszkola.app.protocol.LibrusClassResult
import pl.mojaszkola.app.protocol.LibrusClassCache
import pl.mojaszkola.app.protocol.LibrusClassMetadata
import pl.mojaszkola.app.protocol.LibrusGradesRepository
import pl.mojaszkola.app.protocol.LibrusGradesCache
import pl.mojaszkola.app.protocol.LibrusGradesCacheSnapshot
import pl.mojaszkola.app.protocol.LibrusHomeworkCache
import pl.mojaszkola.app.protocol.LibrusHomeworkRepository
import pl.mojaszkola.app.protocol.LibrusHomeworkResult
import pl.mojaszkola.app.protocol.LibrusGradesResult
import pl.mojaszkola.app.protocol.LibrusTimetableRepository
import pl.mojaszkola.app.protocol.LibrusTimetableCache
import pl.mojaszkola.app.protocol.LibrusTimetableWeek
import pl.mojaszkola.app.protocol.LibrusTimetableResult
import pl.mojaszkola.app.protocol.LibrusCookieJar
import pl.mojaszkola.app.protocol.LibrusLoginClient
import pl.mojaszkola.app.protocol.LibrusProfileRepository
import pl.mojaszkola.app.protocol.LibrusProfileResult
import pl.mojaszkola.app.protocol.LibrusProfileCache
import pl.mojaszkola.app.protocol.LibrusProfile
import pl.mojaszkola.app.protocol.LibrusSessionValidator
import pl.mojaszkola.app.protocol.OkHttpCatalogTransport
import pl.mojaszkola.app.protocol.ProtocolAuthenticationRequestFactory
import pl.mojaszkola.app.protocol.ProtocolCatalogRepository
import pl.mojaszkola.app.protocol.ProtocolEndpointCatalog
import pl.mojaszkola.app.protocol.ProtocolRequestFactory
import pl.mojaszkola.app.protocol.ProtocolUrlResolver
import pl.mojaszkola.app.session.AndroidKeystoreSessionCipher
import pl.mojaszkola.app.session.EncryptedSessionStore
import pl.mojaszkola.app.session.LibrusAccountSessionFactory
import pl.mojaszkola.app.session.LibrusCookieSnapshotCodec
import pl.mojaszkola.app.session.LibrusSessionPersistence
import pl.mojaszkola.app.session.SharedPreferencesEncryptedValueStorage

/** Application-scoped dependencies. Network operations run on a background dispatcher. */
class AppContainer(
    filesDirectory: File,
    applicationContext: Context
) {
    val cacheDatabase: MojaSzkolaCacheDatabase by lazy {
        Room.databaseBuilder(applicationContext, MojaSzkolaCacheDatabase::class.java, "mojaszkola-cache.db").build()
    }

    /** Account list and active selection contain only opaque IDs and display labels. */
    val librusAccountRegistry: LibrusAccountRegistry by lazy {
        LibrusAccountRegistry(SharedPreferencesLibrusAccountRegistryStorage(applicationContext))
    }

    /** Factory for independent cookie jars and encrypted session stores per account. */
    val librusAccountSessionFactory: LibrusAccountSessionFactory by lazy {
        LibrusAccountSessionFactory(applicationContext)
    }

    fun accountScopedModuleCache(accountId: LibrusAccountId): AccountScopedModuleCache =
        AccountScopedModuleCache(moduleCache, accountId)

    val moduleCache: EncryptedModuleCache by lazy {
        EncryptedModuleCache(RoomModuleCacheStorage(cacheDatabase.moduleCacheDao()), AndroidKeystoreCacheCipher())
    }

    val protocolCatalogRepository: ProtocolCatalogRepository by lazy {
        ProtocolCatalogRepository(
            transport = OkHttpCatalogTransport(),
            cache = FileCatalogCache(File(filesDirectory, "protocol/catalog-cache.json"))
        )
    }

    val encryptedSessionStore: EncryptedSessionStore by lazy {
        EncryptedSessionStore(
            storage = SharedPreferencesEncryptedValueStorage(applicationContext),
            cipher = AndroidKeystoreSessionCipher()
        )
    }

    val librusCookieJar: LibrusCookieJar by lazy { LibrusCookieJar() }

    val librusSessionPersistence: LibrusSessionPersistence by lazy {
        LibrusSessionPersistence(
            store = encryptedSessionStore,
            codec = LibrusCookieSnapshotCodec(),
            cookieJar = librusCookieJar
        )
    }


    private val librusClassCache: LibrusClassCache by lazy {
        object : LibrusClassCache {
            override fun read(): LibrusClassMetadata? {
                val payload = moduleCache.read("class", "current") ?: return null
                return runCatching { Json.decodeFromString<LibrusClassMetadata>(payload) }
                    .getOrElse {
                        moduleCache.delete("class", "current")
                        null
                    }
            }

            override fun write(metadata: LibrusClassMetadata) {
                moduleCache.save("class", "current", Json.encodeToString(metadata))
            }
        }
    }

    /** Loads current class metadata with the same app-scoped authenticated cookie jar. */
    fun loadLibrusClass(): LibrusClassResult {
        val catalog = when (val result = protocolCatalogRepository.refresh()) {
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Updated -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.NotModified -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Cached -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Failed -> return LibrusClassResult.Unavailable
        }
        return try {
            val endpoints = ProtocolEndpointCatalog.from(catalog)
            val resolver = ProtocolUrlResolver(catalog, endpoints)
            val factory = ProtocolRequestFactory(endpoints, resolver)
            LibrusClassRepository(factory, LibrusAuthenticationTransport(librusCookieJar), librusClassCache).load()
        } catch (_: pl.mojaszkola.app.protocol.CatalogValidationException) {
            LibrusClassResult.Unknown
        }
    }

    private val librusTimetableCache: LibrusTimetableCache by lazy {
        object : LibrusTimetableCache {
            override fun read(weekStart: String): LibrusTimetableWeek? {
                val payload = moduleCache.read("timetable", weekStart) ?: return null
                return runCatching { Json.decodeFromString<LibrusTimetableWeek>(payload) }
                    .getOrElse {
                        moduleCache.delete("timetable", weekStart)
                        null
                    }
            }

            override fun write(week: LibrusTimetableWeek) {
                moduleCache.save("timetable", week.weekStart, Json.encodeToString(week))
            }
        }
    }

    /** Loads one timetable week with the same app-scoped authenticated cookie jar. */
    fun loadLibrusTimetable(weekStart: String): LibrusTimetableResult {
        val catalog = when (val result = protocolCatalogRepository.refresh()) {
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Updated -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.NotModified -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Cached -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Failed -> return LibrusTimetableResult.Unavailable
        }
        return try {
            val endpoints = ProtocolEndpointCatalog.from(catalog)
            val resolver = ProtocolUrlResolver(catalog, endpoints)
            val factory = ProtocolRequestFactory(endpoints, resolver)
            LibrusTimetableRepository(factory, LibrusAuthenticationTransport(librusCookieJar), librusTimetableCache).load(weekStart)
        } catch (_: pl.mojaszkola.app.protocol.CatalogValidationException) {
            LibrusTimetableResult.Unknown
        }
    }

    private val librusHomeworkCache: LibrusHomeworkCache by lazy {
        object : LibrusHomeworkCache {
            override fun read(): List<pl.mojaszkola.app.protocol.LibrusHomework>? {
                val payload = moduleCache.read("homework", "current") ?: return null
                return runCatching { Json.decodeFromString<List<pl.mojaszkola.app.protocol.LibrusHomework>>(payload) }
                    .getOrElse {
                        moduleCache.delete("homework", "current")
                        null
                    }
            }

            override fun write(items: List<pl.mojaszkola.app.protocol.LibrusHomework>) {
                moduleCache.save("homework", "current", Json.encodeToString(items))
            }
        }
    }

    /** Loads actual homework assignments from the catalog-declared HomeWorkAssignments endpoint. */
    fun loadLibrusHomework(): LibrusHomeworkResult {
        val catalog = when (val result = protocolCatalogRepository.refresh()) {
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Updated -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.NotModified -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Cached -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Failed -> return LibrusHomeworkResult.Unavailable
        }
        return try {
            val endpoints = ProtocolEndpointCatalog.from(catalog)
            val resolver = ProtocolUrlResolver(catalog, endpoints)
            val factory = ProtocolRequestFactory(endpoints, resolver)
            LibrusHomeworkRepository(factory, LibrusAuthenticationTransport(librusCookieJar), librusHomeworkCache).load()
        } catch (_: pl.mojaszkola.app.protocol.CatalogValidationException) {
            LibrusHomeworkResult.Unknown
        }
    }

    private val librusGradesCache: LibrusGradesCache by lazy {
        object : LibrusGradesCache {
            override fun read(): LibrusGradesCacheSnapshot? {
                val payload = moduleCache.read("grades", "current") ?: return null
                return runCatching { Json.decodeFromString<LibrusGradesCacheSnapshot>(payload) }
                    .getOrElse {
                        moduleCache.delete("grades", "current")
                        null
                    }
            }

            override fun write(snapshot: LibrusGradesCacheSnapshot) {
                moduleCache.save("grades", "current", Json.encodeToString(snapshot))
            }
        }
    }

    /** Loads standard and enabled optional grades with encrypted offline fallback. */
    fun loadLibrusGrades(): LibrusGradesResult {
        val catalog = when (val result = protocolCatalogRepository.refresh()) {
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Updated -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.NotModified -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Cached -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Failed -> return LibrusGradesResult.Unavailable
        }
        return try {
            val endpoints = ProtocolEndpointCatalog.from(catalog)
            val resolver = ProtocolUrlResolver(catalog, endpoints)
            val factory = ProtocolRequestFactory(endpoints, resolver)
            LibrusGradesRepository(factory, LibrusAuthenticationTransport(librusCookieJar), librusGradesCache).load()
        } catch (_: pl.mojaszkola.app.protocol.CatalogValidationException) {
            LibrusGradesResult.Unknown
        }
    }

    private val librusProfileCache: LibrusProfileCache by lazy {
        object : LibrusProfileCache {
            override fun read(): LibrusProfile? {
                val payload = moduleCache.read("profile", "current") ?: return null
                return runCatching { Json.decodeFromString<LibrusProfile>(payload) }
                    .getOrElse {
                        moduleCache.delete("profile", "current")
                        null
                    }
            }

            override fun write(profile: LibrusProfile) {
                moduleCache.save("profile", "current", Json.encodeToString(profile))
            }
        }
    }

    /** Loads the current profile with the same app-scoped authenticated cookie jar. */
    fun loadLibrusProfile(): LibrusProfileResult {
        val catalog = when (val result = protocolCatalogRepository.refresh()) {
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Updated -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.NotModified -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Cached -> result.catalog
            is pl.mojaszkola.app.protocol.CatalogLoadResult.Failed -> return LibrusProfileResult.Unavailable
        }
        return try {
            val endpoints = ProtocolEndpointCatalog.from(catalog)
            val resolver = ProtocolUrlResolver(catalog, endpoints)
            val factory = ProtocolRequestFactory(endpoints, resolver)
            LibrusProfileRepository(factory, LibrusAuthenticationTransport(librusCookieJar), librusProfileCache).load()
        } catch (_: pl.mojaszkola.app.protocol.CatalogValidationException) {
            LibrusProfileResult.Unknown
        }
    }

    /** Clears the authenticated session and all user-specific offline snapshots. Call on Dispatchers.IO. */
    fun logoutLibrus() {
        librusAuthenticationCoordinator.logout()
        listOf("timetable", "homework", "grades", "profile", "class").forEach(moduleCache::clearModule)
    }

    val librusAuthenticationCoordinator: LibrusAuthenticationCoordinator by lazy {
        LibrusAuthenticationCoordinator(
            loadCatalog = protocolCatalogRepository::refresh,
            loginAction = { catalog, login, password ->
                val endpoints = ProtocolEndpointCatalog.from(catalog)
                val resolver = ProtocolUrlResolver(catalog, endpoints)
                val factory = ProtocolAuthenticationRequestFactory(endpoints, resolver)
                LibrusLoginClient(factory, LibrusAuthenticationTransport(librusCookieJar), librusCookieJar)
                    .login(login, password)
            },
            sessionPersistence = librusSessionPersistence,
            validateSession = { catalog ->
                val endpoints = ProtocolEndpointCatalog.from(catalog)
                val resolver = ProtocolUrlResolver(catalog, endpoints)
                val factory = ProtocolRequestFactory(endpoints, resolver)
                LibrusSessionValidator(factory, LibrusAuthenticationTransport(librusCookieJar)).validate()
            }
        )
    }
}
