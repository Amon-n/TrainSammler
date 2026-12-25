// Aufruf (beliebiges Arbeitsverzeichnis) mit ios/Models/BingoItem.swift in derselben swiftc-Invocation:
//   swiftc ios/Models/BingoItem.swift scripts/ios/bingo-check/main.swift -o /tmp/bingo-check && /tmp/bingo-check
// Optional kann ein abweichender Pfad zu incidents.json als erstes CLI-Argument übergeben werden.
import Foundation

let fm = FileManager.default
let relativeTarget = "ios/Assets.xcassets/BingoCatalog.dataset/incidents.json"
var candidates: [String] = []
if let explicit = CommandLine.arguments.dropFirst().first, !explicit.isEmpty {
    candidates.append(explicit)
}
if #filePath.hasPrefix("/") {
    let scriptRepoRoot = URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent() // bingo-check
        .deletingLastPathComponent() // ios
        .deletingLastPathComponent() // scripts
        .deletingLastPathComponent() // repo root
    candidates.append(scriptRepoRoot.appendingPathComponent(relativeTarget).path)
}
candidates.append(contentsOf: [
    relativeTarget,
    "../\(relativeTarget)",
    "../../\(relativeTarget)",
    "../../../\(relativeTarget)",
    "Assets.xcassets/BingoCatalog.dataset/incidents.json"
])
guard let path = candidates.first(where: { fm.fileExists(atPath: $0) }) else {
    fputs("Fehler: incidents.json nicht gefunden. Geprüfte Pfade: \(candidates.joined(separator: ", "))\n", stderr)
    exit(1)
}
let rawData = try Data(contentsOf: URL(fileURLWithPath: path))
let rulesRelativeTarget = "ios/Assets.xcassets/GamificationRules.dataset/gamification.json"
var rulesCandidates: [String] = []
if #filePath.hasPrefix("/") {
    let scriptRepoRoot = URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent()
        .deletingLastPathComponent()
        .deletingLastPathComponent()
        .deletingLastPathComponent()
    rulesCandidates.append(scriptRepoRoot.appendingPathComponent(rulesRelativeTarget).path)
}
rulesCandidates.append(contentsOf: [
    rulesRelativeTarget,
    "../\(rulesRelativeTarget)",
    "../../\(rulesRelativeTarget)",
    "../../../\(rulesRelativeTarget)",
    "Assets.xcassets/GamificationRules.dataset/gamification.json"
])
if let rulesPath = rulesCandidates.first(where: { fm.fileExists(atPath: $0) }) {
    let rulesData = try Data(contentsOf: URL(fileURLWithPath: rulesPath))
    try BingoCatalog.configureRules(from: rulesData)
}
let payload = try JSONDecoder().decode(BingoCatalogPayload.self, from: rawData)
precondition(payload.schemaVersion == BingoCatalog.expectedSchemaVersion)
precondition(payload.eligibleTrainScope == BingoCatalog.expectedTrainScope)
let catalog = try BingoCatalog.decode(from: rawData)
precondition(Set(catalog.map(\.id)).count == 240 && Set(catalog.map(\.text)).count == 240)
precondition(BingoRarity.allCases.map { tier in catalog.filter { $0.rarity == tier }.count } == [80,85,55,20])
let themes = Dictionary(grouping: catalog, by: \.category)
precondition(themes.count == 8 && themes.values.allSatisfy { $0.count >= 20 })
for entry in catalog {
    precondition(!entry.rule.isEmpty && !entry.iconKey.isEmpty && !entry.legacySfSymbol.isEmpty && !entry.iconName.isEmpty)
    precondition(BingoCatalog.iconKeyToSfSymbol[entry.iconKey] == entry.legacySfSymbol)
    precondition(entry.iconName == entry.legacySfSymbol)
    if entry.rarity == .rare {
        precondition(entry.source?.url.scheme == "https" && ["Bericht", "Anekdote"].contains(entry.source?.kind))
    }
}
let quotas = [[3,3,2,1], [2,3,3,1], [6,6,3,1], [4,6,4,2], [8,9,5,2], [6,8,7,3]]
func check(_ board: [BingoIncident?], size: Int, expected: [Int]) {
    let entries = board.compactMap { $0 }
    precondition(board.count == size * size)
    precondition(board.indices.filter { board[$0] == nil } == (size == 5 ? [12] : []))
    precondition(Set(entries.map(\.id)).count == entries.count)
    precondition(Set(entries.map(\.category)).count >= size + 1)
    let groups = entries.compactMap(\.exclusivityGroup)
    precondition(Set(groups).count == groups.count)
    precondition(BingoRarity.allCases.map { tier in entries.filter { $0.rarity == tier }.count } == expected)
    let rows = (0..<size).map { r in (0..<size).map { r * size + $0 } }
    let columns = (0..<size).map { c in (0..<size).map { $0 * size + c } }
    let diagonals = [(0..<size).map { $0 * size + $0 }, (0..<size).map { ($0 + 1) * (size - 1) }]
    precondition((rows + columns + diagonals).contains { line in
        line.allSatisfy { board[$0]?.rarity != .uncommon && board[$0]?.rarity != .rare }
    })
}
for size in 3...5 {
    for chaos in [false, true] {
        let expected = quotas[2 * (size - 3) + (chaos ? 1 : 0)]
        var history: [[String]] = []
        for _ in 0..<1000 {
            let recent = Set(history.joined())
            let generator = BingoBoardGenerator(catalog: catalog, recentIDs: recent)
            var board = generator.board(size: size, chaos: chaos)
            check(board, size: size, expected: expected)
            let entries = board.compactMap { $0 }
            let ids = Set(entries.map(\.id))
            for tier in BingoRarity.allCases {
                let fresh = catalog.filter { $0.rarity == tier && !recent.contains($0.id) }
                if let chosen = generator.choose(from: fresh + catalog.filter { $0.rarity == tier }), !fresh.isEmpty {
                    precondition(!recent.contains(chosen.id))
                }
            }
            history = Array((history + [Array(ids)]).suffix(3))
            let index = board.indices.filter { board[$0] != nil }.randomElement()!
            let others = board.enumerated().filter { $0.offset != index }.compactMap { $0.element }
            let replacement = generator.replacement(for: board[index]!.rarity, excluding: ids,
                titles: Set(entries.map(\.text)), groups: Set(others.compactMap(\.exclusivityGroup)),
                otherThemes: Set(others.map(\.category)), size: size)!
            precondition(!ids.contains(replacement.id))
            board[index] = replacement
            check(board, size: size, expected: expected)
        }
        print("OK: 1000 Bretter und Feldtausche, Größe \(size), Chaos \(chaos)")
    }
}
