import SwiftUI
import SwiftData

@main
struct TrainSammlerApp: App {
    var body: some Scene {
        WindowGroup {
            LibraryRootView()
        }
    }
}

private struct LibraryRootView: View {
    @State private var container: ModelContainer?
    @State private var loadError: String?

    var body: some View {
        Group {
            if let container {
                ContentView().modelContainer(container)
            } else if let loadError {
                ContentUnavailableView {
                    Label("Sammlung konnte nicht geöffnet werden", systemImage: "externaldrive.badge.exclamationmark")
                } description: {
                    Text(loadError)
                } actions: {
                    Button("Erneut versuchen", action: openLibrary)
                }
            } else {
                ProgressView("Sammlung wird geöffnet …")
            }
        }
        .task {
            if container == nil && loadError == nil { openLibrary() }
        }
    }

    private func openLibrary() {
        do {
            let schema = Schema([TrainModel.self, SpottedTrain.self, BingoGame.self, BingoCell.self])
            let store = try ModelContainer(for: schema, configurations: [ModelConfiguration(schema: schema)])
            try DataSeeder.seedCatalogIfNeeded(context: store.mainContext)
            container = store
            loadError = nil
        } catch {
            loadError = error.localizedDescription
        }
    }
}

extension View {
    func operationError(_ message: Binding<String?>) -> some View {
        alert("Aktion fehlgeschlagen", isPresented: Binding(
            get: { message.wrappedValue != nil },
            set: { if !$0 { message.wrappedValue = nil } }
        )) {
            Button("OK") { message.wrappedValue = nil }
        } message: {
            Text(message.wrappedValue ?? "")
        }
    }
}
