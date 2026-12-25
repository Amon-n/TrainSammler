import SwiftUI

// MARK: - Railway Ticket Shape (B3-inspiriert)

/// Wiederverwendbare Fahrkarten-Silhouette mit dezenten halbkreisförmigen Aussparungen
/// auf Perforationshöhe. Unterstützt `strokeBorder` über `InsettableShape`.
public struct RailwayTicketShape: InsettableShape {
    public var cornerRadius: CGFloat
    public var notchRadius: CGFloat
    /// Relative vertikale Position der Aussparungen (0.0–1.0). Wird übersteuert, wenn `notchY` gesetzt ist.
    public var notchYRatio: CGFloat
    /// Optionale absolute vertikale Position der Aussparungen (in Punkten).
    public var notchY: CGFloat?
    public var insetAmount: CGFloat = 0

    public init(
        cornerRadius: CGFloat = AppTheme.Radius.card,
        notchRadius: CGFloat = 7,
        notchYRatio: CGFloat = 0.68,
        notchY: CGFloat? = nil
    ) {
        self.cornerRadius = cornerRadius
        self.notchRadius = notchRadius
        self.notchYRatio = notchYRatio
        self.notchY = notchY
    }

    public func inset(by amount: CGFloat) -> RailwayTicketShape {
        var copy = self
        copy.insetAmount += amount
        return copy
    }

    public func path(in rect: CGRect) -> Path {
        let insetRect = rect.insetBy(dx: insetAmount, dy: insetAmount)
        let w = insetRect.width
        let h = insetRect.height
        guard w > 0, h > 0 else { return Path() }

        let cr = min(max(0, cornerRadius - insetAmount), min(w, h) / 2)
        let nr = max(0, min(notchRadius, h / 2 - cr))
        let rawY = (notchY.map { $0 - insetAmount }) ?? (h * notchYRatio)
        let minY = cr + nr + 2
        let maxY = h - cr - nr - 2
        let clampedY = maxY >= minY ? min(max(rawY, minY), maxY) : h / 2

        let left = insetRect.minX
        let right = insetRect.maxX
        let top = insetRect.minY
        let bottom = insetRect.maxY
        let ny = top + clampedY

        var path = Path()

        // Obere Kante + obere rechte Ecke
        path.move(to: CGPoint(x: left + cr, y: top))
        path.addLine(to: CGPoint(x: right - cr, y: top))
        path.addArc(
            center: CGPoint(x: right - cr, y: top + cr),
            radius: cr,
            startAngle: .degrees(270),
            endAngle: .degrees(0),
            clockwise: false
        )

        // Rechte Kante + rechte Perforations-Aussparung
        if nr > 0 {
            path.addLine(to: CGPoint(x: right, y: ny - nr))
            path.addArc(
                center: CGPoint(x: right, y: ny),
                radius: nr,
                startAngle: .degrees(270),
                endAngle: .degrees(90),
                clockwise: true
            )
        }

        // Untere rechte Ecke
        path.addLine(to: CGPoint(x: right, y: bottom - cr))
        path.addArc(
            center: CGPoint(x: right - cr, y: bottom - cr),
            radius: cr,
            startAngle: .degrees(0),
            endAngle: .degrees(90),
            clockwise: false
        )

        // Untere Kante + untere linke Ecke
        path.addLine(to: CGPoint(x: left + cr, y: bottom))
        path.addArc(
            center: CGPoint(x: left + cr, y: bottom - cr),
            radius: cr,
            startAngle: .degrees(90),
            endAngle: .degrees(180),
            clockwise: false
        )

        // Linke Kante + linke Perforations-Aussparung
        if nr > 0 {
            path.addLine(to: CGPoint(x: left, y: ny + nr))
            path.addArc(
                center: CGPoint(x: left, y: ny),
                radius: nr,
                startAngle: .degrees(90),
                endAngle: .degrees(270),
                clockwise: true
            )
        }

        // Obere linke Ecke
        path.addLine(to: CGPoint(x: left, y: top + cr))
        path.addArc(
            center: CGPoint(x: left + cr, y: top + cr),
            radius: cr,
            startAngle: .degrees(180),
            endAngle: .degrees(270),
            clockwise: false
        )

        path.closeSubpath()
        return path
    }
}

// MARK: - Ticket Perforation Divider

private struct HorizontalLineShape: Shape {
    func path(in rect: CGRect) -> Path {
        var path = Path()
        path.move(to: CGPoint(x: rect.minX, y: rect.midY))
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.midY))
        return path
    }
}

/// Dezente gestrichelte Perforationslinie zwischen Fahrkarten-Kopf und -Fuß.
public struct TicketPerforationDivider: View {
    public var color: Color = AppTheme.borderStrong
    public var lineWidth: CGFloat = 1
    public var dash: [CGFloat] = [5, 4]
    public var horizontalInset: CGFloat = 10

    public init(
        color: Color = AppTheme.borderStrong,
        lineWidth: CGFloat = 1,
        dash: [CGFloat] = [5, 4],
        horizontalInset: CGFloat = 10
    ) {
        self.color = color
        self.lineWidth = lineWidth
        self.dash = dash
        self.horizontalInset = horizontalInset
    }

    public var body: some View {
        HorizontalLineShape()
            .stroke(
                color,
                style: StrokeStyle(lineWidth: lineWidth, lineCap: .round, dash: dash)
            )
            .frame(height: lineWidth)
            .padding(.horizontal, horizontalInset)
            .accessibilityHidden(true)
    }
}

// MARK: - Railway Ticket Card

private struct TicketHeaderHeightKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = nextValue()
    }
}

/// B3-inspiriertes Fahrkartendesign für Logbuch-Sichtungen und Spotting-Share-Cards.
/// Bewusst ohne QR-Codes, ohne erfundene Ticketdaten und ohne DB-Markenzeichen.
public struct RailwayTicketCard<Header: View, Footer: View>: View {
    public var cornerRadius: CGFloat
    public var notchRadius: CGFloat
    public var borderColor: Color
    public var borderLineWidth: CGFloat
    public var backgroundColor: Color
    public var perforationColor: Color
    /// Optional festes Verhältnis (0.0–1.0) für sofort exakte Ausrichtung, z. B. im `ImageRenderer`.
    public var fixedNotchYRatio: CGFloat?
    public var showShadow: Bool
    private let header: Header
    private let footer: Footer

    @State private var measuredHeaderHeight: CGFloat = 0

    public init(
        cornerRadius: CGFloat = AppTheme.Radius.card,
        notchRadius: CGFloat = 7,
        borderColor: Color = AppTheme.borderSubtle,
        borderLineWidth: CGFloat = 1,
        backgroundColor: Color = AppTheme.surface,
        perforationColor: Color = AppTheme.borderStrong,
        fixedNotchYRatio: CGFloat? = nil,
        showShadow: Bool = false,
        @ViewBuilder header: () -> Header,
        @ViewBuilder footer: () -> Footer
    ) {
        self.cornerRadius = cornerRadius
        self.notchRadius = notchRadius
        self.borderColor = borderColor
        self.borderLineWidth = borderLineWidth
        self.backgroundColor = backgroundColor
        self.perforationColor = perforationColor
        self.fixedNotchYRatio = fixedNotchYRatio
        self.showShadow = showShadow
        self.header = header()
        self.footer = footer()
    }

    private var ticketShape: RailwayTicketShape {
        if let fixedNotchYRatio {
            return RailwayTicketShape(
                cornerRadius: cornerRadius,
                notchRadius: notchRadius,
                notchYRatio: fixedNotchYRatio
            )
        }
        return RailwayTicketShape(
            cornerRadius: cornerRadius,
            notchRadius: notchRadius,
            notchYRatio: 0.62,
            notchY: measuredHeaderHeight > 0 ? measuredHeaderHeight : nil
        )
    }

    public var body: some View {
        VStack(spacing: 0) {
            header
                .background(
                    GeometryReader { geo in
                        Color.clear
                            .preference(key: TicketHeaderHeightKey.self, value: geo.size.height)
                    }
                )

            TicketPerforationDivider(
                color: perforationColor,
                horizontalInset: notchRadius + 6
            )

            footer
        }
        .onPreferenceChange(TicketHeaderHeightKey.self) { height in
            if abs(height - measuredHeaderHeight) > 0.5 {
                measuredHeaderHeight = height
            }
        }
        .background(backgroundColor)
        .clipShape(ticketShape)
        .overlay(
            ticketShape
                .strokeBorder(borderColor, lineWidth: borderLineWidth)
        )
        .shadow(
            color: showShadow ? AppTheme.Shadow.cardColor : .clear,
            radius: showShadow ? AppTheme.Shadow.cardRadius : 0,
            y: showShadow ? AppTheme.Shadow.cardY : 0
        )
    }
}

#Preview("Railway Ticket Card") {
    VStack(spacing: 20) {
        RailwayTicketCard(showShadow: true) {
            HStack(spacing: 12) {
                TrainImageView(assetName: "ice_3neo")
                    .frame(width: 84, height: 64)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))

                VStack(alignment: .leading, spacing: 4) {
                    Text("ICE 3neo")
                        .font(AppTheme.Typography.cardTitle)
                    Text("BR 408 · Tz 8001")
                        .font(AppTheme.Typography.seriesCode)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                XPBadgePill(xp: 525)
            }
            .padding(14)
        } footer: {
            HStack {
                Label("Frankfurt (Main) Hbf", systemImage: "mappin.and.ellipse")
                    .font(AppTheme.Typography.technicalCaption)
                    .foregroundStyle(.secondary)
                Spacer()
                Text("24.12.2026")
                    .font(AppTheme.Typography.technicalCaption)
                    .foregroundStyle(.secondary)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
        }
    }
    .padding()
    .background(AppTheme.canvas)
}
