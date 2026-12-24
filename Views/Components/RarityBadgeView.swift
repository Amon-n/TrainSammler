import SwiftUI

public struct RarityBadgeView: View {
    public let rarity: RarityTier
    public var style: BadgeStyle = .standard

    @Environment(\.colorScheme) private var colorScheme

    public enum BadgeStyle {
        case minimal
        case standard
        case glowing
    }

    public init(rarity: RarityTier, style: BadgeStyle = .standard) {
        self.rarity = rarity
        self.style = style
    }

    private var foregroundColor: Color {
        rarity == .common ? Color.secondary : rarity.color
    }

    private var backgroundColor: Color {
        switch rarity {
        case .common:
            return colorScheme == .dark ? Color.white.opacity(0.08) : Color.black.opacity(0.05)
        case .uncommon, .rare:
            return rarity.color.opacity(colorScheme == .dark ? 0.16 : 0.11)
        case .legendary:
            return AppTheme.gold.opacity(colorScheme == .dark ? 0.20 : 0.13)
        }
    }

    private var borderColor: Color {
        switch rarity {
        case .common:
            return AppTheme.borderSubtle
        case .uncommon, .rare:
            return rarity.color.opacity(colorScheme == .dark ? 0.34 : 0.28)
        case .legendary:
            return AppTheme.gold.opacity(colorScheme == .dark ? 0.55 : 0.42)
        }
    }

    public var body: some View {
        HStack(spacing: 4) {
            Image(systemName: rarity.iconName)
                .font(.caption2.weight(.semibold))
            Text(rarity.displayName)
                .font(.caption2.weight(.semibold))
        }
        .padding(.horizontal, style == .minimal ? 7 : 9)
        .padding(.vertical, style == .minimal ? 2.5 : 4)
        .foregroundStyle(foregroundColor)
        .background {
            Capsule()
                .fill(backgroundColor)
        }
        .overlay {
            Capsule()
                .strokeBorder(borderColor, lineWidth: style == .glowing && rarity == .legendary ? 1.2 : 1)
        }
        .shadow(
            color: (style == .glowing && rarity == .legendary) ? AppTheme.legendaryGlow : .clear,
            radius: 6,
            x: 0,
            y: 0
        )
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Seltenheit: \(rarity.displayName)")
    }
}

#Preview {
    VStack(spacing: 12) {
        RarityBadgeView(rarity: .common)
        RarityBadgeView(rarity: .uncommon)
        RarityBadgeView(rarity: .rare)
        RarityBadgeView(rarity: .legendary, style: .glowing)
    }
    .padding()
    .background(AppTheme.canvas)
}
