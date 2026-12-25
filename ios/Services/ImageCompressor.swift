import Foundation
import UIKit
import ImageIO

public enum ImageCompressor {
    @MainActor
    private static let thumbnailCache: NSCache<NSString, UIImage> = {
        let cache = NSCache<NSString, UIImage>()
        cache.countLimit = 200
        cache.totalCostLimit = 64 * 1024 * 1024
        return cache
    }()

    @MainActor
    private static var cachedSizesByID: [UUID: Set<Int>] = [:]

    /// Komprimiert rohe Bilddaten (z. B. 12–48 MP aus der Fotomediathek) auf eine speicherschonende Größe.
    public static func compress(
        imageData: Data,
        maxDimension: CGFloat = 1800,
        quality: CGFloat = 0.8
    ) -> Data? {
        guard let image = UIImage(data: imageData) else { return nil }
        return compress(image: image, maxDimension: maxDimension, quality: quality)
    }

    /// Skaliert ein `UIImage` proportional auf maximal `maxDimension` px und kodiert als JPEG.
    public static func compress(
        image: UIImage,
        maxDimension: CGFloat = 1800,
        quality: CGFloat = 0.8
    ) -> Data? {
        let size = image.size
        guard size.width > 0, size.height > 0 else { return nil }

        let longestSide = max(size.width, size.height)
        let scaleFactor = longestSide > maxDimension ? (maxDimension / longestSide) : 1.0
        let targetSize = CGSize(
            width: floor(size.width * scaleFactor),
            height: floor(size.height * scaleFactor)
        )

        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        format.opaque = true

        let renderer = UIGraphicsImageRenderer(size: targetSize, format: format)
        let rendered = renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: targetSize))
        }
        return rendered.jpegData(compressionQuality: quality)
    }

    /// Erzeugt ein gecachtes, speicherschonendes Thumbnail über ImageIO ohne das Vollbild vollständig zu dekodieren.
    @MainActor
    public static func thumbnail(
        id: UUID,
        data: Data,
        maxPixelSize: CGFloat = 240
    ) -> UIImage? {
        let pixelSize = Int(maxPixelSize)
        let key = "\(id.uuidString)_\(pixelSize)" as NSString
        if let cached = thumbnailCache.object(forKey: key) {
            return cached
        }

        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixelSize
        ]

        if let source = CGImageSourceCreateWithData(data as CFData, nil),
           let cgImage = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) {
            let thumb = UIImage(cgImage: cgImage)
            let cost = cgImage.bytesPerRow * cgImage.height
            thumbnailCache.setObject(thumb, forKey: key, cost: cost)
            cachedSizesByID[id, default: []].insert(pixelSize)
            return thumb
        }

        if let fallback = UIImage(data: data) {
            let cost = Int(fallback.size.width * fallback.size.height * 4)
            thumbnailCache.setObject(fallback, forKey: key, cost: max(0, cost))
            cachedSizesByID[id, default: []].insert(pixelSize)
            return fallback
        }
        return nil
    }

    /// Entfernt gecachte Thumbnails einer Sichtung nach Bildbearbeitung oder Löschung.
    @MainActor
    public static func invalidateThumbnail(id: UUID) {
        let trackedSizes = cachedSizesByID.removeValue(forKey: id) ?? []
        let knownSizes: Set<Int> = [160, 180, 200, 220, 240, 320, 400, 600, 800, 1200]
        for size in trackedSizes.union(knownSizes) {
            thumbnailCache.removeObject(forKey: "\(id.uuidString)_\(size)" as NSString)
        }
    }
}
