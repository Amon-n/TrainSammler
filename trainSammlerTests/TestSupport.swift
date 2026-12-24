import Foundation
import SwiftData
import UIKit
@testable import trainSammler

@MainActor
enum TestSupport {
    static func makeInMemoryContainer() throws -> ModelContainer {
        let schema = Schema([TrainModel.self, SpottedTrain.self, BingoGame.self, BingoCell.self])
        let config = ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)
        return try ModelContainer(for: schema, configurations: [config])
    }

    static func makeTestPhotoData(color: UIColor = .systemRed) -> Data {
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: 64, height: 64))
        let image = renderer.image { ctx in
            color.setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: 64, height: 64))
        }
        return image.jpegData(compressionQuality: 0.7) ?? Data([0xFF, 0xD8, 0xFF, 0xE0])
    }
}
