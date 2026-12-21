package de.goork.songflip.core.analytics

import de.goork.songflip.core.engine.createPlatformHttpClient
import de.goork.songflip.core.engine.getCurrentTimeMillis
import de.goork.songflip.core.util.SongFlipLogger
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

@Serializable
data class SystemProps(
    val isDebug: Boolean,
    val osName: String,
    val osVersion: String,
    val locale: String,
    val appVersion: String,
    val appBuildNumber: String,
    val sdkVersion: String = "aptabase-kmp@1.0.0"
)

@Serializable
data class AptabaseEvent(
    val timestamp: String,
    val sessionId: String,
    val eventName: String,
    val systemProps: SystemProps,
    val props: Map<String, JsonElement> = emptyMap()
)

object AptabaseClient {
    val shared: AptabaseClient get() = this

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val client: HttpClient by lazy { createPlatformHttpClient() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var appKey: String = ""
    @Volatile
    private var host: String = ""
    @Volatile
    private var systemProps: SystemProps? = null
    @Volatile
    var isEnabled: Boolean = true
        private set

    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
    }

    private val sessionMutex = Mutex()
    @Volatile
    private var currentSessionId: String = ""
    @Volatile
    private var lastEventTimestamp: Long = 0
    private val sessionTimeoutMs = 60 * 60 * 1000L // 1 hour

    val isInitialized: Boolean
        get() = appKey.isNotEmpty() && host.isNotEmpty() && systemProps != null

    val configuredHost: String
        get() = host

    fun init(
        appKey: String,
        host: String,
        osName: String,
        osVersion: String,
        locale: String,
        appVersion: String,
        appBuildNumber: String,
        isDebug: Boolean
    ) {
        val cleanKey = appKey.trim()
        this.appKey = if (cleanKey.startsWith("$(")) "" else cleanKey
        val sanitizedHost = host.trim()
            .replace("\\/", "/")
            .trimEnd('/')
        this.host = when {
            sanitizedHost.isEmpty() || sanitizedHost.startsWith("$(") ||
                sanitizedHost == "https:" || sanitizedHost == "http:" -> ""
            sanitizedHost.startsWith("https://") || sanitizedHost.startsWith("http://") -> sanitizedHost
            else -> "https://$sanitizedHost"
        }
        this.systemProps = SystemProps(
            isDebug = isDebug,
            osName = osName,
            osVersion = osVersion,
            locale = locale,
            appVersion = appVersion,
            appBuildNumber = appBuildNumber
        )
        this.currentSessionId = generateRandomSessionId()
        this.lastEventTimestamp = getCurrentTimeMillis()
    }

    fun setIsDebug(isDebug: Boolean) {
        systemProps = systemProps?.copy(isDebug = isDebug)
    }

    private fun getValidSessionIdLocked(): String {
        val now = getCurrentTimeMillis()
        if (currentSessionId.isEmpty() || (now - lastEventTimestamp) > sessionTimeoutMs) {
            currentSessionId = generateRandomSessionId()
        }
        lastEventTimestamp = now
        return currentSessionId
    }

    suspend fun trackEventAwait(
        eventName: String,
        props: Map<String, String> = emptyMap(),
        timeoutMs: Long = 1500L
    ): Boolean {
        if (!isEnabled) return false
        val key = appKey
        val h = host
        val sys = systemProps
        if (key.isEmpty() || h.isEmpty() || sys == null) return false

        val event = sessionMutex.withLock {
            val sessionId = getValidSessionIdLocked()
            val jsonProps = buildJsonObject {
                props.forEach { (k, v) ->
                    put(k, JsonPrimitive(v))
                }
            }
            AptabaseEvent(
                timestamp = getIso8601Timestamp(),
                sessionId = sessionId,
                eventName = eventName,
                systemProps = sys,
                props = jsonProps
            )
        }

        return try {
            withTimeoutOrNull(timeoutMs) {
                val url = "$h/api/v0/event"
                val bodyText = json.encodeToString(AptabaseEvent.serializer(), event)
                val response = client.post(url) {
                    header("App-Key", key)
                    contentType(ContentType.Application.Json)
                    setBody(bodyText)
                }
                response.status.value in 200..299
            } ?: false
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            SongFlipLogger.w("AptabaseClient", "dispatch error for event '$eventName'", t)
            false
        }
    }

    suspend fun trackEventAwait(eventName: String): Boolean = trackEventAwait(eventName, emptyMap(), 1500L)
    suspend fun trackEventAwait(eventName: String, props: Map<String, String>): Boolean = trackEventAwait(eventName, props, 1500L)

    fun trackEvent(eventName: String, props: Map<String, String> = emptyMap()) {
        if (!isEnabled) return
        scope.launch {
            trackEventAwait(eventName, props)
        }
    }

    suspend fun flush(timeoutMs: Long = 1500L): Boolean {
        return try {
            withTimeoutOrNull(timeoutMs) {
                val children = scope.coroutineContext[Job]?.children?.toList() ?: emptyList()
                children.joinAll()
            } != null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            SongFlipLogger.w("AptabaseClient", "flush error", t)
            false
        }
    }

    suspend fun flush(): Boolean = flush(1500L)

    fun trackAppLaunched(platform: String, language: String) {
        trackEvent("app_launched", mapOf("platform" to platform, "language" to language))
    }

    fun trackLinkFlipped(
        target: String,
        isAlbum: Boolean,
        isSearch: Boolean,
        source: String? = null
    ) {
        trackLinkFlipped(target, isAlbum, isSearch, source, cacheHit = null)
    }

    fun trackLinkFlipped(
        target: String,
        isAlbum: Boolean,
        isSearch: Boolean,
        source: String?,
        cacheHit: Boolean?
    ) {
        val params = mutableMapOf(
            "target" to target,
            "is_album" to isAlbum.toString(),
            "is_search" to isSearch.toString()
        )
        if (!source.isNullOrBlank()) {
            params["source"] = source
            params["migration"] = "$source -> $target"
        }
        if (cacheHit != null) {
            params["cache_hit"] = cacheHit.toString()
        }
        trackEvent("link_flipped", params)
    }

    @Deprecated("Removed to reduce telemetry noise and preserve quota")
    fun trackHistoryOpened() {
        // No-op: UI sheet noise removed
    }

    @Deprecated("Removed to reduce telemetry noise and preserve quota")
    fun trackSettingsOpened() {
        // No-op: UI sheet noise removed
    }

    fun trackSharePageGenerated(target: String) {
        trackEvent("share_page_generated", mapOf("target" to target))
    }

    private fun anonymizePromoCode(code: String): String {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) return "empty"
        val prefix = clean.substringBefore("-")
        val hash = clean.hashCode().toUInt().toString(16)
        return if (prefix.isNotBlank() && prefix != clean) "${prefix}_$hash" else "code_$hash"
    }

    fun trackPromoRedeemedSuccess(code: String) {
        trackEvent("promo_redeemed_success", mapOf("code_hash" to anonymizePromoCode(code)))
    }

    fun trackPromoRedeemFailed(code: String, error: String) {
        trackEvent("promo_redeem_failed", mapOf("code_hash" to anonymizePromoCode(code), "error" to error))
    }

    fun trackLinkFlipFailed(
        target: String,
        reason: String,
        sourceDomain: String? = null,
        sourcePlatform: String? = null,
        errorReason: String? = null,
        errorDetail: String? = null
    ) {
        val effectiveReason = (errorReason ?: reason).take(64)
        val params = mutableMapOf(
            "target" to target,
            "reason" to effectiveReason,
            "error_reason" to effectiveReason
        )
        if (!errorDetail.isNullOrBlank()) {
            params["error_detail"] = errorDetail.take(64)
        }
        if (!sourceDomain.isNullOrBlank()) {
            params["source_domain"] = sourceDomain.take(64)
        }
        if (!sourcePlatform.isNullOrBlank()) {
            params["source"] = sourcePlatform
            params["migration"] = "$sourcePlatform -> $target"
        }
        trackEvent("link_flip_failed", params)
    }

    fun trackPodcastFlipped(source: String, target: String, isDeepSearch: Boolean = true) {
        trackEvent(
            "podcast_flipped",
            mapOf(
                "source" to source,
                "target" to target,
                "migration" to "$source -> $target",
                "is_deep_search" to isDeepSearch.toString()
            )
        )
    }

    fun trackPodcastIntercepted(target: String) {
        trackEvent("podcast_intercepted", mapOf("target" to target))
    }

    fun trackAudiobookIntercepted(target: String) {
        trackEvent("audiobook_intercepted", mapOf("target" to target))
    }

    fun trackPlaylistRouted(target: String) {
        trackEvent("playlist_routed", mapOf("target" to target))
    }

    fun trackPlaylistConversionStarted(sourcePlatform: String, targetPlatform: String, trackCount: Int) {
        trackEvent(
            "playlist_conversion_started",
            mapOf(
                "source" to sourcePlatform,
                "target" to targetPlatform,
                "track_count" to trackCount.toString()
            )
        )
    }

    fun trackPlaylistConversionCompleted(
        sourcePlatform: String,
        targetPlatform: String,
        totalTracks: Int,
        resolvedTracks: Int,
        failedTracks: Int,
        isBatch: Boolean = false
    ) {
        trackEvent(
            "playlist_conversion_completed",
            mapOf(
                "source" to sourcePlatform,
                "target" to targetPlatform,
                "total_tracks" to totalTracks.toString(),
                "resolved_tracks" to resolvedTracks.toString(),
                "failed_tracks" to failedTracks.toString(),
                "is_batch" to isBatch.toString()
            )
        )
    }

    fun trackPlaylistConversionFailed(
        sourcePlatform: String,
        targetPlatform: String,
        reason: String,
        errorCode: String? = null
    ) {
        val props = mutableMapOf(
            "source" to sourcePlatform,
            "target" to targetPlatform,
            "reason" to reason
        )
        if (!errorCode.isNullOrBlank()) {
            props["error_code"] = errorCode.lowercase()
        }
        trackEvent("playlist_conversion_failed", props)
    }

    fun trackUnsupportedEntityIntercepted(target: String, entityType: String, sourceDomain: String? = null) {
        val props = mutableMapOf("target" to target, "entity_type" to entityType)
        if (!sourceDomain.isNullOrBlank()) {
            props["source_domain"] = sourceDomain.take(64)
        }
        trackEvent("unsupported_entity_intercepted", props)
    }
    fun trackUnsupportedEntityIntercepted(target: String, entityType: String) =
        trackUnsupportedEntityIntercepted(target, entityType, null)

    fun trackTargetPlatformChanged(target: String) {
        trackEvent("target_platform_changed", mapOf("target" to target))
    }

    fun trackDomainSetupClicked() {
        trackEvent("domain_setup_clicked")
    }

    fun trackPauseStateChanged(action: String) {
        trackEvent("pause_state_changed", mapOf("action" to action))
    }

    fun trackPaywallViewed(source: String = "unknown") {
        trackEvent("paywall_viewed", mapOf("source" to source))
    }

    fun trackPaywallViewed(source: String, layout: String?, isSale: Boolean? = null) {
        val props = mutableMapOf("source" to source)
        if (!layout.isNullOrBlank()) props["layout"] = layout
        if (isSale != null) props["is_sale"] = isSale.toString()
        trackEvent("paywall_viewed", props)
    }

    fun trackReviewPromptTriggered(trigger: String = "auto_criteria_met") {
        trackEvent("review_prompt_triggered", mapOf("trigger" to trigger))
    }

    fun trackTestStudioResolved(sourceDomain: String, success: Boolean) {
        trackEvent("test_studio_resolved", mapOf("source_domain" to sourceDomain, "success" to success.toString()))
    }

    fun trackHistoryItemClicked(target: String) {
        trackEvent("history_item_clicked", mapOf("target" to target))
    }

    fun trackHistoryCleared() {
        trackEvent("history_cleared")
    }

    fun trackProPurchased(packageId: String, layout: String? = null, isSale: Boolean? = null) {
        val props = mutableMapOf("package_id" to packageId)
        // Layout is switchable remotely; without it purchases of both variants are indistinguishable.
        if (!layout.isNullOrBlank()) props["layout"] = layout
        if (isSale != null) props["is_sale"] = isSale.toString()
        trackEvent("pro_purchased", props)
    }

    fun trackProPurchaseFailed(
        error: String,
        errorCode: String? = null,
        underlyingError: String? = null
    ) {
        trackProPurchaseFailed(
            error = error,
            errorCode = errorCode,
            underlyingError = underlyingError,
            packageId = null,
            installer = null
        )
    }

    fun trackProPurchaseFailed(
        error: String,
        errorCode: String?,
        underlyingError: String?,
        packageId: String?,
        installer: String?
    ) {
        val props = mutableMapOf<String, String>("error" to error)
        if (!errorCode.isNullOrBlank()) {
            props["error_code"] = errorCode
        }
        if (!underlyingError.isNullOrBlank()) {
            props["underlying_error"] = underlyingError
        }
        if (!packageId.isNullOrBlank()) {
            props["package_id"] = packageId
        }
        if (!installer.isNullOrBlank()) {
            props["installer"] = installer
        }
        trackEvent("pro_purchase_failed", props)
    }

    fun trackRateAppClicked() {
        trackEvent("rate_app_clicked")
    }

    fun trackShareAppClicked() {
        trackEvent("share_app_clicked")
    }

    fun trackAcousticScanMatched(target: String, isPro: Boolean, isOfflineQueue: Boolean = false) {
        trackEvent(
            "acoustic_scan_matched",
            mapOf(
                "target" to target,
                "is_pro" to isPro.toString(),
                "is_offline_queue" to isOfflineQueue.toString()
            )
        )
    }

    fun trackAcousticScanNoMatch(
        target: String,
        isPro: Boolean,
        reason: String = "unknown",
        maxRawPeak: Int? = null,
        durationSec: Int? = null
    ) {
        val props = mutableMapOf(
            "target" to target,
            "is_pro" to isPro.toString(),
            "reason" to reason
        )
        if (maxRawPeak != null) props["max_raw_peak"] = maxRawPeak.toString()
        if (durationSec != null) props["duration_sec"] = durationSec.toString()
        trackEvent("acoustic_scan_no_match", props)
    }

    fun trackAcousticScanCompleted(target: String, matched: Boolean, isPro: Boolean, isOfflineQueue: Boolean = false) {
        if (matched) {
            trackAcousticScanMatched(target = target, isPro = isPro, isOfflineQueue = isOfflineQueue)
        } else {
            trackAcousticScanNoMatch(target = target, isPro = isPro)
        }
    }

    fun trackAcousticOfflineQueued() {
        trackEvent("acoustic_offline_queued")
    }
}
