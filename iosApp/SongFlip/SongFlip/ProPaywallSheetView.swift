import SwiftUI
import RevenueCat
import RevenueCatUI
import SongFlipKit

struct ProPaywallSheetView: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject var settings: SettingsModel
    @ObservedObject var proManager = ProManager.shared

    @State private var openedAsPro: Bool = ProManager.shared.isPro
    @State private var purchaseErrorAlertMessage: String? = nil
    @State private var startedPackageId: String? = nil
    @State private var hasTrackedPaywallView: Bool = false

    var offering: Offering? = nil

    private var lang: String {
        settings.selectedLanguage
    }

    var body: some View {
        if openedAsPro {
            NavigationStack {
                VStack(spacing: 24) {
                    Spacer()

                    // Active PRO Status Card
                    VStack(spacing: 14) {
                        Text("🎉")
                            .font(.system(size: 48))
                        Text(LocalizationManager.string(for: "pro_active_status", lang: lang))
                            .font(.title2)
                            .fontWeight(.bold)
                            .foregroundColor(.primary)

                        let subText: String = {
                            if proManager.proType?.contains("lifetime") == true {
                                return LocalizationManager.string(for: "pro_active_lifetime", lang: lang)
                            } else if let exp = proManager.expirationDate {
                                let formatter = DateFormatter()
                                formatter.locale = Locale(identifier: lang)
                                formatter.dateStyle = .medium
                                let key: String
                                if proManager.proType?.contains("1month") == true {
                                    key = "pro_active_1month"
                                } else if proManager.proType?.contains("3months") == true {
                                    key = "pro_active_3months"
                                } else {
                                    key = "pro_active_annual"
                                }
                                return String(
                                    format: LocalizationManager.string(for: key, lang: lang),
                                    formatter.string(from: exp)
                                )
                            } else {
                                return LocalizationManager.string(for: "pro_active_lifetime", lang: lang)
                            }
                        }()

                        Text(subText)
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(28)
                    .background(Color.green.opacity(0.12))
                    .cornerRadius(20)
                    .overlay(
                        RoundedRectangle(cornerRadius: 20)
                            .stroke(Color.green.opacity(0.4), lineWidth: 1.5)
                    )
                    .padding(.horizontal, 24)

                    Spacer()

                    Button(action: {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        dismiss()
                    }) {
                        Text(LocalizationManager.string(for: "btn_done", lang: lang))
                            .font(.headline)
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(Color(red: 0.016, green: 0.471, blue: 0.341))
                            .cornerRadius(14)
                    }
                    .padding(.horizontal, 24)
                    .padding(.bottom, 16)
                }
                .navigationTitle(LocalizationManager.string(for: "pro_title", lang: lang))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(action: {
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            dismiss()
                        }) {
                            Image(systemName: "xmark.circle.fill")
                                .symbolRenderingMode(.hierarchical)
                                .foregroundColor(.secondary)
                        }
                        .accessibilityLabel(LocalizationManager.string(for: "btn_close", lang: lang))
                    }
                }
            }
        } else if !Purchases.isConfigured {
            VStack(spacing: 16) {
                Spacer()
                Image(systemName: "exclamationmark.triangle")
                    .font(.system(size: 44))
                    .foregroundColor(.orange)
                Text(LocalizationManager.string(for: "pro_offerings_error", lang: lang))
                    .font(.headline)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal)
                Button(action: { dismiss() }) {
                    Text(LocalizationManager.string(for: "btn_done", lang: lang))
                        .fontWeight(.semibold)
                        .padding(.horizontal, 24)
                        .padding(.vertical, 10)
                        .background(Color.accentColor)
                        .foregroundColor(.white)
                        .cornerRadius(8)
                }
                Spacer()
            }
            .padding()
        } else {
            Group {
                if let offering = offering {
                    PaywallView(offering: offering, displayCloseButton: true)
                } else {
                    PaywallView(displayCloseButton: true)
                }
            }
            .onPurchaseStarted { rcPackage in
                startedPackageId = rcPackage.storeProduct.productIdentifier
            }
            .onPurchaseCompleted { customerInfo in
                let activeEntitlement = customerInfo.entitlements["pro"] ?? customerInfo.entitlements["songflip_pro"]
                if activeEntitlement?.isActive == true && activeEntitlement?.isSandbox == false {
                    let packageId = (activeEntitlement?.productIdentifier).flatMap { $0.isEmpty ? nil : $0 } ?? "unknown"
                    AptabaseClient.shared.trackProPurchased(packageId: packageId, layout: nil, isSale: nil)
                }
                proManager.updateFromCustomerInfo(customerInfo)
                dismiss()
            }
            .onPurchaseFailure { error in
                let nsError = error as NSError
                if nsError.domain == RevenueCat.ErrorCode.errorDomain &&
                    nsError.code == RevenueCat.ErrorCode.productAlreadyPurchasedError.rawValue {
                    Task {
                        if let customerInfo = try? await Purchases.shared.restorePurchases() {
                            proManager.updateFromCustomerInfo(customerInfo)
                            if customerInfo.entitlements["pro"]?.isActive == true ||
                                customerInfo.entitlements["songflip_pro"]?.isActive == true {
                                dismiss()
                            }
                        }
                    }
                    return
                }
                let isRcCancelled = nsError.domain == RevenueCat.ErrorCode.errorDomain &&
                    (nsError.code == RevenueCat.ErrorCode.purchaseCancelledError.rawValue ||
                     nsError.code == RevenueCat.ErrorCode.paymentPendingError.rawValue)
                let isSkCancelled = nsError.domain == "SKErrorDomain" && nsError.code == 2
                if isRcCancelled || isSkCancelled {
                    return
                }
                let underlyingNsError = nsError.userInfo[NSUnderlyingErrorKey] as? NSError
                let underlying = underlyingNsError?.localizedDescription
                let isNetworkFailure = (nsError.domain == RevenueCat.ErrorCode.errorDomain &&
                    nsError.code == RevenueCat.ErrorCode.networkError.rawValue) ||
                    nsError.domain == NSURLErrorDomain ||
                    underlyingNsError?.domain == NSURLErrorDomain
                Task {
                    if let recoveredInfo = await proManager.recoverEntitlementAfterStoreError() {
                        let activeEntitlement = recoveredInfo.entitlements["pro"] ?? recoveredInfo.entitlements["songflip_pro"]
                        if activeEntitlement?.isActive == true && activeEntitlement?.isSandbox == false {
                            let packageId = (activeEntitlement?.productIdentifier).flatMap { $0.isEmpty ? nil : $0 } ?? "unknown"
                            AptabaseClient.shared.trackProPurchased(packageId: packageId, layout: nil, isSale: nil)
                        }
                        dismiss()
                        return
                    }
                    if !proManager.isAutomatedTestEnvironment {
                        AptabaseClient.shared.trackProPurchaseFailed(
                            error: nsError.localizedDescription,
                            errorCode: "\(nsError.domain):\(nsError.code)",
                            underlyingError: underlying,
                            packageId: startedPackageId,
                            installer: "app_store"
                        )
                    }
                    let msgKey = isNetworkFailure ? "pro_offerings_error" : "pro_purchase_failed"
                    purchaseErrorAlertMessage = LocalizationManager.string(for: msgKey, lang: lang)
                }
            }
            .alert(
                LocalizationManager.string(for: "pro_title", lang: lang),
                isPresented: Binding(
                    get: { purchaseErrorAlertMessage != nil },
                    set: { if !$0 { purchaseErrorAlertMessage = nil } }
                )
            ) {
                Button(LocalizationManager.string(for: "btn_done", lang: lang), role: .cancel) {
                    purchaseErrorAlertMessage = nil
                }
            } message: {
                Text(purchaseErrorAlertMessage ?? "")
            }
            .onRestoreCompleted { customerInfo in
                proManager.updateFromCustomerInfo(customerInfo)
                if customerInfo.entitlements["pro"]?.isActive == true ||
                   customerInfo.entitlements["songflip_pro"]?.isActive == true {
                    dismiss()
                }
            }
            .onRequestedDismissal {
                dismiss()
            }
            .task {
                if !proManager.isPro && !hasTrackedPaywallView {
                    hasTrackedPaywallView = true
                    AptabaseClient.shared.trackPaywallViewed(source: "paywall_sheet", layout: nil, isSale: nil)
                    proManager.trackPaywallImpression()
                }
            }
        }
    }
}
