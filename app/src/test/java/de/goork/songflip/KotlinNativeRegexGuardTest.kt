package de.goork.songflip

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KotlinNativeRegexGuardTest {

    private fun resolveSharedDir(subpath: String): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val candidates = listOf(
            File(cwd, "../shared/src/$subpath"),
            File(cwd, "shared/src/$subpath")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate shared/src/$subpath from ${cwd.absolutePath}")
    }

    @Test
    fun sharedCommonAndIosMainMustNotUseUnicodePropertyRegexes() {
        val dirs = listOf(resolveSharedDir("commonMain"), resolveSharedDir("iosMain"))
        val violations = mutableListOf<String>()

        for (dir in dirs) {
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    file.readLines().forEachIndexed { idx, line ->
                        if (line.contains("\\p{") || line.contains("\\P{")) {
                            violations.add("${file.path}:${idx + 1}: ${line.trim()}")
                        }
                    }
                }
        }

        assertTrue(
            "Kotlin/Native 2.1.0 throws PatternSyntaxException for \\p{N}/\\P{...} in Regex; use Char.isLetterOrDigit() instead:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
