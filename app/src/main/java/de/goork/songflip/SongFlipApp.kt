package de.goork.songflip

import android.app.ActivityManager
import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.Build
import android.provider.Settings
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import de.goork.songflip.core.analytics.AptabaseClient
import de.goork.songflip.core.cache.AndroidSharedPreferencesCacheStorage
import de.goork.songflip.core.util.SongFlipLogger
import de.goork.songflip.data.AppCheckHelper
import de.goork.songflip.data.ProManager
import de.goork.songflip.util.ImageMemoryPolicy
import java.util.Locale

class SongFlipApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        SongFlipLogger.handler = { level, tag, msg, tr ->
            when (level) {
                SongFlipLogger.Level.DEBUG -> android.util.Log.d(tag, msg, tr)
                SongFlipLogger.Level.INFO -> android.util.Log.i(tag, msg, tr)
                SongFlipLogger.Level.WARN -> android.util.Log.w(tag, msg, tr)
                SongFlipLogger.Level.ERROR -> android.util.Log.e(tag, msg, tr)
            }
        }
        AndroidSharedPreferencesCacheStorage.init(this)
        ProManager.init(this)
        de.goork.songflip.data.ShortcutHelper.updateShortcuts(this)

        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val isTestLab = try {
            Settings.System.getString(contentResolver, "firebase.test.lab") == "true"
        } catch (_: Exception) {
            false
        }
        val isTestHarness = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && try {
            ActivityManager.isRunningInUserTestHarness()
        } catch (_: Exception) {
            false
        }
        val isMonkey = try {
            ActivityManager.isUserAMonkey()
        } catch (_: Exception) {
            false
        }
        val isAutomatedTestBot = isTestLab || isTestHarness || isMonkey
        val isEmulator = Build.FINGERPRINT.startsWith("generic") ||
                Build.FINGERPRINT.startsWith("unknown") ||
                Build.MODEL.contains("google_sdk") ||
                Build.MODEL.contains("Emulator") ||
                Build.MODEL.contains("Android SDK built for x86") ||
                Build.HARDWARE.contains("goldfish") ||
                Build.HARDWARE.contains("ranchu") ||
                Build.PRODUCT.contains("sdk_google") ||
                Build.PRODUCT.contains("google_sdk") ||
                Build.PRODUCT.contains("sdk") ||
                Build.PRODUCT.contains("sdk_x86") ||
                Build.PRODUCT.contains("vbox86p") ||
                Build.PRODUCT.contains("emulator") ||
                Build.PRODUCT.contains("simulator")

        val isDebug = isDebuggable || isAutomatedTestBot || isEmulator
        ProManager.setAutomatedTestEnvironment(isAutomatedTestBot)
        de.goork.songflip.core.engine.EngineConfig.configureBackend(
            cacheBaseUrl = BuildConfig.BACKEND_CACHE_URL,
            webBaseUrl = BuildConfig.BACKEND_WEB_URL
        )

        val pInfo = try { packageManager.getPackageInfo(packageName, 0) } catch (_: Exception) { null }
        val versionName = pInfo?.versionName ?: "1.2.11"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pInfo?.longVersionCode?.toString() ?: "10211"
        } else {
            @Suppress("DEPRECATION")
            pInfo?.versionCode?.toString() ?: "10211"
        }

        val settingsRepo = de.goork.songflip.data.SettingsRepository(this)
        AptabaseClient.shared.setEnabled(settingsRepo.telemetryEnabled)

        // Suppress Aptabase telemetry in automated crawler / Firebase Test Lab environments (#134)
        if (!isAutomatedTestBot && BuildConfig.APTABASE_APP_KEY.isNotBlank() && BuildConfig.APTABASE_HOST.isNotBlank()) {
            AptabaseClient.shared.init(
                appKey = BuildConfig.APTABASE_APP_KEY,
                host = BuildConfig.APTABASE_HOST,
                osName = "Android",
                osVersion = Build.VERSION.RELEASE ?: "",
                locale = Locale.getDefault().toLanguageTag(),
                appVersion = versionName,
                appBuildNumber = versionCode,
                isDebug = isDebug
            )
        }

        if (!isAutomatedTestBot) {
            AppCheckHelper.warmUpAsync(this)
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(ImageMemoryPolicy.MAX_MEMORY_CACHE_PERCENT)
                    .build()
            }
            .allowRgb565(ImageMemoryPolicy.ALLOW_RGB_565)
            .crossfade(true)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (ImageMemoryPolicy.shouldClearMemoryCacheOnTrim(level)) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
}
