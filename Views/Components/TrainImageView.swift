import SwiftUI

public struct TrainImageView: View {
    public let assetName: String
    public var fallbackSymbol: String = "tram.fill"
    public var contentMode: ContentMode = .fill
    public var isSilhouette: Bool = false
    public var showSilhouetteIndicator: Bool = false
    
    public init(
        assetName: String,
        fallbackSymbol: String = "tram.fill",
        contentMode: ContentMode = .fill,
        isSilhouette: Bool = false,
        showSilhouetteIndicator: Bool = false
    ) {
        self.assetName = assetName
        self.fallbackSymbol = fallbackSymbol
        self.contentMode = contentMode
        self.isSilhouette = isSilhouette
        self.showSilhouetteIndicator = showSilhouetteIndicator
    }
    
    public var body: some View {
        GeometryReader { geo in
            ZStack {
                if let uiImage = UIImage(named: assetName) {
                    if isSilhouette {
                        Color(uiColor: .tertiarySystemFill)
                            .overlay(
                                Image(uiImage: uiImage)
                                    .resizable()
                                    .aspectRatio(contentMode: contentMode)
                                    .frame(width: geo.size.width, height: geo.size.height)
                                    .clipped()
                                    .saturation(0)
                                    .contrast(1.08)
                                    .opacity(0.28)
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
                        Color(uiColor: .tertiarySystemFill)
                        Image(systemName: assetName.contains(".") ? assetName : fallbackSymbol)
                            .resizable()
                            .scaledToFit()
                            .frame(maxWidth: geo.size.width * 0.45, maxHeight: geo.size.height * 0.45)
                            .foregroundStyle(.secondary)
                            .opacity(isSilhouette ? 0.35 : 0.75)
                    }
                }

                if isSilhouette && showSilhouetteIndicator {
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
    HStack(spacing: 20) {
        TrainImageView(assetName: "ice_3neo")
            .frame(width: 140, height: 100)
            .clipShape(RoundedRectangle(cornerRadius: 12))
        
        TrainImageView(assetName: "ice_3neo", isSilhouette: true)
            .frame(width: 140, height: 100)
            .clipShape(RoundedRectangle(cornerRadius: 12))
    }
    .padding()
}
