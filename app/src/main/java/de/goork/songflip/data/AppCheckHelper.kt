package de.goork.songflip.data

import android.content.Context
import android.os.Looper
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import de.goork.songflip.BuildConfig
import okhttp3.Request
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

data class AppCheckFetchResult(
    val token: String?,
    val diagStatus: String
)

/**
 * Programmatic Firebase App Check (Play Integrity) helper (#295, Phase 1 soft rollout).
 *
 * Initializes FirebaseApp and the Play Integrity App Check provider only when all three
 * Firebase parameters are supplied via local.properties or CI secrets, keeping open-source
 * clones completely free of google-services.json and Google Services Gradle plugins.
 * Token failures or timeouts degrade gracefully to `null` so soft monitoring never blocks
 * legitimate recognition requests.
 */
object AppCheckHelper {

    private const val TAG = "AppCheckHelper"
    const val DEFAULT_TOKEN_TIMEOUT_MS = 4000L

    @Volatile
    private var isProviderInstalled = false

    /**
     * Extracts the numeric Google Cloud project number (`gcm_defaultSenderId`) from a Firebase App ID
     * (`1:<projectNumber>:android:<hash>`). Required because `PlayIntegrityAppCheckProvider` reads
     * `FirebaseOptions.gcmSenderId` and parses it via `Long.parseLong` for `setCloudProjectNumber`.
     */
    internal fun extractProjectNumber(appId: String = BuildConfig.FIREBASE_APP_ID): String? {
        val parts = appId.trim().split(':')
        if (parts.size < 3) return null
        return parts[1].takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
    }

    internal fun isConfigured(
        projectId: String = BuildConfig.FIREBASE_PROJECT_ID,
        appId: String = BuildConfig.FIREBASE_APP_ID,
        apiKey: String = BuildConfig.FIREBASE_API_KEY
    ): Boolean = projectId.isNotBlank() && extractProjectNumber(appId) != null && apiKey.isNotBlank()

    @Synchronized
    fun initIfConfigured(context: Context): Boolean {
        if (!isConfigured()) return false
        return try {
            val appContext = context.applicationContext
            val projectNumber = extractProjectNumber(BuildConfig.FIREBASE_APP_ID) ?: return false
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                val options = FirebaseOptions.Builder()
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setGcmSenderId(projectNumber)
                    .build()
                FirebaseApp.initializeApp(appContext, options)
            }
            if (!isProviderInstalled) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    PlayIntegrityAppCheckProviderFactory.getInstance()
                )
                isProviderInstalled = true
            }
            true
        } catch (t: Throwable) {
            Log.w(TAG, "App Check init failed (soft fallback): ${t.message}")
            false
        }
    }

    fun warmUpAsync(context: Context) {
        if (!initIfConfigured(context)) return
        try {
            FirebaseAppCheck.getInstance().getAppCheckToken(false)
                .addOnFailureListener { err ->
                    Log.d(TAG, "Async App Check warm-up skipped: ${err.message}")
                }
        } catch (t: Throwable) {
            Log.d(TAG, "Async App Check warm-up failed: ${t.message}")
        }
    }

    internal fun classifyException(t: Throwable): String {
        var cur: Throwable? = t
        while (cur != null) {
            if (cur is TimeoutException) return "timeout"
            val name = cur.javaClass.simpleName
            val msg = cur.message.orEmpty()
            if (name.contains("Integrity", ignoreCase = true) ||
                name.contains("AppCheck", ignoreCase = true) ||
                msg.contains("PlayIntegrity", ignoreCase = true) ||
                msg.contains("attestation", ignoreCase = true)
            ) {
                return "attestation_failed"
            }
            cur = cur.cause
        }
        return "error"
    }

    fun getAppCheckTokenResult(context: Context, timeoutMs: Long = DEFAULT_TOKEN_TIMEOUT_MS): AppCheckFetchResult {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Log.w(TAG, "Skipping blocking App Check fetch on main thread")
            return AppCheckFetchResult(null, "main_thread")
        }
        if (!initIfConfigured(context)) {
            return AppCheckFetchResult(null, "unconfigured")
        }
        return try {
            val tokenResult = Tasks.await(
                FirebaseAppCheck.getInstance().getAppCheckToken(false),
                timeoutMs,
                TimeUnit.MILLISECONDS
            )
            val token = tokenResult.token.takeIf { it.isNotBlank() }
            if (token != null) AppCheckFetchResult(token, "ok") else AppCheckFetchResult(null, "empty")
        } catch (t: Throwable) {
            val diag = classifyException(t)
            Log.w(TAG, "App Check token unavailable ($diag): ${t.message}")
            AppCheckFetchResult(null, diag)
        }
    }

    fun getAppCheckTokenOrNull(context: Context, timeoutMs: Long = DEFAULT_TOKEN_TIMEOUT_MS): String? {
        return getAppCheckTokenResult(context, timeoutMs).token
    }

    internal fun buildShazamTokenRequest(
        endpointUrl: String,
        appVersion: String = BuildConfig.VERSION_NAME,
        appCheckToken: String?,
        diagStatus: String? = null
    ): Request = Request.Builder()
        .url(endpointUrl)
        .header("x-web-client", "songflip-app")
        .header("x-app-version", appVersion)
        .header("x-client-platform", "android")
        .apply {
            if (!diagStatus.isNullOrBlank()) {
                header("x-appcheck-diag", diagStatus.trim().take(32))
            }
            if (!appCheckToken.isNullOrBlank()) {
                header("X-Firebase-AppCheck", appCheckToken)
            }
        }
        .get()
        .build()
}
