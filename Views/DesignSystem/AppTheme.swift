import SwiftUI
import UIKit

/// Zentrales Design-System für TrainSammler: Semantische Farbrollen, Abstände, Radien und Animationen.
public enum AppTheme {
    private static func adaptive(light: UIColor, dark: UIColor) -> Color {
        Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? dark : light })
    }

    // MARK: - Semantische Farben
    /// Primäre Marken- und Aktionsfarbe (DB-Signalrot #EC0016 via AccentColor)
    public static let brand = Color.accentColor

    /// Edler Markenbühnen-Verlauf für Hero-Header und App-Emblem
    public static let brandHeroGradient = LinearGradient(
        colors: [
            Color(red: 0.85, green: 0.03, blue: 0.10),
            Color(red: 0.60, green: 0.02, blue: 0.08)
        ],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    /// Erfolg, abgeschlossene Ziele, Gewinnlinien im Bingo und Sammel-Meilensteine (WCAG AA adaptiv)
    public static let success = adaptive(
        light: UIColor(red: 0.10, green: 0.52, blue: 0.27, alpha: 1.0),
        dark: UIColor(red: 0.22, green: 0.76, blue: 0.45, alpha: 1.0)
    )

    /// Gefüllte Erfolgs-Fläche für weiße Schrift/Icons (≥ 4.7:1 Kontrast in Light & Dark)
    public static let successFill = Color(red: 0.10, green: 0.52, blue: 0.27)

    /// Bahn-XP, Trophäen, Joker-Felder und besondere Auszeichnungen (WCAG AA adaptiv)
    public static let gold = adaptive(
        light: UIColor(red: 0.60, green: 0.38, blue: 0.00, alpha: 1.0),
        dark: UIColor(red: 0.94, green: 0.72, blue: 0.20, alpha: 1.0)
    )

    /// Gefüllte Gold-Fläche für weiße Schrift/Icons (≥ 4.7:1 Kontrast in Light & Dark)
    public static let goldFill = Color(red: 0.62, green: 0.39, blue: 0.00)

    /// Gedämpftes Petrol für Seltenheitsstufe „Besonders“ (WCAG AA adaptiv)
    public static let uncommon = adaptive(
        light: UIColor(red: 0.12, green: 0.45, blue: 0.56, alpha: 1.0),
        dark: UIColor(red: 0.34, green: 0.74, blue: 0.85, alpha: 1.0)
    )

    /// Gedämpftes Indigo für Seltenheitsstufe „Selten“ (WCAG AA adaptiv)
    public static let rare = adaptive(
        light: UIColor(red: 0.34, green: 0.33, blue: 0.78, alpha: 1.0),
        dark: UIColor(red: 0.58, green: 0.57, blue: 0.96, alpha: 1.0)
    )

    // MARK: - Oberflächen & Konturen
    public static let canvas = Color(uiColor: .systemGroupedBackground)
    public static let surface = Color(uiColor: .secondarySystemGroupedBackground)
    public static let surfaceElevated = Color(uiColor: .tertiarySystemGroupedBackground)
    public static let tileBackground = Color(uiColor: .systemBackground)

    public static let borderSubtle = Color.primary.opacity(0.07)
    public static let borderStrong = Color.primary.opacity(0.14)

    // MARK: - Abstände
    public enum Spacing {
        public static let xxs: CGFloat = 4
        public static let xs: CGFloat = 8
        public static let sm: CGFloat = 12
        public static let md: CGFloat = 16
        public static let lg: CGFloat = 20
        public static let xl: CGFloat = 24
    }

    // MARK: - Eckenradien
    public enum Radius {
        public static let chip: CGFloat = 10
        public static let tile: CGFloat = 12
        public static let card: CGFloat = 16
        public static let hero: CGFloat = 20
        public static let modal: CGFloat = 24
    }

    // MARK: - Bewegung
    public enum Motion {
        public static let snappy = Animation.spring(response: 0.32, dampingFraction: 0.82)
        public static let gentle = Animation.spring(response: 0.45, dampingFraction: 0.85)
    }
}
