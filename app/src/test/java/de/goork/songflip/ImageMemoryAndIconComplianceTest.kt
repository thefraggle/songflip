package de.goork.songflip

import android.content.ComponentCallbacks2
import de.goork.songflip.util.ImageMemoryPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer

class ImageMemoryAndIconComplianceTest {

    private fun resolveAppResDir(): File {
        val candidates = listOf(
            File("src/main/res"),
            File("app/src/main/res")
        )
        return candidates.first { it.isDirectory }
    }

    private fun readPngDimensions(file: File): Pair<Int, Int> {
        val bytes = file.readBytes()
        assertTrue("${file.path} must be a valid PNG", bytes.size >= 24)
        val width = ByteBuffer.wrap(bytes, 16, 4).int
        val height = ByteBuffer.wrap(bytes, 20, 4).int
        return width to height
    }

    @Test
    fun `shouldClearMemoryCacheOnTrim evicts on UI_HIDDEN, background, and critical memory levels`() {
        assertTrue(ImageMemoryPolicy.MAX_MEMORY_CACHE_PERCENT in 0.05..0.15)
        assertTrue(ImageMemoryPolicy.ALLOW_RGB_565)

        assertFalse(ImageMemoryPolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertTrue(ImageMemoryPolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertTrue(ImageMemoryPolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertTrue(ImageMemoryPolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertTrue(ImageMemoryPolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertTrue(ImageMemoryPolicy.shouldClearMemoryCacheOnTrim(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
    }

    @Test
    fun `adaptiveLauncherIconsAreDensityScopedAndWithinMemoryBudget`() {
        val resDir = resolveAppResDir()
        assertFalse(
            "Unscaled densityless drawable/ic_launcher_foreground.png causes 48MB RAM upscaling on xxxhdpi",
            File(resDir, "drawable/ic_launcher_foreground.png").exists()
        )
        assertFalse(
            "Unscaled densityless drawable/ic_launcher_monochrome.png causes 48MB RAM upscaling on xxxhdpi",
            File(resDir, "drawable/ic_launcher_monochrome.png").exists()
        )

        val expectedSizes = mapOf(
            "mipmap-mdpi" to 108,
            "mipmap-hdpi" to 162,
            "mipmap-xhdpi" to 216,
            "mipmap-xxhdpi" to 324,
            "mipmap-xxxhdpi" to 432
        )

        for ((folder, expectedPx) in expectedSizes) {
            for (name in listOf("ic_launcher_foreground.png", "ic_launcher_monochrome.png")) {
                val file = File(resDir, "$folder/$name")
                assertTrue("Missing density-scoped adaptive layer ${file.path}", file.exists())
                val (w, h) = readPngDimensions(file)
                assertEquals("Unexpected width for ${file.path}", expectedPx, w)
                assertEquals("Unexpected height for ${file.path}", expectedPx, h)
            }
        }
    }
}
