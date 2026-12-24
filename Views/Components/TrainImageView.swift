import SwiftUI
import UIKit

public struct TrainImageView: View {
    public let assetName: String
    public var fallbackSymbol: String = "tram.fill"
    public var contentMode: ContentMode = .fill
    /// Ältere Silhouette-Darstellung (abwärtskompatibel für bestehende Aufrufer).
    public var isSilhouette: Bool = false
    /// Zeigt bei `isSilhouette` ein Fragezeichen-Symbol. Wird bei `isUnspottedMonochrome` unterdrückt.
    public var showSilhouetteIndicator: Bool = false
    /// B1/B2-Sammelkarten-Darstellung: klares Schwarz-Weiß-Foto mit voller Deckkraft ohne `?`-Overlay.
    public var isUnspottedMonochrome: Bool = false
    /// Optionales persönliches Titelbild (über `ImageCompressor.thumbnail` gecacht).
    public var customPhotoID: UUID? = nil
    public var customPhotoData: Data? = nil
    public var maxPixelSize: CGFloat = 600

    public init(
        assetName: String,
        fallbackSymbol: String = "tram.fill",
        contentMode: ContentMode = .fill,
        isSilhouette: Bool = false,
        showSilhouetteIndicator: Bool = false,
        isUnspottedMonochrome: Bool = false,
        customPhotoID: UUID? = nil,
        customPhotoData: Data? = nil,
        maxPixelSize: CGFloat = 600
    ) {
        self.assetName = assetName
        self.fallbackSymbol = fallbackSymbol
        self.contentMode = contentMode
        self.isSilhouette = isSilhouette
        self.showSilhouetteIndicator = showSilhouetteIndicator
        self.isUnspottedMonochrome = isUnspottedMonochrome
        self.customPhotoID = customPhotoID
        self.customPhotoData = customPhotoData
        self.maxPixelSize = maxPixelSize
    }

    private func resolvedImage() -> UIImage? {
        if let customPhotoID, let customPhotoData,
           let thumb = ImageCompressor.thumbnail(
               id: customPhotoID,
               data: customPhotoData,
               maxPixelSize: maxPixelSize
           ) {
            return thumb
        }
        return UIImage(named: assetName)
    }

    public var body: some View {
        GeometryReader { geo in
            ZStack {
                if let uiImage = resolvedImage() {
                    if isUnspottedMonochrome {
                        Image(uiImage: uiImage)
                            .resizable()
                            .aspectRatio(contentMode: contentMode)
                            .frame(width: geo.size.width, height: geo.size.height)
                            .clipped()
                            .saturation(0)
                            .contrast(1.06)
                    } else if isSilhouette {
                        Color(uiColor: .tertiarySystemFill)
                            .overlay(
                                Image(uiImage: uiImage)
                                    .resizable()
                                    .aspectRatio(contentMode: contentMode)
                                    .frame(width: geo.size.width, height: geo.size.height)
                                    .clipped()
                                    .saturation(0)
                                    .contrast(1.06)
                                    .opacity(0.45)
                            )
                    } else {
                        Image(uiImage: uiImage)
                            .resizable()
                            .aspectRatio(contentMode: contentMode)
                            .frame(width: geo.size.width, height: geo.size.height)
                            .clipped()
                    }
                } else {
                    ZStack {
                        AppTheme.surfaceElevated
                        Image(systemName: assetName.contains(".") ? assetName : fallbackSymbol)
                            .resizable()
                            .scaledToFit()
                            .frame(maxWidth: geo.size.width * 0.42, maxHeight: geo.size.height * 0.42)
                            .foregroundStyle(.secondary)
                            .opacity(isUnspottedMonochrome ? 0.55 : (isSilhouette ? 0.4 : 0.78))
                    }
                }

                if isSilhouette && showSilhouetteIndicator && !isUnspottedMonochrome {
                    Image(systemName: "questionmark")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.secondary)
                        .frame(width: 28, height: 28)
                        .background(.ultraThinMaterial, in: Circle())
                        .overlay(
                            Circle()
                                .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
                        )
                }
            }
        }
    }
}

#Preview {
    HStack(spacing: 16) {
        TrainImageView(assetName: "ice_3neo")
            .frame(width: 140, height: 110)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))

        TrainImageView(assetName: "ice_3neo", isUnspottedMonochrome: true)
            .frame(width: 140, height: 110)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
    }
    .padding()
    .background(AppTheme.canvas)
}
