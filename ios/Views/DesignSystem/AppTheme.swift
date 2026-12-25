import SwiftUI
import UIKit

/// Zentrales Design-System für TrainSammler v2.1 (B1 Dark Collector, B2 Light Collector, B3 Railway Collector).
/// Definiert semantische Farbrollen, Typografie-Helfer, Abstände, Radien, Schatten und Bewegungs-Tokens.
public enum AppTheme {
    private static func adaptive(light: UIColor, dark: UIColor) -> Color {
        Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? dark : light })
    }

    // MARK: - Semantische Marken- & Statusfarben (WCAG AA Light & Dark)

    /// Explizites Signalrot (#EC0016) für Share-Cards & Markenemblem.
    public static let signalRed = Color(red: 0xEC / 255.0, green: 0x00 / 255.0, blue: 0x16 / 255.0)

    /// Gefüllte Marken-/Aktionsfläche für weiße Schrift & Icons (Light #D90015: 5.3:1, Dark #DF0F22: 5.0:1).
    public static let brandFill = adaptive(
        light: UIColor(red: 0xD9 / 255.0, green: 0x00 / 255.0, blue: 0x15 / 255.0, alpha: 1.0),
        dark: UIColor(red: 0xDF / 255.0, green: 0x0F / 255.0, blue: 0x22 / 255.0, alpha: 1.0)
    )

    /// Primäre Marken- und Aktionsflächenfarbe (Signalrot).
    public static let brand = brandFill

    /// Adaptive Markenfarbe für interaktive Textlinks, Inline-Akzente & Icons auf Flächen
    /// (Light #C80013: 5.3–6.1:1 AA, Dark #FF5A67: 5.2–5.8:1 AA).
    public static let brandText = adaptive(
        light: UIColor(red: 0xC8 / 255.0, green: 0x00 / 255.0, blue: 0x13 / 255.0, alpha: 1.0),
        dark: UIColor(red: 0xFF / 255.0, green: 0x5A / 255.0, blue: 0x67 / 255.0, alpha: 1.0)
    )

    /// Edler Markenbühnen-Verlauf für Hero-Header, App-Emblem und Share-Cards.
    public static let brandHeroGradient = LinearGradient(
        colors: [
            Color(red: 0xEC / 255.0, green: 0x00 / 255.0, blue: 0x16 / 255.0),
            Color(red: 0xA8 / 255.0, green: 0x00 / 255.0, blue: 0x10 / 255.0)
        ],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    /// Erfolg, abgeschlossene Ziele, Gewinnlinien im Bingo und Sammel-Meilensteine (WCAG AA adaptiv).
    public static let success = adaptive(
        light: UIColor(red: 0.09, green: 0.48, blue: 0.24, alpha: 1.0),
        dark: UIColor(red: 0.28, green: 0.82, blue: 0.50, alpha: 1.0)
    )

    /// Gefüllte Erfolgs-Fläche für weiße Schrift/Icons (≥ 4.9:1 Kontrast).
    public static let successFill = Color(red: 0.09, green: 0.48, blue: 0.24)

    /// Semantisches Gold für XP, Trophäen, Joker-Felder und legendäre Züge (WCAG AA adaptiv).
    public static let gold = adaptive(
        light: UIColor(red: 0.56, green: 0.36, blue: 0.00, alpha: 1.0),
        dark: UIColor(red: 0.96, green: 0.77, blue: 0.26, alpha: 1.0)
    )

    /// Gefüllte Gold-Fläche für weiße Schrift/Icons (≥ 5.2:1 Kontrast).
    public static let goldFill = Color(red: 0.56, green: 0.36, blue: 0.00)

    /// Metallischer Gold-Verlauf für Rahmen legendärer Sammelkarten (wie B1/B2/B3).
    public static let legendaryBorderGradient = LinearGradient(
        colors: [
            Color(red: 0.97, green: 0.85, blue: 0.42),
            Color(red: 0.83, green: 0.62, blue: 0.12),
            Color(red: 1.00, green: 0.90, blue: 0.56),
            Color(red: 0.72, green: 0.50, blue: 0.08),
            Color(red: 0.93, green: 0.77, blue: 0.30)
        ],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    /// Dezenter Gold-Schein für legendäre Karten und Badges.
    public static let legendaryGlow = adaptive(
        light: UIColor(red: 0.85, green: 0.64, blue: 0.10, alpha: 0.28),
        dark: UIColor(red: 0.96, green: 0.78, blue: 0.26, alpha: 0.35)
    )

    /// Gedämpftes Petrol für Seltenheitsstufe „Besonders“ (WCAG AA adaptiv).
    public static let uncommon = adaptive(
        light: UIColor(red: 0.09, green: 0.42, blue: 0.54, alpha: 1.0),
        dark: UIColor(red: 0.38, green: 0.78, blue: 0.90, alpha: 1.0)
    )

    /// Gedämpftes Indigo für Seltenheitsstufe „Selten“ (WCAG AA adaptiv).
    public static let rare = adaptive(
        light: UIColor(red: 0.32, green: 0.30, blue: 0.76, alpha: 1.0),
        dark: UIColor(red: 0.64, green: 0.63, blue: 0.98, alpha: 1.0)
    )

    /// Neutrales Bernstein/Warnung für Hinweise wie „Bestimmung offen“ (WCAG AA adaptiv).
    public static let warning = adaptive(
        light: UIColor(red: 0.64, green: 0.33, blue: 0.00, alpha: 1.0),
        dark: UIColor(red: 0.99, green: 0.69, blue: 0.28, alpha: 1.0)
    )

    /// Gefüllte Warn-/Offen-Fläche für weiße Schrift/Icons (≥ 5.4:1 Kontrast).
    public static let warningFill = Color(red: 0.64, green: 0.33, blue: 0.00)

    // MARK: - Ruhige neutrale Oberflächen (B1 Dark / B2 Light)

    /// Haupt-Hintergrundfläche: ruhig hell im Light Mode, tiefes Collector-Canvas im Dark Mode.
    public static let canvas = adaptive(
        light: UIColor(red: 0.965, green: 0.965, blue: 0.973, alpha: 1.0),
        dark: UIColor(red: 0.043, green: 0.043, blue: 0.055, alpha: 1.0)
    )

    /// Primäre Karten- und Container-Fläche.
    public static let surface = adaptive(
        light: UIColor.white,
        dark: UIColor(red: 0.094, green: 0.094, blue: 0.114, alpha: 1.0)
    )

    /// Leicht angehobene Fläche für sekundäre Bereiche, Filter-Container und Ticket-Akzente.
    public static let surfaceElevated = adaptive(
        light: UIColor(red: 0.935, green: 0.935, blue: 0.950, alpha: 1.0),
        dark: UIColor(red: 0.133, green: 0.133, blue: 0.161, alpha: 1.0)
    )

    /// Neutrale Kachel- und Eingabefläche.
    public static let tileBackground = adaptive(
        light: UIColor.white,
        dark: UIColor(red: 0.075, green: 0.075, blue: 0.094, alpha: 1.0)
    )

    /// Inaktive Pill-/Filterchip-Fläche (B1/B2).
    public static let chipBackground = adaptive(
        light: UIColor(red: 0.918, green: 0.918, blue: 0.933, alpha: 1.0),
        dark: UIColor(red: 0.118, green: 0.118, blue: 0.141, alpha: 1.0)
    )

    /// Schienen- bzw. Fortschrittsbalken-Hintergrund.
    public static let progressTrack = adaptive(
        light: UIColor.black.withAlphaComponent(0.09),
        dark: UIColor.white.withAlphaComponent(0.18)
    )

    /// Dezente Konturen & Trennlinien.
    public static let borderSubtle = adaptive(
        light: UIColor.black.withAlphaComponent(0.07),
        dark: UIColor.white.withAlphaComponent(0.09)
    )

    public static let borderStrong = adaptive(
        light: UIColor.black.withAlphaComponent(0.14),
        dark: UIColor.white.withAlphaComponent(0.18)
    )

    /// Lesbarkeits-Verlauf für Textüberlagerungen auf vollflächigen Zugfotos (B1/B2/B3).
    public static let cardPhotoScrim = LinearGradient(
        stops: [
            .init(color: .clear, location: 0.0),
            .init(color: Color.black.opacity(0.08), location: 0.42),
            .init(color: Color.black.opacity(0.62), location: 0.74),
            .init(color: Color.black.opacity(0.88), location: 1.0)
        ],
        startPoint: .top,
        endPoint: .bottom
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
        public static let xxs: CGFloat = 4
        public static let xs: CGFloat = 8
        public static let sm: CGFloat = 12
        public static let md: CGFloat = 16
        public static let lg: CGFloat = 20
        public static let xl: CGFloat = 24
        public static let xxl: CGFloat = 32
    }

    // MARK: - Eckenradien

    public enum Radius {
        public static let chip: CGFloat = 10
        public static let tile: CGFloat = 12
        public static let card: CGFloat = 16
        public static let hero: CGFloat = 20
        public static let modal: CGFloat = 24
    }

    // MARK: - Zurückhaltende Schatten

    public enum Shadow {
        public static let cardColor = adaptive(
            light: UIColor.black.withAlphaComponent(0.06),
            dark: UIColor.black.withAlphaComponent(0.32)
        )
        public static let cardRadius: CGFloat = 8
        public static let cardY: CGFloat = 3

        public static let elevatedColor = adaptive(
            light: UIColor.black.withAlphaComponent(0.10),
            dark: UIColor.black.withAlphaComponent(0.45)
        )
        public static let elevatedRadius: CGFloat = 14
        public static let elevatedY: CGFloat = 6
    }

    // MARK: - Bewegung

    public enum Motion {
        public static let snappy = Animation.spring(response: 0.30, dampingFraction: 0.84)
        public static let gentle = Animation.spring(response: 0.44, dampingFraction: 0.86)
    }
}
