package de.goork.songflip.data

import android.content.Context
import android.content.SharedPreferences

class SettingsRepository(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var targetPlatform: String
        get() {
            val saved = prefs.getString(KEY_TARGET_PLATFORM, null)
            if (!saved.isNullOrBlank()) return saved

            val detected = detectDefaultTargetPlatform(appContext)
            prefs.edit().putString(KEY_TARGET_PLATFORM, detected).apply()
            return detected
        }
        set(value) {
            prefs.edit().putString(KEY_TARGET_PLATFORM, value).apply()
        }

    var appLanguage: String
        get() {
            val saved = prefs.getString(KEY_APP_LANGUAGE, null)
            if (!saved.isNullOrBlank()) {
                return when (saved) {
                    "id" -> "in"
                    "zh-CN", "zh-Hans" -> "zh"
                    "no" -> "nb"
                    else -> saved
                }
            }
            val currentAppLocale = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()
            val locale = if (!currentAppLocale.isEmpty) currentAppLocale[0] else java.util.Locale.getDefault()
            val lang = locale?.language.orEmpty()
            val country = locale?.country.orEmpty()
            val script = locale?.script.orEmpty()
            if (lang == "zh" && (country in listOf("TW", "HK", "MO") || script == "Hant")) {
                return "zh-TW"
            }
            if (lang == "no" || lang == "nn") return "nb"
            if (lang == "id") return "in"
            return if (SUPPORTED_LANGUAGE_CODES.contains(lang)) lang else DEFAULT_LANGUAGE
        }
        set(value) {
            prefs.edit().putString(KEY_APP_LANGUAGE, value).apply()
        }

    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, DEFAULT_THEME_MODE) ?: DEFAULT_THEME_MODE
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value).apply()
        }

    var preferredYouTubePlayerPackage: String?
        get() = prefs.getString(KEY_PREFERRED_YOUTUBE_PLAYER, null)?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) {
                prefs.edit().remove(KEY_PREFERRED_YOUTUBE_PLAYER).apply()
            } else {
                prefs.edit().putString(KEY_PREFERRED_YOUTUBE_PLAYER, value).apply()
            }
            PackageUtils.invalidateCache()
        }

    var preferredTidalPlayerPackage: String?
        get() = prefs.getString(KEY_PREFERRED_TIDAL_PLAYER, null)?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) {
                prefs.edit().remove(KEY_PREFERRED_TIDAL_PLAYER).apply()
            } else {
                prefs.edit().putString(KEY_PREFERRED_TIDAL_PLAYER, value).apply()
            }
            PackageUtils.invalidateCache()
        }

    fun getPreferredPlayerPackage(platformKey: String): String? {
        val cleanKey = platformKey.substringBefore("_")
        return when (cleanKey) {
            "youtubeMusic" -> preferredYouTubePlayerPackage
            "tidal" -> preferredTidalPlayerPackage
            else -> prefs.getString("preferred_player_$cleanKey", null)?.takeIf { it.isNotBlank() }
        }
    }

    fun setPreferredPlayerPackage(platformKey: String, packageName: String?) {
        val cleanKey = platformKey.substringBefore("_")
        when (cleanKey) {
            "youtubeMusic" -> preferredYouTubePlayerPackage = packageName
            "tidal" -> preferredTidalPlayerPackage = packageName
            else -> {
                if (packageName.isNullOrBlank()) {
                    prefs.edit().remove("preferred_player_$cleanKey").apply()
                } else {
                    prefs.edit().putString("preferred_player_$cleanKey", packageName).apply()
                }
                PackageUtils.invalidateCache()
            }
        }
    }

    var customApiUrl: String
        get() = prefs.getString(KEY_CUSTOM_API_URL, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_CUSTOM_API_URL, value).apply()
        }

    var customApiToken: String
        get() = prefs.getString(KEY_CUSTOM_API_TOKEN, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_CUSTOM_API_TOKEN, value).apply()
        }

    var successfulFlipCount: Int
        get() = prefs.getInt(KEY_SUCCESSFUL_FLIP_COUNT, 0)
        set(value) {
            prefs.edit().putInt(KEY_SUCCESSFUL_FLIP_COUNT, value).apply()
        }

    fun incrementSuccessfulFlips(): Int = synchronized(GLOBAL_LOCK) {
        val next = prefs.getInt(KEY_SUCCESSFUL_FLIP_COUNT, 0) + 1
        prefs.edit().putInt(KEY_SUCCESSFUL_FLIP_COUNT, next).apply()
        next
    }

    var firstInstallTimestamp: Long
        get() {
            val ts = prefs.getLong(KEY_FIRST_INSTALL_TS, 0L)
            if (ts == 0L) {
                val now = System.currentTimeMillis()
                prefs.edit().putLong(KEY_FIRST_INSTALL_TS, now).apply()
                return now
            }
            return ts
        }
        set(value) {
            prefs.edit().putLong(KEY_FIRST_INSTALL_TS, value).apply()
        }

    var lastReviewPromptTimestamp: Long
        get() = prefs.getLong(KEY_LAST_REVIEW_PROMPT_TS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_REVIEW_PROMPT_TS, value).apply()
        }

    var pendingReviewTrigger: String?
        get() = prefs.getString(KEY_PENDING_REVIEW_TRIGGER, null)?.trim()?.takeIf { it.isNotBlank() }
        set(value) = synchronized(GLOBAL_LOCK) {
            val cleaned = value?.trim()?.takeIf { it.isNotBlank() }
            if (cleaned == null) {
                prefs.edit().remove(KEY_PENDING_REVIEW_TRIGGER).apply()
            } else {
                prefs.edit().putString(KEY_PENDING_REVIEW_TRIGGER, cleaned).apply()
            }
        }

    fun consumePendingReviewTrigger(): String? = synchronized(GLOBAL_LOCK) {
        val current = prefs.getString(KEY_PENDING_REVIEW_TRIGGER, null)?.trim()?.takeIf { it.isNotBlank() }
        if (current != null) {
            prefs.edit().remove(KEY_PENDING_REVIEW_TRIGGER).apply()
        }
        current
    }

    var autoClipboardDetect: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CLIPBOARD_DETECT, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_CLIPBOARD_DETECT, value).apply()
        }

    var telemetryEnabled: Boolean
        get() = prefs.getBoolean(KEY_TELEMETRY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_TELEMETRY_ENABLED, value).apply()
            de.goork.songflip.core.analytics.AptabaseClient.shared.setEnabled(value)
        }

    var askEveryTime: Boolean
        get() = prefs.getBoolean(KEY_ASK_EVERY_TIME, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ASK_EVERY_TIME, value).apply()
        }

    fun getQuickPickerPlatforms(): Set<String> {
        return normalizeQuickPickerPlatforms(prefs.getString(KEY_QUICK_PICKER_PLATFORMS, null))
    }

    fun toggleQuickPickerPlatform(key: String): Set<String> = synchronized(GLOBAL_LOCK) {
        val current = getQuickPickerPlatforms()
        val updated = toggleQuickPickerPlatformInSet(current, key)
        if (updated != current) {
            val orderedCsv = ALL_QUICK_PICKER_PLATFORM_KEYS.filter { it in updated }.joinToString(",")
            prefs.edit().putString(KEY_QUICK_PICKER_PLATFORMS, orderedCsv).apply()
        }
        updated
    }

    var audiophileMode: Boolean
        get() = prefs.getBoolean(KEY_AUDIOPHILE_MODE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUDIOPHILE_MODE, value).apply()
        }

    var lastDismissedProNudgeMilestone: Int
        get() = prefs.getInt(KEY_LAST_DISMISSED_PRO_NUDGE_MILESTONE, 0)
        set(value) {
            prefs.edit().putInt(KEY_LAST_DISMISSED_PRO_NUDGE_MILESTONE, value).apply()
        }

    var cachedPromoBannerJson: String?
        get() = prefs.getString(KEY_CACHED_PROMO_BANNER, null)
        set(value) {
            prefs.edit().putString(KEY_CACHED_PROMO_BANNER, value).apply()
        }

    var hasSeenFirstLaunchGuide: Boolean
        get() = prefs.getBoolean(KEY_HAS_SEEN_FIRST_LAUNCH_GUIDE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_HAS_SEEN_FIRST_LAUNCH_GUIDE, value).apply()
        }

    var hasShownPostFlipPaywall: Boolean
        get() = prefs.getBoolean(KEY_HAS_SHOWN_POST_FLIP_PAYWALL, false)
        set(value) {
            prefs.edit().putBoolean(KEY_HAS_SHOWN_POST_FLIP_PAYWALL, value).apply()
        }

    fun shouldTriggerPostFlipPaywall(isPro: Boolean): Boolean =
        shouldTriggerPostFlipPaywall(isPro, successfulFlipCount, hasShownPostFlipPaywall)

    /**
     * Calculates the active milestone (5, 20, 50, 100, and every 50 thereafter)
     * if the user hasn't dismissed it yet. Returns 0 if no nudge should be shown.
     */
    fun getActiveProNudgeMilestone(): Int = calculateActiveMilestone(successfulFlipCount, lastDismissedProNudgeMilestone)

    fun dismissProNudgeMilestone(milestone: Int) {
        lastDismissedProNudgeMilestone = milestone
    }

    companion object {
        fun shouldTriggerPostFlipPaywall(isPro: Boolean, flips: Int, hasShown: Boolean): Boolean =
            !isPro && flips == 5 && !hasShown

        fun calculateActiveMilestone(flips: Int, lastDismissed: Int): Int {
            val milestone = when {
                flips >= 100 -> (flips / 50) * 50
                flips >= 50 -> 50
                flips >= 20 -> 20
                flips >= 5 -> 5
                else -> 0
            }
            return if (milestone > 0 && lastDismissed < milestone) milestone else 0
        }
        const val PREFS_NAME = "songflip_settings"
        private const val KEY_TARGET_PLATFORM = "target_platform"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_CUSTOM_API_URL = "custom_api_url"
        private const val KEY_CUSTOM_API_TOKEN = "custom_api_token"
        private const val KEY_SUCCESSFUL_FLIP_COUNT = "successful_flip_count"
        private const val KEY_FIRST_INSTALL_TS = "first_install_timestamp"
        private const val KEY_LAST_REVIEW_PROMPT_TS = "last_review_prompt_timestamp"
        private const val KEY_PENDING_REVIEW_TRIGGER = "pending_review_trigger"
        private const val KEY_AUTO_CLIPBOARD_DETECT = "auto_clipboard_detect"
        private const val KEY_TELEMETRY_ENABLED = "telemetry_enabled"
        private const val KEY_ASK_EVERY_TIME = "ask_every_time"
        const val KEY_QUICK_PICKER_PLATFORMS = "quick_picker_platforms"
        val ALL_QUICK_PICKER_PLATFORM_KEYS = listOf(
            "youtubeMusic",
            "appleMusic",
            "spotify",
            "tidal",
            "deezer",
            "amazonMusic",
            "soundcloud",
            "qobuz",
            "audiomack",
            "idagio",
            "anghami"
        )

        fun normalizeQuickPickerPlatforms(
            rawCsv: String?,
            allKeys: List<String> = ALL_QUICK_PICKER_PLATFORM_KEYS
        ): Set<String> {
            if (rawCsv.isNullOrBlank()) return allKeys.toSet()
            val allowed = allKeys.toSet()
            val parsed = rawCsv.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it in allowed }
                .toSet()
            return if (parsed.size >= 2) parsed else allKeys.toSet()
        }

        fun toggleQuickPickerPlatformInSet(
            current: Set<String>,
            key: String,
            allKeys: List<String> = ALL_QUICK_PICKER_PLATFORM_KEYS
        ): Set<String> {
            if (key !in allKeys) return current
            return if (key in current) {
                if (current.size > 2) current - key else current
            } else {
                current + key
            }
        }
        private const val KEY_AUDIOPHILE_MODE = "audiophile_mode"
        private const val KEY_PREFERRED_YOUTUBE_PLAYER = "preferred_youtube_player"
        private const val KEY_PREFERRED_TIDAL_PLAYER = "preferred_tidal_player"
        private const val KEY_LAST_DISMISSED_PRO_NUDGE_MILESTONE = "last_dismissed_pro_nudge_milestone"
        private const val KEY_CACHED_PROMO_BANNER = "cached_promo_banner_json"
        private const val KEY_HAS_SEEN_FIRST_LAUNCH_GUIDE = "has_seen_first_launch_guide"
        private const val KEY_HAS_SHOWN_POST_FLIP_PAYWALL = "has_shown_post_flip_paywall"
        private val GLOBAL_LOCK = Any()

        const val DEFAULT_TARGET = "youtubeMusic"
        const val DEFAULT_LANGUAGE = "en"
        const val DEFAULT_THEME_MODE = "dark"

        val SUPPORTED_LANGUAGE_CODES = setOf(
            "de", "en", "da", "nb", "sv", "nl", "fr", "es", "it", "pt", "pl",
            "ru", "tr", "uk", "ja", "ko", "zh", "zh-TW", "in", "id", "vi", "bn", "hi", "mr",
            "cs", "hu", "fi", "el", "ro", "th", "ar"
        )

        /**
         * Detects the optimal default music player on first launch:
         * 1. Prioritizes user-installed third-party streaming apps (Spotify, Apple Music, Tidal, Deezer, Amazon Music).
         * 2. If no third-party app installed, checks if pre-installed YouTube Music app exists.
         * 3. Fallback when no music app is installed -> YouTube Music Web (works without account in browser).
         */
        fun detectDefaultTargetPlatform(isInstalled: (String) -> Boolean): String {
            val preferredServices = listOf("spotify", "appleMusic", "tidal", "deezer", "amazonMusic", "soundcloud", "qobuz")
            for (service in preferredServices) {
                if (isInstalled(service)) {
                    return service
                }
            }
            if (isInstalled("youtubeMusic")) {
                return "youtubeMusic"
            }
            return DEFAULT_TARGET
        }

        fun detectDefaultTargetPlatform(context: Context): String {
            return detectDefaultTargetPlatform { serviceKey ->
                PackageUtils.isAppInstalled(context, serviceKey)
            }
        }
    }
}
