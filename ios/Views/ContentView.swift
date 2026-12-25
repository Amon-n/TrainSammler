import SwiftUI
import SwiftData

@MainActor
public struct ContentView: View {
    @State private var selectedTab: TabItem = .quickSpot
    @State private var logbookSection: SpottedHistoryView.LogbookSection = .spottings
    
    enum TabItem: Hashable {
        case quickSpot
        case catalog
        case bingo
        case history
        case stats
    }

    public init() {
        #if DEBUG
        let args = ProcessInfo.processInfo.arguments
        if let idx = args.firstIndex(of: "-demoTab"), args.indices.contains(idx + 1) {
            switch args[idx + 1].lowercased() {
            case "spotten": _selectedTab = State(initialValue: .quickSpot)
            case "dex": _selectedTab = State(initialValue: .catalog)
            case "bingo": _selectedTab = State(initialValue: .bingo)
            case "logbuch": _selectedTab = State(initialValue: .history)
            case "stats": _selectedTab = State(initialValue: .stats)
            default: break
            }
        }
        #endif
    }

    #if DEBUG
    init(initialTabForReview: TabItem) {
        _selectedTab = State(initialValue: initialTabForReview)
    }
    #endif
    
    public var body: some View {
        TabView(selection: $selectedTab) {
            QuickSpotView()
                .tabItem {
                    Label("Spotten", systemImage: "bolt.fill")
                }
                .tag(TabItem.quickSpot)
            
            TrainCatalogView()
                .tabItem {
                    Label("Train-Dex", systemImage: "tram.fill")
                }
                .tag(TabItem.catalog)
            
            DBBingoView(onOpenLogbook: {
                logbookSection = .bingo
                selectedTab = .history
            })
            .tabItem {
                Label("DB-Bingo", systemImage: "checkerboard.rectangle")
            }
            .tag(TabItem.bingo)
            
            SpottedHistoryView(selectedSection: $logbookSection)
                .tabItem {
                    Label("Logbuch", systemImage: "clock.arrow.circlepath")
                }
                .tag(TabItem.history)
            
            StatsView()
                .tabItem {
                    Label("Statistiken", systemImage: "chart.bar.xaxis")
                }
                .tag(TabItem.stats)
        }
        .tint(AppTheme.brandText)
    }
}

#Preview {
    ContentView()
        .modelContainer(for: [TrainModel.self, SpottedTrain.self, BingoGame.self, BingoCell.self], inMemory: true)
}
