package de.goork.songflip.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Helper to coordinate Google Play In-App Reviews politely and unobtrusively.
 */
object ReviewHelper {

    private const val MIN_FLIPS_FOR_REVIEW = 3
    private const val MIN_DAYS_AFTER_INSTALL_MS = 1 * 24 * 60 * 60 * 1000L // 1 day
    private const val PROMPT_COOLDOWN_MS = 21 * 24 * 60 * 60 * 1000L // 21 days (aligned with healthy store quotas)

    @Volatile
    private var isRequestInFlight = false

    fun isEligibleForReview(
        now: Long,
        flips: Int,
        installTime: Long,
        lastPrompt: Long
    ): Boolean {
        val isInstalledLongEnough = (now - installTime) >= MIN_DAYS_AFTER_INSTALL_MS
        val isCooldownPassed = (now - lastPrompt) >= PROMPT_COOLDOWN_MS
        val hasEnoughFlips = flips >= MIN_FLIPS_FOR_REVIEW
        return hasEnoughFlips && isInstalledLongEnough && isCooldownPassed
    }

    fun canAutoRequestReviewInSession(
        showProPaywall: Boolean,
        paywallShownThisSession: Boolean
    ): Boolean = !showProPaywall && !paywallShownThisSession

    fun resolveResumeTrigger(
        pendingTrigger: String?,
        defaultTrigger: String = "resume_milestone_idle"
    ): String = pendingTrigger?.trim()?.takeIf { it.isNotBlank() } ?: defaultTrigger

    fun deferReviewUntilNextResume(
        settingsRepository: SettingsRepository,
        trigger: String
    ) {
        if (trigger.isNotBlank()) {
            settingsRepository.pendingReviewTrigger = trigger
        }
    }

    private fun isActivityResumedAndAlive(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isDestroyed) return false
        val lifecycleState = (activity as? LifecycleOwner)?.lifecycle?.currentState
        return lifecycleState == null || lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    }

    /**
     * Checks activity and timing criteria before requesting Google Play In-App Review.
     * Commits lastReviewPromptTimestamp only after requestReviewFlow() succeeds while SongFlip
     * is still resumed, avoiding 21-day quota burn on failed requests or external player jumps (#142).
     */
    fun maybeRequestReview(
        activity: Activity,
        settingsRepository: SettingsRepository,
        trigger: String = "auto_criteria_met",
        canRequestInSession: Boolean = true
    ) {
        if (!canRequestInSession || isRequestInFlight || !isActivityResumedAndAlive(activity)) return

        val now = System.currentTimeMillis()
        val flips = settingsRepository.successfulFlipCount
        val installTime = settingsRepository.firstInstallTimestamp
        val lastPrompt = settingsRepository.lastReviewPromptTimestamp

        if (!isEligibleForReview(now, flips, installTime, lastPrompt)) return

        settingsRepository.pendingReviewTrigger = null
        isRequestInFlight = true
        try {
            val manager = ReviewManagerFactory.create(activity)
            val request = manager.requestReviewFlow()
            request.addOnCompleteListener { task ->
                isRequestInFlight = false
                if (task.isSuccessful && isActivityResumedAndAlive(activity)) {
                    settingsRepository.lastReviewPromptTimestamp = System.currentTimeMillis()
                    de.goork.songflip.core.analytics.AptabaseClient.shared.trackReviewPromptTriggered(trigger)
                    manager.launchReviewFlow(activity, task.result)
                }
            }
        } catch (_: Throwable) {
            isRequestInFlight = false
        }
    }

    /**
     * Directly triggers the In-App Review Flow.
     */
    fun launchReviewFlow(
        activity: Activity,
        trigger: String = "auto_criteria_met",
        onComplete: (() -> Unit)? = null
    ) {
        try {
            de.goork.songflip.core.analytics.AptabaseClient.shared.trackReviewPromptTriggered(trigger)
            val manager = ReviewManagerFactory.create(activity)
            val request = manager.requestReviewFlow()
            request.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val reviewInfo = task.result
                    val flow = manager.launchReviewFlow(activity, reviewInfo)
                    flow.addOnCompleteListener {
                        onComplete?.invoke()
                    }
                } else {
                    onComplete?.invoke()
                }
            }
        } catch (_: Throwable) {
            onComplete?.invoke()
        }
    }

    /**
     * Opens Play Store app listing as a direct fallback or manual feedback option.
     */
    fun openPlayStoreListing(context: Context) {
        val packageName = context.packageName
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            } catch (_: Exception) {
                // Ignore if no browser is available
            }
        }
    }
}
