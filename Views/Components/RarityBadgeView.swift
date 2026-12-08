import SwiftUI

public struct RarityBadgeView: View {
    public let rarity: RarityTier
    public var style: BadgeStyle = .standard
    
    public enum BadgeStyle {
        case minimal
        case standard
        case glowing
    }
    
    public init(rarity: RarityTier, style: BadgeStyle = .standard) {
        self.rarity = rarity
        self.style = style
    }
    
    public var body: some View {
        HStack(spacing: 4) {
            Image(systemName: rarity.iconName)
                .font(.caption2.weight(.bold))
            Text(rarity.displayName)
                .font(.caption2.weight(.bold))
        }
        .padding(.horizontal, style == .minimal ? 7 : 9)
        .padding(.vertical, style == .minimal ? 2.5 : 4)
        .foregroundStyle(rarity == .common ? Color.secondary : rarity.color)
        .background {
            Capsule()
                .fill(rarity.color.opacity(rarity == .common ? 0.12 : 0.14))
        }
        .overlay {
            Capsule()
                .strokeBorder(rarity.color.opacity(0.32), lineWidth: 1)
        }
        .shadow(
            color: (style == .glowing && rarity == .legendary) ? rarity.color.opacity(0.45) : .clear,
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
}
