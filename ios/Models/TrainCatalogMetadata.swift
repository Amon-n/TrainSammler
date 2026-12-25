import Foundation
import SwiftUI

/// Metadaten zu einem kuratierten Foto mit Erkennungsmerkmal und Lizenznachweis.
public struct TrainPhotoDetail: Identifiable, Hashable, Sendable {
    public let id: String
    public let assetName: String
    public let label: String
    public let characteristicDescription: String
    public let photographer: String
    public let license: String
    public let commonsUrl: String?

    public init(
        assetName: String,
        label: String,
        characteristicDescription: String,
        photographer: String,
        license: String,
        commonsUrl: String? = nil
    ) {
        self.id = assetName
        self.assetName = assetName
        self.label = label
        self.characteristicDescription = characteristicDescription
        self.photographer = photographer
        self.license = license
        self.commonsUrl = commonsUrl
    }
}

/// Visuelles Erkennungsmerkmal für den Spotter-Guide.
public struct SpotterFeature: Identifiable, Sendable {
    public let id: String
    public let icon: String
    public let title: String
    public let description: String

    public init(icon: String, title: String, description: String) {
        self.id = title
        self.icon = icon
        self.title = title
        self.description = description
    }
}

/// Verbindlicher Katalog-Eintrag für TrainSammler Version 2.1 (50 aktive Züge).
public struct TrainCatalogEntry: Identifiable, Sendable {
    public let id: String
    public let seriesCode: String
    public let commercialName: String
    public let designation: String?
    public let rarity: RarityTier
    public let category: TrainCategory
    public let overviewDescription: String
    public let assetName: String
    public let maxSpeedKmH: Int?
    public let propulsion: PropulsionType
    public let isDieselMultipleUnit: Bool
    public let manufacturer: String
    public let builtFromYear: Int?
    public let regions: [String]
    public let operators: [String]
    public let searchKeywords: [String]
    public let galleryAssetNames: [String]
    public let spotterFeatures: [SpotterFeature]

    public init(
        id: String,
        seriesCode: String,
        commercialName: String,
        designation: String? = nil,
        rarity: RarityTier,
        category: TrainCategory,
        overviewDescription: String,
        assetName: String,
        maxSpeedKmH: Int? = nil,
        propulsion: PropulsionType,
        isDieselMultipleUnit: Bool = false,
        manufacturer: String,
        builtFromYear: Int? = nil,
        regions: [String],
        operators: [String],
        searchKeywords: [String],
        galleryAssetNames: [String],
        spotterFeatures: [SpotterFeature]
    ) {
        self.id = id
        self.seriesCode = seriesCode
        self.commercialName = commercialName
        self.designation = designation
        self.rarity = rarity
        self.category = category
        self.overviewDescription = overviewDescription
        self.assetName = assetName
        self.maxSpeedKmH = maxSpeedKmH
        self.propulsion = propulsion
        self.isDieselMultipleUnit = isDieselMultipleUnit
        self.manufacturer = manufacturer
        self.builtFromYear = builtFromYear
        self.regions = regions
        self.operators = operators
        self.searchKeywords = searchKeywords
        self.galleryAssetNames = galleryAssetNames
        self.spotterFeatures = spotterFeatures
    }
}

/// Zentraler 50-Züge-Katalog, Alt-ID-Mapping und Fotometadaten für Version 2.1.
public enum TrainCatalogData {
    /// Alt-Katalog-ID für zusammengelegte Einträge vom Typ "BR 423 / 430" vor Version 2.1.
    public static let legacy423430CatalogID = "legacy_s_bahn_423_430"

    /// Alle 33 unveränderten Alt-Baureihencodes aus DataSeeder.swift -> neue catalogID.
    public static let legacySeriesCodeToCatalogID: [String: String] = [
        "BR 403 (Tz 304)": "ice_regenbogen",
        "BR 406 (Tz 4601)": "ice_europa",
        "BR 412 (Tz 9457)": "ice_4_brd",
        "BR 412 (Tz 9015)": "ice_female",
        "BR 410": "ice_s",
        "BR 605": "advanced_trainlab",
        "BR 408": "ice_3neo",
        "BR 407": "ice_3_velaro",
        "BR 403": "ice_3",
        "BR 406": "ice_3m",
        "BR 412": "ice_4",
        "BR 412 (XXL)": "ice_4_xxl",
        "BR 412 (K7)": "ice_4_k7",
        "BR 411": "ice_t_7",
        "BR 415": "ice_t_5",
        "BR 401": "ice_1",
        "BR 402": "ice_2",
        "BR 105": "ice_l",
        "RABe 501": "sbb_giruno",
        "RJ / BR 1116": "oebb_railjet",
        "BR 193": "br_193_vectron",
        "BR 101": "ic1_br101",
        "BR 146.5 / 147.5": "ic2_twindexx",
        "BR 4110": "ic2_kiss",
        "Nightjet Viaggio": "oebb_nightjet",
        "BR 462": "desiro_hc",
        "BR 442": "talent_2",
        "BR 1428 / 1429": "flirt_3",
        "BR 463": "mireo",
        "BR 445 / 446": "twindexx_regio",
        "BR 1440": "coradia_continental",
        "BR 622 / 648": "coradia_lint",
        "BR 425": "et_425",
    ]

    /// Verbindlicher 50-Züge-Katalog (6 Sonderzüge, 19 Fernverkehr, 18 Regionalverkehr, 7 S-Bahn).
    public static let entries: [TrainCatalogEntry] = [
        TrainCatalogEntry(
            id: "ice_regenbogen",
            seriesCode: "BR 403 (Tz 304)",
            commercialName: "Regenbogen-ICE",
            designation: "München",
            rarity: .legendary,
            category: .special,
            overviewDescription: "Der berühmte ICE 3 mit sechsfarbigem Regenbogen-Zierstreifen für Toleranz, Vielfalt und Respekt auf deutschen Schienen.",
            assetName: "ice_regenbogen",
            maxSpeedKmH: 330,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Bombardier",
            builtFromYear: 2000,
            regions: ["Bundesweit (ICE-Netz)"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["Regenbogen", "Pride", "Tz 304", "München", "ICE 3", "403", "Sonderzug", "Vielfalt"],
            galleryAssetNames: ["ice_regenbogen", "ice_regenbogen_detail", "ice_3_lounge"],
            spotterFeatures: [
                SpotterFeature(icon: "paintpalette.fill", title: "Regenbogen-Streifen", description: "Trägt den sechsfarbigen Pride-Regenbogenstreifen an beiden Endwagen anstelle des roten DB-Streifens."),
                SpotterFeature(icon: "tag.fill", title: "Taufname „München“", description: "Einzelstück (Tz 304) der Baureihe 403 als Botschafter für Vielfalt im gesamten ICE-Netz."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_europa",
            seriesCode: "BR 406 (Tz 4601)",
            commercialName: "Europa-ICE",
            designation: "Europa / Frankfurt am Main",
            rarity: .legendary,
            category: .special,
            overviewDescription: "ICE 3M Mehrsystemzug mit blauem Europa-Streifen und Sternen als Botschafter für ein vereintes Europa.",
            assetName: "ice_europa",
            maxSpeedKmH: 320,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Bombardier",
            builtFromYear: 2000,
            regions: ["Westdeutschland", "Benelux / Frankreich", "Fernverkehr"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["Europa", "Europe", "Tz 4601", "ICE 3M", "406", "Sterne", "blau", "Sonderzug"],
            galleryAssetNames: ["ice_europa", "ice_europa_detail", "ice_3m_multi"],
            spotterFeatures: [
                SpotterFeature(icon: "flag.fill", title: "Blauer Europa-Zierstreifen", description: "Dunkelblauer Streifen mit gelben europäischen Sternen anstelle des verkehrsroten Bands."),
                SpotterFeature(icon: "network", title: "Mehrsystemzug Tz 4601", description: "Einer der bekanntesten Sonderbotschafter der Baureihe 406 im grenzüberschreitenden Verkehr."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_4_brd",
            seriesCode: "BR 412 (Tz 9457)",
            commercialName: "ICE Bundesrepublik Deutschland",
            designation: "Bundesrepublik Deutschland",
            rarity: .legendary,
            category: .special,
            overviewDescription: "Feierlicher 13-teiliger Jubiläums-ICE 4 mit schwarz-rot-goldener Flaggen-Linierung an beiden Endwagen.",
            assetName: "ice_4_brd",
            maxSpeedKmH: 265,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility / Bombardier",
            builtFromYear: 2021,
            regions: ["Bundesweit (Nord-Süd-Magistralen)"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["BRD", "Bundesrepublik", "Deutschland", "Tz 9457", "9457", "Schwarz-Rot-Gold", "ICE 4", "412"],
            galleryAssetNames: ["ice_4_brd", "ice_4_altengronau", "ice_4_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "flag.2.crossed", title: "Schwarz-Rot-Gold", description: "Beide Endwagen tragen die deutsche Bundesflagge als langen Zierstreifen."),
                SpotterFeature(icon: "crown.fill", title: "13-Teiler XXL (Tz 9457)", description: "Auf den Namen „Bundesrepublik Deutschland“ getaufter 374-Meter-Langzug."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_female",
            seriesCode: "BR 412 (Tz 9015)",
            commercialName: "Female ICE",
            designation: "Mainz",
            rarity: .legendary,
            category: .special,
            overviewDescription: "Symbolzug für Frauenförderung im Schienenverkehr mit markanter Aktionsbeklebung am Triebkopf und Bordrestaurant.",
            assetName: "ice_female_cab",
            maxSpeedKmH: 265,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility / Bombardier",
            builtFromYear: 2017,
            regions: ["Bundesweit (ICE-Netz)"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["Female ICE", "Mainz", "Tz 9015", "9015", "Frauen", "ICE 4", "412", "Sonderzug"],
            galleryAssetNames: ["ice_female_cab", "ice_female_restaurant", "ice_4"],
            spotterFeatures: [
                SpotterFeature(icon: "person.2.fill", title: "Female-ICE-Signet", description: "Auffälliges „Female ICE“-Aktionslogo mit weiblicher Silhouette am Triebkopf und Bordrestaurant."),
                SpotterFeature(icon: "tag.fill", title: "Triebzug 9015 „Mainz“", description: "12-teiliger ICE 4 als rollender Botschafter für Frauen in eisenbahntechnischen Berufen."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_s",
            seriesCode: "BR 410",
            commercialName: "ICE S",
            designation: "Mess- & Erprobungszug",
            rarity: .legendary,
            category: .special,
            overviewDescription: "Hochgeschwindigkeits-Messzug der DB Systemtechnik für Streckenprüfungen und Stromabnehmer-Tests bis 393 km/h.",
            assetName: "ice_s",
            maxSpeedKmH: 393,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / AEG / Krauss-Maffei",
            builtFromYear: 1996,
            regions: ["Bundesweit (Schnellfahrstrecken)"],
            operators: ["DB Systemtechnik"],
            searchKeywords: ["ICE S", "410", "Messzug", "Testzug", "DB Systemtechnik", "Erprobung", "393"],
            galleryAssetNames: ["ice_s", "ice_s_run"],
            spotterFeatures: [
                SpotterFeature(icon: "gearshape.2.fill", title: "Mess- & Prüfzug", description: "Zahlreiche Kameras, Laser-Sensoren und Messstromabnehmer auf dem Dach und an den Drehgestellen."),
                SpotterFeature(icon: "speedometer", title: "393-km/h-Versuchsträger", description: "Kurzer Spezialzug der DB Systemtechnik mit gelbem „ICE S“-Schriftzug."),
            ]
        ),
        TrainCatalogEntry(
            id: "advanced_trainlab",
            seriesCode: "BR 605",
            commercialName: "advanced TrainLab",
            designation: "Fahrendes Digitallabor",
            rarity: .legendary,
            category: .special,
            overviewDescription: "Ehemaliger dieselgetriebener ICE TD, der als Versuchsträger für Sensorik, Lidar, 5G und automatisiertes Fahren dient.",
            assetName: "ice_605_trainlab",
            maxSpeedKmH: 200,
            propulsion: .diesel,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Bombardier",
            builtFromYear: 2001,
            regions: ["Bundesweit (Test- & Erprobungsfahrten)"],
            operators: ["DB Systemtechnik"],
            searchKeywords: ["advanced TrainLab", "TrainLab", "605", "ICE TD", "Sensor", "Lidar", "5G", "Messzug"],
            galleryAssetNames: ["ice_605_trainlab", "ice_605_sensors"],
            spotterFeatures: [
                SpotterFeature(icon: "waveform.path.ecg", title: "Grau-Türkise Sensorbeklebung", description: "Auffällige „advanced TrainLab“-Lackierung mit Lidar-, Radar- und 5G-Antennen an der Nase."),
                SpotterFeature(icon: "engine.combustion", title: "Diesel-elektrischer Antrieb", description: "Ehemaliger ICE TD (BR 605), der auch ohne Oberleitung überall im Netz testen kann."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_3neo",
            seriesCode: "BR 408",
            commercialName: "ICE 3neo",
            designation: "Siemens Velaro MS",
            rarity: .rare,
            category: .highSpeed,
            overviewDescription: "Neueste Viersystem-Weiterentwicklung der Siemens-Velaro-Plattform (15 kV / 25 kV AC, 1,5 kV / 3 kV DC) mit mobilfunkdurchlässigen Scheiben und neuem Innendesign.",
            assetName: "ice_3neo",
            maxSpeedKmH: 320,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2022,
            regions: ["Bundesweit", "Westdeutschland / Benelux", "Süddeutschland"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE 3neo", "408", "Velaro MS", "Siemens", "320", "Fernverkehr"],
            galleryAssetNames: ["ice_3neo", "ice_3neo_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "window.shade.closed", title: "Laser-Scheiben & schwarzes Band", description: "Feines Raster in den Fensterscheiben für besseren Mobilfunkempfang und tiefschwarzes Fensterband."),
                SpotterFeature(icon: "figure.roll", title: "10 Einstiegstüren pro Seite", description: "Zwei zusätzliche Türen gegenüber dem BR 407 sowie integrierter Rollstuhllift."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_3_velaro",
            seriesCode: "BR 407",
            commercialName: "ICE 3 (Velaro D)",
            designation: "Mehrsystem-Sprinter",
            rarity: .uncommon,
            category: .highSpeed,
            overviewDescription: "Viersystem-Hochgeschwindigkeitszug von Siemens für den internationalen Fernverkehr nach Frankreich und Belgien.",
            assetName: "ice_3_velaro",
            maxSpeedKmH: 320,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2013,
            regions: ["Bundesweit", "Rhein-Main / Südwest", "Frankreich / Belgien"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["Velaro D", "407", "ICE 3", "Mehrsystem", "Paris", "Brüssel", "320"],
            galleryAssetNames: ["ice_3_velaro", "ice_407_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "shield.lefthalf.filled", title: "Durchgehender Dachbuckel", description: "Markant erhöhte, aerodynamische Dachverkleidung über die gesamte Zuglänge."),
                SpotterFeature(icon: "window.ceiling", title: "Separate Führerstandstür", description: "Eigene Außentür zum Führerstand und steilere, bulligere Velaro-Kopfform als beim BR 403."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_3",
            seriesCode: "BR 403",
            commercialName: "ICE 3 (1./2. Bauserie)",
            designation: "Der Ur-Sprinter",
            rarity: .uncommon,
            category: .highSpeed,
            overviewDescription: "Die Design-Ikone der Schnellfahrstrecke Köln–Rhein/Main mit Unterflurantrieb und Panorama-Lounge direkt hinter dem Führerstand.",
            assetName: "ice_3_sfs",
            maxSpeedKmH: 330,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Bombardier",
            builtFromYear: 2000,
            regions: ["Bundesweit", "Köln–Rhein/Main", "Süddeutschland"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE 3", "403", "KRM", "Lounge", "330", "Sprinter"],
            galleryAssetNames: ["ice_3_sfs", "ice_3_lounge", "ice_3_velaro"],
            spotterFeatures: [
                SpotterFeature(icon: "speedometer", title: "Unterflur-Triebzug", description: "Keine Triebköpfe: Die Technik verteilt sich unter dem gesamten 8-teiligen Zug."),
                SpotterFeature(icon: "eye.fill", title: "Panorama-Lounge", description: "Sitzplätze direkt hinter dem Lokführer mit freier Sicht durch die Frontscheibe auf die Strecke."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_3m",
            seriesCode: "BR 406",
            commercialName: "ICE 3M",
            designation: "Mehrsystem-Pionier",
            rarity: .uncommon,
            category: .highSpeed,
            overviewDescription: "Erste internationale Mehrsystem-Variante des ICE 3 mit sechs Dachstromabnehmern für vier europäische Bahnstromsysteme.",
            assetName: "ice_3m_multi",
            maxSpeedKmH: 320,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Bombardier",
            builtFromYear: 2000,
            regions: ["Westdeutschland", "Rhein-Main", "Benelux / Frankreich"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE 3M", "406", "Mehrsystem", "Stromabnehmer", "Amsterdam", "Brüssel", "Paris"],
            galleryAssetNames: ["ice_3m_multi", "ice_3_sfs", "ice_3_lounge"],
            spotterFeatures: [
                SpotterFeature(icon: "bolt.fill", title: "Sechs Dachstromabnehmer", description: "Ausgerüstet für vier Stromsysteme (DE/AT/CH, FR, BE, NL) auf den Mittelwagen."),
                SpotterFeature(icon: "flag.fill", title: "Internationaler Pionier", description: "Äußerlich fast baugleich zum BR 403, aber an den zusätzlichen Stromabnehmern auf dem Dach erkennbar."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_4",
            seriesCode: "BR 412",
            commercialName: "ICE 4 (12-Teiler)",
            designation: "Rückgrat des Fernverkehrs",
            rarity: .common,
            category: .highSpeed,
            overviewDescription: "Das moderne Arbeitspferd im DB-Fernverkehr von Siemens mit modularem Powercar-Konzept und 28 Meter langen Großraumwagen.",
            assetName: "ice_4",
            maxSpeedKmH: 265,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility / Bombardier",
            builtFromYear: 2017,
            regions: ["Bundesweit (ICE-Netz)"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE 4", "412", "12-Teiler", "Powercar", "Fernverkehr", "265"],
            galleryAssetNames: ["ice_4", "ice_4_front", "ice_4_altengronau", "ice_4_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "diamond.fill", title: "Kantige ICE-4-Kopfform", description: "Markante Front mit schmalem roten Zierstreifen oberhalb der Führerstandsscheibe."),
                SpotterFeature(icon: "ruler.fill", title: "28-Meter-Großraumwagen", description: "Ungewöhnlich lange Wagenkästen mit außenliegenden Trittstufen an den Türen."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_4_xxl",
            seriesCode: "BR 412 (XXL)",
            commercialName: "ICE 4 XXL (13-Teiler)",
            designation: "374-Meter-Kapazitätsriese",
            rarity: .rare,
            category: .highSpeed,
            overviewDescription: "Längster Triebzug im DB-Netz (BR 412.4) mit 13 Wagen und 918 Sitzplätzen auf hochfrequentierten Nord-Süd-Magistralen.",
            assetName: "ice_4_altengronau",
            maxSpeedKmH: 265,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility / Bombardier",
            builtFromYear: 2021,
            regions: ["Bundesweit (Nord-Süd-Magistralen)", "Schweiz (Basel/Zürich/Interlaken)"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE 4 XXL", "XXL", "13-Teiler", "412.4", "94xx", "374", "412"],
            galleryAssetNames: ["ice_4_altengronau", "ice_4", "ice_4_front", "ice_4_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "ruler.fill", title: "374 Meter (13 Wagen)", description: "Füllt selbst längste Fernbahnsteige komplett aus – erkennbar an Wagen 11, 12 und 14."),
                SpotterFeature(icon: "number", title: "Triebzugnummern 94xx", description: "Außen am Bug mit einer vierstelligen Tz-Nummer ab 9401 (BR 412.4) gekennzeichnet."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_4_k7",
            seriesCode: "BR 412 (K7)",
            commercialName: "ICE 4 (7-Teiler)",
            designation: "Kurzzug / Flügelzug",
            rarity: .uncommon,
            category: .highSpeed,
            overviewDescription: "Kompakte 7-Wagen-Ausführung (BR 412.2) des ICE 4 für bis zu 250 km/h, oft in Doppeltraktion oder auf Tagesrandlinien unterwegs.",
            assetName: "ice_4_front",
            maxSpeedKmH: 250,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility / Bombardier",
            builtFromYear: 2020,
            regions: ["Bundesweit", "NRW / Berlin", "Süddeutschland"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE 4 K7", "K7", "7-Teiler", "412.2", "92xx", "Flügelzug", "412"],
            galleryAssetNames: ["ice_4_front", "ice_4", "ice_4_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "scissors", title: "Kompakter 7-Teiler (200 m)", description: "Deutlich kürzere Garnitur mit nur einem 1.-Klasse-Endwagen, oft in Doppeltraktion gekuppelt."),
                SpotterFeature(icon: "speedometer", title: "250 km/h (BR 412.2)", description: "Trägt außen Triebzugnummern im 92xx-Bereich und ist für 250 km/h zugelassen."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_t_7",
            seriesCode: "BR 411",
            commercialName: "ICE T (7-Teiler)",
            designation: "Elektrischer Neigezug",
            rarity: .rare,
            category: .highSpeed,
            overviewDescription: "Mit aktiver Neigetechnik ausgestatteter ICE für kurvenreiche Strecken in Mitteldeutschland und nach Österreich.",
            assetName: "ice_t",
            maxSpeedKmH: 230,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Bombardier / Fiat",
            builtFromYear: 1999,
            regions: ["Mitteldeutschland", "Bayern / Hessen", "Österreich (Wien)"],
            operators: ["DB Fernverkehr", "ÖBB (Kooperation)"],
            searchKeywords: ["ICE T", "411", "Neigezug", "Neigetechnik", "7-Teiler", "Wien"],
            galleryAssetNames: ["ice_t", "ice_3_lounge"],
            spotterFeatures: [
                SpotterFeature(icon: "arrow.left.and.right", title: "Neigetechnik-Wagenkasten", description: "Nach oben hin leicht verjüngter Querschnitt, der sich in Kurven um bis zu 8 Grad neigt."),
                SpotterFeature(icon: "wind", title: "Steile Frontpartie", description: "Kürzere, steilere Nase als beim ICE 3 mit einem einzigen zentralen Scheibenwischer."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_t_5",
            seriesCode: "BR 415",
            commercialName: "ICE T (5-Teiler)",
            designation: "Kurzer Neigezug",
            rarity: .rare,
            category: .highSpeed,
            overviewDescription: "Kürzere 5-Wagen-Variante des ICE T mit Neigetechnik für schnelle Verbindungen auf bogenreichen Hauptbahnen.",
            assetName: "ice_t",
            maxSpeedKmH: 230,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Bombardier / Fiat",
            builtFromYear: 1999,
            regions: ["Mitteldeutschland", "Ostdeutschland", "Süddeutschland"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE T", "415", "Neigezug", "5-Teiler", "Kurzzug"],
            galleryAssetNames: ["ice_t", "ice_3_lounge"],
            spotterFeatures: [
                SpotterFeature(icon: "arrow.left.and.right", title: "Neigetechnik-Wagenkasten", description: "Nach oben hin leicht verjüngter Querschnitt, der sich in Kurven um bis zu 8 Grad neigt."),
                SpotterFeature(icon: "ruler", title: "Kompakter 5-Teiler", description: "Mit nur fünf Wagen deutlich kürzer als die BR 411, oft in Doppeltraktion im Einsatz."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_1",
            seriesCode: "BR 401",
            commercialName: "ICE 1 (LDV)",
            designation: "Der Ur-ICE mit Buckelspeisewagen",
            rarity: .uncommon,
            category: .highSpeed,
            overviewDescription: "Der Klassiker von 1991 mit zwei Triebköpfen und dem berühmten erhöhten Bordrestaurant, modernisiert als 9-Wagen-Zug.",
            assetName: "ice_1",
            maxSpeedKmH: 280,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / AEG / Krauss-Maffei",
            builtFromYear: 1991,
            regions: ["Bundesweit (Nord-Süd-Achsen)", "Schweiz"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE 1", "401", "LDV", "Buckelspeisewagen", "Triebkopf", "Ur-ICE"],
            galleryAssetNames: ["ice_1", "ice_1_powerhead", "ice_1_restaurant", "ice_1_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "arrow.forward.to.line", title: "Zwei Triebköpfe", description: "Klassische Lokomotiv-Triebköpfe ohne Fahrgastfenster an beiden Zugenden mit mittigem DB-Logo."),
                SpotterFeature(icon: "building.2.crop.none", title: "Buckelspeisewagen", description: "Das Bordrestaurant in der Zugmitte überragt mit seinem erhöhten Dach alle anderen Wagen."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_2",
            seriesCode: "BR 402",
            commercialName: "ICE 2",
            designation: "Halbzug mit Steuerwagen",
            rarity: .uncommon,
            category: .highSpeed,
            overviewDescription: "Die 2. ICE-Generation mit einem Triebkopf und einem Steuerwagen (808), konzipiert für das Flügelzugkonzept.",
            assetName: "ice_2",
            maxSpeedKmH: 280,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Adtranz / DWA",
            builtFromYear: 1996,
            regions: ["West–Ost (NRW–Berlin)", "Norddeutschland", "Süddeutschland"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE 2", "402", "808", "Steuerwagen", "Flügelzug", "Bugklappe"],
            galleryAssetNames: ["ice_2", "ice_2_cab", "ice_2_front"],
            spotterFeatures: [
                SpotterFeature(icon: "arrow.triangle.pull", title: "Triebkopf + Steuerwagen", description: "Ein Ende besitzt einen Triebkopf (402), das andere einen Steuerwagen (808) mit Fahrgasttüren."),
                SpotterFeature(icon: "link", title: "Flügelzug-Bugklappe", description: "Glatte, zweiteilige Bugklappe für schnelles Kuppeln zweier Halbzüge."),
            ]
        ),
        TrainCatalogEntry(
            id: "ice_l",
            seriesCode: "BR 105",
            commercialName: "ICE L",
            designation: "Talgo 230 Niederflur",
            rarity: .rare,
            category: .highSpeed,
            overviewDescription: "Neueste Generation stufenloser Fernverkehrszüge von Talgo mit Einzelrad-Fahrwerken, Steuerwagen und Mehrsystemlok BR 105.",
            assetName: "ice_l_cab",
            maxSpeedKmH: 230,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Talgo",
            builtFromYear: 2024,
            regions: ["Norddeutschland / Berlin", "Westdeutschland", "Urlaubsstrecken (Sylt/Alpen)"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["ICE L", "Talgo", "Talgo 230", "105", "BR 105", "Niederflur", "barrierefrei"],
            galleryAssetNames: ["ice_l_cab", "ice_l", "ice_l_side", "ice_l_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "figure.roll", title: "Stufenloser 76-cm-Einstieg", description: "Durchgehend ebenerdiger Einstieg ohne Treppenstufen an Standardbahnsteigen."),
                SpotterFeature(icon: "circle.grid.2x1.fill", title: "Kurze Talgo-Gliederwagen", description: "Charakteristisch kurze 13-Meter-Wagen mit Einzelrad-Fahrwerken und Talgo-Lok BR 105."),
            ]
        ),
        TrainCatalogEntry(
            id: "sbb_giruno",
            seriesCode: "RABe 501",
            commercialName: "SBB Giruno",
            designation: "Stadler SMILE (EC 250)",
            rarity: .rare,
            category: .highSpeed,
            overviewDescription: "Elfteiliger Schweizer Hochgeschwindigkeits-Niederflurtriebzug von Stadler Rail für den alpenquerenden Verkehr zwischen Deutschland, der Schweiz und Italien.",
            assetName: "sbb_giruno_zurich",
            maxSpeedKmH: 250,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Stadler Rail",
            builtFromYear: 2019,
            regions: ["Schweiz (Gotthard)", "Südwestdeutschland / Rhein-Achse", "Italien"],
            operators: ["SBB", "DB Fernverkehr (Kooperation)"],
            searchKeywords: ["Giruno", "SBB", "RABe 501", "501", "SMILE", "Stadler", "EC 250", "Schweiz"],
            galleryAssetNames: ["sbb_giruno_zurich", "sbb_giruno"],
            spotterFeatures: [
                SpotterFeature(icon: "plus.square.fill", title: "Schweizer SBB-Design", description: "Rot-weiß-schwarze Kopfform mit Schweizer Kreuz an der Front und vier Stromabnehmern."),
                SpotterFeature(icon: "figure.walk", title: "Zwei Einstiegshöhen", description: "Besitzt separate Niederflurtüren für 55 cm (CH/IT) und 76 cm (DE) Bahnsteighöhe."),
            ]
        ),
        TrainCatalogEntry(
            id: "oebb_railjet",
            seriesCode: "RJ / BR 1116",
            commercialName: "ÖBB Railjet",
            designation: "Taurus & Viaggio Comfort",
            rarity: .uncommon,
            category: .highSpeed,
            overviewDescription: "Hochgeschwindigkeits-Wendezug der Österreichischen Bundesbahnen (Siemens Viaggio Comfort & Rh 1116 „Taurus“) im DACH-Fernverkehr.",
            assetName: "oebb_railjet",
            maxSpeedKmH: 230,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2008,
            regions: ["Österreich", "Süddeutschland (München)", "Schweiz / Tschechien / Ungarn"],
            operators: ["ÖBB", "ČD", "DB Fernverkehr (Kooperation)"],
            searchKeywords: ["Railjet", "RJ", "ÖBB", "Taurus", "1116", "Viaggio", "Tonleiter"],
            galleryAssetNames: ["oebb_railjet", "oebb_railjet_taurus"],
            spotterFeatures: [
                SpotterFeature(icon: "music.note", title: "Taurus-Tonleiter beim Anfahren", description: "Die Lokomotive Rh 1116 erzeugt beim Anfahren eine weltberühmte akustische Tonleiter."),
                SpotterFeature(icon: "paintbrush.fill", title: "Rubinrot-Anthrazit", description: "Durchgängiges Design von der Taurus-Lok bis zum aerodynamischen Steuerwagen."),
            ]
        ),
        TrainCatalogEntry(
            id: "br_193_vectron",
            seriesCode: "BR 193",
            commercialName: "Siemens Vectron",
            designation: "Europas Universallokomotive",
            rarity: .common,
            category: .highSpeed,
            overviewDescription: "Moderne Mehrsystem-Elektrolokomotive von Siemens Mobility vor internationalen EuroCity-, Nacht- und Güterzügen im gesamten DACH-Raum.",
            assetName: "br_193_vectron",
            maxSpeedKmH: 200,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2010,
            regions: ["Bundesweit & Europa (DACH / EU)"],
            operators: ["DB", "ÖBB", "SBB Cargo", "diverse EVU"],
            searchKeywords: ["Vectron", "193", "BR 193", "Siemens", "Mehrsystem", "EuroCity", "Kiemen"],
            galleryAssetNames: ["br_193_vectron", "br_193_vectron_dresden"],
            spotterFeatures: [
                SpotterFeature(icon: "line.3.horizontal", title: "Charakteristische Front-Kiemen", description: "Drei horizontale Sicken („Kiemen“) links und rechts neben dem Frontlogo."),
                SpotterFeature(icon: "bolt.horizontal.fill", title: "Mehrsystem-Dachgarten", description: "Bis zu vier Stromabnehmer für den Einsatz von Skandinavien über DACH bis Italien und den Balkan."),
            ]
        ),
        TrainCatalogEntry(
            id: "ic1_br101",
            seriesCode: "BR 101",
            commercialName: "Intercity 1 (BR 101)",
            designation: "Drehstrom-Schnellzuglok",
            rarity: .uncommon,
            category: .highSpeed,
            overviewDescription: "Die legendäre Hochleistungs-Schnellzuglokomotive von Adtranz vor klassischen Intercity- und EuroCity-Wagengarnituren.",
            assetName: "br_101",
            maxSpeedKmH: 220,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Adtranz",
            builtFromYear: 1996,
            regions: ["Bundesweit (Intercity-Netz)"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["IC 1", "IC1", "Intercity", "101", "BR 101", "Adtranz", "Schnellzuglok"],
            galleryAssetNames: ["br_101", "br_101_cab"],
            spotterFeatures: [
                SpotterFeature(icon: "cube.fill", title: "Abgeschrägte Drehstrom-Front", description: "Kräftige vierachsige Schnellzuglokomotive mit glatten Seitenwänden vor klassischen IC-Wagen."),
                SpotterFeature(icon: "antenna.radiowaves.left.and.right", title: "Schraubenkupplung & Puffer", description: "Klassische Zug- und Stoßeinrichtung an beiden Führerständen."),
            ]
        ),
        TrainCatalogEntry(
            id: "ic2_twindexx",
            seriesCode: "BR 146.5 / 147.5",
            commercialName: "Intercity 2 (Twindexx)",
            designation: "Doppelstock-Wendezug",
            rarity: .common,
            category: .highSpeed,
            overviewDescription: "Weiß lackierter Bombardier-Doppelstock-Wendezug im Fernverkehrsdesign mit TRAXX-Lokomotive und Steuerwagen.",
            assetName: "ic2_twindexx_cab",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Bombardier Transportation",
            builtFromYear: 2015,
            regions: ["Bundesweit (IC2-Linien)"],
            operators: ["DB Fernverkehr"],
            searchKeywords: ["IC 2", "IC2", "Intercity 2", "Twindexx", "146.5", "147.5", "Doppelstock", "weiß"],
            galleryAssetNames: ["ic2_twindexx_cab"],
            spotterFeatures: [
                SpotterFeature(icon: "arrow.up.and.down", title: "Weißer Doppelstock-Wendezug", description: "Fünfteilige Doppelstockgarnitur im weißen ICE-Farbschema, geschoben/gezogen von BR 146.5 oder 147.5."),
                SpotterFeature(icon: "arrow.up.left.and.down.right.magnifyingglass", title: "Panoramablick im Oberdeck", description: "Große Fenster im Obergeschoss bieten weite Sicht über Lärmschutzwände."),
            ]
        ),
        TrainCatalogEntry(
            id: "ic2_kiss",
            seriesCode: "BR 4110",
            commercialName: "Intercity 2 (KISS)",
            designation: "Stadler Dosto-Triebzug",
            rarity: .rare,
            category: .highSpeed,
            overviewDescription: "Spurtschneller Doppelstock-Triebzug von Stadler Rail für 200 km/h mit markanter Front und hohem Reisekomfort.",
            assetName: "ic2_kiss",
            maxSpeedKmH: 200,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Stadler Rail",
            builtFromYear: 2011,
            regions: ["Ost-/Norddeutschland (Rostock–Berlin–Dresden)", "Süddeutschland / Österreich"],
            operators: ["DB Fernverkehr (zuvor Westbahn)"],
            searchKeywords: ["IC 2", "KISS", "4110", "4010", "Stadler", "Doppelstock", "200"],
            galleryAssetNames: ["ic2_kiss", "ic2_kiss_front", "ic2_kiss_wien"],
            spotterFeatures: [
                SpotterFeature(icon: "bolt.fill", title: "Stadler-KISS-Kopfform", description: "Doppelstock-Triebzug (ohne separate Lok) mit dynamisch geschwungener Schweizer Front."),
                SpotterFeature(icon: "hare.fill", title: "Spurtstarker 200-km/h-Dosto", description: "Angetriebene Drehgestelle unter den Endwagen sorgen für hohe Beschleunigung."),
            ]
        ),
        TrainCatalogEntry(
            id: "oebb_nightjet",
            seriesCode: "Nightjet Viaggio",
            commercialName: "ÖBB Nightjet (NextGen)",
            designation: "Siemens Viaggio Next Level",
            rarity: .rare,
            category: .highSpeed,
            overviewDescription: "Siebenteilige Nachtzug-Generation von Siemens mit Steuerwagen, barrierefreiem Einstieg und innovativen Mini-Cabins.",
            assetName: "nightjet_cab",
            maxSpeedKmH: 230,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2023,
            regions: ["Österreich", "Deutschland (Nachtzug-Korridore)", "Schweiz / Italien / Benelux"],
            operators: ["ÖBB"],
            searchKeywords: ["Nightjet", "NJ", "Viaggio", "Mini-Cabin", "Nachtzug", "ÖBB", "NextGen"],
            galleryAssetNames: ["nightjet_cab", "nightjet_viaggio", "nightjet_minicabin"],
            spotterFeatures: [
                SpotterFeature(icon: "moon.stars.fill", title: "Nachtblaues Sternendesign", description: "Dunkelblaue Lackierung mit feinem Sternenhimmel-Dekor und roter Kontrastlinie."),
                SpotterFeature(icon: "bed.double.fill", title: "Versetzte Mini-Cabin-Fenster", description: "Am Liegewagen sind die zweistöckig versetzten Fenster der Einzel-Schlafkapseln erkennbar."),
            ]
        ),
        TrainCatalogEntry(
            id: "desiro_hc",
            seriesCode: "BR 462",
            commercialName: "Siemens Desiro HC",
            designation: "High Capacity (z. B. RRX)",
            rarity: .uncommon,
            category: .regional,
            overviewDescription: "Teil-Doppelstocktriebzug von Siemens mit einstöckigen angetriebenen Endwagen und doppelstöckigen Mittelwagen (u. a. RRX, Franken-Thüringen-Express, Rheintalbahn).",
            assetName: "desiro_hc",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2018,
            regions: ["NRW (RRX)", "Baden-Württemberg (Rheintal)", "Bayern / Franken", "Brandenburg"],
            operators: ["National Express", "DB Regio", "ODEG"],
            searchKeywords: ["Desiro HC", "RRX", "462", "Siemens", "Doppelstock", "Hybrid"],
            galleryAssetNames: ["desiro_hc", "desiro_hc_hybrid", "desiro_hc_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "arrow.up.arrow.down.square", title: "Einstöckig außen, Dosto innen", description: "Markantes Hybrid-Profil: Die beiden angetriebenen Endwagen sind einstöckig, die Mittelwagen doppelstöckig."),
                SpotterFeature(icon: "lightbulb.fill", title: "Schräge LED-Scheinwerfer", description: "Typisches Siemens-Desiro-Gesicht mit großer Zielanzeige hinter der Frontscheibe."),
            ]
        ),
        TrainCatalogEntry(
            id: "talent_2",
            seriesCode: "BR 442",
            commercialName: "Talent 2",
            designation: "„Hamsterbacke“",
            rarity: .common,
            category: .regional,
            overviewDescription: "Weitverbreiteter elektrischer Regional- und S-Bahn-Triebzug von Bombardier mit charakteristischer gewölbter Kopfform.",
            assetName: "talent_2",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Bombardier Transportation",
            builtFromYear: 2008,
            regions: ["Bundesweit (Regional- & S-Bahn-Netze)"],
            operators: ["DB Regio", "Abellio", "SWEG / diverse EVU"],
            searchKeywords: ["Talent 2", "Hamsterbacke", "442", "1442", "Bombardier", "Regional"],
            galleryAssetNames: ["talent_2", "talent_2_front", "talent_2_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "face.smiling", title: "„Hamsterbacken“-Wölbung", description: "Kräftig nach außen gewölbte Seitenpartien an der Front gaben ihm seinen berühmten Spitznamen."),
                SpotterFeature(icon: "arrow.down.to.line", title: "Jakobs-Drehgestelle", description: "Wagenkästen liegen an den Übergängen gemeinsam auf einem Drehgestell auf."),
            ]
        ),
        TrainCatalogEntry(
            id: "flirt_3",
            seriesCode: "BR 1428 / 1429",
            commercialName: "Stadler FLIRT 3",
            designation: "Flinker Leichter Regionaltriebzug",
            rarity: .common,
            category: .regional,
            overviewDescription: "Spurtschneller elektrischer Niederflurtriebzug von Stadler Rail (auch als BR 429 / 1430 / FLIRT 3 XL) im Regionalexpress- und S-Bahn-Dienst.",
            assetName: "flirt_3",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Stadler Rail",
            builtFromYear: 2013,
            regions: ["Bundesweit (u. a. SÜWEX, NRW, Norddeutschland)"],
            operators: ["DB Regio", "Go-Ahead / Arverio", "NordWestBahn", "diverse EVU"],
            searchKeywords: ["FLIRT", "FLIRT 3", "1428", "1429", "429", "1430", "SÜWEX", "Stadler"],
            galleryAssetNames: ["flirt_3", "flirt_3_front", "flirt_3_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "windshield.front.and.heat.waves", title: "Kantige Stadler-Front", description: "Steile, aerodynamische Frontscheibe mit tief sitzenden LED-Scheinwerfern."),
                SpotterFeature(icon: "tram.fill", title: "Große Panoramafenster", description: "Durchgehend helle Niederflur-Großräume mit stufenlosen Wagenübergängen."),
            ]
        ),
        TrainCatalogEntry(
            id: "mireo",
            seriesCode: "BR 463",
            commercialName: "Siemens Mireo",
            designation: "Leichtbau-Regionaltriebzug",
            rarity: .uncommon,
            category: .regional,
            overviewDescription: "Energieeffizienter Leichtbau-Triebzug von Siemens in Aluminium-Integralbauweise für Regional- und S-Bahn-Netze.",
            assetName: "mireo",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2020,
            regions: ["Baden-Württemberg", "Südwestdeutschland", "Ostdeutschland / Bayern"],
            operators: ["DB Regio", "Arverio", "ODEG"],
            searchKeywords: ["Mireo", "463", "Siemens", "bwegt", "Leichtbau", "Regional"],
            galleryAssetNames: ["mireo", "mireo_front", "mireo_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "leaf.fill", title: "Scharf geschnittene Leichtbau-Nase", description: "Markante horizontale Bügelfalte an der Front mit schmalen LED-Lichtleisten."),
                SpotterFeature(icon: "bolt.batteryblock.fill", title: "Plattform-Familie", description: "Dient auch als Basis für die Batterie- (Plus B, BR 563) und Wasserstoff-Varianten (Plus H)."),
            ]
        ),
        TrainCatalogEntry(
            id: "twindexx_regio",
            seriesCode: "BR 445 / 446",
            commercialName: "Twindexx Vario (Regio)",
            designation: "Doppelstock-Triebzug",
            rarity: .common,
            category: .regional,
            overviewDescription: "Verkehrsroter oder im Landesdesign lackierter Doppelstock-Triebzug mit angetriebenen Endwagen für aufkommensstarke Regionallinien.",
            assetName: "twindexx_vario",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Bombardier Transportation",
            builtFromYear: 2015,
            regions: ["Schleswig-Holstein", "Bayern", "Hessen / Rhein-Main", "Baden-Württemberg"],
            operators: ["DB Regio"],
            searchKeywords: ["Twindexx", "Vario", "445", "446", "Doppelstock", "Dosto", "Triebzug"],
            galleryAssetNames: ["twindexx_vario", "twindexx_regio_cab"],
            spotterFeatures: [
                SpotterFeature(icon: "arrow.up.and.down", title: "Angetriebene Dosto-Endwagen", description: "Doppelstockzug ohne Lokomotive: Die Endwagen (BR 445/446) besitzen eigene Dachstromabnehmer und Motoren."),
                SpotterFeature(icon: "person.3.fill", title: "Hohe Pendlerkapazität", description: "Durchgehend doppelstöckiger Zugverband im Verkehrsrot oder Landesdesign."),
            ]
        ),
        TrainCatalogEntry(
            id: "coradia_continental",
            seriesCode: "BR 1440",
            commercialName: "Coradia Continental",
            designation: "„Grinsekatze“ (Alstom)",
            rarity: .common,
            category: .regional,
            overviewDescription: "Elektrischer Niederflur-Triebzug von Alstom mit markanter Scheinwerferpartie und Dach-Antriebstechnik für S-Bahn- und Regionalnetze.",
            assetName: "coradia_continental",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Alstom",
            builtFromYear: 2008,
            regions: ["NRW", "Sachsen", "Bayern", "Niedersachsen / Hessen"],
            operators: ["DB Regio", "MRB", "Hessische Landesbahn", "ENNO"],
            searchKeywords: ["Coradia Continental", "Grinsekatze", "1440", "440", "Alstom"],
            galleryAssetNames: ["coradia_continental", "coradia_continental_front"],
            spotterFeatures: [
                SpotterFeature(icon: "face.smiling.inverse", title: "„Grinsekatze“-Front", description: "Die geschwungene Scheinwerfer- und Kühlerpartie der neueren Bauserie erinnert an ein breites Lächeln."),
                SpotterFeature(icon: "arrow.up.to.line", title: "Dach-Technikcontainer", description: "Fast die gesamte Antriebs- und Klimatechnik sitzt auf dem Dach für durchgehenden Niederflurboden."),
            ]
        ),
        TrainCatalogEntry(
            id: "coradia_lint",
            seriesCode: "BR 622 / 648",
            commercialName: "Coradia LINT",
            designation: "Diesel-Regionaltriebwagen",
            rarity: .common,
            category: .regional,
            overviewDescription: "Bewährter Dieseltriebwagen von Alstom (LINT 27 / 41 / 54 / 81) für nicht elektrifizierte Regional- und Nebenbahnen.",
            assetName: "coradia_lint",
            maxSpeedKmH: 140,
            propulsion: .diesel,
            isDieselMultipleUnit: true,
            manufacturer: "Alstom",
            builtFromYear: 1999,
            regions: ["Bundesweit (Neben- & Regionalstrecken)"],
            operators: ["DB Regio", "erixx", "vareo", "NordWestBahn", "diverse EVU"],
            searchKeywords: ["LINT", "Coradia LINT", "622", "623", "648", "640", "Diesel", "Alstom"],
            galleryAssetNames: ["coradia_lint", "coradia_lint_front", "coradia_lint_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "engine.combustion", title: "Unterflur-Dieselmotoren", description: "Markantes Dieselgeräusch beim Beschleunigen auf nicht elektrifizierten Strecken."),
                SpotterFeature(icon: "car.side.fill", title: "Kompakter 1- bis 3-Teiler", description: "Niederflur-Einstiegsbereich zwischen den Drehgestellen und große Seitenfenster."),
            ]
        ),
        TrainCatalogEntry(
            id: "et_425",
            seriesCode: "BR 425",
            commercialName: "ET 425",
            designation: "„Quietschie“",
            rarity: .common,
            category: .regional,
            overviewDescription: "Klassischer Elektrotriebzug mit Jakobs-Drehgestellen und markantem Stromrichter-Klang im Regional- und S-Bahn-Verkehr.",
            assetName: "et_425",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens / Bombardier / Alstom",
            builtFromYear: 1999,
            regions: ["NRW", "Rhein-Neckar", "Niedersachsen", "Baden-Württemberg"],
            operators: ["DB Regio"],
            searchKeywords: ["ET 425", "425", "Quietschie", "424", "426", "Regionalbahn"],
            galleryAssetNames: ["et_425", "et_425_front", "et_425_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "speaker.wave.3.fill", title: "Unverwechselbares „Quietschie“-Heulen", description: "Charakteristisches elektronisches Anfahr- und Bremsgeräusch der Stromrichter."),
                SpotterFeature(icon: "rectangle.portrait.split.2x1", title: "Zwei Türen pro Wagenseite", description: "Optisch eng verwandt mit der BR 423, aber mit nur zwei Türen je Wagen und Trittstufen für Regionalbahnsteige."),
            ]
        ),
        TrainCatalogEntry(
            id: "desiro_classic_642",
            seriesCode: "BR 642",
            commercialName: "Siemens Desiro Classic",
            designation: "Diesel-Gelenktriebwagen",
            rarity: .common,
            category: .regional,
            overviewDescription: "Zweiteiliger Niederflur-Dieseltriebzug von Siemens mit Jakobs-Drehgestell, weit verbreitet auf ländlichen Regional- und Nebenbahnen.",
            assetName: "desiro_classic_642",
            maxSpeedKmH: 120,
            propulsion: .diesel,
            isDieselMultipleUnit: true,
            manufacturer: "Siemens",
            builtFromYear: 1999,
            regions: ["Sachsen / Thüringen", "Bayern", "Rheinland-Pfalz / Hessen", "Norddeutschland"],
            operators: ["DB Regio", "Erzgebirgsbahn", "Vogtlandbahn", "diverse EVU"],
            searchKeywords: ["Desiro Classic", "Desiro", "642", "BR 642", "Diesel", "Siemens", "Nebenbahn"],
            galleryAssetNames: ["desiro_classic_642", "desiro_classic_642_front"],
            spotterFeatures: [
                SpotterFeature(icon: "windshield.front.and.heat.waves", title: "Stark gewölbte Frontscheibe", description: "Markant abgerundete, große Panoramafront mit mittigem Zielanzeiger über der Kupplung."),
                SpotterFeature(icon: "engine.combustion", title: "Zweiteiliger Diesel-Gelenkzug", description: "Typisch zwei Wagen auf einem gemeinsamen Jakobs-Drehgestell mit Dach-Abgasanlage."),
            ]
        ),
        TrainCatalogEntry(
            id: "regio_shuttle_650",
            seriesCode: "BR 650",
            commercialName: "Stadler Regio-Shuttle RS1",
            designation: "Trapezfenster-Klassiker",
            rarity: .common,
            category: .regional,
            overviewDescription: "Einteiliger Dieseltriebwagen mit den unverwechselbaren schrägen Trapezfenstern – seit Ende der 1990er Jahre ein Klassiker im Regionalverkehr.",
            assetName: "regio_shuttle_650",
            maxSpeedKmH: 120,
            propulsion: .diesel,
            isDieselMultipleUnit: true,
            manufacturer: "Adtranz / Stadler Rail",
            builtFromYear: 1996,
            regions: ["Baden-Württemberg", "Thüringen / Sachsen", "Bayern", "Brandenburg"],
            operators: ["DB Regio", "SWEG", "Erfurter Bahn", "Agilis", "ODEG", "diverse EVU"],
            searchKeywords: ["RS1", "Regio-Shuttle", "650", "BR 650", "Stadler", "Trapezfenster", "Diesel"],
            galleryAssetNames: ["regio_shuttle_650", "regio_shuttle_650_side"],
            spotterFeatures: [
                SpotterFeature(icon: "rectangle.on.rectangle.angled", title: "Trapezförmige Seitenfenster", description: "Das weltweit bekannteste Erkennungsmerkmal: Schräg abgeschnittene Streben verleihen dem Wagenkasten eine Fachwerk-Optik."),
                SpotterFeature(icon: "car.side.fill", title: "Kompakter Einzelwagen", description: "Kurzer einteiliger Triebwagen, der flexibel in Mehrfachtraktion bis zu vierfach gekuppelt fährt."),
            ]
        ),
        TrainCatalogEntry(
            id: "talent_643",
            seriesCode: "BR 643 / 644",
            commercialName: "Bombardier Talent",
            designation: "Ur-Talent (Diesel)",
            rarity: .uncommon,
            category: .regional,
            overviewDescription: "Erste Generation der Talent-Familie mit runder Frontmaske, zwei- oder dreiteilig für nicht elektrifizierte Regional- und Vorortstrecken.",
            assetName: "talent_643",
            maxSpeedKmH: 120,
            propulsion: .diesel,
            isDieselMultipleUnit: true,
            manufacturer: "Talbot / Bombardier",
            builtFromYear: 1996,
            regions: ["NRW", "Rheinland-Pfalz / Saarland", "Schleswig-Holstein / Niedersachsen"],
            operators: ["DB Regio", "Euregiobahn", "NordWestBahn", "diverse EVU"],
            searchKeywords: ["Talent", "643", "644", "BR 643", "BR 644", "Bombardier", "Talbot", "Diesel"],
            galleryAssetNames: ["talent_643", "talent_643_side"],
            spotterFeatures: [
                SpotterFeature(icon: "oval.fill", title: "Glatt abgerundete Nase", description: "Deutlich schlichtere, eiförmige Front ohne die seitlichen Backenwölbungen des neueren Talent 2."),
                SpotterFeature(icon: "arrow.down.to.line", title: "Niederflur & Jakobs-Drehgestelle", description: "Typisch stark abgerundeter Seitenquerschnitt mit schwarzem Fensterband."),
            ]
        ),
        TrainCatalogEntry(
            id: "dosto_br146",
            seriesCode: "BR 146 + Dosto",
            commercialName: "Doppelstockzug (BR 146)",
            designation: "Lokbespannter RE-Wendezug",
            rarity: .common,
            category: .regional,
            overviewDescription: "Der klassische lokbespannte Regionalexpress-Wendezug: eine TRAXX-Schnellzuglokomotive der Baureihe 146 mit vier bis sechs Doppelstockwagen.",
            assetName: "dosto_br146",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Bombardier Transportation",
            builtFromYear: 2001,
            regions: ["Bundesweit (RE-Linien)"],
            operators: ["DB Regio", "metronom", "diverse EVU"],
            searchKeywords: ["146", "BR 146", "Dosto", "Doppelstock", "Doppelstockzug", "TRAXX", "RE"],
            galleryAssetNames: ["dosto_br146", "dosto_br146_regio"],
            spotterFeatures: [
                SpotterFeature(icon: "tram.tunnel.fill", title: "Separate Lok BR 146", description: "Anders als Triebzüge (BR 445) zieht oder schiebt hier eine eigenständige Lokomotive mit Zugzielanzeiger über der Frontscheibe."),
                SpotterFeature(icon: "arrow.up.and.down", title: "Verkehrsrote Doppelstockwagen", description: "Lange Züge aus vier bis sechs zweistöckigen Wagen mit hoher Kapazität im Berufsverkehr."),
            ]
        ),
        TrainCatalogEntry(
            id: "stadler_kiss_regio",
            seriesCode: "BR 0445 (KISS)",
            commercialName: "Stadler KISS (Regio)",
            designation: "Regional-Doppelstocktriebzug",
            rarity: .uncommon,
            category: .regional,
            overviewDescription: "Spurtstarker Doppelstock-Elektrotriebzug von Stadler Rail im Regionalexpress-Verkehr, bekannt im grünen ODEG- oder blau-weißen NAH.SH-Design.",
            assetName: "stadler_kiss_regio",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Stadler Rail",
            builtFromYear: 2012,
            regions: ["Berlin / Brandenburg", "Schleswig-Holstein / Hamburg", "Niedersachsen / NRW"],
            operators: ["ODEG", "DB Regio (NAH.SH)", "WestfalenBahn"],
            searchKeywords: ["KISS", "Stadler KISS", "0445", "445", "ODEG", "NAH.SH", "Doppelstock", "Regio"],
            galleryAssetNames: ["stadler_kiss_regio", "stadler_kiss_regio_odeg"],
            spotterFeatures: [
                SpotterFeature(icon: "bolt.fill", title: "Steile, kantige Stadler-KISS-Nase", description: "Im Unterschied zum Twindexx (BR 445) sofort an der schräg angesetzten Stadler-Front und dem weißen Fensterband zu erkennen."),
                SpotterFeature(icon: "paintpalette.fill", title: "Markante Landesdesigns", description: "Häufig im grün-gelben ODEG-, türkis-blauen NAH.SH- oder blauen WestfalenBahn-Design unterwegs."),
            ]
        ),
        TrainCatalogEntry(
            id: "coradia_ilint",
            seriesCode: "BR 554",
            commercialName: "Alstom Coradia iLint",
            designation: "Wasserstoff-Brennstoffzellenzug",
            rarity: .rare,
            category: .regional,
            overviewDescription: "Weltweit erster Serien-Wasserstoffzug von Alstom (offizielle deutsche Baureihe 554 gemäß DB-Systemverbund/TLS-554). Er fährt lokal emissionsfrei mit Brennstoffzellen auf nicht elektrifizierten Strecken.",
            assetName: "coradia_ilint",
            maxSpeedKmH: 140,
            propulsion: .hydrogen,
            isDieselMultipleUnit: false,
            manufacturer: "Alstom",
            builtFromYear: 2018,
            regions: ["Niedersachsen (Elbe-Weser)", "Hessen (Taunus / RMV)"],
            operators: ["EVB", "Start Taunus (DB)"],
            searchKeywords: ["iLint", "Coradia iLint", "554", "BR 554", "Wasserstoff", "Hydrogen", "Brennstoffzelle", "Alstom"],
            galleryAssetNames: ["coradia_ilint", "coradia_ilint_side"],
            spotterFeatures: [
                SpotterFeature(icon: "drop.fill", title: "Wasserstoff-Dachaufbauten", description: "Auf dem Dach sitzen markante verkleidete Wasserstofftanks und Brennstoffzellen anstelle von Stromabnehmern."),
                SpotterFeature(icon: "sparkles", title: "Blaue Sonderlackierung", description: "Typischerweise in auffälligem Blau oder Blau-Weiß mit „Wasserstoff“- bzw. „iLint“-Aufschrift unterwegs."),
            ]
        ),
        TrainCatalogEntry(
            id: "mireo_plus_b",
            seriesCode: "BR 563",
            commercialName: "Siemens Mireo Plus B",
            designation: "Batterie-Hybridtriebzug",
            rarity: .rare,
            category: .regional,
            overviewDescription: "Batterie-elektrische Variante der Siemens-Mireo-Familie: Lädt unter der Oberleitung oder beim Bremsen und überbrückt oberleitungsfreie Abschnitte leise per Akku.",
            assetName: "mireo_plus_b",
            maxSpeedKmH: 160,
            propulsion: .battery,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2023,
            regions: ["Baden-Württemberg (Ortenau)", "Sachsen / Mitteldeutschland", "Ostdeutschland"],
            operators: ["SWEG", "DB Regio", "NEB"],
            searchKeywords: ["Mireo Plus B", "Plus B", "563", "BR 563", "Akku", "Batterie", "Siemens", "Ortenau"],
            galleryAssetNames: ["mireo_plus_b", "mireo_plus_b_front"],
            spotterFeatures: [
                SpotterFeature(icon: "battery.100.bolt", title: "Unterflur-Batteriecontainer", description: "Kräftige seitliche und Unterflur-Verkleidungen für die Lithium-Ionen-Akkus kombiniert mit einem Dachstromabnehmer."),
                SpotterFeature(icon: "leaf.fill", title: "Scharfe Mireo-Kopfform", description: "Äußerlich eng verwandt mit dem BR 463, aber an der Baureihennummer 563 und Akku-Hinweisen erkennbar."),
            ]
        ),
        TrainCatalogEntry(
            id: "flirt_akku",
            seriesCode: "BR 526",
            commercialName: "Stadler FLIRT Akku",
            designation: "Batterie-Regionaltriebzug",
            rarity: .rare,
            category: .regional,
            overviewDescription: "Zweiteiliger batterie-elektrischer Stadler FLIRT mit dachmontierten Hochleistungsakkus für lange oberleitungsfreie Regionalstrecken.",
            assetName: "flirt_akku",
            maxSpeedKmH: 140,
            propulsion: .battery,
            isDieselMultipleUnit: false,
            manufacturer: "Stadler Rail",
            builtFromYear: 2023,
            regions: ["Schleswig-Holstein", "Rheinland-Pfalz (Pfalz)", "NRW / Saarland"],
            operators: ["erixx Holstein", "NordBahn", "DB Regio"],
            searchKeywords: ["FLIRT Akku", "Akku", "Batterie", "526", "BR 526", "6526", "Stadler", "BEMU"],
            galleryAssetNames: ["flirt_akku", "flirt_akku_platform"],
            spotterFeatures: [
                SpotterFeature(icon: "battery.100.bolt", title: "Dach-Batteriemodule", description: "Erhöhte, markante Batteriepacks entlang des Daches unterscheiden ihn klar vom reinen Elektro-FLIRT 3."),
                SpotterFeature(icon: "bolt.fill", title: "Zweiteiler mit Stromabnehmer", description: "Kompakter 2-Teiler, der an Bahnhöfen und unter Oberleitung seine Akkus nachlädt."),
            ]
        ),
        TrainCatalogEntry(
            id: "br_628",
            seriesCode: "BR 628 / 928",
            commercialName: "BR 628 / 928",
            designation: "Nebenbahn-Legende",
            rarity: .rare,
            category: .regional,
            overviewDescription: "Der legendäre zweiteilige Dieseltriebwagen aus Motorwagen (BR 628) und Steuerwagen (BR 928) – jahrzehntelang Symbol der deutschen Nebenbahn.",
            assetName: "br_628_red",
            maxSpeedKmH: 120,
            propulsion: .diesel,
            isDieselMultipleUnit: true,
            manufacturer: "Düwag / Waggon Union / LHB",
            builtFromYear: 1974,
            regions: ["Rheinland-Pfalz / Pfalz", "Bayern (Allgäu/Niederbayern)", "Baden-Württemberg", "Norddeutschland"],
            operators: ["DB Regio", "Westfrankenbahn", "Südostbayernbahn", "diverse EVU"],
            searchKeywords: ["628", "928", "BR 628", "BR 928", "VT 628", "Nebenbahn", "Klassiker", "Diesel"],
            galleryAssetNames: ["br_628_red", "br_628"],
            spotterFeatures: [
                SpotterFeature(icon: "square.grid.2x2", title: "Klassische Rechteck-Front", description: "Kantige, schnörkellose Führerstandsfront mit großer geteilter Frontscheibe und runden Scheinwerfern."),
                SpotterFeature(icon: "clock.arrow.circlepath", title: "Motor- und Steuerwagen-Paar", description: "Besteht aus dem angetriebenen Triebwagen 628 und dem gekuppelten Steuerwagen 928."),
            ]
        ),
        TrainCatalogEntry(
            id: "desiro_ml_460",
            seriesCode: "BR 460",
            commercialName: "Siemens Desiro ML",
            designation: "Mainline (MittelrheinBahn)",
            rarity: .uncommon,
            category: .regional,
            overviewDescription: "Dreiteiliger elektrischer Regionaltriebzug von Siemens aus der Desiro-Mainline-Familie, in Deutschland vor allem durch die MittelrheinBahn bekannt.",
            assetName: "desiro_ml_460",
            maxSpeedKmH: 160,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Siemens Mobility",
            builtFromYear: 2008,
            regions: ["NRW / Rheinland-Pfalz (Mittelrheintal)"],
            operators: ["Trans Regio (MittelrheinBahn)"],
            searchKeywords: ["Desiro ML", "Mainline", "460", "BR 460", "MittelrheinBahn", "Trans Regio", "Siemens"],
            galleryAssetNames: ["desiro_ml_460", "desiro_ml_460_mainz"],
            spotterFeatures: [
                SpotterFeature(icon: "circle.grid.2x1", title: "Einzelwagen statt Jakobs-Drehgestell", description: "Im Gegensatz zu vielen modernen Triebzügen besitzt jeder Wagen zwei eigene Drehgestelle."),
                SpotterFeature(icon: "paintbrush.fill", title: "Silber-Weiß-Blaues Mittelrhein-Design", description: "Durch die auffällige Trans-Regio-Lackierung und das glatte, rundliche Desiro-ML-Gesicht sofort erkennbar."),
            ]
        ),
        TrainCatalogEntry(
            id: "s_bahn_br423",
            seriesCode: "BR 423",
            commercialName: "S-Bahn BR 423",
            designation: "Metropolen-S-Bahn",
            rarity: .common,
            category: .sBahn,
            overviewDescription: "Vierteiliger Oberleitungs-S-Bahn-Triebzug mit 12 Türen je Seite – das vertraute Rückgrat der S-Bahn-Netze in München, Rhein-Main, Köln und Stuttgart.",
            assetName: "s_bahn_br423",
            maxSpeedKmH: 140,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Alstom / Bombardier / Adtranz",
            builtFromYear: 1998,
            regions: ["Bayern (München)", "Hessen (Rhein-Main)", "NRW (Köln)", "Baden-Württemberg (Stuttgart)"],
            operators: ["DB Regio (S-Bahn)"],
            searchKeywords: ["423", "BR 423", "ET 423", "S-Bahn", "München", "Köln", "Rhein-Main", "Stuttgart"],
            galleryAssetNames: ["s_bahn_br423", "et_423_front", "et_423_interior"],
            spotterFeatures: [
                SpotterFeature(icon: "door.left.hand.open", title: "12 Türen pro Zugseite", description: "Drei Doppelschwenkschiebetüren je Wagenkasten für sekundenschnellen Fahrgastwechsel."),
                SpotterFeature(icon: "circle.fill", title: "Runde Scheinwerfer (vs. BR 430)", description: "Gegenüber der jüngeren BR 430 sofort an den ovalen/rundlichen Scheinwerfern und der schmaleren grauen Frontmaske erkennbar."),
            ]
        ),
        TrainCatalogEntry(
            id: "s_bahn_br430",
            seriesCode: "BR 430",
            commercialName: "S-Bahn BR 430",
            designation: "Moderne Metropolen-S-Bahn",
            rarity: .common,
            category: .sBahn,
            overviewDescription: "Weiterentwicklung der BR 423 mit crashoptimierter Front, Klimaanlage, modernem LED-Licht und barrierefreien Spaltüberbrückungen für Stuttgart und Rhein-Main.",
            assetName: "s_bahn_br430_rheinmain",
            maxSpeedKmH: 140,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "Bombardier / Alstom",
            builtFromYear: 2012,
            regions: ["Baden-Württemberg (Stuttgart)", "Hessen (Rhein-Main)"],
            operators: ["DB Regio (S-Bahn)"],
            searchKeywords: ["430", "BR 430", "ET 430", "S-Bahn", "Stuttgart", "Rhein-Main", "Frankfurt"],
            galleryAssetNames: ["s_bahn_br430_rheinmain", "s_bahn_br430"],
            spotterFeatures: [
                SpotterFeature(icon: "lightbulb.led.fill", title: "Markante LED-Tagfahrleuchten", description: "Auffällige schräge, langgezogene LED-Lichtmodule und eine breite schwarze Frontmaske unterscheiden sie klar von der BR 423."),
                SpotterFeature(icon: "rectangle.compress.vertical", title: "96-cm-Hochflur & Spaltüberbrückung", description: "Entwickelt für Hochbahnsteige mit ausfahrbaren Schiebetritten an den Türen."),
            ]
        ),
        TrainCatalogEntry(
            id: "s_bahn_br481",
            seriesCode: "BR 481",
            commercialName: "S-Bahn Berlin (BR 481)",
            designation: "Berliner Traditionsfarben",
            rarity: .common,
            category: .sBahn,
            overviewDescription: "Das Gesicht der Berliner S-Bahn: Viertelzug in den klassischen Farben Ocker und Rot mit seitlicher Gleichstromschiene.",
            assetName: "s_bahn_br481",
            maxSpeedKmH: 100,
            propulsion: .thirdRail,
            isDieselMultipleUnit: false,
            manufacturer: "AEG / Adtranz / DWA",
            builtFromYear: 1996,
            regions: ["Berlin / Brandenburg"],
            operators: ["S-Bahn Berlin (DB)"],
            searchKeywords: ["481", "482", "BR 481", "S-Bahn Berlin", "Berlin", "Stromschiene", "Ocker"],
            galleryAssetNames: ["s_bahn_br481", "s_bahn_br481_mod"],
            spotterFeatures: [
                SpotterFeature(icon: "bolt.horizontal.fill", title: "Seitliche Stromschiene (750 V DC)", description: "Kein Dachstromabnehmer – die Stromversorgung erfolgt über seitliche Stromabnehmer neben den Drehgestellen."),
                SpotterFeature(icon: "paintpalette.fill", title: "Ocker-Rote Klassikerfront", description: "Typisch gewölbte, glatte Stirnfront in den historischen Berliner Stadtfarben."),
            ]
        ),
        TrainCatalogEntry(
            id: "s_bahn_br483",
            seriesCode: "BR 483 / 484",
            commercialName: "S-Bahn Berlin (BR 483/484)",
            designation: "Neue Generation Berlin",
            rarity: .uncommon,
            category: .sBahn,
            overviewDescription: "Neueste Generation der Berliner S-Bahn von Stadler und Siemens mit moderner LED-Lichtsignatur, Klimaanlage und durchgängigem Innenraum.",
            assetName: "s_bahn_br483",
            maxSpeedKmH: 100,
            propulsion: .thirdRail,
            isDieselMultipleUnit: false,
            manufacturer: "Stadler Rail / Siemens Mobility",
            builtFromYear: 2021,
            regions: ["Berlin / Brandenburg (Ringbahn & Südost)"],
            operators: ["S-Bahn Berlin (DB)"],
            searchKeywords: ["483", "484", "BR 483", "BR 484", "S-Bahn Berlin", "Berlin", "Ringbahn", "Stromschiene", "Stadler"],
            galleryAssetNames: ["s_bahn_br483", "s_bahn_br483_s45"],
            spotterFeatures: [
                SpotterFeature(icon: "light.strip.2", title: "Kantige Maske & LED-Lichtband", description: "Auffällig scharf geschnittene schwarze Front mit horizontalen LED-Streifen und roter Schürze."),
                SpotterFeature(icon: "tram.fill", title: "Zwei- und Vierteiler", description: "Als Zweiteiler (BR 483) und Vierteiler (BR 484) im gemeinsamen Verband auf Ring- und Flughafenlinien unterwegs."),
            ]
        ),
        TrainCatalogEntry(
            id: "s_bahn_br474",
            seriesCode: "BR 474",
            commercialName: "S-Bahn Hamburg (BR 474)",
            designation: "Elbmetropolen-S-Bahn",
            rarity: .common,
            category: .sBahn,
            overviewDescription: "Dreiteiliger Triebzug der Hamburger S-Bahn mit Gleichstrom-Stromschienenantrieb (BR 474.3 auch zusätzlich mit Dachstromabnehmer).",
            assetName: "s_bahn_br474",
            maxSpeedKmH: 100,
            propulsion: .thirdRail,
            isDieselMultipleUnit: false,
            manufacturer: "LHB / Alstom / ABB",
            builtFromYear: 1997,
            regions: ["Hamburg / Schleswig-Holstein / Niedersachsen"],
            operators: ["S-Bahn Hamburg (DB)"],
            searchKeywords: ["474", "BR 474", "S-Bahn Hamburg", "Hamburg", "Stromschiene", "HVV"],
            galleryAssetNames: ["s_bahn_br474", "s_bahn_br474_dammtor"],
            spotterFeatures: [
                SpotterFeature(icon: "square.fill", title: "Flache, kantige Front", description: "Deutlich geradere, kastenförmigere Kopfform als die jüngere Hamburger BR 490."),
                SpotterFeature(icon: "bolt.horizontal.fill", title: "Stromschiene (1.200 V DC)", description: "Charakteristische Hamburger Stromschiene – bei der Zweisystem-Variante 474.3 zusätzlich mit Pantograph auf dem Dach."),
            ]
        ),
        TrainCatalogEntry(
            id: "s_bahn_br490",
            seriesCode: "BR 490",
            commercialName: "S-Bahn Hamburg (BR 490)",
            designation: "Moderne Hamburger S-Bahn",
            rarity: .uncommon,
            category: .sBahn,
            overviewDescription: "Modernste Generation der Hamburger S-Bahn von Bombardier/Alstom mit schräger LED-Front. Die Zweisystemvariante BR 490.1 fährt zusätzlich unter Oberleitung.",
            assetName: "s_bahn_br490",
            maxSpeedKmH: 140,
            propulsion: .thirdRail,
            isDieselMultipleUnit: false,
            manufacturer: "Bombardier / Alstom",
            builtFromYear: 2018,
            regions: ["Hamburg / Schleswig-Holstein / Niedersachsen (Stade)"],
            operators: ["S-Bahn Hamburg (DB)"],
            searchKeywords: ["490", "BR 490", "490.1", "S-Bahn Hamburg", "Hamburg", "Stromschiene", "Zweisystem", "HVV"],
            galleryAssetNames: ["s_bahn_br490", "s_bahn_br490_harburg"],
            spotterFeatures: [
                SpotterFeature(icon: "diamond.fill", title: "Hellgrau-Rote Pfeilfront", description: "Auffällig dynamisches Gesicht mit breiter silberner Frontmaske und schrägen LED-Scheinwerfern."),
                SpotterFeature(icon: "bolt.badge.a.fill", title: "Auch als Zweisystemzug (490.1)", description: "Die Variante 490.1 besitzt zusätzlich einen Dachstromabnehmer für die oberleitungselektrifizierte Strecke nach Stade."),
            ]
        ),
        TrainCatalogEntry(
            id: "s_bahn_br420",
            seriesCode: "BR 420",
            commercialName: "S-Bahn Klassiker (BR 420)",
            designation: "„Olympia-Triebzug“",
            rarity: .rare,
            category: .sBahn,
            overviewDescription: "Die Kult-S-Bahn seit den Olympischen Spielen 1972 in München – bekannt für ihre vier Taschenschiebetüren pro Seite und die ikonische Front.",
            assetName: "s_bahn_br420",
            maxSpeedKmH: 120,
            propulsion: .electric,
            isDieselMultipleUnit: false,
            manufacturer: "MAN / WMD / LHB / Düwag",
            builtFromYear: 1969,
            regions: ["Bayern (München)", "NRW (Köln)", "historisch Rhein-Main & Stuttgart"],
            operators: ["DB Regio (S-Bahn)"],
            searchKeywords: ["420", "BR 420", "ET 420", "Olympia", "Klassiker", "S-Bahn", "München", "Köln"],
            galleryAssetNames: ["s_bahn_br420", "s_bahn_br420_munich"],
            spotterFeatures: [
                SpotterFeature(icon: "door.sliding.left.hand.open", title: "Vier Taschenschiebetüren je Seite", description: "Jeder Wagenkasten des Dreiteilers hat vier Doppeltüren mit charakteristischem lautem Zisch-Schließgeräusch."),
                SpotterFeature(icon: "sparkles", title: "Kult-Front von 1972", description: "Geteilte schräge Frontscheiben, kantige Scheinwerfer und runder dritter Spitzenscheinwerfer über der Stirn."),
            ]
        ),
    ]

    /// Schneller Lookup per catalogID.
    public static let entriesByID: [String: TrainCatalogEntry] = Dictionary(
        uniqueKeysWithValues: entries.map { ($0.id, $0) }
    )

    /// Globaler Katalog aller kuratierten Fotos (Bestand + Version 2.1) mit Lizenz- und Urheberdaten.
    public static let photoCatalog: [String: TrainPhotoDetail] = [
        "ice_regenbogen": TrainPhotoDetail(
            assetName: "ice_regenbogen",
            label: "Hauptansicht (Strecke)",
            characteristicDescription: "Der berühmte ICE 3 mit sechsfarbigem Regenbogen-Zierstreifen für Toleranz und Vielfalt.",
            photographer: "Johannes Maximilian",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_403_026_2024-08-02_JM_5D413719.jpg"
        ),
        "ice_regenbogen_detail": TrainPhotoDetail(
            assetName: "ice_regenbogen_detail",
            label: "Regenbogen-Zierstreifen & Front",
            characteristicDescription: "Der charakteristische sechsfarbige Streifen und die Haifischnase des Triebzuges 304 München.",
            photographer: "Jedesto",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Regenbogen-ICE_in_Stuttgart.jpg"
        ),
        "ice_europa": TrainPhotoDetail(
            assetName: "ice_europa",
            label: "Hauptansicht (Europa-Zierstreifen)",
            characteristicDescription: "ICE 3M Triebzug mit blauem Europa-Streifen und europäischen Sternen als Botschafter für ein vereintes Europa.",
            photographer: "Johannes Maximilian",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_406_501_2024-08-02_JM_5D413712.jpg"
        ),
        "ice_europa_detail": TrainPhotoDetail(
            assetName: "ice_europa_detail",
            label: "Europa-Sterne & Flagge",
            characteristicDescription: "Die europäischen Sterne und der blaue Kontraststreifen am Triebkopf von Tz 4601.",
            photographer: "universalamateur",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_%22Europa-Europe%22_End_2.jpg"
        ),
        "ice_4_brd": TrainPhotoDetail(
            assetName: "ice_4_brd",
            label: "Jubiläumsdesign (Schwarz-Rot-Gold)",
            characteristicDescription: "Feierlicher Jubiläums-ICE 4 mit schwarz-rot-goldener Flaggen-Linierung an beiden Endwagen.",
            photographer: "Geogast",
            license: "CC BY 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_Bundesrepublik_Deutschland.jpg"
        ),
        "ice_female_cab": TrainPhotoDetail(
            assetName: "ice_female_cab",
            label: "Female ICE Triebkopf",
            characteristicDescription: "Triebkopf Tz 9015 Mainz mit der auffälligen Female-ICE-Symbolbeklebung.",
            photographer: "Foobian",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Female_ICE_driving_end.jpg"
        ),
        "ice_female_restaurant": TrainPhotoDetail(
            assetName: "ice_female_restaurant",
            label: "Bordrestaurant Tz 9015",
            characteristicDescription: "Speisewagen mit besonderem Aktionsdesign zur Frauenförderung im Schienenverkehr.",
            photographer: "Foobian",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Female_ICE_Bordrestaurant.jpg"
        ),
        "ice_s": TrainPhotoDetail(
            assetName: "ice_s",
            label: "Hochgeschwindigkeits-Messzug",
            characteristicDescription: "Erprobungszug der DB Systemtechnik für Geschwindigkeiten bis 393 km/h.",
            photographer: "Bvcmz248.5 / DB Systemtechnik",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_S_410.jpg"
        ),
        "ice_s_run": TrainPhotoDetail(
            assetName: "ice_s_run",
            label: "Messfahrt bei 300+ km/h",
            characteristicDescription: "Erprobungszug der DB Systemtechnik bei einer Hochgeschwindigkeits-Testfahrt auf der Schnellfahrstrecke.",
            photographer: "Sebastian Terfloth User:Sese_Ingolstadt",
            license: "CC BY-SA 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_S_Geisbergtunnel.jpg"
        ),
        "ice_605_trainlab": TrainPhotoDetail(
            assetName: "ice_605_trainlab",
            label: "Fahrendes Digitallabor",
            characteristicDescription: "Ehemaliger dieselgetriebener ICE-TD mit Kameras, Lidar und Sensoren am Triebkopf.",
            photographer: "Anton B. Krüger",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Das_advanced_TrainLab_mit_Sensorik_am_Endwagen.jpg"
        ),
        "ice_605_sensors": TrainPhotoDetail(
            assetName: "ice_605_sensors",
            label: "Messfahrt & Sensorik",
            characteristicDescription: "Ehemaliger ICE-TD Triebzug bei der Sensor-Erprobung mit 5G-Antennen auf freier Strecke.",
            photographer: "Bybbisch94, Christian Gebhardt",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:20230916.Advanced_TrainLab.-011.jpg"
        ),
        "ice_1": TrainPhotoDetail(
            assetName: "ice_1",
            label: "Hauptansicht (Berlin Hbf)",
            characteristicDescription: "Der Ur-ICE von 1991 im Jubiläumsdesign bei der Ausfahrt aus Berlin Hbf.",
            photographer: "Matti Blume",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_1_Berlin_Hbf.jpg"
        ),
        "ice_1_powerhead": TrainPhotoDetail(
            assetName: "ice_1_powerhead",
            label: "Klassischer Triebkopf",
            characteristicDescription: "Charakteristische, geschwungene Nase des Triebkopfes 401 mit DB-Keks ohne Fronttüren.",
            photographer: "Yannick Bammert",
            license: "CC BY 2.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Triebkopf_ICE_1_(4872423367).jpg"
        ),
        "ice_1_restaurant": TrainPhotoDetail(
            assetName: "ice_1_restaurant",
            label: "Buckelspeisewagen",
            characteristicDescription: "Das unverkennbare Bordrestaurant mit erhöhtem Dach – das absolute Wahrzeichen des ICE 1.",
            photographer: "Ra Boe / Wikipedia",
            license: "CC BY-SA 3.0 de",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Deutsche_Bahn_ICE_2020_-DBAG_Class_401_Speisewagen-_by_RaBoe00102.jpg"
        ),
        "ice_1_interior": TrainPhotoDetail(
            assetName: "ice_1_interior",
            label: "Fahrgastabteil Redesign",
            characteristicDescription: "Modernisierter Fahrgastraum im Lebensdauerverlängerungs-Programm (LDV).",
            photographer: "MaxEmanuel",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_1-Abteil_zweiter_Klasse_nach_zweitem_Redesign.jpg"
        ),
        "ice_2": TrainPhotoDetail(
            assetName: "ice_2",
            label: "Hauptansicht (Berlin Hbf)",
            characteristicDescription: "Halbzug mit Triebkopf und Steuerwagen für das flexible Flügelungskonzept.",
            photographer: "RAIL P / Matti Blume",
            license: "CC0 / CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_2_Berlin_Hbf.jpg"
        ),
        "ice_2_cab": TrainPhotoDetail(
            assetName: "ice_2_cab",
            label: "Steuerwagen 808 Front",
            characteristicDescription: "Der Steuerwagen mit integriertem Führerstand und Fahrgastabteil am Zugende.",
            photographer: "Falk2",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:J33_160_Bf_Hannover_Hbf,_808_003.jpg"
        ),
        "ice_2_front": TrainPhotoDetail(
            assetName: "ice_2_front",
            label: "Fahrgastraum Steuerwagen",
            characteristicDescription: "Reiseabteil im Steuerwagen mit charakteristischer Deckenbeleuchtung und bequemen Sitzen.",
            photographer: "L. Willms",
            license: "CC BY 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Passenger_compartment_of_an_ICE-2_driving_van_trailer.jpg"
        ),
        "ice_3_sfs": TrainPhotoDetail(
            assetName: "ice_3_sfs",
            label: "Schnellfahrstrecke 300 km/h",
            characteristicDescription: "Der Hochgeschwindigkeits-Klassiker mit 300 km/h auf der KRM-Neubaustrecke bei Weilbach.",
            photographer: "Joachim Seyferth",
            license: "CC BY 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_3_auf_der_Schnellfahrstrecke_K%C3%B6ln_-_Rhein-Main_bei_Weilbach.jpg"
        ),
        "ice_3_lounge": TrainPhotoDetail(
            assetName: "ice_3_lounge",
            label: "Lounge mit Lokführerblick",
            characteristicDescription: "Einzigartiger Lounge-Blick durch die Panoramascheibe direkt auf die Strecke.",
            photographer: "Sebastian Terfloth User:Sese_Ingolstadt",
            license: "CC BY-SA 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Lounge_ICE_3.jpg"
        ),
        "ice_3m_multi": TrainPhotoDetail(
            assetName: "ice_3m_multi",
            label: "Mehrsystem-Dachausrüstung",
            characteristicDescription: "Vier verschiedene Dachstromabnehmer für Bahnstrom in Deutschland, Frankreich, Belgien und den Niederlanden.",
            photographer: "InterCityExpress",
            license: "CC BY-SA 2.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:406_001_-_DB_Fernverkehr_--_Eschweiler_-_2._April_2014_(14304734175).jpg"
        ),
        "ice_3_velaro": TrainPhotoDetail(
            assetName: "ice_3_velaro",
            label: "Aerodynamische Front",
            characteristicDescription: "Fließende Velaro-Kopfform für minimalen Luftwiderstand und internationale Zulassung.",
            photographer: "Stephan Preißler",
            license: "CC BY-SA 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DBAG_Class_407.jpg"
        ),
        "ice_407_interior": TrainPhotoDetail(
            assetName: "ice_407_interior",
            label: "Velaro D Fahrgastraum",
            characteristicDescription: "Moderne 2. Klasse des Siemens Velaro D mit ergonomischen Sitzen und Deckenmonitoren.",
            photographer: "Florian Bausch",
            license: "CC BY-SA 2.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DBAG_Class_407_interior_2nd_2014-01.jpg"
        ),
        "ice_3neo": TrainPhotoDetail(
            assetName: "ice_3neo",
            label: "Hauptansicht (Köln Messe/Deutz)",
            characteristicDescription: "Modernste Weiterentwicklung der Siemens-Velaro-Plattform mit 320 km/h.",
            photographer: "TheFrog001",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_3neo_DB_408.jpg"
        ),
        "ice_3neo_interior": TrainPhotoDetail(
            assetName: "ice_3neo_interior",
            label: "Neues DB-Innendesign",
            characteristicDescription: "Neues Designkonzept der Deutschen Bahn mit Holztönen, warmen Stoffen und Tablet-Haltern.",
            photographer: "MaxEmanuel",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DBAG_Class_408_Interior.jpg"
        ),
        "ice_t": TrainPhotoDetail(
            assetName: "ice_t",
            label: "Streckenfahrt (Maria Anzbach)",
            characteristicDescription: "Mit Neigetechnik ausgestatteter ICE für bogenreiche Strecken.",
            photographer: "Linie29",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_Class_411_ICE-T.jpg"
        ),
        "ice_4": TrainPhotoDetail(
            assetName: "ice_4",
            label: "Hauptansicht (Berlin Hbf)",
            characteristicDescription: "Das moderne Arbeitspferd im DB-Fernverkehr mit hoher Energieeffizienz.",
            photographer: "RAIL P (RAIL.PHOTOGRAPHY)",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_4_Berlin_Hbf.jpg"
        ),
        "ice_4_front": TrainPhotoDetail(
            assetName: "ice_4_front",
            label: "Kantige Frontpartie",
            characteristicDescription: "Die markante, kantig-aerodynamische Kopfform der Baureihe 412 mit LED-Lichtband.",
            photographer: "Martin Lechler",
            license: "Public Domain",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE4_Front.jpg"
        ),
        "ice_4_altengronau": TrainPhotoDetail(
            assetName: "ice_4_altengronau",
            label: "Streckenfahrt bei Altengronau",
            characteristicDescription: "Moderne Zugbildung im Hochgeschwindigkeits-Netz der DB in Hessen.",
            photographer: "Joachim Seyferth",
            license: "CC BY 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_4_Altengronau.jpg"
        ),
        "ice_4_interior": TrainPhotoDetail(
            assetName: "ice_4_interior",
            label: "ICE 4 Fahrgastbereich (Display)",
            characteristicDescription: "Fahrgastinformation und Innenraum eines ICE 4 auf dem Weg nach Augsburg Hbf.",
            photographer: "Robot8A",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File%3AAugsburg%20Aug%202023%2015%2037%2022%20164000.jpeg"
        ),
        "ice_l": TrainPhotoDetail(
            assetName: "ice_l",
            label: "Lokomotive 105 019",
            characteristicDescription: "Lokomotive der neuesten Generation barrierefreier Fernverkehrszüge von Talgo.",
            photographer: "Sven-IngCH",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_L_105.jpg"
        ),
        "ice_l_cab": TrainPhotoDetail(
            assetName: "ice_l_cab",
            label: "ICE L Steuerwagen",
            characteristicDescription: "Modernster Steuerwagen von Talgo für den Wendezugbetrieb auf Urlaubsstrecken.",
            photographer: "E235JREMU",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_L_SteuerwagenLV_12.23.jpg"
        ),
        "ice_l_side": TrainPhotoDetail(
            assetName: "ice_l_side",
            label: "Talgo-Niederflurwagen",
            characteristicDescription: "Stufenloser Einstieg direkt auf Höhe der Standardbahnsteige.",
            photographer: "Sven-IngCH",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:ICE_L_Talgo.jpg"
        ),
        "ice_l_interior": TrainPhotoDetail(
            assetName: "ice_l_interior",
            label: "Stufenloser Niederflur-Einstieg",
            characteristicDescription: "Barrierefreier Fahrgastraum mit ebenem Boden ohne Stufen zwischen den Wagen.",
            photographer: "Pablo Lopez Estape",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Talgo_230_DB_ICE-L_at_InnoTrans_2022_05.jpg"
        ),
        "br_101": TrainPhotoDetail(
            assetName: "br_101",
            label: "Hauptansicht Streckenlok",
            characteristicDescription: "Die legendäre Schnellzuglokomotive der 90er Jahre vor traditionellen Intercity-Wagen.",
            photographer: "Lars Steffens",
            license: "CC BY-SA 2.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_Class_101.jpg"
        ),
        "br_101_cab": TrainPhotoDetail(
            assetName: "br_101_cab",
            label: "BR 101 Führerstand",
            characteristicDescription: "Echter Führertisch der Baureihe 101 mit Fahrschalter, Ebula-Display und MFA-Instrumenten.",
            photographer: "Sebastian Terfloth User:Sese_Ingolstadt",
            license: "CC BY 2.5",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_AG_101_F%C3%BChrerstand.jpg"
        ),
        "twindexx_vario": TrainPhotoDetail(
            assetName: "twindexx_vario",
            label: "Doppelstock-Wendezug",
            characteristicDescription: "Doppelstock-Garnitur mit Panoramablick aus dem oberen Stockwerk.",
            photographer: "UMO1 / Foobian",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Twindexx_Vario.jpg"
        ),
        "ic2_twindexx_cab": TrainPhotoDetail(
            assetName: "ic2_twindexx_cab",
            label: "Weißer IC2 Steuerwagen",
            characteristicDescription: "Weiß lackierter Doppelstock-Steuerwagen im ICE-Farbkleid mit spitzer Nase.",
            photographer: "Falk2",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:J24_331_Sch%C3%B6nefelder_Gruppe,_DBpbzfa_668.2.jpg"
        ),
        "ic2_kiss": TrainPhotoDetail(
            assetName: "ic2_kiss",
            label: "Stadler KISS auf Strecke",
            characteristicDescription: "Spurtschneller Doppelstock-Triebzug aus der Schweiz im Intercity-Dienst.",
            photographer: "Mirkone",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Stadler_KISS_DB_4110.jpg"
        ),
        "ic2_kiss_front": TrainPhotoDetail(
            assetName: "ic2_kiss_front",
            label: "Stadler KISS Front",
            characteristicDescription: "Kraftvoller Doppelstock-Triebkopf des Schweizer Herstellers Stadler im DB-Fernverkehr.",
            photographer: "Zug Videos Bilder",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:4110_110(2)_Kiss.jpg"
        ),
        "ic2_kiss_wien": TrainPhotoDetail(
            assetName: "ic2_kiss_wien",
            label: "BR 4110 Doppelstockzug",
            characteristicDescription: "Spurtschneller 6-teiliger Doppelstock-Triebzug am Bahnsteig.",
            photographer: "Rosso Robot",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:2021-06-18_Stadler_KISS_BR_4110_at_Wien_Hauptbahnhof.jpg"
        ),
        "nightjet_viaggio": TrainPhotoDetail(
            assetName: "nightjet_viaggio",
            label: "ÖBB Nightjet (Viaggio)",
            characteristicDescription: "Neuer Nachtzug der Zukunft im charakteristischen nachtblauen Siemens-Design.",
            photographer: "TheFrog001",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Siemens_Viaggio_Next_Level_%C3%96BB_nightjet_2023-12_-_05.jpg"
        ),
        "nightjet_cab": TrainPhotoDetail(
            assetName: "nightjet_cab",
            label: "Nightjet Steuerwagen",
            characteristicDescription: "Aerodynamischer Steuerwagen für den schnellen Wendezugbetrieb bei 230 km/h.",
            photographer: "TheFrog001",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Steuerwagen_Siemens_Viaggio_Next_Level_%C3%96BB_nightjet_2023-12_-_03.jpg"
        ),
        "nightjet_minicabin": TrainPhotoDetail(
            assetName: "nightjet_minicabin",
            label: "Mini-Cabin Schlafkapseln",
            characteristicDescription: "Die revolutionären Mini-Cabins für ungestörten Schlaf von Alleinreisenden im Nachtzug.",
            photographer: "TheFrog001",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Mini_cabin_coach_of_Siemens_Viaggio_Next_Level_%C3%96BB_nightjet_2023-12_-_06.jpg"
        ),
        "desiro_hc": TrainPhotoDetail(
            assetName: "desiro_hc",
            label: "Hauptansicht (Wuppertal Hbf)",
            characteristicDescription: "Rhein-Ruhr-Express Triebzug im modernen RRX-Farbdesign.",
            photographer: "Gsadfaw1223",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Siemens_Desiro_HC_RRX.jpg"
        ),
        "desiro_hc_hybrid": TrainPhotoDetail(
            assetName: "desiro_hc_hybrid",
            label: "Hybrid-Wagenzug (Dosto & Flach)",
            characteristicDescription: "Übergang vom einstöckigen Endwagen zum doppelstöckigen Mittelwagen – die Besonderheit des Desiro HC.",
            photographer: "Falk2",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:J33_779_Desiro_HC_(462_083).jpg"
        ),
        "desiro_hc_interior": TrainPhotoDetail(
            assetName: "desiro_hc_interior",
            label: "RRX Fahrgastraum",
            characteristicDescription: "Moderner Rhein-Ruhr-Express Innenraum mit Steckdosen, Monitoren und Leselampen.",
            photographer: "Sacrety",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:RRX_2.Klasse.jpg"
        ),
        "talent_2": TrainPhotoDetail(
            assetName: "talent_2",
            label: "Hauptansicht (Hennigsdorf)",
            characteristicDescription: "Charakteristischer Regionaltriebzug von Bombardier im RE- und S-Bahn-Einsatz.",
            photographer: "Andreas Schwarzkopf",
            license: "CC BY-SA 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Bombardier_Talent_2.jpg"
        ),
        "talent_2_front": TrainPhotoDetail(
            assetName: "talent_2_front",
            label: "Charakteristische Hamsterbacke",
            characteristicDescription: "Die prägnante, tiefgezogene Kopfform, die dem Bombardier Talent 2 seinen Kult-Kosenamen gab.",
            photographer: "Matti Blume",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Talent,_Stralsund_(LRM_20240104_140825).jpg"
        ),
        "talent_2_interior": TrainPhotoDetail(
            assetName: "talent_2_interior",
            label: "Fahrgastraum & Niederflur",
            characteristicDescription: "Niederfluriger Einstiegsbereich mit Jakobs-Drehgestellübergang und bequemen Sitzen.",
            photographer: "Falk2",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:I11_333_Bombardier_Talent_2,_Innenraum.jpg"
        ),
        "flirt_3": TrainPhotoDetail(
            assetName: "flirt_3",
            label: "Hauptansicht Streckenfahrt",
            characteristicDescription: "Spurtschneller Niederflurtriebzug mit hervorragender Beschleunigung.",
            photographer: "Johannes Maximilian",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Stadler_FLIRT_3.jpg"
        ),
        "flirt_3_front": TrainPhotoDetail(
            assetName: "flirt_3_front",
            label: "FLIRT 3 Frontpartie",
            characteristicDescription: "Markante, kantige Stadler-FLIRT-Kopfform im schnittigen SÜWEX-Design mit LED-Leuchten.",
            photographer: "Hoff1980",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:S%C3%BCwex_Flirt_Mannheim_Hbf.JPG"
        ),
        "flirt_3_interior": TrainPhotoDetail(
            assetName: "flirt_3_interior",
            label: "Großraum-Fahrgastabteil",
            characteristicDescription: "Heller, stufenloser Innenraum mit Jakobs-Gelenken und Panoramaverglasung.",
            photographer: "JoachimKohler-HB",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Fahrgastraum_eines_Stadler_FLIRT_3_XL_der_NWB_(2024).jpg"
        ),
        "mireo": TrainPhotoDetail(
            assetName: "mireo",
            label: "Hauptansicht Neufahrzeug",
            characteristicDescription: "Extrem energieeffizienter, leichter Nahverkehrszug.",
            photographer: "Joachim Lutz",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Siemens_Mireo.jpg"
        ),
        "mireo_front": TrainPhotoDetail(
            assetName: "mireo_front",
            label: "Mireo Aerodynamik-Front",
            characteristicDescription: "Energieeffiziente, windschnittige Kopfform der Siemens-Mireo-Familie im bwegt-Design.",
            photographer: "Kevin.B",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Mireo_Bwegt_-_Offenburg.jpg"
        ),
        "mireo_interior": TrainPhotoDetail(
            assetName: "mireo_interior",
            label: "Mireo Fahrgastraum",
            characteristicDescription: "Großzügiges Leichtbau-Fahrgastabteil mit moderner LED-Ambientebeleuchtung.",
            photographer: "MireoDriver",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:FahrgastraumMireoNetz4.jpg"
        ),
        "twindexx_regio_cab": TrainPhotoDetail(
            assetName: "twindexx_regio_cab",
            label: "Twindexx Vario Triebwagen",
            characteristicDescription: "Angetriebener Doppelstock-Endwagen (BR 445) mit vollwertigem Antrieb unter den Drehgestellen.",
            photographer: "Malte Hübner",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Twindexx_445_013_Nortorf.jpg"
        ),
        "coradia_continental": TrainPhotoDetail(
            assetName: "coradia_continental",
            label: "Coradia Continental (BR 1440)",
            characteristicDescription: "Elektrischer Triebzug 1440 020 mit dem markanten, freundlichen Frontlächeln („Grinsekatze“) und Dach-Antriebstechnik.",
            photographer: "Alex Noble",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:20230611_DB_Regio_1440020.jpg"
        ),
        "coradia_continental_front": TrainPhotoDetail(
            assetName: "coradia_continental_front",
            label: "Grinsekatze Frontpartie",
            characteristicDescription: "Geschwungene Scheinwerfermaske und aerodynamische Kopfform der Baureihe 1440.",
            photographer: "Der Messer",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Alstom_Coradia_Continental_(1440)_am_Bw_Aachen.jpg"
        ),
        "coradia_lint": TrainPhotoDetail(
            assetName: "coradia_lint",
            label: "Streckenfahrt LINT 27",
            characteristicDescription: "Der unbestrittene König nicht elektrifizierter Nebenbahnen im ländlichen Raum.",
            photographer: "Spudgun67",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Alstom_Coradia_LINT.jpg"
        ),
        "coradia_lint_front": TrainPhotoDetail(
            assetName: "coradia_lint_front",
            label: "LINT Triebwagen-Front",
            characteristicDescription: "Charakteristische Nahverkehrs-Diesel-Front mit hochgesetzter Scheibe und Scharfenbergkupplung.",
            photographer: "EM311",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_Regio_623_505_Alstom_Coradia_LINT_Weinheim.jpg"
        ),
        "coradia_lint_interior": TrainPhotoDetail(
            assetName: "coradia_lint_interior",
            label: "LINT 41 Innenraum",
            characteristicDescription: "Moderner Regional-Fahrgastraum für Nebenstrecken mit großflächigen Fenstern.",
            photographer: "Pentium1000~dewiki",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Innenraum_eines_modernisierten_LNVG_Lint_41.JPG"
        ),
        "et_423": TrainPhotoDetail(
            assetName: "et_423",
            label: "Legacy-Asset (nicht aktiv zugeordnet)",
            characteristicDescription: "Altes Bestandsfoto aus v1.x (zeigt DB 140 423-5 statt BR 423; für BR 423 wird ab v2.1 s_bahn_br423 genutzt).",
            photographer: "Paul Smith",
            license: "CC BY 2.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DBAG_Class_423.jpg"
        ),
        "et_423_front": TrainPhotoDetail(
            assetName: "et_423_front",
            label: "S-Bahn Frontpartie",
            characteristicDescription: "Kompakte, abgerundete Kopfform mit Zielanzeige für schnellen Fahrgastwechsel im S-Bahn-Netz.",
            photographer: "Wikimedia-User Jivee Blau",
            license: "CC BY-SA 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Mainz-Kastel-_Bahnhof-_auf_Br%C3%BCcke_der_Bundesstra%C3%9Fe_40-_Richtung_Frankfurt_am_Main-_DBAG-Baureihe_423_873-9_4.6.2010.jpg"
        ),
        "et_423_interior": TrainPhotoDetail(
            assetName: "et_423_interior",
            label: "S-Bahn Großraumwagen",
            characteristicDescription: "Durchgängiger Großraumtriebzug ohne Trenntüren mit Haltestangen für hohen Pendlerandrang.",
            photographer: "User:Mattes",
            license: "Public Domain",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:S-Bahn_M%C3%BCnchen,_Klasse_423,_Waggon_2._Klasse,_innen_%E2%80%94_2005.jpg"
        ),
        "et_425": TrainPhotoDetail(
            assetName: "et_425",
            label: "Hauptansicht Weinheim",
            characteristicDescription: "Kult-Regionalbahn mit unverwechselbarem Frequenzumrichter-Quietschen beim Anfahren.",
            photographer: "Frank Nowotny",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_Baureihe_425.jpg"
        ),
        "et_425_front": TrainPhotoDetail(
            assetName: "et_425_front",
            label: "ET 425 Front & Falttüren",
            characteristicDescription: "Flache, steile Frontpartie und zahlreiche Außenschwenktüren für schnelle Halte.",
            photographer: "Photographs by Radosław Drożdżewski (User:Zwiadowca21)",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Bahnhof_Weinheim_-_DB-Baureihe_425_-_425-818_-_2019-02-13_14-46-41.jpg"
        ),
        "et_425_interior": TrainPhotoDetail(
            assetName: "et_425_interior",
            label: "ET 425 Innenraum",
            characteristicDescription: "Klassischer Regionalbahn-Innenraum mit Klappsitzen im Mehrzweckbereich.",
            photographer: "Wikimedia-User Jivee Blau",
            license: "CC BY-SA 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DBAG-Baureihe_425-_Interieur.JPG"
        ),
        "br_193_vectron": TrainPhotoDetail(
            assetName: "br_193_vectron",
            label: "Siemens Vectron (BR 193)",
            characteristicDescription: "Die markante Front der 500. gelieferten Siemens-Vectron-Lokomotive (193 331) mit den typischen seitlichen „Kiemen“.",
            photographer: "EM311",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Siemens_Vectron_DB_Cargo_193_331_Graben-Neudorf.jpg"
        ),
        "br_193_vectron_dresden": TrainPhotoDetail(
            assetName: "br_193_vectron_dresden",
            label: "Streckenfahrt (Dresden Hbf)",
            characteristicDescription: "Mehrsystemlokomotive 193 389 im grenzüberschreitenden Einsatz in Dresden Hauptbahnhof.",
            photographer: "Rainerhaufe",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_193_389_Dresden_Hauptbahnhof_Ensogeb%C3%A4ude.jpg"
        ),
        "oebb_railjet": TrainPhotoDetail(
            assetName: "oebb_railjet",
            label: "ÖBB Railjet auf Strecke",
            characteristicDescription: "Siebenteiliger Hochgeschwindigkeits-Wendezug der ÖBB mit passend lackierter Taurus-Lokomotive 1116 bei Rosenheim.",
            photographer: "Manfred Kopka",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:%C3%96BB_1116_237_mit_Railjet_bei_Rosenheim.jpg"
        ),
        "oebb_railjet_taurus": TrainPhotoDetail(
            assetName: "oebb_railjet_taurus",
            label: "Taurus-Lokomotive (Rh 1116)",
            characteristicDescription: "Die berühmte „Tonleiter-Lok“ EuroSprinter ES64U2 (Rh 1116) im rubinroten Railjet-Design am Bahnsteig.",
            photographer: "Pedalito",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:%C3%96BB_railjet_Taurus_1116_218.jpg"
        ),
        "sbb_giruno_zurich": TrainPhotoDetail(
            assetName: "sbb_giruno_zurich",
            label: "SBB Giruno Kopfform (Zürich HB)",
            characteristicDescription: "Aerodynamische Frontpartie des Stadler SMILE (RABe 501) mit SBB-Signet im Zürcher Hauptbahnhof.",
            photographer: "JoachimKohler-HB",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:SBB_RABe_501_030_%22Lambarda%22_in_Z%C3%BCrich_HB_(2026).jpg"
        ),
        "sbb_giruno": TrainPhotoDetail(
            assetName: "sbb_giruno",
            label: "Elfteiliger Gliederzug auf Strecke",
            characteristicDescription: "Der 202 Meter lange Niederflur-Hochgeschwindigkeitszug RABe 501 mit Jakobs-Drehgestellen bei Erlen.",
            photographer: "Plutowiki",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:SBB_RABe_501_Erlen.jpg"
        ),
        "s_bahn_br423": TrainPhotoDetail(
            assetName: "s_bahn_br423",
            label: "S-Bahn BR 423 (Hauptansicht)",
            characteristicDescription: "Vierteiliger S-Bahn-Triebzug der Baureihe 423 mit markanter Front und drei Doppelschwenkschiebetüren je Wagenseite.",
            photographer: "Rolf Heinrich, Köln",
            license: "CC BY 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:423_263_K%C3%B6ln_Hohenzollernbr%C3%BCcke_2016-04-16-01.JPG"
        ),
        "s_bahn_br430": TrainPhotoDetail(
            assetName: "s_bahn_br430",
            label: "S-Bahn BR 430 (Stuttgart)",
            characteristicDescription: "Triebzug 430 001 der S-Bahn Stuttgart mit der eigenständigen, modernisierten Frontpartie und LED-Spitzensignal.",
            photographer: "DoomWarrior",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB430_001_Rosensteinbr%C3%BCcke_2019.jpg"
        ),
        "s_bahn_br430_rheinmain": TrainPhotoDetail(
            assetName: "s_bahn_br430_rheinmain",
            label: "S-Bahn BR 430 (Rhein-Main)",
            characteristicDescription: "Baureihe 430 im S-Bahn-Netz Rhein-Main mit charakteristischer schwarzer Frontmaske.",
            photographer: "Clic",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_430_140_Frankfurt_Gateway_Gardens_2001241242.jpg"
        ),
        "desiro_classic_642": TrainPhotoDetail(
            assetName: "desiro_classic_642",
            label: "Desiro Classic (Hauptansicht)",
            characteristicDescription: "Zweiteiliger Dieseltriebzug der Baureihe 642 mit Jakobs-Drehgestell und großzügiger Frontscheibe.",
            photographer: "Falk2",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:02-11_Bf_Le-Hl_Flughafen,_642_181.jpg"
        ),
        "desiro_classic_642_front": TrainPhotoDetail(
            assetName: "desiro_classic_642_front",
            label: "BR 642 im Regionalverkehr",
            characteristicDescription: "Siemens Desiro Classic (642 037) im Einsatz auf einer nicht elektrifizierten Nebenbahn.",
            photographer: "Phil Richards from London, UK",
            license: "CC BY-SA 2.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:11.05.14_Zittau_642.037_(14050052368).jpg"
        ),
        "regio_shuttle_650": TrainPhotoDetail(
            assetName: "regio_shuttle_650",
            label: "Regio-Shuttle RS1 (Hauptansicht)",
            characteristicDescription: "Einteiliger Dieseltriebwagen mit den unverwechselbaren trapezförmigen Seitenfenstern.",
            photographer: "JoachimKohler-HB",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Stadler_Regio-Shuttle_als_DB-Baureihe_650_in_Radolfzell.jpg"
        ),
        "regio_shuttle_650_side": TrainPhotoDetail(
            assetName: "regio_shuttle_650_side",
            label: "BR 650 in Tübingen",
            characteristicDescription: "Kompakter Regio-Shuttle RS1 der Baureihe 650 mit Niederflureinstieg zwischen den Drehgestellen.",
            photographer: "DoomWarrior",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB650_003_T%C3%BCbingen_2020.jpg"
        ),
        "talent_643": TrainPhotoDetail(
            assetName: "talent_643",
            label: "Bombardier Talent (Hauptansicht)",
            characteristicDescription: "Erste Generation des Talent-Triebzugs mit der charakteristischen runden Frontpartie.",
            photographer: "Alf van Beem",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_643_002-9_p1.JPG"
        ),
        "talent_643_side": TrainPhotoDetail(
            assetName: "talent_643_side",
            label: "BR 643 im Regionaldienst",
            characteristicDescription: "Diesel-Triebzug der Baureihe 643 mit Jakobs-Drehgestellen und flachem Niederflurbereich.",
            photographer: "Conan174",
            license: "CC BY-SA 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:643-504_am_28.03.2011_in_Landau.jpg"
        ),
        "dosto_br146": TrainPhotoDetail(
            assetName: "dosto_br146",
            label: "BR 146 vor Doppelstockwagen",
            characteristicDescription: "Verkehrsrote TRAXX-Schnellzuglokomotive der Baureihe 146 mit klassischem Doppelstock-Wendezug.",
            photographer: "Rob Dammers",
            license: "CC BY 2.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Mehrhoog_DB_146_261_Doppelstock_Testfahrt_(38849727515).jpg"
        ),
        "dosto_br146_regio": TrainPhotoDetail(
            assetName: "dosto_br146_regio",
            label: "BR 146.1 im Regionalverkehr",
            characteristicDescription: "Baureihe 146.1 mit Doppelstockwagen im planmäßigen Regionalbahn-Einsatz.",
            photographer: "Joachim Seyferth",
            license: "CC BY 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:146_118_mit_Regionalbahn_im_Haltepunkt_Darmstadt_S%C3%BCd.jpg"
        ),
        "stadler_kiss_regio": TrainPhotoDetail(
            assetName: "stadler_kiss_regio",
            label: "Stadler KISS (DB Regio)",
            characteristicDescription: "Doppelstock-Triebzug Stadler KISS der Baureihe 0445 im Regionalexpress-Verkehr.",
            photographer: "Alex Noble",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:20230709_DB_Regio_445119.jpg"
        ),
        "stadler_kiss_regio_odeg": TrainPhotoDetail(
            assetName: "stadler_kiss_regio_odeg",
            label: "Stadler KISS (ODEG)",
            characteristicDescription: "Vierteiliger Stadler KISS der ODEG im charakteristischen grün-gelben Landesdesign.",
            photographer: "Ralf Roletschek",
            license: "CC BY 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:13-12-07-schwerin-by-RalfR-01.jpg"
        ),
        "coradia_ilint": TrainPhotoDetail(
            assetName: "coradia_ilint",
            label: "Coradia iLint (Wasserstoffzug)",
            characteristicDescription: "Wasserstoff-Triebzug mit Brennstoffzellen-Antrieb (BR 554) im RMV-Einsatz in Frankfurt Hbf.",
            photographer: "E235JREMU",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:LR25_RMV_iLINT_Frankfurt_Hbf.jpg"
        ),
        "coradia_ilint_side": TrainPhotoDetail(
            assetName: "coradia_ilint_side",
            label: "Coradia iLint Seitenansicht",
            characteristicDescription: "Typische Wasserstofftanks und Brennstoffzellen-Aggregate auf dem Dach des Coradia iLint (BR 554).",
            photographer: "Plutowiki",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Coradia_iLint_Velim.jpg"
        ),
        "mireo_plus_b": TrainPhotoDetail(
            assetName: "mireo_plus_b",
            label: "Mireo Plus B (Hauptansicht)",
            characteristicDescription: "Batterie-elektrischer Leichtbautriebzug der Baureihe 563 mit Unterflur-Akkumulatoren.",
            photographer: "Falk2",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:J42_582_Bf_Leipzig_Hbf,_563_205.jpg"
        ),
        "mireo_plus_b_front": TrainPhotoDetail(
            assetName: "mireo_plus_b_front",
            label: "BR 563 Front & Dachausrüstung",
            characteristicDescription: "Windschnittige Mireo-Kopfform mit Stromabnehmer für das Nachladen unter Oberleitung.",
            photographer: "Falk2",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:J42_583_Bf_Leipzig_Hbf,_563_205.jpg"
        ),
        "flirt_akku": TrainPhotoDetail(
            assetName: "flirt_akku",
            label: "FLIRT Akku (Hauptansicht)",
            characteristicDescription: "Batterie-elektrischer Stadler FLIRT Akku (BR 526) mit Dachbatteriemodulen.",
            photographer: "Leonhard. 628",
            license: "CC BY 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:6526_005_Kaiserslautern_20.09.2025.jpg"
        ),
        "flirt_akku_platform": TrainPhotoDetail(
            assetName: "flirt_akku_platform",
            label: "FLIRT Akku am Bahnsteig",
            characteristicDescription: "Zweiteiliger FLIRT Akku beim Laden unter der Oberleitung im Bahnhof.",
            photographer: "Achim Lammerts (Syntaxys)",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:2026-10-15_Stadler_FLIRT_Akku_in_Karlsruhe_Hbf_Track_101_(Z5-11379E)_by_Achim_Lammerts.jpg"
        ),
        "br_628": TrainPhotoDetail(
            assetName: "br_628",
            label: "BR 628.2 (Klassische Lackierung)",
            characteristicDescription: "Der legendäre Dieseltriebwagen BR 628/928, jahrzehntelang Symbol ländlicher Nebenbahnen.",
            photographer: "Peter Nath",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:1994_01_22_VT_628_241-2_Donaueschingen.jpg"
        ),
        "br_628_red": TrainPhotoDetail(
            assetName: "br_628_red",
            label: "BR 928 Steuerwagen",
            characteristicDescription: "Steuerwagen der Baureihe 928 im modernen Streckeneinsatz.",
            photographer: "Achim Lammerts (Syntaxys)",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:2025-09-12_D500-0618_Achim-Lammerts_W%C3%B6rth-Bahnhof-Bahnsteige-928-916.jpg"
        ),
        "desiro_ml_460": TrainPhotoDetail(
            assetName: "desiro_ml_460",
            label: "Desiro ML (MittelrheinBahn)",
            characteristicDescription: "Dreiteiliger elektrischer Triebzug der Baureihe 460 im charakteristischen Trans-Regio-Design.",
            photographer: "Rolf Heinrich, Köln",
            license: "CC BY 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:460_001-1_(Siemens_Desiro_Mainline)_K%C3%B6ln-Deutz_2015-10-05.JPG"
        ),
        "desiro_ml_460_mainz": TrainPhotoDetail(
            assetName: "desiro_ml_460_mainz",
            label: "Desiro ML in Mainz Hbf",
            characteristicDescription: "Einzelwagen mit Drehgestellen (keine Jakobs-Drehgestelle) – typisches Merkmal des Desiro ML.",
            photographer: "NAC",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Transregio_460_003-7_Mainz_Hbf_050913.jpg"
        ),
        "s_bahn_br481": TrainPhotoDetail(
            assetName: "s_bahn_br481",
            label: "S-Bahn Berlin BR 481",
            characteristicDescription: "Das klassische Rückgrat der Berliner S-Bahn in den traditionellen Farben Ocker und Rot bei der Einfahrt nach Berlin Hbf.",
            photographer: "Patrycja Rosa (ptrcnull)",
            license: "CC BY 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:2025-09-06,_S-Bahn_BR_481_approaching_Berlin_Hbf.jpg"
        ),
        "s_bahn_br481_mod": TrainPhotoDetail(
            assetName: "s_bahn_br481_mod",
            label: "BR 481 (Modernisiert)",
            characteristicDescription: "Modernisierte Ausführung der Baureihe 481/482 mit Stromschienenantrieb.",
            photographer: "JoachimKohler-HB",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:100_Jahre_Berliner_S-Bahn_(Hbf,_2024).jpg"
        ),
        "s_bahn_br483": TrainPhotoDetail(
            assetName: "s_bahn_br483",
            label: "BR 483/484 (Hauptansicht)",
            characteristicDescription: "Neueste Generation der Berliner S-Bahn von Stadler/Siemens mit LED-Lichtband und schwarzer Maske.",
            photographer: "Mirkone",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Baureihe_483-484_der_S-Bahn_Berlin.jpg"
        ),
        "s_bahn_br483_s45": TrainPhotoDetail(
            assetName: "s_bahn_br483_s45",
            label: "BR 483/484 (Ringbahn S41)",
            characteristicDescription: "Berliner Stromschienen-Triebzug im modernen Stadler-Design bei der Einfahrt in Südkreuz.",
            photographer: "JoachimKohler-HB",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Bahnhof_Berlin-S%C3%BCdkreuz_-_Einfahrende_S41_(2025).jpg"
        ),
        "s_bahn_br474": TrainPhotoDetail(
            assetName: "s_bahn_br474",
            label: "S-Bahn Hamburg BR 474",
            characteristicDescription: "Dreiteiliger Gleichstrom-Triebzug der Hamburger S-Bahn mit seitlicher Stromschienen-Aufnahme.",
            photographer: "Fresoh",
            license: "CC0 1.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:Baureihe_474_auf_S_1_HH_Wandsbeker_Chaussee.jpg"
        ),
        "s_bahn_br474_dammtor": TrainPhotoDetail(
            assetName: "s_bahn_br474_dammtor",
            label: "BR 474 Doppeltraktion",
            characteristicDescription: "Vollzug aus zwei BR 474 im historischen Bahnhof Hamburg-Dammtor.",
            photographer: "Erdem1370",
            license: "CC BY 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:BR_474_Doppeltraktion_im_Haltepunkt_Hamburg-Dammtor.jpg"
        ),
        "s_bahn_br490": TrainPhotoDetail(
            assetName: "s_bahn_br490",
            label: "S-Bahn Hamburg BR 490",
            characteristicDescription: "Modernste Generation der Hamburger S-Bahn von Bombardier/Alstom mit flacher, markanter Front.",
            photographer: "Bahnatiker",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:490_002_am_Hamburger_Hauptbahnhof.jpg"
        ),
        "s_bahn_br490_harburg": TrainPhotoDetail(
            assetName: "s_bahn_br490_harburg",
            label: "BR 490 auf freier Strecke",
            characteristicDescription: "Zweisystemvariante BR 490.1 (mit zusätzlichem Dachstromabnehmer) nahe Hamburg-Harburg.",
            photographer: "Superalbs",
            license: "CC BY-SA 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:DB_490117_Near_Harburg.jpg"
        ),
        "s_bahn_br420": TrainPhotoDetail(
            assetName: "s_bahn_br420",
            label: "BR 420 (S-Bahn Köln)",
            characteristicDescription: "Der legendäre „Olympia-Triebzug“ von 1972 mit vier Taschenschiebetüren pro Wagenseite.",
            photographer: "Rolf Heinrich, Köln",
            license: "CC BY 3.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:420_426-9_K%C3%B6ln_Hauptbahnhof_2015-12-28.jpg"
        ),
        "s_bahn_br420_munich": TrainPhotoDetail(
            assetName: "s_bahn_br420_munich",
            label: "BR 420 (S-Bahn München)",
            characteristicDescription: "Klassiker der Baureihe 420 im Münchner S-Bahn-Netz.",
            photographer: "BastianRustler",
            license: "CC BY 4.0",
            commonsUrl: "https://commons.wikimedia.org/wiki/File:420_in_Neubiberg.jpg"
        ),
    ]
}
