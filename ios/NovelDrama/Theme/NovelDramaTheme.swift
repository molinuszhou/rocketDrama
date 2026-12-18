import SwiftUI

/// Obsidian-Charcoal base with lime-yellow primary CTAs and restrained gold/emerald accents,
/// matching the Android NovelDrama white-label visual identity.
public enum NovelDramaTheme {
    public static let background = Color(hex: 0x101217)
    public static let card = Color(hex: 0x181B22)
    public static let cardElevated = Color(hex: 0x1F232F)
    public static let cardStroke = Color(hex: 0x272C38)
    public static let surface = Color(hex: 0x222631)

    public static let accent = Color(hex: 0xD7F75B)
    public static let accentEnd = Color(hex: 0xB5EC46)
    public static let gold = Color(hex: 0xF5D77F)
    public static let goldEnd = Color(hex: 0xE5BE56)
    public static let emerald = Color(hex: 0x34D399)
    public static let coral = Color(hex: 0xFF4757)

    public static let ink = Color(hex: 0x101217)
    public static let textPrimary = Color(hex: 0xF8FAFC)
    public static let textMuted = Color(hex: 0x94A3B8)

    public static let accentGradient = LinearGradient(
        colors: [accent, accentEnd],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    public static let heroCardGradient = LinearGradient(
        colors: [cardElevated, card],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )
}

public extension Color {
    init(hex: UInt32, opacity: Double = 1.0) {
        let red = Double((hex >> 16) & 0xFF) / 255.0
        let green = Double((hex >> 8) & 0xFF) / 255.0
        let blue = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: red, green: green, blue: blue, opacity: opacity)
    }
}

public struct PrimaryAccentButtonStyle: ButtonStyle {
    public var cornerRadius: CGFloat = 24
    public var height: CGFloat = 48

    public init(cornerRadius: CGFloat = 24, height: CGFloat = 48) {
        self.cornerRadius = cornerRadius
        self.height = height
    }

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 15, weight: .bold))
            .foregroundColor(NovelDramaTheme.ink)
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .background(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .fill(NovelDramaTheme.accentGradient)
            )
            .scaleEffect(configuration.isPressed ? 0.98 : 1.0)
            .opacity(configuration.isPressed ? 0.9 : 1.0)
            .animation(.easeOut(duration: 0.14), value: configuration.isPressed)
    }
}

public struct SecondarySurfaceButtonStyle: ButtonStyle {
    public var cornerRadius: CGFloat = 16
    public var height: CGFloat = 48

    public init(cornerRadius: CGFloat = 16, height: CGFloat = 48) {
        self.cornerRadius = cornerRadius
        self.height = height
    }

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 14, weight: .bold))
            .foregroundColor(NovelDramaTheme.textPrimary)
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .background(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .fill(NovelDramaTheme.surface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
            )
            .scaleEffect(configuration.isPressed ? 0.98 : 1.0)
            .opacity(configuration.isPressed ? 0.88 : 1.0)
            .animation(.easeOut(duration: 0.14), value: configuration.isPressed)
    }
}

public struct NovelDramaLogoMark: View {
    public var compact: Bool = false

    public init(compact: Bool = false) {
        self.compact = compact
    }

    public var body: some View {
        HStack(spacing: compact ? 8 : 10) {
            ZStack {
                RoundedRectangle(cornerRadius: compact ? 9 : 10, style: .continuous)
                    .fill(NovelDramaTheme.accentGradient)
                    .frame(width: compact ? 28 : 32, height: compact ? 28 : 32)
                Image(systemName: "play.fill")
                    .font(.system(size: compact ? 13 : 14, weight: .black))
                    .foregroundColor(NovelDramaTheme.ink)
                    .offset(x: 1)
            }
            Text("NovelDrama")
                .font(.system(size: compact ? 18 : 21, weight: .bold, design: .default))
                .tracking(-0.3)
                .foregroundColor(NovelDramaTheme.textPrimary)
        }
    }
}
