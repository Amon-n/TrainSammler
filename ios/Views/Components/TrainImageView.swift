import SwiftUI
import UIKit

/// Kuratierte Bildausschnitte für die 50 Katalog-Titelbilder, damit Fahrzeugfronten
/// im Sammelkarten-Format nicht abgeschnitten werden (ohne Verzerrung oder schwarze Ränder).
public enum TrainImageFraming {
    public static func focalPoint(for assetName: String) -> UnitPoint {
        switch assetName {
        case "ice_regenbogen":        return UnitPoint(x: 0.15, y: 0.50)
        case "ice_europa":            return UnitPoint(x: 0.08, y: 0.50)
        case "ice_4_brd":             return UnitPoint(x: 0.18, y: 0.50)
        case "ice_s":                 return UnitPoint(x: 0.22, y: 0.50)
        case "ice_605_trainlab":      return UnitPoint(x: 0.18, y: 0.50)
        case "ice_3_velaro":          return UnitPoint(x: 0.15, y: 0.50)
        case "ice_3m_multi":          return UnitPoint(x: 0.08, y: 0.50)
        case "ice_4":                 return UnitPoint(x: 0.16, y: 0.50)
        case "ice_4_altengronau":     return UnitPoint(x: 0.12, y: 0.50)
        case "ice_4_front":           return UnitPoint(x: 0.18, y: 0.50)
        case "ice_t":                 return UnitPoint(x: 0.86, y: 0.50)
        case "ice_1":                 return UnitPoint(x: 0.72, y: 0.50)
        case "ice_l_cab":             return UnitPoint(x: 0.24, y: 0.50)
        case "sbb_giruno_zurich":     return UnitPoint(x: 0.14, y: 0.50)
        case "oebb_railjet":          return UnitPoint(x: 0.72, y: 0.50)
        case "br_101":                return UnitPoint(x: 0.35, y: 0.50)
        case "ic2_twindexx_cab":      return UnitPoint(x: 0.16, y: 0.50)
        case "ic2_kiss":              return UnitPoint(x: 0.72, y: 0.50)
        case "nightjet_cab":          return UnitPoint(x: 0.70, y: 0.50)
        case "talent_2":              return UnitPoint(x: 0.88, y: 0.45)
        case "mireo":                 return UnitPoint(x: 0.18, y: 0.50)
        case "coradia_continental":   return UnitPoint(x: 0.16, y: 0.50)
        case "coradia_lint":          return UnitPoint(x: 0.68, y: 0.50)
        case "regio_shuttle_650":     return UnitPoint(x: 0.76, y: 0.50)
        case "dosto_br146":           return UnitPoint(x: 0.22, y: 0.50)
        case "stadler_kiss_regio":    return UnitPoint(x: 0.84, y: 0.50)
        case "mireo_plus_b":          return UnitPoint(x: 0.14, y: 0.50)
        case "flirt_akku":            return UnitPoint(x: 0.76, y: 0.50)
        case "br_628_red":            return UnitPoint(x: 0.22, y: 0.50)
        case "s_bahn_br430_rheinmain": return UnitPoint(x: 0.74, y: 0.50)
        case "s_bahn_br481":          return UnitPoint(x: 0.40, y: 0.50)
        case "s_bahn_br474":          return UnitPoint(x: 0.24, y: 0.50)
        case "s_bahn_br490":          return UnitPoint(x: 0.36, y: 0.50)
        case "s_bahn_br420":          return UnitPoint(x: 0.18, y: 0.50)
        default:                      return .center
        }
    }
}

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
    /// Optionaler Fokuspunkt (nil = automatisch für Katalogbilder, `.center` für Nutzerfotos).
    public var focalPoint: UnitPoint? = nil

    public init(
        assetName: String,
        fallbackSymbol: String = "tram.fill",
        contentMode: ContentMode = .fill,
        isSilhouette: Bool = false,
        showSilhouetteIndicator: Bool = false,
        isUnspottedMonochrome: Bool = false,
        customPhotoID: UUID? = nil,
        customPhotoData: Data? = nil,
        maxPixelSize: CGFloat = 600,
        focalPoint: UnitPoint? = nil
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
        self.focalPoint = focalPoint
    }

    private func resolvedImage() -> (image: UIImage, isCustom: Bool)? {
        if let customPhotoID, let customPhotoData,
           let thumb = ImageCompressor.thumbnail(
               id: customPhotoID,
               data: customPhotoData,
               maxPixelSize: maxPixelSize
           ) {
            return (thumb, true)
        }
        if let asset = UIImage(named: assetName) {
            return (asset, false)
        }
        return nil
    }

    @ViewBuilder
    private func positionedImage(_ uiImage: UIImage, isCustom: Bool, containerSize: CGSize) -> some View {
        let imgSize = uiImage.size
        let targetFocal = focalPoint ?? (isCustom ? .center : TrainImageFraming.focalPoint(for: assetName))

        if contentMode == .fill,
           imgSize.width > 0, imgSize.height > 0,
           containerSize.width > 0, containerSize.height > 0 {
            let scale = max(containerSize.width / imgSize.width, containerSize.height / imgSize.height)
            let scaledW = imgSize.width * scale
            let scaledH = imgSize.height * scale
            let offsetX = (0.5 - targetFocal.x) * max(0, scaledW - containerSize.width)
            let offsetY = (0.5 - targetFocal.y) * max(0, scaledH - containerSize.height)

            Image(uiImage: uiImage)
                .resizable()
                .frame(width: scaledW, height: scaledH)
                .offset(x: offsetX, y: offsetY)
                .frame(width: containerSize.width, height: containerSize.height)
                .clipped()
        } else {
            Image(uiImage: uiImage)
                .resizable()
                .aspectRatio(contentMode: contentMode)
                .frame(width: containerSize.width, height: containerSize.height)
                .clipped()
        }
    }

    public var body: some View {
        GeometryReader { geo in
            ZStack {
                if let resolved = resolvedImage() {
                    if isUnspottedMonochrome {
                        positionedImage(resolved.image, isCustom: resolved.isCustom, containerSize: geo.size)
                            .saturation(0)
                            .contrast(1.06)
                    } else if isSilhouette {
                        Color(uiColor: .tertiarySystemFill)
                            .overlay(
                                positionedImage(resolved.image, isCustom: resolved.isCustom, containerSize: geo.size)
                                    .saturation(0)
                                    .contrast(1.06)
                                    .opacity(0.45)
                            )
                    } else {
                        positionedImage(resolved.image, isCustom: resolved.isCustom, containerSize: geo.size)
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
