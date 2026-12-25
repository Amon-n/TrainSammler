import SwiftUI
import UIKit

/// Zentrales Design-System für TrainSammler v2.1 (B1 Dark Collector, B2 Light Collector, B3 Railway Collector).
/// Bezieht Farben, Verläufe, Abstände, Radien, Schatten und Bewegungs-Tokens aus `SharedDesignTokens.current`
/// (mit identischen Compile-Time-Fallbacks für Previews/Randfälle).
public enum AppTheme {
    private static var tokens: SharedResourceLoader.DesignTokensDTO {
        SharedDesignTokens.current
    }

    private static func uiColor(from rgba: [Double], fallback: UIColor) -> UIColor {
        guard rgba.count == 4 else { return fallback }
        return UIColor(red: rgba[0], green: rgba[1], blue: rgba[2], alpha: rgba[3])
    }

    private static func color(from dto: SharedResourceLoader.ColorValueDTO?, fallback: Color) -> Color {
        guard let rgba = dto?.rgba, rgba.count == 4 else { return fallback }
        return Color(red: rgba[0], green: rgba[1], blue: rgba[2], opacity: rgba[3])
    }

    private static func adaptive(light: UIColor, dark: UIColor) -> Color {
        Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? dark : light })
    }

    private static func adaptiveToken(
        _ key: String,
        fallbackLight: UIColor,
        fallbackDark: UIColor
    ) -> Color {
        let dto = tokens.colors.adaptive[key]
        return adaptive(
            light: uiColor(from: dto?.light.rgba ?? [], fallback: fallbackLight),
            dark: uiColor(from: dto?.dark.rgba ?? [], fallback: fallbackDark)
        )
    }

    private static func solidToken(_ key: String, fallback: Color) -> Color {
        color(from: tokens.colors.solid[key], fallback: fallback)
    }

    private static func unitPoint(_ name: String, fallback: UnitPoint) -> UnitPoint {
        switch name {
        case "top": return .top
        case "bottom": return .bottom
        case "leading": return .leading
        case "trailing": return .trailing
        case "topLeading": return .topLeading
        case "topTrailing": return .topTrailing
        case "bottomLeading": return .bottomLeading
        case "bottomTrailing": return .bottomTrailing
        case "center": return .center
        default: return fallback
        }
    }

    private static func gradientToken(
        _ key: String,
        fallbackStops: [Gradient.Stop],
        fallbackStart: UnitPoint,
        fallbackEnd: UnitPoint
    ) -> LinearGradient {
        guard let dto = tokens.colors.gradients[key], !dto.stops.isEmpty else {
            return LinearGradient(stops: fallbackStops, startPoint: fallbackStart, endPoint: fallbackEnd)
        }
        let stops = dto.stops.compactMap { stop -> Gradient.Stop? in
            guard stop.rgba.count == 4 else { return nil }
            return Gradient.Stop(
                color: Color(red: stop.rgba[0], green: stop.rgba[1], blue: stop.rgba[2], opacity: stop.rgba[3]),
                location: stop.location
            )
        }
        guard stops.count == dto.stops.count else {
            return LinearGradient(stops: fallbackStops, startPoint: fallbackStart, endPoint: fallbackEnd)
        }
        return LinearGradient(
            stops: stops,
            startPoint: unitPoint(dto.startPoint, fallback: fallbackStart),
            endPoint: unitPoint(dto.endPoint, fallback: fallbackEnd)
        )
    }

    // MARK: - Semantische Marken- & Statusfarben (WCAG AA Light & Dark)

    /// Explizites Signalrot (#EC0016) für Share-Cards & Markenemblem.
    public static let signalRed = solidToken(
        "signalRed",
        fallback: Color(red: 0xEC / 255.0, green: 0x00 / 255.0, blue: 0x16 / 255.0)
    )

    /// Gefüllte Marken-/Aktionsfläche für weiße Schrift & Icons (Light #D90015: 5.3:1, Dark #DF0F22: 5.0:1).
    public static let brandFill = adaptiveToken(
        "brandFill",
        fallbackLight: UIColor(red: 0xD9 / 255.0, green: 0x00 / 255.0, blue: 0x15 / 255.0, alpha: 1.0),
        fallbackDark: UIColor(red: 0xDF / 255.0, green: 0x0F / 255.0, blue: 0x22 / 255.0, alpha: 1.0)
    )

    /// Primäre Marken- und Aktionsflächenfarbe (Signalrot).
    public static let brand = brandFill

    /// Adaptive Markenfarbe für interaktive Textlinks, Inline-Akzente & Icons auf Flächen
    /// (Light #C80013: 5.3–6.1:1 AA, Dark #FF5A67: 5.2–5.8:1 AA).
    public static let brandText = adaptiveToken(
        "brandText",
        fallbackLight: UIColor(red: 0xC8 / 255.0, green: 0x00 / 255.0, blue: 0x13 / 255.0, alpha: 1.0),
        fallbackDark: UIColor(red: 0xFF / 255.0, green: 0x5A / 255.0, blue: 0x67 / 255.0, alpha: 1.0)
    )

    /// Edler Markenbühnen-Verlauf für Hero-Header, App-Emblem und Share-Cards.
    public static let brandHeroGradient = gradientToken(
        "brandHeroGradient",
        fallbackStops: [
            .init(color: Color(red: 0xEC / 255.0, green: 0x00 / 255.0, blue: 0x16 / 255.0), location: 0.0),
            .init(color: Color(red: 0xA8 / 255.0, green: 0x00 / 255.0, blue: 0x10 / 255.0), location: 1.0)
        ],
        fallbackStart: .topLeading,
        fallbackEnd: .bottomTrailing
    )

    /// Erfolg, abgeschlossene Ziele, Gewinnlinien im Bingo und Sammel-Meilensteine (WCAG AA adaptiv).
    public static let success = adaptiveToken(
        "success",
        fallbackLight: UIColor(red: 0.09, green: 0.48, blue: 0.24, alpha: 1.0),
        fallbackDark: UIColor(red: 0.28, green: 0.82, blue: 0.50, alpha: 1.0)
    )

    /// Gefüllte Erfolgs-Fläche für weiße Schrift/Icons (≥ 4.9:1 Kontrast).
    public static let successFill = solidToken(
        "successFill",
        fallback: Color(red: 0.09, green: 0.48, blue: 0.24)
    )

    /// Semantisches Gold für XP, Trophäen, Joker-Felder und legendäre Züge (WCAG AA adaptiv).
    public static let gold = adaptiveToken(
        "gold",
        fallbackLight: UIColor(red: 0.56, green: 0.36, blue: 0.00, alpha: 1.0),
        fallbackDark: UIColor(red: 0.96, green: 0.77, blue: 0.26, alpha: 1.0)
    )

    /// Gefüllte Gold-Fläche für weiße Schrift/Icons (≥ 5.2:1 Kontrast).
    public static let goldFill = solidToken(
        "goldFill",
        fallback: Color(red: 0.56, green: 0.36, blue: 0.00)
    )

    /// Metallischer Gold-Verlauf für Rahmen legendärer Sammelkarten (wie B1/B2/B3).
    public static let legendaryBorderGradient = gradientToken(
        "legendaryBorderGradient",
        fallbackStops: [
            .init(color: Color(red: 0.97, green: 0.85, blue: 0.42), location: 0.0),
            .init(color: Color(red: 0.83, green: 0.62, blue: 0.12), location: 0.25),
            .init(color: Color(red: 1.00, green: 0.90, blue: 0.56), location: 0.50),
            .init(color: Color(red: 0.72, green: 0.50, blue: 0.08), location: 0.75),
            .init(color: Color(red: 0.93, green: 0.77, blue: 0.30), location: 1.0)
        ],
        fallbackStart: .topLeading,
        fallbackEnd: .bottomTrailing
    )

    /// Dezenter Gold-Schein für legendäre Karten und Badges.
    public static let legendaryGlow = adaptiveToken(
        "legendaryGlow",
        fallbackLight: UIColor(red: 0.85, green: 0.64, blue: 0.10, alpha: 0.28),
        fallbackDark: UIColor(red: 0.96, green: 0.78, blue: 0.26, alpha: 0.35)
    )

    /// Gedämpftes Petrol für Seltenheitsstufe „Besonders“ (WCAG AA adaptiv).
    public static let uncommon = adaptiveToken(
        "uncommon",
        fallbackLight: UIColor(red: 0.09, green: 0.42, blue: 0.54, alpha: 1.0),
        fallbackDark: UIColor(red: 0.38, green: 0.78, blue: 0.90, alpha: 1.0)
    )

    /// Gedämpftes Indigo für Seltenheitsstufe „Selten“ (WCAG AA adaptiv).
    public static let rare = adaptiveToken(
        "rare",
        fallbackLight: UIColor(red: 0.32, green: 0.30, blue: 0.76, alpha: 1.0),
        fallbackDark: UIColor(red: 0.64, green: 0.63, blue: 0.98, alpha: 1.0)
    )

    /// Neutrales Bernstein/Warnung für Hinweise wie „Bestimmung offen“ (WCAG AA adaptiv).
    public static let warning = adaptiveToken(
        "warning",
        fallbackLight: UIColor(red: 0.64, green: 0.33, blue: 0.00, alpha: 1.0),
        fallbackDark: UIColor(red: 0.99, green: 0.69, blue: 0.28, alpha: 1.0)
    )

    /// Gefüllte Warn-/Offen-Fläche für weiße Schrift/Icons (≥ 5.4:1 Kontrast).
    public static let warningFill = solidToken(
        "warningFill",
        fallback: Color(red: 0.64, green: 0.33, blue: 0.00)
    )

    // MARK: - Ruhige neutrale Oberflächen (B1 Dark / B2 Light)

    /// Haupt-Hintergrundfläche: ruhig hell im Light Mode, tiefes Collector-Canvas im Dark Mode.
    public static let canvas = adaptiveToken(
        "canvas",
        fallbackLight: UIColor(red: 0.965, green: 0.965, blue: 0.973, alpha: 1.0),
        fallbackDark: UIColor(red: 0.043, green: 0.043, blue: 0.055, alpha: 1.0)
    )

    /// Primäre Karten- und Container-Fläche.
    public static let surface = adaptiveToken(
        "surface",
        fallbackLight: UIColor.white,
        fallbackDark: UIColor(red: 0.094, green: 0.094, blue: 0.114, alpha: 1.0)
    )

    /// Leicht angehobene Fläche für sekundäre Bereiche, Filter-Container und Ticket-Akzente.
    public static let surfaceElevated = adaptiveToken(
        "surfaceElevated",
        fallbackLight: UIColor(red: 0.935, green: 0.935, blue: 0.950, alpha: 1.0),
        fallbackDark: UIColor(red: 0.133, green: 0.133, blue: 0.161, alpha: 1.0)
    )

    /// Neutrale Kachel- und Eingabefläche.
    public static let tileBackground = adaptiveToken(
        "tileBackground",
        fallbackLight: UIColor.white,
        fallbackDark: UIColor(red: 0.075, green: 0.075, blue: 0.094, alpha: 1.0)
    )

    /// Inaktive Pill-/Filterchip-Fläche (B1/B2).
    public static let chipBackground = adaptiveToken(
        "chipBackground",
        fallbackLight: UIColor(red: 0.918, green: 0.918, blue: 0.933, alpha: 1.0),
        fallbackDark: UIColor(red: 0.118, green: 0.118, blue: 0.141, alpha: 1.0)
    )

    /// Schienen- bzw. Fortschrittsbalken-Hintergrund.
    public static let progressTrack = adaptiveToken(
        "progressTrack",
        fallbackLight: UIColor.black.withAlphaComponent(0.09),
        fallbackDark: UIColor.white.withAlphaComponent(0.18)
    )

    /// Dezente Konturen & Trennlinien.
    public static let borderSubtle = adaptiveToken(
        "borderSubtle",
        fallbackLight: UIColor.black.withAlphaComponent(0.07),
        fallbackDark: UIColor.white.withAlphaComponent(0.09)
    )

    public static let borderStrong = adaptiveToken(
        "borderStrong",
        fallbackLight: UIColor.black.withAlphaComponent(0.14),
        fallbackDark: UIColor.white.withAlphaComponent(0.18)
    )

    /// Lesbarkeits-Verlauf für Textüberlagerungen auf vollflächigen Zugfotos (B1/B2/B3).
    public static let cardPhotoScrim = gradientToken(
        "cardPhotoScrim",
        fallbackStops: [
            .init(color: .clear, location: 0.0),
            .init(color: Color.black.opacity(0.08), location: 0.42),
            .init(color: Color.black.opacity(0.62), location: 0.74),
            .init(color: Color.black.opacity(0.88), location: 1.0)
        ],
        fallbackStart: .top,
        fallbackEnd: .bottom
    )

    // MARK: - Typografie (Dynamic-Type-fähig)

    public enum Typography {
        /// Monospace-Baureihenbezeichnung auf Sammelkarten (z. B. „BR 408“, „BR 650“).
        public static let seriesCode: Font = .system(.caption, design: .monospaced).weight(.semibold)

        /// Größere Monospace-Baureihenanzeige für Detail-Hero & Ticket-Köpfe.
        public static let seriesCodeLarge: Font = .system(.subheadline, design: .monospaced).weight(.bold)

        /// Feine technische Metadaten (z. B. Baujahr, Kategorie-Kürzel, Haltepunkt-Prozente).
        public static let technicalCaption: Font = .system(.caption2, design: .monospaced).weight(.medium)

        /// Technische Kennwerte (z. B. Tz-Nummer, Höchstgeschwindigkeit, Ticket-Zeitstempel).
        public static let technicalValue: Font = .system(.subheadline, design: .monospaced).weight(.semibold)

        /// Kräftiger Titel auf vollflächigen Sammelkarten.
        public static let cardTitle: Font = .system(.headline, design: .default).weight(.bold)
    }

    // MARK: - Abstände

    public enum Spacing {
        public static let xxs: CGFloat = CGFloat(tokens.spacing["xxs"] ?? 4)
        public static let xs: CGFloat = CGFloat(tokens.spacing["xs"] ?? 8)
        public static let sm: CGFloat = CGFloat(tokens.spacing["sm"] ?? 12)
        public static let md: CGFloat = CGFloat(tokens.spacing["md"] ?? 16)
        public static let lg: CGFloat = CGFloat(tokens.spacing["lg"] ?? 20)
        public static let xl: CGFloat = CGFloat(tokens.spacing["xl"] ?? 24)
        public static let xxl: CGFloat = CGFloat(tokens.spacing["xxl"] ?? 32)
    }

    // MARK: - Eckenradien

    public enum Radius {
        public static let chip: CGFloat = CGFloat(tokens.radius["chip"] ?? 10)
        public static let tile: CGFloat = CGFloat(tokens.radius["tile"] ?? 12)
        public static let card: CGFloat = CGFloat(tokens.radius["card"] ?? 16)
        public static let hero: CGFloat = CGFloat(tokens.radius["hero"] ?? 20)
        public static let modal: CGFloat = CGFloat(tokens.radius["modal"] ?? 24)
    }

    // MARK: - Zurückhaltende Schatten

    public enum Shadow {
        private static let cardToken = tokens.shadow["card"]
        private static let elevatedToken = tokens.shadow["elevated"]

        public static let cardColor = adaptive(
            light: uiColor(from: cardToken?.light.rgba ?? [], fallback: UIColor.black.withAlphaComponent(0.06)),
            dark: uiColor(from: cardToken?.dark.rgba ?? [], fallback: UIColor.black.withAlphaComponent(0.32))
        )
        public static let cardRadius: CGFloat = CGFloat(cardToken?.radius ?? 8)
        public static let cardY: CGFloat = CGFloat(cardToken?.y ?? 3)

        public static let elevatedColor = adaptive(
            light: uiColor(from: elevatedToken?.light.rgba ?? [], fallback: UIColor.black.withAlphaComponent(0.10)),
            dark: uiColor(from: elevatedToken?.dark.rgba ?? [], fallback: UIColor.black.withAlphaComponent(0.45))
        )
        public static let elevatedRadius: CGFloat = CGFloat(elevatedToken?.radius ?? 14)
        public static let elevatedY: CGFloat = CGFloat(elevatedToken?.y ?? 6)
    }

    // MARK: - Bewegung

    public enum Motion {
        private static let snappyToken = tokens.motion["snappy"]
        private static let gentleToken = tokens.motion["gentle"]

        public static let snappy = Animation.spring(
            response: snappyToken?.response ?? 0.30,
            dampingFraction: snappyToken?.dampingFraction ?? 0.84
        )
        public static let gentle = Animation.spring(
            response: gentleToken?.response ?? 0.44,
            dampingFraction: gentleToken?.dampingFraction ?? 0.86
        )
    }
}
