package de.goork.songflip

import com.revenuecat.purchases.PurchasesErrorCode
import de.goork.songflip.ui.components.PurchaseFailureResolution
import de.goork.songflip.ui.components.classifyPurchaseFailure
import de.goork.songflip.ui.components.isLifetimePromoEligible
import de.goork.songflip.ui.components.resolveNonSandboxPurchaseProductId
import de.goork.songflip.ui.components.shouldTrackPurchaseError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProPurchaseTelemetryTest {

    @Test
    fun returnsNullWhenEntitlementIsInactive() {
        val result = resolveNonSandboxPurchaseProductId(
            isActive = false,
            isSandbox = false,
            transactionProductIds = listOf("songflip_pro_annual"),
            entitlementProductId = "songflip_pro_annual"
        )
        assertNull(result)
    }

    @Test
    fun returnsNullWhenPurchaseIsSandbox() {
        val result = resolveNonSandboxPurchaseProductId(
            isActive = true,
            isSandbox = true,
            transactionProductIds = listOf("songflip_pro_annual"),
            entitlementProductId = "songflip_pro_annual"
        )
        assertNull(result)
    }

    @Test
    fun prefersStoreTransactionProductIdWhenPresent() {
        val result = resolveNonSandboxPurchaseProductId(
            isActive = true,
            isSandbox = false,
            transactionProductIds = listOf("songflip_pro_lifetime"),
            entitlementProductId = "songflip_pro_annual"
        )
        assertEquals("songflip_pro_lifetime", result)
    }

    @Test
    fun fallsBackToEntitlementProductIdWhenTransactionListIsEmpty() {
        val result = resolveNonSandboxPurchaseProductId(
            isActive = true,
            isSandbox = false,
            transactionProductIds = emptyList(),
            entitlementProductId = "songflip_pro_monthly"
        )
        assertEquals("songflip_pro_monthly", result)
    }

    @Test
    fun fallsBackToUnknownWhenNoProductIdAvailable() {
        val result = resolveNonSandboxPurchaseProductId(
            isActive = true,
            isSandbox = false,
            transactionProductIds = listOf("  "),
            entitlementProductId = ""
        )
        assertEquals("unknown", result)
    }

    @Test
    fun ignoresUserCancelledPurchaseErrorsInTelemetry() {
        assertEquals(false, shouldTrackPurchaseError(PurchasesErrorCode.PurchaseCancelledError))
        assertEquals(false, shouldTrackPurchaseError(PurchasesErrorCode.PaymentPendingError))
        assertEquals(true, shouldTrackPurchaseError(PurchasesErrorCode.StoreProblemError))
    }

    @Test
    fun proPaywallLatchesInitialProStateAndTracksPaywallViewed() {
        val paywallFile = java.io.File("src/main/java/de/goork/songflip/ui/components/ProPaywallBottomSheet.kt")
        val resolved = if (paywallFile.exists()) paywallFile else java.io.File("app/src/main/java/de/goork/songflip/ui/components/ProPaywallBottomSheet.kt")
        val content = resolved.readText()
        org.junit.Assert.assertTrue(
            "ProPaywallBottomSheet must latch initial Pro state via rememberSaveable so PaywallDialog is not unmounted mid-purchase",
            content.contains("val openedAsPro = rememberSaveable { proState.isPro }") && content.contains("if (openedAsPro)")
        )
        org.junit.Assert.assertTrue(
            "ProPaywallBottomSheet must track Aptabase paywall_viewed on impression",
            content.contains("AptabaseClient.trackPaywallViewed(")
        )
        org.junit.Assert.assertTrue(
            "ProPaywallBottomSheet must provide onPurchaseStarted and DisposableEffect fallback for pro_purchased",
            content.contains("override fun onPurchaseStarted(") && content.contains("DisposableEffect(Unit)")
        )
    }

    @Test
    fun ignoresProductAlreadyPurchasedErrorInTelemetry() {
        assertEquals(false, shouldTrackPurchaseError(PurchasesErrorCode.ProductAlreadyPurchasedError))
    }

    @Test
    fun suppressesPurchaseErrorTelemetryInAutomatedTestEnvironments() {
        assertFalse(
            shouldTrackPurchaseError(
                errorCode = PurchasesErrorCode.PurchaseNotAllowedError,
                isAutomatedTestEnv = true
            )
        )
    }

    @Test
    fun classifiesObservedProductionPurchaseErrorsAccurately() {
        // 1. User cancellation & pending payment -> silent ignore
        assertEquals(
            PurchaseFailureResolution.IGNORE,
            classifyPurchaseFailure(PurchasesErrorCode.PurchaseCancelledError, null)
        )
        assertEquals(
            PurchaseFailureResolution.IGNORE,
            classifyPurchaseFailure(PurchasesErrorCode.PaymentPendingError, null)
        )

        // 2. Already owned (explicit code or underlying Play Billing ITEM_ALREADY_OWNED) -> auto-restore
        assertEquals(
            PurchaseFailureResolution.AUTO_RESTORE,
            classifyPurchaseFailure(PurchasesErrorCode.ProductAlreadyPurchasedError, null)
        )
        assertEquals(
            PurchaseFailureResolution.AUTO_RESTORE,
            classifyPurchaseFailure(
                PurchasesErrorCode.StoreProblemError,
                "Error updating purchases. ErrorCode: ITEM_ALREADY_OWNED."
            )
        )

        // 3. Billing unavailable or sideloaded/mismatched APK signature (DEVELOPER_ERROR) -> store unavailable feedback
        assertEquals(
            PurchaseFailureResolution.STORE_UNAVAILABLE,
            classifyPurchaseFailure(
                PurchasesErrorCode.PurchaseNotAllowedError,
                "Error updating purchases. DebugMessage: Billing Unavailable. ErrorCode: BILLING_UNAVAILABLE."
            )
        )
        assertEquals(
            PurchaseFailureResolution.STORE_UNAVAILABLE,
            classifyPurchaseFailure(
                PurchasesErrorCode.PurchaseInvalidError,
                "Error updating purchases. DebugMessage: Please ensure the app is signed correctly.. ErrorCode: DEVELOPER_ERROR."
            )
        )

        // 4. Network / offline errors -> sync entitlement first, otherwise show connection error
        assertEquals(
            PurchaseFailureResolution.RECOVER_OR_RETRY_NETWORK,
            classifyPurchaseFailure(PurchasesErrorCode.NetworkError, "Unable to resolve host")
        )
        assertEquals(
            PurchaseFailureResolution.RECOVER_OR_RETRY_NETWORK,
            classifyPurchaseFailure(PurchasesErrorCode.StoreProblemError, "Device is offline")
        )

        // 5. Transient Play Billing StoreProblemError ("An internal error occurred.") -> sync entitlement first, then retry toast
        assertEquals(
            PurchaseFailureResolution.RECOVER_OR_RETRY_STORE,
            classifyPurchaseFailure(
                PurchasesErrorCode.StoreProblemError,
                "Error updating purchases. DebugMessage: An internal error occurred.. ErrorCode: ERROR."
            )
        )
    }

    @Test
    fun isLifetimePromoEligibleRequiresActiveRemoteCampaignAndDiscountedPrice() {
        assertFalse(
            isLifetimePromoEligible(
                isPromoRequested = false,
                isRemotePromoBannerValid = true,
                lifetimeAmountMicros = 9_990_000L,
                annualAmountMicros = 9_990_000L
            )
        )
        assertFalse(
            isLifetimePromoEligible(
                isPromoRequested = true,
                isRemotePromoBannerValid = false,
                lifetimeAmountMicros = 9_990_000L,
                annualAmountMicros = 9_990_000L
            )
        )
        assertFalse(
            isLifetimePromoEligible(
                isPromoRequested = true,
                isRemotePromoBannerValid = true,
                lifetimeAmountMicros = 19_990_000L,
                annualAmountMicros = 9_990_000L
            )
        )
        assertTrue(
            isLifetimePromoEligible(
                isPromoRequested = true,
                isRemotePromoBannerValid = true,
                lifetimeAmountMicros = 9_990_000L,
                annualAmountMicros = 9_990_000L
            )
        )
    }

    @Test
    fun milestoneRedeemButtonOpensCouponDialogInsteadOfPromoPaywall() {
        val mainFile = java.io.File("src/main/java/de/goork/songflip/ui/MainActivity.kt")
        val resolved = if (mainFile.exists()) mainFile else java.io.File("app/src/main/java/de/goork/songflip/ui/MainActivity.kt")
        val content = resolved.readText()
        assertTrue(
            "MainActivity must render CouponRedeemDialog when triggered from ProNudgeBanner",
            content.contains("CouponRedeemDialog(") && content.contains("showCouponRedeemDialog = true")
        )
        val nudgeStart = content.indexOf("ProNudgeBanner(")
        val nudgeEnd = content.indexOf("onDismiss =", startIndex = nudgeStart)
        assertTrue("ProNudgeBanner block must exist in MainActivity.kt", nudgeStart != -1 && nudgeEnd > nudgeStart)
        val nudgeBlock = content.substring(nudgeStart, nudgeEnd)
        assertFalse(
            "ProNudgeBanner onRedeemPromo must not open lifetime_promo_offering via initialShowPromoInPaywall = true",
            nudgeBlock.contains("initialShowPromoInPaywall = true")
        )
    }

    @Test
    fun suppressesStoreUnavailableOnSideloadedInstalls() {
        assertFalse(
            shouldTrackPurchaseError(
                errorCode = PurchasesErrorCode.PurchaseNotAllowedError,
                underlyingErrorMessage = "Billing Unavailable. ErrorCode: BILLING_UNAVAILABLE.",
                isAutomatedTestEnv = false,
                installerPackage = "sideload_or_unknown"
            )
        )
        assertTrue(
            shouldTrackPurchaseError(
                errorCode = PurchasesErrorCode.StoreProblemError,
                underlyingErrorMessage = "An internal error occurred.",
                isAutomatedTestEnv = false,
                installerPackage = "com.android.vending"
            )
        )
    }

    @Test
    fun deduplicatesPaywallViewedPerSheetSession() {
        val paywallFile = java.io.File("src/main/java/de/goork/songflip/ui/components/ProPaywallBottomSheet.kt")
        val resolved = if (paywallFile.exists()) paywallFile else java.io.File("app/src/main/java/de/goork/songflip/ui/components/ProPaywallBottomSheet.kt")
        val content = resolved.readText()
        assertTrue(
            "ProPaywallBottomSheet must guard trackPaywallViewed with hasTrackedPaywallView",
            content.contains("hasTrackedPaywallView")
        )
    }
}
