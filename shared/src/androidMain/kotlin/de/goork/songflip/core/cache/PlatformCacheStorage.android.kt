package de.goork.songflip.core.cache

import android.content.Context
import android.content.SharedPreferences
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import de.goork.songflip.core.db.SongFlipDatabase
import de.goork.songflip.core.util.SongFlipLogger
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AndroidSharedPreferencesCacheStorage(
    private val prefsSupplier: () -> SharedPreferences? = { null }
) : CacheStorage {

    companion object {
        private const val PREFS_NAME = "songflip_link_cache"
        private const val CACHE_VERSION_KEY = "songflip_cache_version"
        private const val CURRENT_CACHE_VERSION = 5
        private const val MAX_PERSISTENT_ENTRIES = 500
        private const val DB_NAME = "songflip_store.db"
        private const val MIGRATION_KEY_ANDROID = "android_prefs_v1"

        @Volatile
        private var appContext: Context? = null
        private var sharedPrefs: SharedPreferences? = null
        private var sqlDelightStorage: SqlDelightCacheStorage? = null

        internal fun getApplicationContextOrNull(): Context? = appContext

        @Synchronized
        fun init(context: Context) {
            val isFirstContext = (appContext == null)
            appContext = context.applicationContext
            sharedPrefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            
            // If storage was previously initialized in-memory without context, reset it so the persistent SQLite driver is used
            if (isFirstContext && sqlDelightStorage != null) {
                sqlDelightStorage = null
            }
            
            // Initialize database and trigger synchronous onDatabaseReady legacy migration
            val storage = getOrCreateSqlDelightStorage()
            storage.getDatabase()
            checkCacheVersionMigration()
        }

        @Synchronized
        fun init(prefs: SharedPreferences) {
            sharedPrefs = prefs
            val storage = createInMemorySqlDelightStorage(prefs)
            storage.getDatabase()
            sqlDelightStorage = storage
            checkCacheVersionMigration()
        }

        @Synchronized
        fun getOrCreateSqlDelightStorage(): SqlDelightCacheStorage {
            sqlDelightStorage?.let { return it }
            val created = SqlDelightCacheStorage(
                driverProvider = {
                    val ctx = appContext
                    if (ctx != null) {
                        AndroidSqliteDriver(
                            schema = SongFlipDatabase.Schema,
                            context = ctx,
                            name = DB_NAME,
                            callback = object : AndroidSqliteDriver.Callback(SongFlipDatabase.Schema) {
                                override fun onConfigure(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                                    super.onConfigure(db)
                                    try {
                                        db.enableWriteAheadLogging()
                                        db.query("PRAGMA busy_timeout = 5000;").close()
                                    } catch (t: Throwable) {
                                        de.goork.songflip.core.util.SongFlipLogger.w(
                                            "AndroidCacheStorage",
                                            "Safe onConfigure recovery: ${t.message}"
                                        )
                                    }
                                }

                                override fun onUpgrade(
                                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                                    oldVersion: Int,
                                    newVersion: Int
                                ) {
                                    try {
                                        super.onUpgrade(db, oldVersion, newVersion)
                                    } catch (t: Throwable) {
                                        de.goork.songflip.core.util.SongFlipLogger.e(
                                            "AndroidCacheStorage",
                                            "Database upgrade $oldVersion -> $newVersion failed: ${t.message}",
                                            t
                                        )
                                        throw t
                                    }
                                }

                                override fun onDowngrade(
                                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                                    oldVersion: Int,
                                    newVersion: Int
                                ) {
                                    de.goork.songflip.core.util.SongFlipLogger.i(
                                        "AndroidCacheStorage",
                                        "Safe onDowngrade from $oldVersion to $newVersion"
                                    )
                                }
                            }
                        )
                    } else {
                        // Warn and fallback to in-memory only in test/early-start scenarios until init(context) is called
                        de.goork.songflip.core.util.SongFlipLogger.w("AndroidCacheStorage", "appContext is null when creating SQL driver. Falling back to in-memory temporary database.")
                        createInMemoryTestDriver()
                    }
                },
                onDatabaseReady = { storage, _ ->
                    val legacyEntries = AndroidSharedPreferencesCacheStorage().loadAll()
                    if (legacyEntries.isNotEmpty()) {
                        storage.migrateLegacyEntries(legacyEntries, MIGRATION_KEY_ANDROID)
                    } else if (sharedPrefs != null) {
                        storage.migrateLegacyEntries(emptyMap(), MIGRATION_KEY_ANDROID)
                    }
                }
            )
            sqlDelightStorage = created
            return created
        }

        private fun createInMemoryTestDriver(): SqlDriver {
            val driverClass = Class.forName("app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver")
            val ctor = driverClass.getConstructor(String::class.java, java.util.Properties::class.java)
            val driver = ctor.newInstance("jdbc:sqlite:", java.util.Properties()) as SqlDriver
            SongFlipDatabase.Schema.create(driver)
            return driver
        }

        fun createInMemorySqlDelightStorage(legacyPrefs: SharedPreferences? = null): SqlDelightCacheStorage {
            return SqlDelightCacheStorage(
                driverProvider = { createInMemoryTestDriver() },
                onDatabaseReady = { storage, _ ->
                    val legacy = if (legacyPrefs != null) {
                        AndroidSharedPreferencesCacheStorage { legacyPrefs }.loadAll()
                    } else {
                        emptyMap()
                    }
                    storage.migrateLegacyEntries(legacy, MIGRATION_KEY_ANDROID)
                }
            )
        }

        private fun checkCacheVersionMigration() {
            val prefs = sharedPrefs ?: return
            val savedVersion = prefs.getInt(CACHE_VERSION_KEY, 1)
            if (savedVersion < CURRENT_CACHE_VERSION) {
                val editor = prefs.edit()
                for ((k, v) in prefs.all) {
                    if (k == CACHE_VERSION_KEY) continue
                    if (k.contains("|") || (v is String && v.trimStart().startsWith("{") && v.contains("\"targetUrl\""))) {
                        editor.remove(k)
                    }
                }
                editor.putInt(CACHE_VERSION_KEY, CURRENT_CACHE_VERSION).apply()
            }
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private fun getPrefs(): SharedPreferences? = sharedPrefs ?: prefsSupplier()

    override fun get(key: String): CacheEntry? {
        val prefs = getPrefs() ?: return null
        val raw = prefs.getString(key, null) ?: return null
        return try {
            json.decodeFromString<CacheEntry>(raw)
        } catch (_: Throwable) {
            null
        }
    }

    override fun put(key: String, entry: CacheEntry) {
        val prefs = getPrefs() ?: return
        try {
            val encoded = json.encodeToString(entry)
            val editor = prefs.edit()
            editor.putString(key, encoded)
            val all = prefs.all
            if (all.size > MAX_PERSISTENT_ENTRIES) {
                pruneIfNeeded(editor, all)
            }
            editor.apply()
        } catch (t: Throwable) {
            SongFlipLogger.w("AndroidCacheStorage", "Failed to persist cache entry for $key", t)
        }
    }

    private fun pruneIfNeeded(editor: SharedPreferences.Editor, allEntries: Map<String, *>) {
        try {
            val prunable = mutableListOf<Pair<String, Long>>()
            for ((k, v) in allEntries) {
                if (k == CACHE_VERSION_KEY) continue
                if (v is String) {
                    val entry = try { json.decodeFromString<CacheEntry>(v) } catch (t: Throwable) {
                        SongFlipLogger.w("AndroidCacheStorage", "Corrupt entry during prune $k", t)
                        null
                    }
                    // Favorites are user data and must survive storage pruning (#105)
                    if (entry?.isFavorite == true) continue
                    prunable.add(k to (entry?.timestamp ?: 0L))
                }
            }
            prunable.sortBy { it.second }
            val removeCount = allEntries.size - (MAX_PERSISTENT_ENTRIES - 50)
            for (i in 0 until minOf(removeCount, prunable.size)) {
                editor.remove(prunable[i].first)
            }
        } catch (t: Throwable) {
            SongFlipLogger.w("AndroidCacheStorage", "Prune failed", t)
        }
    }

    override fun remove(key: String) {
        getPrefs()?.edit()?.remove(key)?.apply()
    }

    override fun clear() {
        getPrefs()?.edit()?.clear()?.putInt(CACHE_VERSION_KEY, CURRENT_CACHE_VERSION)?.apply()
    }

    override fun loadAll(): Map<String, CacheEntry> {
        val prefs = getPrefs() ?: return emptyMap()
        val result = mutableMapOf<String, CacheEntry>()
        val all = prefs.all
        for ((k, v) in all) {
            if (k == CACHE_VERSION_KEY) continue
            if (v is String) {
                try {
                    val entry = json.decodeFromString<CacheEntry>(v)
                    result[k] = entry
                } catch (t: Throwable) {
                    SongFlipLogger.w("AndroidCacheStorage", "Failed to decode entry $k", t)
                }
            }
        }
        return result
    }
}

actual fun createDefaultCacheStorage(): CacheStorage =
    AndroidSharedPreferencesCacheStorage.getOrCreateSqlDelightStorage()


