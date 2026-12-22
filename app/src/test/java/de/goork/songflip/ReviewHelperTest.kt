package de.goork.songflip

import de.goork.songflip.data.ReviewHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReviewHelperTest {

    private val now = 1700000000000L
    private val dayMs = 24 * 60 * 60 * 1000L

    @Test
    fun testEligibleWhenAllCriteriaMet() {
        val installTime = now - (1 * dayMs) // Installed 1 day ago (needs >= 1 day)
        val lastPrompt = 0L // Never prompted before
        val flips = 3 // Has 3 flips (needs >= 3)

        val eligible = ReviewHelper.isEligibleForReview(now, flips, installTime, lastPrompt)
        assertTrue("Expected eligible when all criteria are met", eligible)
    }

    @Test
    fun testNotEligibleWhenFlipsBelowThreshold() {
        val installTime = now - (10 * dayMs)
        val lastPrompt = 0L
        val flips = 2 // Only 2 flips, needs 3

        val eligible = ReviewHelper.isEligibleForReview(now, flips, installTime, lastPrompt)
        assertFalse("Should not prompt if flip count is below 3", eligible)
    }

    @Test
    fun testNotEligibleWhenInstalledTooRecently() {
        val installTime = now - (12 * 60 * 60 * 1000L) // Only 12h installed, needs >= 1 day
        val lastPrompt = 0L
        val flips = 10

        val eligible = ReviewHelper.isEligibleForReview(now, flips, installTime, lastPrompt)
        assertFalse("Should not prompt if installed for less than 1 day", eligible)
    }

    @Test
    fun testNotEligibleDuringCooldown() {
        val installTime = now - (90 * dayMs)
        val lastPrompt = now - (15 * dayMs) // Prompted 15 days ago (cooldown is 21 days)
        val flips = 25

        val eligible = ReviewHelper.isEligibleForReview(now, flips, installTime, lastPrompt)
        assertFalse("Should not prompt during 21-day cooldown", eligible)
    }

    @Test
    fun testEligibleAfterCooldownPassed() {
        val installTime = now - (90 * dayMs)
        val lastPrompt = now - (22 * dayMs) // 22 days ago (cooldown expired)
        val flips = 25

        val eligible = ReviewHelper.isEligibleForReview(now, flips, installTime, lastPrompt)
        assertTrue("Should prompt after 21-day cooldown expires", eligible)
    }

    @Test
    fun testCanAutoRequestReviewInSessionIgnoresActiveMilestoneAndRespectsPaywall() {
        assertTrue(
            "Auto review must remain enabled when no paywall was shown (even if Pro nudge milestone is active)",
            ReviewHelper.canAutoRequestReviewInSession(
                showProPaywall = false,
                paywallShownThisSession = false
            )
        )
        assertFalse(
            "Auto review must be suppressed while paywall sheet is open",
            ReviewHelper.canAutoRequestReviewInSession(
                showProPaywall = true,
                paywallShownThisSession = false
            )
        )
        assertFalse(
            "Auto review must be suppressed if paywall was already shown this session",
            ReviewHelper.canAutoRequestReviewInSession(
                showProPaywall = false,
                paywallShownThisSession = true
            )
        )
    }

    @Test
    fun testResolveResumeTriggerPrefersPendingHappyMomentTrigger() {
        assertEquals(
            "search_flip_success",
            ReviewHelper.resolveResumeTrigger("search_flip_success")
        )
        assertEquals(
            "resume_milestone_idle",
            ReviewHelper.resolveResumeTrigger(null)
        )
        assertEquals(
            "resume_milestone_idle",
            ReviewHelper.resolveResumeTrigger("   ")
        )
    }

    private fun resolveRepoFile(relativePath: String): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        while (!File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile ?: break
        }
        return File(dir, relativePath)
    }

    @Test
    fun testAndroidAndIosReviewTriggersAndMilestoneDecouplingParity() {
        val mainActivity = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/MainActivity.kt").readText()
        assertFalse(
            "MainActivity ON_RESUME must not block ReviewHelper on activeMilestone <= 0",
            mainActivity.contains("activeMilestone <= 0")
        )
        assertTrue(
            "MainActivity ON_RESUME must use ReviewHelper.canAutoRequestReviewInSession",
            mainActivity.contains("canAutoRequestReviewInSession")
        )

        val listenSheet = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/ListenAndFlipBottomSheet.kt").readText()
        assertTrue(
            "ListenAndFlipBottomSheet must trigger ReviewHelper on AcousticRecognitionState.Matched",
            listenSheet.contains("listen_match_success") && listenSheet.contains("ReviewHelper.maybeRequestReview")
        )
        val openTargetBlock = listenSheet.substringAfter("private fun openTargetInPlayer(")
        assertFalse(
            "Guideline #142: openTargetInPlayer must never invoke ReviewHelper synchronously",
            openTargetBlock.contains("ReviewHelper")
        )

        val searchSheet = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/SearchBottomSheet.kt").readText()
        assertTrue(
            "SearchBottomSheet must trigger ReviewHelper for direct search flips",
            searchSheet.contains("search_flip_success") && searchSheet.contains("ReviewHelper")
        )

        val iosContentView = resolveRepoFile("iosApp/SongFlip/SongFlip/ContentView.swift").readText()
        assertFalse(
            "iOS ContentView must not block ReviewManager on activeMilestone == 0",
            iosContentView.contains("activeMilestone == 0")
        )
        assertTrue(
            "iOS ContentView must schedule foreground review/paywall check for Share Extension flips",
            iosContentView.contains("scheduleForegroundReviewOrPaywallCheck")
        )

        val iosSearchSheet = resolveRepoFile("iosApp/SongFlip/SongFlip/SearchSheetView.swift").readText()
        assertTrue(
            "iOS SearchSheetView must trigger ReviewManager for search flips",
            iosSearchSheet.contains("ReviewManager.shared") && iosSearchSheet.contains("search_flip_success")
        )

        val iosListenSheet = resolveRepoFile("iosApp/SongFlip/SongFlip/ListenAndFlipSheetView.swift").readText()
        assertTrue(
            "iOS ListenAndFlipSheetView must trigger ReviewManager on .matched state",
            iosListenSheet.contains("listen_match_success") && iosListenSheet.contains("ReviewManager.shared.maybeRequestReview")
        )
    }
}
