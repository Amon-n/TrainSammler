import SwiftUI

// MARK: - Card Surface Modifier

public struct AppCardModifier: ViewModifier {
    let radius: CGFloat
    let padding: CGFloat
    let borderColor: Color
    let lineWidth: CGFloat

    public func body(content: Content) -> some View {
        content
            .padding(padding)
            .background(AppTheme.surface)
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .strokeBorder(borderColor, lineWidth: lineWidth)
            )
    }
}

public extension View {
    /// Einheitliche Karten-Oberfläche mit konsistentem Innenabstand, Radius und subtiler Kontur.
    func appCard(
        radius: CGFloat = AppTheme.Radius.card,
        padding: CGFloat = AppTheme.Spacing.md,
        borderColor: Color = AppTheme.borderSubtle,
        lineWidth: CGFloat = 1
    ) -> some View {
        modifier(
            AppCardModifier(
                radius: radius,
                padding: padding,
                borderColor: borderColor,
                lineWidth: lineWidth
            )
        )
    }
}

// MARK: - Section Header

public struct SectionHeaderView: View {
    public let title: String
    public var trailing: String? = nil
    public var systemImage: String? = nil

    public init(title: String, trailing: String? = nil, systemImage: String? = nil) {
        self.title = title
        self.trailing = trailing
        self.systemImage = systemImage
    }

    public var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: AppTheme.Spacing.xs) {
            if let systemImage {
                Label(title, systemImage: systemImage)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.secondary)
            } else {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.secondary)
            }

            Spacer()

            if let trailing {
                Text(trailing)
                    .font(AppTheme.Typography.technicalCaption)
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
            }
        }
    }
}

// MARK: - Button Styles

public struct ScalePressButtonStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init() {}

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.97 : 1.0)
            .opacity(configuration.isPressed ? 0.92 : 1.0)
            .animation(reduceMotion ? nil : AppTheme.Motion.snappy, value: configuration.isPressed)
    }
}

public struct PrimaryActionButtonStyle: ButtonStyle {
    public var tint: Color = AppTheme.brand
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init(tint: Color = AppTheme.brand) {
        self.tint = tint
    }

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline.weight(.semibold))
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity)
            .padding(.horizontal, AppTheme.Spacing.md)
            .padding(.vertical, 15)
            .background(
                RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous)
                    .fill(isEnabled ? tint : Color.secondary.opacity(0.32))
            )
            .shadow(
                color: isEnabled ? tint.opacity(configuration.isPressed ? 0.14 : 0.22) : .clear,
                radius: configuration.isPressed ? 4 : 8,
                y: configuration.isPressed ? 2 : 3
            )
            .scaleEffect(configuration.isPressed && isEnabled && !reduceMotion ? 0.98 : 1.0)
            .animation(reduceMotion ? nil : AppTheme.Motion.snappy, value: configuration.isPressed)
    }
}

// MARK: - Progress Bar

public struct AppProgressBar: View {
    public let progress: Double
    public var tint: Color = AppTheme.brand
    public var trackColor: Color = AppTheme.progressTrack
    public var height: CGFloat = 7

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    public init(
        progress: Double,
        tint: Color = AppTheme.brand,
        trackColor: Color = AppTheme.progressTrack,
        height: CGFloat = 7
    ) {
        self.progress = progress
        self.tint = tint
        self.trackColor = trackColor
        self.height = height
    }

    private var clampedProgress: Double {
        min(1.0, max(0.0, progress))
    }

    public var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(trackColor)

                Capsule()
                    .fill(tint)
                    .frame(width: max(clampedProgress > 0 ? height : 0, geo.size.width * clampedProgress))
                    .animation(reduceMotion ? nil : AppTheme.Motion.gentle, value: clampedProgress)
            }
        }
        .frame(height: height)
        .accessibilityElement(children: .ignore)
        .accessibilityValue("\(Int((clampedProgress * 100).rounded())) Prozent")
    }
}

// MARK: - Railway Progress Track (B3-inspiriert)

/// Abstrahierter Streckenverlauf mit mathematisch exaktem Fortschritt in Signalrot
/// und 5 Haltepunkten bei 0 %, 25 %, 50 %, 75 % und 100 %.
public struct RailwayProgressTrackView: View {
    public let progress: Double
    public var tint: Color = AppTheme.brand
    public var trackColor: Color = AppTheme.progressTrack
    public var accessibilityLabel: String = "Sammlungsfortschritt"
    public var showMilestoneLabels: Bool = false

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var colorScheme

    private let milestones: [Double] = [0.0, 0.25, 0.5, 0.75, 1.0]
    private let trackHeight: CGFloat = 4
    private let stopDiameter: CGFloat = 9
    private let currentDotDiameter: CGFloat = 13
    private let edgeInset: CGFloat = 7.5

    public init(
        progress: Double,
        tint: Color = AppTheme.brand,
        trackColor: Color = AppTheme.progressTrack,
        accessibilityLabel: String = "Sammlungsfortschritt",
        showMilestoneLabels: Bool = false
    ) {
        self.progress = progress
        self.tint = tint
        self.trackColor = trackColor
        self.accessibilityLabel = accessibilityLabel
        self.showMilestoneLabels = showMilestoneLabels
    }

    private var clampedProgress: Double {
        guard progress.isFinite else { return 0 }
        return min(1.0, max(0.0, progress))
    }

    private var percentageInt: Int {
        Int((clampedProgress * 100).rounded())
    }

    private var reachedStopsCount: Int {
        milestones.filter { clampedProgress + 0.0001 >= $0 }.count
    }

    private var unreachedStrokeColor: Color {
        colorScheme == .dark ? Color.white.opacity(0.72) : Color.primary.opacity(0.42)
    }

    private var markerRingColor: Color {
        colorScheme == .dark ? Color.white : AppTheme.surface
    }

    public var body: some View {
        VStack(spacing: 4) {
            GeometryReader { geo in
                let usableWidth = max(0, geo.size.width - edgeInset * 2)
                let centerY = geo.size.height / 2
                let currentX = edgeInset + usableWidth * clampedProgress
                let isNearStop = milestones.contains { abs(clampedProgress - $0) < 0.018 }

                ZStack {
                    // Durchgehende Schiene (Basis)
                    Capsule()
                        .fill(trackColor)
                        .frame(width: usableWidth, height: trackHeight)
                        .position(x: edgeInset + usableWidth / 2, y: centerY)

                    // Befahrener Abschnitt (Fortschritt)
                    if clampedProgress > 0 {
                        Capsule()
                            .fill(tint)
                            .frame(width: max(trackHeight, usableWidth * clampedProgress), height: trackHeight)
                            .position(x: edgeInset + max(trackHeight, usableWidth * clampedProgress) / 2, y: centerY)
                    }

                    // 5 Haltepunkte: 0 %, 25 %, 50 %, 75 %, 100 %
                    ForEach(Array(milestones.enumerated()), id: \.offset) { _, stop in
                        let stopX = edgeInset + usableWidth * stop
                        let isReached = clampedProgress + 0.0001 >= stop
                        let isCurrentStop = abs(clampedProgress - stop) < 0.018
                        let diameter = isCurrentStop ? currentDotDiameter : stopDiameter

                        ZStack {
                            if isCurrentStop && clampedProgress > 0 {
                                Circle()
                                    .fill(tint.opacity(0.24))
                                    .frame(width: diameter + 6, height: diameter + 6)
                            }

                            Circle()
                                .fill(isReached ? tint : AppTheme.canvas)
                                .frame(width: diameter, height: diameter)
                                .overlay(
                                    Circle()
                                        .strokeBorder(
                                            isReached ? markerRingColor : unreachedStrokeColor,
                                            lineWidth: isCurrentStop ? 2.0 : 1.5
                                        )
                                )
                        }
                        .position(x: stopX, y: centerY)
                    }

                    // Aktueller Fortschrittspunkt zwischen zwei Haltepunkten
                    if !isNearStop {
                        ZStack {
                            Circle()
                                .fill(tint.opacity(0.24))
                                .frame(width: currentDotDiameter + 6, height: currentDotDiameter + 6)

                            Circle()
                                .fill(tint)
                                .frame(width: currentDotDiameter, height: currentDotDiameter)
                                .overlay(
                                    Circle()
                                        .strokeBorder(markerRingColor, lineWidth: 2.0)
                                )
                        }
                        .position(x: currentX, y: centerY)
                    }
                }
                .animation(reduceMotion ? nil : AppTheme.Motion.gentle, value: clampedProgress)
            }
            .frame(height: currentDotDiameter + 6)

            if showMilestoneLabels {
                HStack {
                    ForEach(milestones, id: \.self) { stop in
                        Text("\(Int(stop * 100))%")
                            .font(AppTheme.Typography.technicalCaption)
                            .foregroundStyle(clampedProgress + 0.0001 >= stop ? .primary : .secondary)
                            .monospacedDigit()
                        if stop < 1.0 {
                            Spacer()
                        }
                    }
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityLabel)
        .accessibilityValue("\(percentageInt) Prozent, \(reachedStopsCount) von 5 Haltepunkten erreicht")
    }
}

// MARK: - Metric Tile & XP Pill

public struct MetricTileView: View {
    public let title: String
    public let value: String
    public let systemImage: String
    public var tint: Color = .secondary

    public init(title: String, value: String, systemImage: String, tint: Color = .secondary) {
        self.title = title
        self.value = value
        self.systemImage = systemImage
        self.tint = tint
    }

    public var body: some View {
        VStack(spacing: AppTheme.Spacing.xxs) {
            HStack(spacing: AppTheme.Spacing.xxs) {
                Image(systemName: systemImage)
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(tint)

                Text(value)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(.primary)
                    .monospacedDigit()
                    .contentTransition(.numericText())
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }

            Text(title)
                .font(.caption2)
                .foregroundStyle(.secondary)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .padding(.horizontal, AppTheme.Spacing.xxs)
        .background(AppTheme.surface)
        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous)
                .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
        )
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(title): \(value)")
    }
}

public struct XPBadgePill: View {
    public let xp: Int
    public var prefix: String = "+"
    public var prominent: Bool = false

    public init(xp: Int, prefix: String = "+", prominent: Bool = false) {
        self.xp = xp
        self.prefix = prefix
        self.prominent = prominent
    }

    public var body: some View {
        Text("\(prefix)\(xp) XP")
            .font(AppTheme.Typography.technicalCaption.weight(.bold))
            .monospacedDigit()
            .foregroundStyle(prominent ? Color.white : AppTheme.gold)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(
                Capsule()
                    .fill(prominent ? AppTheme.goldFill : AppTheme.gold.opacity(0.14))
            )
            .overlay(
                Capsule()
                    .strokeBorder(prominent ? Color.clear : AppTheme.gold.opacity(0.28), lineWidth: 1)
            )
    }
}

// MARK: - User Photo Badge

public struct UserPhotoBadge: View {
    public var text: String? = "Dein Foto"
    public var compact: Bool = false

    public init(text: String? = "Dein Foto", compact: Bool = false) {
        self.text = text
        self.compact = compact
    }

    public var body: some View {
        HStack(spacing: 5) {
            Image(systemName: "camera.fill")
                .font(.caption2.weight(.bold))
                .foregroundStyle(AppTheme.gold)

            if !compact, let text {
                Text(text)
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(.white)
            }
        }
        .padding(.horizontal, compact ? 7 : 10)
        .padding(.vertical, compact ? 6 : 5)
        .background(Color.black.opacity(0.70), in: Capsule())
        .overlay(
            Capsule()
                .strokeBorder(Color.white.opacity(0.18), lineWidth: 1)
        )
    }
}

// MARK: - Unified Floating Toast Banner

public struct AppToastBanner: View {
    public let icon: String
    public let tint: Color
    public let title: String
    public let subtitle: String
    public var badge: String? = nil
    public var actionTitle: String? = nil
    public var onAction: (() -> Void)? = nil

    public init(
        icon: String,
        tint: Color,
        title: String,
        subtitle: String,
        badge: String? = nil,
        actionTitle: String? = nil,
        onAction: (() -> Void)? = nil
    ) {
        self.icon = icon
        self.tint = tint
        self.title = title
        self.subtitle = subtitle
        self.badge = badge
        self.actionTitle = actionTitle
        self.onAction = onAction
    }

    public var body: some View {
        HStack(spacing: AppTheme.Spacing.sm) {
            ZStack {
                Circle()
                    .fill(tint.opacity(0.16))
                    .frame(width: 40, height: 40)

                Image(systemName: icon)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(tint)
            }

            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(title)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)

                    if let badge {
                        Text(badge)
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(tint)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1.5)
                            .background(tint.opacity(0.14), in: Capsule())
                    }
                }

                Text(subtitle)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            }

            Spacer(minLength: 4)

            if let actionTitle, let onAction {
                Button(actionTitle, action: onAction)
                    .font(.caption.weight(.semibold))
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .tint(tint)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous)
                .strokeBorder(tint.opacity(0.28), lineWidth: 1)
        )
        .shadow(
            color: AppTheme.Shadow.elevatedColor,
            radius: AppTheme.Shadow.elevatedRadius,
            y: AppTheme.Shadow.elevatedY
        )
        .padding(.horizontal, AppTheme.Spacing.md)
        .padding(.top, AppTheme.Spacing.xs)
        .accessibilityElement(children: onAction == nil ? .combine : .contain)
    }
}

#Preview("Railway Progress Track") {
    VStack(spacing: 24) {
        RailwayProgressTrackView(progress: 0.0, showMilestoneLabels: true)
        RailwayProgressTrackView(progress: 0.36)
        RailwayProgressTrackView(progress: 0.50)
        RailwayProgressTrackView(progress: 0.78)
        RailwayProgressTrackView(progress: 1.0, tint: AppTheme.success, showMilestoneLabels: true)
    }
    .padding()
    .background(AppTheme.canvas)
}
