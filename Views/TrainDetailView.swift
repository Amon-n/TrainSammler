import SwiftUI
import SwiftData
import PhotosUI

public enum DetailPhotoItem: Identifiable, Hashable {
    case user(id: UUID, data: Data, station: String?, date: Date)
    case catalog(photo: TrainPhotoDetail)
    
    public var id: String {
        switch self {
        case .user(let uid, _, _, _):
            return "user_\(uid.uuidString)"
        case .catalog(let photo):
            return "cat_\(photo.assetName)"
        }
    }
}

@MainActor
public struct TrainDetailView: View {
    let train: TrainModel
    
    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var modelContext
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    
    @State private var selectedPhotoIndex: Int = 0
    @State private var isShowingSpotSheet = false
    @State private var spotSuccessToast = false
    @State private var lastEarnedSpotXP: Int = 0
    @State private var selectedAttributionPhoto: TrainPhotoDetail? = nil
    @State private var previewSpot: SpottedTrain? = nil
    @State private var editingSpot: SpottedTrain? = nil
    @State private var showingDirectCamera = false
    @State private var showCameraUnavailableAlert = false
    
    // Direkt-Spotting Form
    @State private var tzInput: String = ""
    @State private var notesInput: String = ""
    @State private var formError: String?
    @State private var selectedPhotoItem: PhotosPickerItem?
    @State private var capturedPhotoData: Data?
    
    enum SpotField: Hashable {
        case tz
        case notes
    }
    @FocusState private var spotFocusedField: SpotField?
    
    @State private var locationManager = LocationManager()
    
    public init(train: TrainModel) {
        self.train = train
    }
    
    /// Alle verfügbaren Fotos: Zuerst persönliche Nutzer-Fotos, dann alle offiziellen Katalog-Bilder
    private var allPhotos: [DetailPhotoItem] {
        var items: [DetailPhotoItem] = []
        
        for spot in train.spottings.sorted(by: { $0.spottedAt > $1.spottedAt }) {
            if let data = spot.photoData {
                items.append(.user(id: spot.id, data: data, station: spot.stationOrLocationName, date: spot.spottedAt))
            }
        }
        
        for photo in train.galleryPhotos {
            items.append(.catalog(photo: photo))
        }
        
        return items
    }
    
    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: AppTheme.Spacing.lg) {
                    // 1. Flüssig wischbare Bildergalerie, Thumbnail-Leiste & aktive Bildbeschreibung
                    heroGallerySection
                    
                    // 2. Titel & Baureihe & Seltenheit
                    titleCard
                    
                    // 3. Schnell-Fakten (Speed, Category, Status)
                    quickFactsSection
                    
                    // 4. Spotter-Guide ("Woran erkenne ich ihn?")
                    spotterGuideSection
                    
                    // 5. Beschreibung & Details
                    overviewSection
                    
                    // 6. Deine Sichtungen (inkl. Fotovorschau)
                    pastSpottingsSection
                    
                    // 7. Action Button: Jetzt erfassen
                    spotActionButton
                }
                .padding(.top, AppTheme.Spacing.xs)
            }
            .background(AppTheme.canvas)
            .navigationTitle(train.seriesCode)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Fertig") { dismiss() }
                        .fontWeight(.semibold)
                }
            }
            .sheet(isPresented: $isShowingSpotSheet) {
                directSpotSheet
            }
            .sheet(item: $selectedAttributionPhoto) { photo in
                PhotoAttributionDetailSheet(photo: photo)
            }
            .sheet(item: $previewSpot) { spot in
                PhotoPreviewSheet(spot: spot)
            }
            .sheet(item: $editingSpot) { spot in
                EditSpottingSheet(spot: spot)
            }
            .overlay(alignment: .top) {
                if spotSuccessToast {
                    successToast
                }
            }
            .onChange(of: isShowingSpotSheet) { _, showing in
                if showing {
                    locationManager.requestLocation()
                }
            }
            .task(id: spotSuccessToast) {
                guard spotSuccessToast else { return }
                try? await Task.sleep(for: .seconds(2.5))
                guard !Task.isCancelled else { return }
                withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                    spotSuccessToast = false
                }
            }
        }
    }
    
    // MARK: - 1. Hero Gallery, Thumbnails & Aktive Bildunterschrift
    
    private var heroGallerySection: some View {
        let photos = allPhotos
        let safeIndex = min(selectedPhotoIndex, max(0, photos.count - 1))

        return VStack(spacing: 10) {
            // A. Großer wischbarer Image Slider (ohne überladenen Text am unteren Bildrand)
            TabView(selection: $selectedPhotoIndex) {
                ForEach(Array(photos.enumerated()), id: \.element.id) { index, photo in
                    ZStack(alignment: .top) {
                        switch photo {
                        case .user(_, let data, _, _):
                            if let uiImg = UIImage(data: data) {
                                Image(uiImage: uiImg)
                                    .resizable()
                                    .aspectRatio(contentMode: .fill)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 235)
                                    .clipped()
                            } else {
                                Color.secondary.opacity(0.12)
                                    .frame(height: 235)
                            }
                        case .catalog(let catPhoto):
                            TrainImageView(assetName: catPhoto.assetName, isSilhouette: false)
                                .frame(maxWidth: .infinity)
                                .frame(height: 235)
                                .clipped()
                        }
                        
                        LinearGradient(
                            colors: [.black.opacity(0.45), .clear],
                            startPoint: .top,
                            endPoint: .center
                        )
                        .allowsHitTesting(false)
                        
                        HStack {
                            switch photo {
                            case .user(let uid, _, let station, _):
                                Button {
                                    if let spot = train.spottings.first(where: { $0.id == uid }) {
                                        previewSpot = spot
                                    }
                                } label: {
                                    UserPhotoBadge(text: station != nil ? "Dein Foto · \(station!)" : "Dein Foto")
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("Eigenes Foto im Vollbild öffnen")
                            case .catalog(let catPhoto):
                                HStack(spacing: 5) {
                                    Image(systemName: "photo.on.rectangle.angled")
                                        .font(.system(size: 11))
                                    Text(catPhoto.label)
                                        .font(.caption2.weight(.bold))
                                }
                                .foregroundStyle(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(.ultraThinMaterial, in: Capsule())
                            }
                            
                            Spacer()
                            
                            Text("\(index + 1) / \(photos.count)")
                                .font(.caption2.weight(.bold))
                                .monospacedDigit()
                                .foregroundStyle(.white)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(Color.black.opacity(0.6), in: Capsule())
                        }
                        .padding(AppTheme.Spacing.sm)
                    }
                    .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous)
                            .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
                    )
                    .tag(index)
                }
            }
            .frame(height: 235)
            .tabViewStyle(.page(indexDisplayMode: .never))
            .padding(.horizontal, AppTheme.Spacing.md)
            
            // B. Interaktive Thumbnail-Leiste
            if photos.count > 1 {
                ScrollViewReader { proxy in
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: AppTheme.Spacing.xs) {
                            ForEach(Array(photos.enumerated()), id: \.element.id) { index, photo in
                                Button {
                                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                                        selectedPhotoIndex = index
                                    }
                                } label: {
                                    ZStack(alignment: .bottomTrailing) {
                                        switch photo {
                                        case .user(let uid, let data, _, _):
                                            if let uiImg = ImageCompressor.thumbnail(id: uid, data: data, maxPixelSize: 180) {
                                                Image(uiImage: uiImg)
                                                    .resizable()
                                                    .aspectRatio(contentMode: .fill)
                                                    .frame(width: 58, height: 40)
                                                    .clipped()
                                            }
                                            Image(systemName: "camera.fill")
                                                .font(.system(size: 7))
                                                .foregroundStyle(AppTheme.gold)
                                                .padding(3)
                                                .background(Color.black.opacity(0.75), in: Circle())
                                                .padding(2)
                                        case .catalog(let photo):
                                            TrainImageView(assetName: photo.assetName, isSilhouette: false)
                                                .frame(width: 58, height: 40)
                                                .clipped()
                                        }
                                    }
                                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                                            .stroke(safeIndex == index ? AppTheme.brand : Color.clear, lineWidth: 2.5)
                                    )
                                    .opacity(safeIndex == index ? 1.0 : 0.55)
                                }
                                .accessibilityLabel(thumbnailAccessibilityLabel(for: photo, index: index, total: photos.count))
                                .id(index)
                            }
                        }
                        .padding(.horizontal, AppTheme.Spacing.md)
                        .padding(.vertical, 2)
                    }
                    .onChange(of: selectedPhotoIndex) { _, newIndex in
                        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                            proxy.scrollTo(newIndex, anchor: .center)
                        }
                    }
                }
            }

            // C. Kompakte Detailzeile zum aktiv ausgewählten Bild (ersetzt doppelte Galerieliste)
            if photos.indices.contains(safeIndex) {
                activePhotoCaptionCard(for: photos[safeIndex])
                    .padding(.horizontal, AppTheme.Spacing.md)
            }
        }
    }

    private func thumbnailAccessibilityLabel(for photo: DetailPhotoItem, index: Int, total: Int) -> String {
        switch photo {
        case .user(_, _, let station, _):
            return "Eigenes Foto \(index + 1) von \(total)" + (station.map { ", \($0)" } ?? "")
        case .catalog(let catPhoto):
            return "Katalogfoto \(index + 1) von \(total): \(catPhoto.label)"
        }
    }

    @ViewBuilder
    private func activePhotoCaptionCard(for photo: DetailPhotoItem) -> some View {
        switch photo {
        case .user(let uid, _, let station, let date):
            HStack(spacing: AppTheme.Spacing.sm) {
                Image(systemName: "camera.fill")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(AppTheme.gold)
                    .frame(width: 28, height: 28)
                    .background(AppTheme.gold.opacity(0.14), in: Circle())

                VStack(alignment: .leading, spacing: 2) {
                    Text(station ?? "Deine Zugsichtung")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Text("Aufgenommen am \(date.formatted(date: .abbreviated, time: .shortened))")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                Spacer()

                if let spot = train.spottings.first(where: { $0.id == uid }) {
                    Button {
                        previewSpot = spot
                    } label: {
                        Label("Vollbild", systemImage: "arrow.up.left.and.down.right.magnifyingglass")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(AppTheme.brand)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(AppTheme.brand.opacity(0.1), in: Capsule())
                    }
                    .accessibilityLabel("Foto im Vollbild ansehen")
                }
            }
            .appCard(radius: AppTheme.Radius.tile, padding: 10)

        case .catalog(let catPhoto):
            HStack(alignment: .top, spacing: 10) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(catPhoto.characteristicDescription)
                        .font(.caption)
                        .foregroundStyle(.primary)
                        .fixedSize(horizontal: false, vertical: true)

                    HStack(spacing: 4) {
                        Image(systemName: "c.circle")
                            .font(.caption2)
                        Text("\(catPhoto.photographer) · \(catPhoto.license)")
                            .font(.caption2)
                    }
                    .foregroundStyle(.secondary)
                }

                Spacer(minLength: 4)

                Button {
                    selectedAttributionPhoto = catPhoto
                } label: {
                    Image(systemName: "info.circle")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(AppTheme.brand)
                        .frame(width: 30, height: 30)
                        .background(AppTheme.brand.opacity(0.1), in: Circle())
                }
                .accessibilityLabel("Bildnachweis und Lizenzdetails anzeigen")
            }
            .appCard(radius: AppTheme.Radius.tile, padding: AppTheme.Spacing.sm)
        }
    }
    
    // MARK: - 2. Titel-Karte
    
    private var titleCard: some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 4) {
                Text(train.seriesCode)
                    .font(.title2.weight(.heavy))
                    .foregroundStyle(.primary)
                
                Text(train.commercialName)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            
            Spacer()
            
            RarityBadgeView(rarity: train.rarity, style: train.rarity == .legendary ? .glowing : .standard)
        }
        .padding(.horizontal, AppTheme.Spacing.md)
    }
    
    // MARK: - 3. Schnell-Fakten
    
    private var quickFactsSection: some View {
        HStack(spacing: 10) {
            if let speed = train.maxSpeedKmH {
                FactPill(icon: "speedometer", title: "Top-Speed", value: "\(speed) km/h")
            }
            
            FactPill(
                icon: train.category.icon,
                title: "Kategorie",
                value: train.category.shortLabel
            )
            
            FactPill(
                icon: train.isSpotted ? "checkmark.seal.fill" : "lock.fill",
                title: "Status",
                value: train.isSpotted ? "\(train.spotCount)× Gespottet" : "Unentdeckt",
                iconColor: train.isSpotted ? AppTheme.success : .secondary,
                valueColor: train.isSpotted ? AppTheme.success : .secondary
            )
        }
        .padding(.horizontal, AppTheme.Spacing.md)
    }
    
    // MARK: - 4. Spotter-Guide
    
    private var spotterGuideSection: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Label("Woran erkenne ich ihn?", systemImage: "binoculars.fill")
                    .font(.headline)
                    .foregroundStyle(.primary)
                Spacer()
                Text("Spotter-Guide")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(AppTheme.brand)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(AppTheme.brand.opacity(0.12), in: Capsule())
            }
            
            VStack(spacing: 10) {
                ForEach(train.spotterFeatures) { feature in
                    HStack(alignment: .top, spacing: AppTheme.Spacing.sm) {
                        Image(systemName: feature.icon)
                            .font(.system(size: 14, weight: .bold))
                            .foregroundStyle(train.rarity == .common ? AppTheme.brand : train.rarity.color)
                            .frame(width: 32, height: 32)
                            .background(
                                (train.rarity == .common ? AppTheme.brand : train.rarity.color).opacity(0.12),
                                in: Circle()
                            )
                        
                        VStack(alignment: .leading, spacing: 2) {
                            Text(feature.title)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                            Text(feature.description)
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(10)
                    .background(AppTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                }
            }
        }
        .appCard(radius: AppTheme.Radius.hero, padding: AppTheme.Spacing.md)
        .padding(.horizontal, AppTheme.Spacing.md)
    }
    
    // MARK: - 5. Übersicht & Besonderheiten
    
    private var overviewSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Über diese Baureihe")
                .font(.headline)
            
            Text(train.overviewDescription)
                .font(.body)
                .foregroundStyle(.secondary)
                .lineSpacing(4)
            
            if let desig = train.designation {
                Divider()
                    .padding(.vertical, 4)
                
                HStack {
                    Text("Besonderheit / Taufname")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                    Spacer()
                    Text(desig)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.primary)
                        .multilineTextAlignment(.trailing)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .appCard(radius: AppTheme.Radius.hero, padding: 18)
        .padding(.horizontal, AppTheme.Spacing.md)
    }
    
    // MARK: - 6. Deine Sichtungen

    private var collectedTzUnits: [String] {
        var seen = Set<String>()
        var ordered: [String] = []
        for spot in train.spottings.sorted(by: { $0.spottedAt > $1.spottedAt }) {
            if let tz = SpottedTrain.normalizedTz(spot.tzNumber), !seen.contains(tz) {
                seen.insert(tz)
                ordered.append(tz)
            }
        }
        return ordered
    }

    private var pastSpottingsSection: some View {
        let tzUnits = collectedTzUnits

        return VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            SectionHeaderView(
                title: "Deine Sichtungen",
                trailing: "\(train.spotCount)"
            )
            .padding(.horizontal, AppTheme.Spacing.md)

            if !tzUnits.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    Text("Gesammelte Triebzüge (\(tzUnits.count))")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, AppTheme.Spacing.md)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: AppTheme.Spacing.xs) {
                            ForEach(tzUnits, id: \.self) { tz in
                                Label("Tz \(tz)", systemImage: "number")
                                    .font(.caption.weight(.semibold))
                                    .monospacedDigit()
                                    .foregroundStyle(AppTheme.brand)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 5)
                                    .background(AppTheme.brand.opacity(0.12), in: Capsule())
                            }
                        }
                        .padding(.horizontal, AppTheme.Spacing.md)
                    }
                }
            }

            if train.spottings.isEmpty {
                VStack(spacing: AppTheme.Spacing.xs) {
                    Image(systemName: "camera.viewfinder")
                        .font(.largeTitle)
                        .foregroundStyle(.secondary)
                    Text("Noch kein Eintrag im Logbuch")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                    Text("Sobald du diesen Zug am Gleis erfasst, wird er mit deinen Fotos hier gespeichert.")
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, AppTheme.Spacing.lg)
                }
                .frame(maxWidth: .infinity)
                .appCard(radius: AppTheme.Radius.card, padding: AppTheme.Spacing.lg)
                .padding(.horizontal, AppTheme.Spacing.md)
            } else {
                VStack(spacing: AppTheme.Spacing.xs) {
                    ForEach(train.spottings.sorted { $0.spottedAt > $1.spottedAt }) { spot in
                        Button {
                            if spot.photoData != nil {
                                previewSpot = spot
                            } else {
                                editingSpot = spot
                            }
                        } label: {
                            HStack(spacing: AppTheme.Spacing.sm) {
                                if let data = spot.photoData,
                                   let uiImg = ImageCompressor.thumbnail(id: spot.id, data: data, maxPixelSize: 160) {
                                    ZStack(alignment: .bottomTrailing) {
                                        Image(uiImage: uiImg)
                                            .resizable()
                                            .aspectRatio(contentMode: .fill)
                                            .frame(width: 44, height: 44)
                                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                                        
                                        Image(systemName: "arrow.up.left.and.down.right.magnifyingglass")
                                            .font(.system(size: 7, weight: .bold))
                                            .foregroundStyle(.white)
                                            .padding(2)
                                            .background(Color.black.opacity(0.65), in: Circle())
                                            .padding(1)
                                    }
                                } else {
                                    Image(systemName: "tram.fill")
                                        .foregroundStyle(train.rarity == .common ? AppTheme.brand : train.rarity.color)
                                        .frame(width: 38, height: 38)
                                        .background(
                                            (train.rarity == .common ? AppTheme.brand : train.rarity.color).opacity(0.12),
                                            in: Circle()
                                        )
                                }
                                
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(spot.stationOrLocationName ?? "Standort erfasst")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                    if let tz = spot.tzNumber, !tz.isEmpty {
                                        Text("Triebzug: \(tz)")
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                    if let notes = spot.notes, !notes.isEmpty {
                                        Text(notes)
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                            .lineLimit(2)
                                    }
                                }
                                
                                Spacer()
                                
                                Text(spot.spottedAt.formatted(date: .abbreviated, time: .omitted))
                                    .font(.caption2)
                                    .foregroundStyle(.tertiary)
                            }
                            .appCard(radius: 14, padding: AppTheme.Spacing.sm)
                        }
                        .buttonStyle(ScalePressButtonStyle())
                        .contextMenu {
                            Button {
                                editingSpot = spot
                            } label: {
                                Label("Sichtung bearbeiten", systemImage: "pencil")
                            }

                            if spot.photoData != nil {
                                Button {
                                    previewSpot = spot
                                } label: {
                                    Label("Foto ansehen", systemImage: "photo")
                                }
                            }

                            ShareLink(
                                item: LazySpottingShareCard(spot: spot),
                                subject: Text("\(train.seriesCode) gespottet!"),
                                preview: SharePreview(train.seriesCode)
                            ) {
                                Label("Als Bild-Karte teilen", systemImage: "square.and.arrow.up")
                            }
                        }
                    }
                }
                .padding(.horizontal, AppTheme.Spacing.md)
            }
        }
    }
    
    // MARK: - 7. Action Button
    
    private var spotActionButton: some View {
        Button {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            isShowingSpotSheet = true
        } label: {
            HStack(spacing: AppTheme.Spacing.xs) {
                Image(systemName: "bolt.fill")
                Text("Diesen Zug jetzt erfassen")
            }
        }
        .buttonStyle(PrimaryActionButtonStyle())
        .padding(.horizontal, AppTheme.Spacing.md)
        .padding(.top, 4)
        .padding(.bottom, AppTheme.Spacing.xl)
    }
    
    // MARK: - Direkt-Spotting Sheet
    
    private var directSpotSheet: some View {
        NavigationStack {
            Form {
                Section("Zug") {
                    HStack {
                        TrainImageView(assetName: train.assetName, isSilhouette: false)
                            .frame(width: 60, height: 42)
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(train.seriesCode)
                                .font(.headline)
                            Text(train.commercialName)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        RarityBadgeView(rarity: train.rarity, style: .minimal)
                    }
                }
                
                Section("Standort & Details") {
                    HStack {
                        Image(systemName: "location.fill")
                            .foregroundStyle(AppTheme.brand)
                        Text(locationManager.currentPlaceName.isEmpty ? "Standort wird ermittelt..." : locationManager.currentPlaceName)
                            .font(.subheadline)
                    }
                    
                    TextField("Triebzug-Nummer (z.B. Tz 408 015)", text: $tzInput)
                        .focused($spotFocusedField, equals: .tz)
                        .submitLabel(.next)
                        .onSubmit { spotFocusedField = .notes }
                    
                    TextField("Notizen (optional)", text: $notesInput)
                        .focused($spotFocusedField, equals: .notes)
                        .submitLabel(.done)
                        .onSubmit { spotFocusedField = nil }
                }
                
                Section("Eigenes Foto (Optional)") {
                    if let data = capturedPhotoData, let uiImage = UIImage(data: data) {
                        ZStack(alignment: .topTrailing) {
                            Image(uiImage: uiImage)
                                .resizable()
                                .scaledToFill()
                                .frame(maxWidth: .infinity)
                                .frame(height: 150)
                                .clipped()
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                            
                            Button {
                                capturedPhotoData = nil
                                selectedPhotoItem = nil
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.title2)
                                    .foregroundStyle(.white, .black.opacity(0.6))
                                    .padding(8)
                            }
                            .accessibilityLabel("Foto entfernen")
                        }
                    } else {
                        Button {
                            if CameraPickerView.isCameraAvailable {
                                showingDirectCamera = true
                            } else {
                                showCameraUnavailableAlert = true
                            }
                        } label: {
                            Label("Kamera aufnehmen", systemImage: "camera.fill")
                                .foregroundStyle(AppTheme.brand)
                        }

                        let pickerTitle = selectedPhotoItem == nil ? "Aus Mediathek wählen" : "Foto lädt …"
                        PhotosPicker(selection: $selectedPhotoItem, matching: .images) {
                            Label(pickerTitle, systemImage: "photo.on.rectangle")
                                .foregroundStyle(AppTheme.brand)
                        }
                    }
                }
            }
            .loadSpotPhoto(selection: $selectedPhotoItem, data: $capturedPhotoData, error: $formError)
            .operationError($formError)
            .scrollDismissesKeyboard(.interactively)
            .fullScreenCover(isPresented: $showingDirectCamera) {
                CameraPickerView { compressedData in
                    selectedPhotoItem = nil
                    capturedPhotoData = compressedData
                }
                .ignoresSafeArea()
            }
            .alert("Kamera nicht verfügbar", isPresented: $showCameraUnavailableAlert) {
                Button("OK", role: .cancel) {}
            } message: {
                Text("Auf diesem Gerät steht aktuell keine Live-Kamera zur Verfügung. Nutze stattdessen „Aus Mediathek wählen“.")
            }
            .navigationTitle("Zug erfassen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Fertig") {
                        spotFocusedField = nil
                    }
                    .fontWeight(.semibold)
                }
                ToolbarItem(placement: .cancellationAction) {
                    Button("Abbrechen") { isShowingSpotSheet = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Speichern") {
                        saveDirectSpot()
                    }
                    .disabled(selectedPhotoItem != nil && capturedPhotoData == nil)
                    .fontWeight(.bold)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
    
    private func saveDirectSpot() {
        let isFirstCatch = !train.isSpotted
        let normalizedInputTz = SpottedTrain.normalizedTz(tzInput)
        let existingTzUnits = Set(train.spottings.compactMap { SpottedTrain.normalizedTz($0.tzNumber) })
        let tzBonus = (normalizedInputTz != nil && !existingTzUnits.contains(normalizedInputTz!)) ? StatsCalculator.uniqueTzBonusPoints : 0
        lastEarnedSpotXP = (isFirstCatch ? (train.rarity.points * 2) : train.rarity.points) + tzBonus

        let coord = locationManager.lastLocation?.coordinate
        let newSpot = SpottedTrain(
            spottedAt: Date(),
            tzNumber: tzInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : tzInput.trimmingCharacters(in: .whitespacesAndNewlines),
            latitude: coord?.latitude,
            longitude: coord?.longitude,
            stationOrLocationName: QuickSpotViewModel.sanitizeStationName(locationManager.currentPlaceName),
            photoData: capturedPhotoData,
            notes: notesInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : notesInput.trimmingCharacters(in: .whitespacesAndNewlines),
            trainModel: train
        )
        modelContext.insert(newSpot)
        do {
            try modelContext.save()
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            isShowingSpotSheet = false
            capturedPhotoData = nil
            selectedPhotoItem = nil
            tzInput = ""
            notesInput = ""
            selectedPhotoIndex = 0
            withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                spotSuccessToast = true
            }
        } catch {
            modelContext.rollback()
            formError = error.localizedDescription
        }
    }
    
    private var successToast: some View {
        AppToastBanner(
            icon: "checkmark.circle.fill",
            tint: AppTheme.success,
            title: "Erfolgreich erfasst!",
            subtitle: "+\(lastEarnedSpotXP) Sammler-XP hinzugefügt"
        )
        .transition(.move(edge: .top).combined(with: .opacity))
    }
}

// MARK: - Fact Pill Component
private struct FactPill: View {
    let icon: String
    let title: String
    let value: String
    var iconColor: Color = AppTheme.brand
    var valueColor: Color = .primary
    
    var body: some View {
        VStack(spacing: 6) {
            Image(systemName: icon)
                .font(.title3)
                .foregroundStyle(iconColor)
            
            Text(title)
                .font(.caption2)
                .foregroundStyle(.secondary)
            
            Text(value)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(valueColor)
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity)
        .appCard(radius: 14, padding: 10)
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Foto-Attribution Detail Sheet
struct PhotoAttributionDetailSheet: View {
    let photo: TrainPhotoDetail
    @Environment(\.dismiss) private var dismiss
    
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    TrainImageView(assetName: photo.assetName, isSilhouette: false)
                        .frame(maxWidth: .infinity)
                        .frame(height: 220)
                        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous))
                        .clipped()
                    
                    VStack(alignment: .leading, spacing: 6) {
                        Text(photo.label)
                            .font(.title3.bold())
                        Text(photo.characteristicDescription)
                            .font(.body)
                            .foregroundStyle(.secondary)
                    }
                    
                    VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
                        Text("Bildnachweis & Lizenz")
                            .font(.headline)
                        
                        VStack(spacing: 10) {
                            HStack {
                                Text("Urheber / Fotograf:")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                                Spacer()
                                Text(photo.photographer)
                                    .font(.subheadline.weight(.semibold))
                                    .multilineTextAlignment(.trailing)
                            }
                            Divider()
                            HStack {
                                Text("Lizenz:")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                                Spacer()
                                Text(photo.license)
                                    .font(.subheadline.weight(.semibold))
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(AppTheme.brand.opacity(0.12), in: Capsule())
                            }
                            if let urlStr = photo.commonsUrl, let url = URL(string: urlStr) {
                                Divider()
                                Link(destination: url) {
                                    HStack {
                                        Label("Auf Wikimedia Commons ansehen", systemImage: "arrow.up.right.square")
                                            .font(.subheadline.weight(.medium))
                                        Spacer()
                                        Image(systemName: "chevron.right")
                                            .font(.caption2)
                                    }
                                }
                                .padding(.top, 4)
                            }
                        }
                        .appCard(radius: AppTheme.Radius.tile, padding: 14)
                    }
                }
                .padding(AppTheme.Spacing.md)
            }
            .background(AppTheme.canvas)
            .navigationTitle("Bildnachweis")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Schließen") { dismiss() }
                        .fontWeight(.semibold)
                }
            }
        }
    }
}
