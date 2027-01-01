import SwiftUI

/// SongFlip Web & Mobile Design System tokens (Dark AMOLED NightSlate + Emerald).
enum SongFlipTheme {
    static let emerald = Color("AccentColor")

    static func onEmerald(for scheme: ColorScheme) -> Color {
        scheme == .dark
            ? Color(red: 0.008, green: 0.173, blue: 0.133) // #022C22
            : .white
    }

    static func cardSurface(for scheme: ColorScheme) -> Color {
        scheme == .dark
            ? Color(red: 0.075, green: 0.114, blue: 0.184) // #131D2F
            : .white
    }

    static func elevatedSurface(for scheme: ColorScheme) -> Color {
        scheme == .dark
            ? Color(red: 0.118, green: 0.161, blue: 0.231) // #1E293B
            : Color(red: 0.973, green: 0.980, blue: 0.988) // #F8FAFC
    }

    static func inputSurface(for scheme: ColorScheme) -> Color {
        scheme == .dark
            ? Color(red: 0.043, green: 0.067, blue: 0.114) // #0B111D
            : Color(red: 0.945, green: 0.961, blue: 0.976) // #F1F5F9
    }

    static func subtleBorder(for scheme: ColorScheme) -> Color {
        scheme == .dark
            ? Color.white.opacity(0.10)
            : Color(red: 0.886, green: 0.910, blue: 0.941) // #E2E8F0
    }

    static func activeBorder(for scheme: ColorScheme) -> Color {
        emerald.opacity(scheme == .dark ? 0.55 : 0.45)
    }

    static func proCrownGold(for scheme: ColorScheme) -> Color {
        scheme == .dark
            ? Color(red: 0.984, green: 0.749, blue: 0.141) // #FBBF24
            : Color(red: 0.851, green: 0.467, blue: 0.024) // #D97706
    }
}

struct SongFlipBackgroundView: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        ZStack(alignment: .top) {
            Color("BackgroundColor")
                .ignoresSafeArea()

            if colorScheme == .dark {
                LinearGradient(
                    colors: [
                        Color(red: 0.075, green: 0.133, blue: 0.220).opacity(0.65),
                        Color.clear
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .frame(height: 340)
                .ignoresSafeArea()
                .allowsHitTesting(false)
            }
        }
    }
}

struct SongFlipLogoBadgeView: View {
    var size: CGFloat = 34

    var body: some View {
        let radius = size * 0.28
        Image("ic_songflip_logo")
            .renderingMode(.original)
            .resizable()
            .scaledToFill()
            .frame(width: size, height: size)
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .stroke(Color.white.opacity(0.10), lineWidth: 1)
            )
    }
}

struct SongFlipProLogoBadgeView: View {
    var size: CGFloat = 38

    var body: some View {
        let radius = size * 0.28
        Image("ic_songflip_pro_logo")
            .renderingMode(.original)
            .resizable()
            .scaledToFill()
            .frame(width: size, height: size)
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .stroke(Color(red: 0.984, green: 0.749, blue: 0.141).opacity(0.35), lineWidth: 1)
            )
    }
}

struct ProCrownIconView: View {
    var size: CGFloat = 12
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Image(systemName: "crown.fill")
            .font(.system(size: size, weight: .semibold))
            .foregroundColor(SongFlipTheme.proCrownGold(for: colorScheme))
    }
}

struct PlatformBrandIconView: View {
    let platformKey: String
    var size: CGFloat = 24

    var body: some View {
        if let asset = platformIconAsset(for: platformKey) {
            Image(asset)
                .renderingMode(.original)
                .resizable()
                .scaledToFit()
                .frame(width: size, height: size)
        } else {
            Image(systemName: platformIcon(for: platformKey))
                .font(.system(size: size * 0.72, weight: .semibold))
                .foregroundColor(platformColor(for: platformKey))
                .frame(width: size, height: size)
        }
    }
}
