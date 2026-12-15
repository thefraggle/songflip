package de.goork.songflip.util

import android.content.ComponentCallbacks2

/**
 * Bounded image memory-cache policy for Coil (#311) to stay well below
 * Android Vitals P90 bitmap & anonymous-RSS thresholds.
 */
object ImageMemoryPolicy {
    const val MAX_MEMORY_CACHE_PERCENT = 0.12
    const val ALLOW_RGB_565 = true

    fun shouldClearMemoryCacheOnTrim(level: Int): Boolean {
        return level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
    }
}
