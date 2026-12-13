import SwiftUI

/**
 * Onboarding guidance section cards for iOS Shortcuts & Share Sheet (#241).
 * Automatically collapses into a compact accordion row once the user has history or >= 3 flips.
 */
struct GuideCardsSectionView: View {
    let lang: String
    var initiallyCollapsed: Bool = false
    let onOpenShareGuide: () -> Void
    let onOpenShortcutsGuide: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var isExpanded: Bool = true
    @State private var didInitialize: Bool = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Button(action: {
                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                if reduceMotion {
                    isExpanded.toggle()
                } else {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isExpanded.toggle()
                    }
                }
            }) {
                HStack(spacing: 10) {
                    Image(systemName: "questionmark.circle.fill")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(SongFlipTheme.emerald)

                    Text(LocalizationManager.string(for: isExpanded ? "how_it_works_ios" : "settings_how_it_works", lang: lang))
                        .font(.caption)
                        .fontWeight(.bold)
                        .foregroundColor(.secondary)

                    Spacer()

                    Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundColor(.secondary)
                }
                .frame(minHeight: 32)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if isExpanded {
                // 1. Share Sheet Action
                Button(action: {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    onOpenShareGuide()
                }) {
                    HStack(alignment: .center, spacing: 12) {
                        ZStack {
                            RoundedRectangle(cornerRadius: 8, style: .continuous)
                                .fill(SongFlipTheme.elevatedSurface(for: colorScheme))
                                .frame(width: 32, height: 32)
                            Image(systemName: "square.and.arrow.up.fill")
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundColor(SongFlipTheme.emerald)
                        }

                        VStack(alignment: .leading, spacing: 3) {
                            Text(LocalizationManager.string(for: "step1_title", lang: lang))
                                .font(.subheadline)
                                .fontWeight(.semibold)
                                .foregroundColor(.primary)
                            Text(LocalizationManager.string(for: "step1_desc", lang: lang))
                                .font(.caption)
                                .foregroundColor(.secondary)
                                .multilineTextAlignment(.leading)
                        }

                        Spacer(minLength: 4)

                        Image(systemName: "info.circle")
                            .font(.system(size: 18))
                            .foregroundColor(SongFlipTheme.emerald)
                    }
                    .frame(minHeight: 44)
                }
                .buttonStyle(.plain)

                Divider()

                // 2. Action Button & Shortcuts Action
                Button(action: {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    onOpenShortcutsGuide()
                }) {
                    HStack(alignment: .center, spacing: 12) {
                        ZStack {
                            RoundedRectangle(cornerRadius: 8, style: .continuous)
                                .fill(SongFlipTheme.elevatedSurface(for: colorScheme))
                                .frame(width: 32, height: 32)
                            Image(systemName: "button.programmable")
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundColor(SongFlipTheme.emerald)
                        }

                        VStack(alignment: .leading, spacing: 3) {
                            Text(LocalizationManager.string(for: "step2_title", lang: lang))
                                .font(.subheadline)
                                .fontWeight(.semibold)
                                .foregroundColor(.primary)
                            Text(LocalizationManager.string(for: "step2_desc", lang: lang))
                                .font(.caption)
                                .foregroundColor(.secondary)
                                .multilineTextAlignment(.leading)
                        }

                        Spacer(minLength: 4)

                        Image(systemName: "info.circle")
                            .font(.system(size: 18))
                            .foregroundColor(SongFlipTheme.emerald)
                    }
                    .frame(minHeight: 44)
                }
                .buttonStyle(.plain)

                Divider()

                HStack(alignment: .top, spacing: 12) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(SongFlipTheme.elevatedSurface(for: colorScheme))
                            .frame(width: 32, height: 32)
                        Image(systemName: "doc.on.clipboard.fill")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundColor(SongFlipTheme.emerald)
                    }

                    VStack(alignment: .leading, spacing: 3) {
                        Text(LocalizationManager.string(for: "step3_title", lang: lang))
                            .font(.subheadline)
                            .fontWeight(.semibold)
                            .foregroundColor(.primary)
                        Text(LocalizationManager.string(for: "step3_desc", lang: lang))
                            .font(.caption)
                            .foregroundColor(.secondary)
                    }
                }
            }
        }
        .padding(16)
        .background(SongFlipTheme.cardSurface(for: colorScheme))
        .cornerRadius(16)
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(SongFlipTheme.subtleBorder(for: colorScheme), lineWidth: 1)
        )
        .onAppear {
            if !didInitialize {
                isExpanded = !initiallyCollapsed
                didInitialize = true
            }
        }
    }
}
