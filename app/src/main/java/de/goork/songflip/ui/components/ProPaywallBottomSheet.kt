package de.goork.songflip.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.Offering
import com.revenuecat.purchases.PurchasesError
import com.revenuecat.purchases.PurchasesErrorCode
import com.revenuecat.purchases.models.StoreTransaction
import com.revenuecat.purchases.ui.revenuecatui.PaywallDialog
import com.revenuecat.purchases.ui.revenuecatui.PaywallDialogOptions
import com.revenuecat.purchases.ui.revenuecatui.PaywallListener
import de.goork.songflip.R
import de.goork.songflip.core.analytics.AptabaseClient
import de.goork.songflip.data.ProManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProPaywallBottomSheet(
    onDismissRequest: () -> Unit,
    initialShowPromo: Boolean = false,
    source: String = "paywall_sheet"
) {
    val proState by ProManager.proState.collectAsState()
    val context = LocalContext.current
    // Latch initial Pro status so reactive CustomerInfo updates during an active purchase
    // do not unmount PaywallDialog before awaitPurchase/onPurchaseCompleted finishes.
    val openedAsPro = rememberSaveable { proState.isPro }

    if (openedAsPro) {
        val haptic = LocalHapticFeedback.current

        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Row with Title & Close Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("💎", fontSize = 18.sp)
                            }
                        }
                        Text(
                            text = stringResource(R.string.pro_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(onClick = onDismissRequest) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.pause_cancel),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Active PRO Status Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("🎉", fontSize = 40.sp)
                        Text(
                            text = stringResource(R.string.pro_active_status),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val subText = when (proState.proType) {
                            "lifetime_coupon", "revenuecat_lifetime" -> stringResource(R.string.pro_active_lifetime)
                            "1year_coupon", "annual_coupon" -> {
                                val dateStr = proState.expirationDate?.let {
                                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))
                                } ?: ""
                                stringResource(R.string.pro_active_annual, dateStr)
                            }
                            "3months_coupon" -> {
                                val dateStr = proState.expirationDate?.let {
                                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))
                                } ?: ""
                                stringResource(R.string.pro_active_3months, dateStr)
                            }
                            "1month_coupon" -> {
                                val dateStr = proState.expirationDate?.let {
                                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))
                                } ?: ""
                                stringResource(R.string.pro_active_1month, dateStr)
                            }
                            "revenuecat_subscription", "revenuecat" -> {
                                val dateStr = proState.expirationDate?.let {
                                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))
                                }
                                if (!dateStr.isNullOrBlank()) {
                                    stringResource(R.string.pro_active_annual, dateStr)
                                } else {
                                    stringResource(R.string.pro_active_lifetime)
                                }
                            }
                            else -> {
                                val dateStr = proState.expirationDate?.let {
                                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))
                                }
                                if (!dateStr.isNullOrBlank()) {
                                    stringResource(R.string.pro_active_annual, dateStr)
                                } else {
                                    stringResource(R.string.pro_active_lifetime)
                                }
                            }
                        }
                        Text(
                            text = subText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismissRequest()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(android.R.string.ok),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                val isDebuggable = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                if (isDebuggable) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            ProManager.resetProForTesting()
                            Toast.makeText(context, context.getString(R.string.pro_debug_reset_status), Toast.LENGTH_SHORT).show()
                            onDismissRequest()
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.pro_debug_reset_button),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
        return
    }

    var selectedOffering by remember { mutableStateOf<Offering?>(null) }
    var offeringsLoaded by remember { mutableStateOf(!initialShowPromo) }
    var isEffectivePromoSale by rememberSaveable { mutableStateOf(false) }
    var purchaseTracked by rememberSaveable { mutableStateOf(false) }
    var startedPackageId by rememberSaveable { mutableStateOf<String?>(null) }

    var hasTrackedPaywallView by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(source, offeringsLoaded) {
        if (offeringsLoaded && !hasTrackedPaywallView) {
            hasTrackedPaywallView = true
            AptabaseClient.trackPaywallViewed(
                source = source,
                layout = null,
                isSale = if (isEffectivePromoSale) true else null
            )
            ProManager.trackPaywallImpression()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (!purchaseTracked && startedPackageId != null && ProManager.proState.value.isPro && !ProManager.isLastCustomerInfoSandbox) {
                purchaseTracked = true
                AptabaseClient.trackProPurchased(
                    packageId = startedPackageId ?: "unknown",
                    isSale = if (isEffectivePromoSale) true else null
                )
            }
        }
    }

    LaunchedEffect(initialShowPromo) {
        if (initialShowPromo) {
            val remotePromoValid = de.goork.songflip.core.engine.PromoBannerManager.config.value
                .isValid(System.currentTimeMillis())
            withContext(Dispatchers.IO) {
                try {
                    ProManager.getOfferings(
                        onSuccess = { offerings ->
                            val promoCandidate = offerings["lifetime_promo_offering"]
                                ?: offerings["promo_lifetime_offering"]
                            val lifetimeMicros = promoCandidate?.lifetime?.product?.price?.amountMicros
                            val annualMicros = (promoCandidate?.annual ?: offerings.current?.annual)?.product?.price?.amountMicros
                            val usePromo = promoCandidate != null && isLifetimePromoEligible(
                                isPromoRequested = initialShowPromo,
                                isRemotePromoBannerValid = remotePromoValid,
                                lifetimeAmountMicros = lifetimeMicros,
                                annualAmountMicros = annualMicros
                            )
                            isEffectivePromoSale = usePromo
                            selectedOffering = if (usePromo) promoCandidate else offerings.current
                            offeringsLoaded = true
                        },
                        onError = {
                            offeringsLoaded = true
                        }
                    )
                } catch (_: Exception) {
                    offeringsLoaded = true
                }
            }
        }
    }

    if (!com.revenuecat.purchases.Purchases.isConfigured) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            android.widget.Toast.makeText(
                context,
                context.getString(R.string.pro_play_store_unavailable),
                android.widget.Toast.LENGTH_SHORT
            ).show()
            onDismissRequest()
        }
        return
    }

    if (offeringsLoaded) {
        val listener = remember {
            object : PaywallListener {
                override fun onPurchaseStarted(rcPackage: com.revenuecat.purchases.Package) {
                    startedPackageId = rcPackage.product.id.ifBlank { rcPackage.identifier }
                }

                override fun onPurchaseCompleted(customerInfo: CustomerInfo, storeTransaction: StoreTransaction) {
                    val activeEntitlement = customerInfo.entitlements["pro"]
                        ?: customerInfo.entitlements["songflip_pro"]
                    if (!purchaseTracked) {
                        resolveNonSandboxPurchaseProductId(
                            isActive = activeEntitlement?.isActive == true,
                            isSandbox = activeEntitlement?.isSandbox == true,
                            transactionProductIds = storeTransaction.productIds,
                            entitlementProductId = activeEntitlement?.productIdentifier ?: startedPackageId
                        )?.let { packageId ->
                            purchaseTracked = true
                            AptabaseClient.trackProPurchased(
                                packageId = packageId,
                                isSale = if (isEffectivePromoSale) true else null
                            )
                        }
                    }
                    ProManager.updateFromCustomerInfo(customerInfo)
                    onDismissRequest()
                }

                override fun onPurchaseError(error: PurchasesError) {
                    when (val resolution = classifyPurchaseFailure(error.code, error.underlyingErrorMessage)) {
                        PurchaseFailureResolution.IGNORE -> return
                        PurchaseFailureResolution.AUTO_RESTORE -> {
                            ProManager.restorePurchases(
                                onSuccess = { onDismissRequest() },
                                onError = { _ -> }
                            )
                        }
                        PurchaseFailureResolution.STORE_UNAVAILABLE -> {
                            val installer = ProManager.getInstallerPackage(context)
                            if (shouldTrackPurchaseError(
                                    errorCode = error.code,
                                    underlyingErrorMessage = error.underlyingErrorMessage,
                                    isAutomatedTestEnv = ProManager.isAutomatedTest(),
                                    installerPackage = installer
                                )
                            ) {
                                AptabaseClient.trackProPurchaseFailed(
                                    error = error.message,
                                    errorCode = error.code.name,
                                    underlyingError = error.underlyingErrorMessage,
                                    packageId = startedPackageId,
                                    installer = installer
                                )
                            }
                            Toast.makeText(
                                context,
                                context.getString(R.string.pro_play_store_unavailable),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        PurchaseFailureResolution.RECOVER_OR_RETRY_NETWORK,
                        PurchaseFailureResolution.RECOVER_OR_RETRY_STORE -> {
                            ProManager.recoverEntitlementAfterStoreError(
                                onRecovered = { recoveredInfo ->
                                    val activeEntitlement = recoveredInfo.entitlements["pro"]
                                        ?: recoveredInfo.entitlements["songflip_pro"]
                                    if (!purchaseTracked) {
                                        resolveNonSandboxPurchaseProductId(
                                            isActive = activeEntitlement?.isActive == true,
                                            isSandbox = activeEntitlement?.isSandbox == true,
                                            transactionProductIds = emptyList(),
                                            entitlementProductId = activeEntitlement?.productIdentifier ?: startedPackageId
                                        )?.let { packageId ->
                                            purchaseTracked = true
                                            AptabaseClient.trackProPurchased(
                                                packageId = packageId,
                                                isSale = if (isEffectivePromoSale) true else null
                                            )
                                        }
                                    }
                                    onDismissRequest()
                                },
                                onNotRecovered = {
                                    val installer = ProManager.getInstallerPackage(context)
                                    if (shouldTrackPurchaseError(
                                            errorCode = error.code,
                                            underlyingErrorMessage = error.underlyingErrorMessage,
                                            isAutomatedTestEnv = ProManager.isAutomatedTest(),
                                            installerPackage = installer
                                        )
                                    ) {
                                        AptabaseClient.trackProPurchaseFailed(
                                            error = error.message,
                                            errorCode = error.code.name,
                                            underlyingError = error.underlyingErrorMessage,
                                            packageId = startedPackageId,
                                            installer = installer
                                        )
                                    }
                                    val msgRes = if (resolution == PurchaseFailureResolution.RECOVER_OR_RETRY_NETWORK) {
                                        R.string.pro_offerings_error
                                    } else {
                                        R.string.pro_purchase_failed
                                    }
                                    Toast.makeText(
                                        context,
                                        context.getString(msgRes),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            )
                        }
                    }
                }

                override fun onRestoreCompleted(customerInfo: CustomerInfo) {
                    ProManager.updateFromCustomerInfo(customerInfo)
                    if (customerInfo.entitlements["pro"]?.isActive == true ||
                        customerInfo.entitlements["songflip_pro"]?.isActive == true) {
                        onDismissRequest()
                    }
                }
            }
        }

        val options = remember(selectedOffering) {
            PaywallDialogOptions.Builder()
                .setDismissRequest(onDismissRequest)
                .setListener(listener)
                .apply {
                    if (selectedOffering != null) {
                        setOffering(selectedOffering)
                    }
                }
                .build()
        }

        PaywallDialog(options)
    }
}

/**
 * Guards `lifetime_promo_offering` against rendering stale "50% DEAL" badges when no active
 * sale campaign is running or when Play Billing still returns the full regular Lifetime price (> 1.5x Annual).
 */
internal fun isLifetimePromoEligible(
    isPromoRequested: Boolean,
    isRemotePromoBannerValid: Boolean,
    lifetimeAmountMicros: Long?,
    annualAmountMicros: Long?
): Boolean {
    if (!isPromoRequested || !isRemotePromoBannerValid) return false
    if (lifetimeAmountMicros != null && annualAmountMicros != null && annualAmountMicros > 0L) {
        if (lifetimeAmountMicros * 2L > annualAmountMicros * 3L) return false
    }
    return true
}

internal fun Context.findActivity(): Activity? {
    var currentContext = this
    while (currentContext is ContextWrapper) {
        if (currentContext is Activity) {
            return currentContext
        }
        currentContext = currentContext.baseContext
    }
    return null
}

/**
 * Resolves the product ID for Aptabase `pro_purchased` telemetry while filtering out
 * inactive entitlements and sandbox/test purchases.
 */
internal fun resolveNonSandboxPurchaseProductId(
    isActive: Boolean,
    isSandbox: Boolean,
    transactionProductIds: List<String>,
    entitlementProductId: String?
): String? {
    if (!isActive || isSandbox) return null
    return transactionProductIds.firstOrNull { it.isNotBlank() }
        ?: entitlementProductId?.takeIf { it.isNotBlank() }
        ?: "unknown"
}

internal enum class PurchaseFailureResolution {
    IGNORE,
    AUTO_RESTORE,
    STORE_UNAVAILABLE,
    RECOVER_OR_RETRY_NETWORK,
    RECOVER_OR_RETRY_STORE
}

/**
 * Classifies RevenueCat / Google Play Billing errors into actionable UX & recovery paths
 * based on production telemetry (`BILLING_UNAVAILABLE`, `DEVELOPER_ERROR` on sideloaded builds,
 * `ITEM_ALREADY_OWNED`, and transient `StoreProblemError`).
 */
internal fun classifyPurchaseFailure(
    errorCode: PurchasesErrorCode,
    underlyingErrorMessage: String?
): PurchaseFailureResolution {
    val underlying = underlyingErrorMessage.orEmpty()
    if (errorCode == PurchasesErrorCode.PurchaseCancelledError ||
        errorCode == PurchasesErrorCode.PaymentPendingError
    ) {
        return PurchaseFailureResolution.IGNORE
    }
    if (errorCode == PurchasesErrorCode.ProductAlreadyPurchasedError ||
        underlying.contains("ITEM_ALREADY_OWNED", ignoreCase = true)
    ) {
        return PurchaseFailureResolution.AUTO_RESTORE
    }
    if (errorCode == PurchasesErrorCode.PurchaseNotAllowedError ||
        underlying.contains("BILLING_UNAVAILABLE", ignoreCase = true) ||
        (errorCode == PurchasesErrorCode.PurchaseInvalidError &&
            (underlying.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                underlying.contains("signed correctly", ignoreCase = true)))
    ) {
        return PurchaseFailureResolution.STORE_UNAVAILABLE
    }
    if (errorCode == PurchasesErrorCode.NetworkError ||
        underlying.contains("offline", ignoreCase = true) ||
        underlying.contains("unable to resolve host", ignoreCase = true)
    ) {
        return PurchaseFailureResolution.RECOVER_OR_RETRY_NETWORK
    }
    return PurchaseFailureResolution.RECOVER_OR_RETRY_STORE
}

/**
 * Filters out intentional user cancellations, auto-restorable already-owned states, and automated
 * test crawlers (Play Pre-Launch Reports) so only real billing/store errors fire `pro_purchase_failed`.
 */
internal fun shouldTrackPurchaseError(
    errorCode: PurchasesErrorCode,
    underlyingErrorMessage: String? = null,
    isAutomatedTestEnv: Boolean = false,
    installerPackage: String? = null
): Boolean {
    if (isAutomatedTestEnv) return false
    val resolution = classifyPurchaseFailure(errorCode, underlyingErrorMessage)
    if (resolution == PurchaseFailureResolution.IGNORE ||
        resolution == PurchaseFailureResolution.AUTO_RESTORE
    ) {
        return false
    }
    if (resolution == PurchaseFailureResolution.STORE_UNAVAILABLE &&
        installerPackage == "sideload_or_unknown"
    ) {
        return false
    }
    return true
}
