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
    @State private var toastTitle: String = "Erfolgreich erfasst!"
    @State private var toastSubtitle: String = ""
    @State private var toastTint: Color = AppTheme.success
    @State private var toastIcon: String = "checkmark.circle.fill"
    @State private var selectedAttributionPhoto: TrainPhotoDetail? = nil
    @State private var previewSpot: SpottedTrain? = nil
    @State private var editingSpot: SpottedTrain? = nil
    @State private var showingDirectCamera = false
    @State private var showCameraUnavailableAlert = false
    @State private var coverError: String? = nil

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

    /// Alle verfügbaren Fotos: Zuerst persönliche Nutzer-Fotos, dann alle offiziellen Katalog-Bilder.
    private var allPhotos: [DetailPhotoItem] {
        var items: [DetailPhotoItem] = []

        for spot in train.userPhotoSpottings {
            if let data = spot.photoData {
                items.append(.user(id: spot.id, data: data, station: spot.stationOrLocationName, date: spot.spottedAt))
            }
        }

        for photo in train.galleryPhotos {
            items.append(.catalog(photo: photo))
        }

        return items
    }

    private var hasTechnicalSpecs: Bool {
        train.maxSpeedKmH != nil || train.propulsion != nil || train.manufacturer != nil || train.builtFromYear != nil
    }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: AppTheme.Spacing.lg) {
                    if train.isLegacyEntry {
                        legacyWarningBanner
                    }

                    // 1. Wischbare Hero-Galerie, Thumbnails & aktive Bildbeschreibung + Titelbild-Aktion
                    heroGallerySection

                    // 2. Zugname, Baureihe & Seltenheit
                    titleCard

                    // 3. Technische Kennwerte & Status
                    quickFactsSection

                    // 4. Spotter-Guide
                    spotterGuideSection

                    // 5. Beschreibung & Besonderheiten
                    overviewSection

                    // 6. Typische Einsatzgebiete & Betreiber
                    if !train.regions.isEmpty || !train.operators.isEmpty {
                        deploymentSection
                    }

                    // 7. Deine Sichtungen
                    pastSpottingsSection

                    // 8. Primäre Aktion (nicht für Altbestand-Platzhalter)
                    if !train.isLegacyEntry {
                        spotActionButton
                    }
                }
                .padding(.top, AppTheme.Spacing.xs)
                .padding(.bottom, AppTheme.Spacing.md)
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
            .operationError($coverError)
            .overlay(alignment: .top) {
                if spotSuccessToast {
                    AppToastBanner(
                        icon: toastIcon,
                        tint: toastTint,
                        title: toastTitle,
                        subtitle: toastSubtitle
                    )
                    .transition(.move(edge: .top).combined(with: .opacity))
                }
            }
            .onChange(of: isShowingSpotSheet) { _, showing in
                if showing {
                    locationManager.requestLocation()
                }
            }
            .task(id: spotSuccessToast) {
                guard spotSuccessToast else { return }
                try? await Task.sleep(for: .seconds(2.6))
                guard !Task.isCancelled else { return }
                withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                    spotSuccessToast = false
                }
            }
        }
    }

    // MARK: - Legacy Banner

    private var legacyWarningBanner: some View {
        HStack(alignment: .top, spacing: AppTheme.Spacing.sm) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(AppTheme.warning)
                .font(.subheadline)

            VStack(alignment: .leading, spacing: 2) {
                Text("Altbestand BR 423 / 430")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                Text("In Version 2.1 sind BR 423 und BR 430 getrennte Einträge. Öffne deine Sichtungen im Logbuch, um sie eindeutig zuzuordnen.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .appCard(
            radius: AppTheme.Radius.card,
            padding: AppTheme.Spacing.sm,
            borderColor: AppTheme.warning.opacity(0.45),
            lineWidth: 1.2
        )
        .padding(.horizontal, AppTheme.Spacing.md)
    }

    // MARK: - 1. Hero Gallery, Thumbnails & Bildbeschreibung

    private var heroGallerySection: some View {
        let photos = allPhotos
        let safeIndex = min(selectedPhotoIndex, max(0, photos.count - 1))

        return VStack(spacing: 10) {
            TabView(selection: $selectedPhotoIndex) {
                ForEach(Array(photos.enumerated()), id: \.element.id) { index, photo in
                    ZStack(alignment: .top) {
                        switch photo {
                        case .user(let uid, let data, _, _):
                            if let uiImg = ImageCompressor.thumbnail(id: uid, data: data, maxPixelSize: 1200) ?? UIImage(data: data) {
                                Image(uiImage: uiImg)
                                    .resizable()
                                    .aspectRatio(contentMode: .fill)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 245)
                                    .clipped()
                            } else {
                                AppTheme.surfaceElevated
                                    .frame(height: 245)
                            }
                        case .catalog(let catPhoto):
                            TrainImageView(assetName: catPhoto.assetName)
                                .frame(maxWidth: .infinity)
                                .frame(height: 245)
                                .clipped()
                        }

                        LinearGradient(
                            colors: [.black.opacity(0.46), .clear],
                            startPoint: .top,
                            endPoint: .center
                        )
                        .allowsHitTesting(false)

                        HStack(spacing: 6) {
                            switch photo {
                            case .user(let uid, _, let station, _):
                                let isCover = train.customCoverSpottingID == uid
                                Button {
                                    if let spot = train.spottings.first(where: { $0.id == uid }) {
                                        previewSpot = spot
                                    }
                                } label: {
                                    UserPhotoBadge(
                                        text: isCover ? "Titelbild" : (station != nil ? "Dein Foto · \(station!)" : "Dein Foto")
                                    )
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("Eigenes Foto im Vollbild öffnen")

                            case .catalog(let catPhoto):
                                HStack(spacing: 5) {
                                    Image(systemName: "photo.on.rectangle.angled")
                                        .font(.caption2)
                                    Text(catPhoto.label)
                                        .font(.caption2.weight(.semibold))
                                }
                                .foregroundStyle(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(Color.black.opacity(0.56), in: Capsule())
                            }

                            Spacer()

                            if photos.count > 1 {
                                Text("\(index + 1)/\(photos.count)")
                                    .font(AppTheme.Typography.technicalCaption)
                                    .monospacedDigit()
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(Color.black.opacity(0.58), in: Capsule())
                            }
                        }
                        .padding(AppTheme.Spacing.sm)
                    }
                    .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous))
                    .overlay {
                        if train.rarity == .legendary {
                            RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous)
                                .strokeBorder(AppTheme.legendaryBorderGradient, lineWidth: 1.8)
                        } else {
                            RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous)
                                .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
                        }
                    }
                    .tag(index)
                }
            }
            .frame(height: 245)
            .tabViewStyle(.page(indexDisplayMode: .never))
            .padding(.horizontal, AppTheme.Spacing.md)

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
                                                    .frame(width: 60, height: 42)
                                                    .clipped()
                                            }
                                            Image(systemName: train.customCoverSpottingID == uid ? "star.fill" : "camera.fill")
                                                .font(.system(size: 7, weight: .bold))
                                                .foregroundStyle(AppTheme.gold)
                                                .padding(3)
                                                .background(Color.black.opacity(0.75), in: Circle())
                                                .padding(2)
                                        case .catalog(let catPhoto):
                                            TrainImageView(assetName: catPhoto.assetName)
                                                .frame(width: 60, height: 42)
                                                .clipped()
                                        }
                                    }
                                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                                            .stroke(safeIndex == index ? AppTheme.brandText : Color.clear, lineWidth: 2)
                                    )
                                    .opacity(safeIndex == index ? 1.0 : 0.58)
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

            if photos.indices.contains(safeIndex) {
                activePhotoCaptionCard(for: photos[safeIndex])
                    .padding(.horizontal, AppTheme.Spacing.md)
            }
        }
    }

    private func thumbnailAccessibilityLabel(for photo: DetailPhotoItem, index: Int, total: Int) -> String {
        switch photo {
        case .user(let uid, _, let station, _):
            let coverHint = train.customCoverSpottingID == uid ? ", aktuelles Titelbild" : ""
            return "Eigenes Foto \(index + 1) von \(total)" + (station.map { ", \($0)" } ?? "") + coverHint
        case .catalog(let catPhoto):
            return "Katalogfoto \(index + 1) von \(total): \(catPhoto.label)"
        }
    }

    @ViewBuilder
    private func activePhotoCaptionCard(for photo: DetailPhotoItem) -> some View {
        switch photo {
        case .user(let uid, _, let station, let date):
            let spot = train.spottings.first(where: { $0.id == uid })
            let isCover = train.customCoverSpottingID == uid

            VStack(spacing: AppTheme.Spacing.xs) {
                HStack(spacing: AppTheme.Spacing.sm) {
                    Image(systemName: isCover ? "star.fill" : "camera.fill")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(AppTheme.gold)
                        .frame(width: 28, height: 28)
                        .background(AppTheme.gold.opacity(0.14), in: Circle())

                    VStack(alignment: .leading, spacing: 2) {
                        Text(station ?? "Deine Zugsichtung")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                        Text(date.formatted(date: .abbreviated, time: .shortened))
                            .font(AppTheme.Typography.technicalCaption)
                            .foregroundStyle(.secondary)
                    }

                    Spacer()

                    if let spot {
                        Button {
                            previewSpot = spot
                        } label: {
                            Image(systemName: "arrow.up.left.and.down.right.magnifyingglass")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(AppTheme.brandText)
                                .frame(width: 30, height: 30)
                                .background(AppTheme.brandText.opacity(0.12), in: Circle())
                        }
                        .accessibilityLabel("Foto im Vollbild ansehen")
                    }
                }

                if let spot, !train.isLegacyEntry {
                    Divider()
                    Button {
                        toggleCustomCover(for: spot)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: isCover ? "photo.badge.minus" : "star.circle.fill")
                                .font(.caption.weight(.semibold))
                            Text(isCover ? "Titelbild entfernen" : "Als Titelbild im Train-Dex")
                                .font(.caption.weight(.semibold))
                            Spacer()
                            if isCover {
                                Text("Aktiv")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(AppTheme.gold)
                            }
                        }
                        .foregroundStyle(isCover ? Color.secondary : AppTheme.brandText)
                    }
                    .buttonStyle(.plain)
                }
            }
            .appCard(radius: AppTheme.Radius.tile, padding: AppTheme.Spacing.sm)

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
                        .foregroundStyle(AppTheme.brandText)
                        .frame(width: 30, height: 30)
                        .background(AppTheme.brandText.opacity(0.12), in: Circle())
                }
                .accessibilityLabel("Bildnachweis und Lizenzdetails anzeigen")
            }
            .appCard(radius: AppTheme.Radius.tile, padding: AppTheme.Spacing.sm)
        }
    }

    // MARK: - 2. Titel & Baureihe

    private var titleCard: some View {
        HStack(alignment: .top, spacing: AppTheme.Spacing.sm) {
            VStack(alignment: .leading, spacing: 4) {
                Text(train.displayTitle)
                    .font(.title2.weight(.bold))
                    .foregroundStyle(.primary)

                Text(train.seriesCode)
                    .font(AppTheme.Typography.seriesCodeLarge)
                    .foregroundStyle(.secondary)
            }

            Spacer()

            RarityBadgeView(rarity: train.rarity, style: train.rarity == .legendary ? .glowing : .standard)
        }
        .padding(.horizontal, AppTheme.Spacing.md)
    }

    // MARK: - 3. Technische Daten & Status

    private var quickFactsSection: some View {
        let columns = [GridItem(.adaptive(minimum: 108), spacing: AppTheme.Spacing.xs)]

        return LazyVGrid(columns: columns, spacing: AppTheme.Spacing.xs) {
            if let speed = train.maxSpeedKmH {
                FactPill(icon: "speedometer", title: "Vmax", value: "\(speed) km/h", isMonospaced: true)
            }

            if let propulsion = train.propulsion {
                FactPill(icon: propulsion.iconName, title: "Antrieb", value: propulsion.shortLabel)
            }

            FactPill(
                icon: train.category.icon,
                title: "Kategorie",
                value: train.category.shortLabel
            )

            if let year = train.builtFromYear {
                FactPill(icon: "calendar", title: "Baujahr ab", value: "\(year)", isMonospaced: true)
            }

            if let manufacturer = train.manufacturer, !manufacturer.isEmpty {
                FactPill(icon: "gearshape.2", title: "Hersteller", value: manufacturer)
            }

            FactPill(
                icon: train.isSpotted ? "checkmark.circle.fill" : "circle.dashed",
                title: "Status",
                value: train.isSpotted ? "\(train.spotCount)× erfasst" : "Offen",
                iconColor: train.isSpotted ? AppTheme.success : .secondary,
                valueColor: train.isSpotted ? AppTheme.success : .secondary
            )
        }
        .padding(.horizontal, AppTheme.Spacing.md)
    }

    // MARK: - 4. Spotter-Guide

    private var spotterGuideSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            SectionHeaderView(
                title: "Woran erkenne ich ihn?",
                trailing: "Spotter-Guide",
                systemImage: "binoculars.fill"
            )

            VStack(spacing: AppTheme.Spacing.xs) {
                ForEach(train.spotterFeatures) { feature in
                    HStack(alignment: .top, spacing: AppTheme.Spacing.sm) {
                        Image(systemName: feature.icon)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(train.rarity == .common ? AppTheme.brandText : train.rarity.color)
                            .frame(width: 30, height: 30)
                            .background(
                                (train.rarity == .common ? AppTheme.brandText : train.rarity.color).opacity(0.12),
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
        .appCard(radius: AppTheme.Radius.card, padding: AppTheme.Spacing.md)
        .padding(.horizontal, AppTheme.Spacing.md)
    }

    // MARK: - 5. Übersicht

    private var overviewSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Über diese Baureihe")
                .font(.headline)

            Text(train.overviewDescription)
                .font(.body)
                .foregroundStyle(.secondary)
                .lineSpacing(3)

            if let desig = train.designation, !desig.isEmpty {
                Divider()
                    .padding(.vertical, 2)

                HStack {
                    Text("Besonderheit")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.secondary)
                    Spacer()
                    Text(desig)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)
                        .multilineTextAlignment(.trailing)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .appCard(radius: AppTheme.Radius.card, padding: AppTheme.Spacing.md)
        .padding(.horizontal, AppTheme.Spacing.md)
    }

    // MARK: - 6. Typische Einsatzgebiete & Betreiber

    private var deploymentSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            SectionHeaderView(
                title: "Typische Einsatzgebiete & Betreiber",
                systemImage: "map.fill"
            )

            if !train.regions.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    Text("REGIONEN")
                        .font(AppTheme.Typography.technicalCaption)
                        .foregroundStyle(.secondary)

                    Text(train.regions.joined(separator: " · "))
                        .font(.subheadline)
                        .foregroundStyle(.primary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }

            if !train.regions.isEmpty && !train.operators.isEmpty {
                Divider()
            }

            if !train.operators.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    Text("BETREIBER")
                        .font(AppTheme.Typography.technicalCaption)
                        .foregroundStyle(.secondary)

                    Text(train.operators.joined(separator: " · "))
                        .font(.subheadline)
                        .foregroundStyle(.primary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }

            Text("Hinweis: Typische Einsatzinformationen – keine garantierte aktuelle Fahrzeugdisposition.")
                .font(.caption2)
                .foregroundStyle(.tertiary)
                .padding(.top, 2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .appCard(radius: AppTheme.Radius.card, padding: AppTheme.Spacing.md)
        .padding(.horizontal, AppTheme.Spacing.md)
    }

    // MARK: - 7. Deine Sichtungen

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
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: AppTheme.Spacing.xs) {
                        ForEach(tzUnits, id: \.self) { tz in
                            Label("Tz \(SpottedTrain.normalizedTz(tz) ?? tz)", systemImage: "number")
                                .font(AppTheme.Typography.technicalCaption.weight(.semibold))
                                .foregroundStyle(AppTheme.brandText)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(AppTheme.brandText.opacity(0.12), in: Capsule())
                        }
                    }
                    .padding(.horizontal, AppTheme.Spacing.md)
                }
            }

            if train.spottings.isEmpty {
                VStack(spacing: AppTheme.Spacing.xs) {
                    Image(systemName: "camera.viewfinder")
                        .font(.title)
                        .foregroundStyle(.secondary)
                    Text("Noch kein Eintrag im Logbuch")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                    Text("Erfasse diesen Zug am Gleis, um ihn im Train-Dex freizuschalten.")
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                        .multilineTextAlignment(.center)
                }
                .frame(maxWidth: .infinity)
                .appCard(radius: AppTheme.Radius.card, padding: AppTheme.Spacing.lg)
                .padding(.horizontal, AppTheme.Spacing.md)
            } else {
                VStack(spacing: AppTheme.Spacing.xs) {
                    ForEach(train.spottings.sorted { $0.spottedAt > $1.spottedAt }) { spot in
                        let isCover = train.customCoverSpottingID == spot.id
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
                                    ZStack(alignment: .topTrailing) {
                                        Image(uiImage: uiImg)
                                            .resizable()
                                            .aspectRatio(contentMode: .fill)
                                            .frame(width: 48, height: 48)
                                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))

                                        if isCover {
                                            Image(systemName: "star.fill")
                                                .font(.system(size: 8, weight: .bold))
                                                .foregroundStyle(AppTheme.gold)
                                                .padding(3)
                                                .background(Color.black.opacity(0.75), in: Circle())
                                                .padding(2)
                                        }
                                    }
                                } else {
                                    Image(systemName: "tram.fill")
                                        .foregroundStyle(AppTheme.brandText)
                                        .frame(width: 40, height: 40)
                                        .background(AppTheme.brandText.opacity(0.12), in: Circle())
                                }

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(spot.stationOrLocationName ?? "Standort erfasst")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                        .lineLimit(1)

                                    HStack(spacing: 6) {
                                        if let tz = SpottedTrain.normalizedTz(spot.tzNumber) {
                                            Text("Tz \(tz)")
                                                .font(AppTheme.Typography.technicalCaption)
                                                .foregroundStyle(.secondary)
                                        }
                                        if isCover {
                                            Text("Titelbild")
                                                .font(.caption2.weight(.semibold))
                                                .foregroundStyle(AppTheme.gold)
                                        }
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
                                    .font(AppTheme.Typography.technicalCaption)
                                    .foregroundStyle(.tertiary)
                            }
                            .appCard(radius: AppTheme.Radius.tile, padding: AppTheme.Spacing.sm)
                        }
                        .buttonStyle(ScalePressButtonStyle())
                        .contextMenu {
                            if spot.photoData != nil && !train.isLegacyEntry {
                                Button {
                                    toggleCustomCover(for: spot)
                                } label: {
                                    Label(
                                        isCover ? "Titelbild entfernen" : "Als Titelbild setzen",
                                        systemImage: isCover ? "photo.badge.minus" : "star.circle"
                                    )
                                }
                            }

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
                                Label("Als Fahrkarte teilen", systemImage: "square.and.arrow.up")
                            }

                            Divider()

                            Button(role: .destructive) {
                                deleteSpotting(spot)
                            } label: {
                                Label("Löschen", systemImage: "trash")
                            }
                        }
                    }
                }
                .padding(.horizontal, AppTheme.Spacing.md)
            }
        }
    }

    // MARK: - 8. Primary Action

    private var spotActionButton: some View {
        Button {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            isShowingSpotSheet = true
        } label: {
            HStack(spacing: AppTheme.Spacing.xs) {
                Image(systemName: "bolt.fill")
                Text("Sichtung erfassen")
            }
        }
        .buttonStyle(PrimaryActionButtonStyle())
        .padding(.horizontal, AppTheme.Spacing.md)
        .padding(.top, AppTheme.Spacing.xxs)
    }

    // MARK: - Direkt-Spotting Sheet

    private var directSpotSheet: some View {
        NavigationStack {
            Form {
                Section("Zug") {
                    HStack(spacing: AppTheme.Spacing.sm) {
                        TrainImageView(assetName: train.assetName)
                            .frame(width: 60, height: 42)
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(train.displayTitle)
                                .font(.headline)
                            Text(train.seriesCode)
                                .font(AppTheme.Typography.seriesCode)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        RarityBadgeView(rarity: train.rarity, style: .minimal)
                    }
                }

                Section("Standort & Details") {
                    HStack {
                        Image(systemName: "location.fill")
                            .foregroundStyle(AppTheme.brandText)
                        Text(
                            locationManager.isLocationStale
                                ? "Standort veraltet"
                                : (locationManager.currentPlaceName.isEmpty ? "Standort wird ermittelt..." : locationManager.currentPlaceName)
                        )
                            .font(.subheadline)
                    }

                    TextField("Triebzug-Nummer (z. B. Tz 408 015)", text: $tzInput)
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
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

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
                                .foregroundStyle(AppTheme.brandText)
                        }

                        let pickerTitle = selectedPhotoItem == nil ? "Aus Mediathek wählen" : "Foto lädt …"
                        PhotosPicker(selection: $selectedPhotoItem, matching: .images) {
                            Label(pickerTitle, systemImage: "photo.on.rectangle")
                                .foregroundStyle(AppTheme.brandText)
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
            .navigationTitle("Sichtung erfassen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Fertig") { spotFocusedField = nil }
                        .fontWeight(.semibold)
                }
                ToolbarItem(placement: .cancellationAction) {
                    Button("Abbrechen") { isShowingSpotSheet = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Speichern") { saveDirectSpot() }
                        .disabled(selectedPhotoItem != nil && capturedPhotoData == nil)
                        .fontWeight(.bold)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    // MARK: - Actions

    private func toggleCustomCover(for spot: SpottedTrain) {
        do {
            if train.customCoverSpottingID == spot.id {
                try SpottingService.clearCustomCover(for: train, context: modelContext)
                showToast(icon: "photo", tint: .secondary, title: "Titelbild entfernt", subtitle: "Im Train-Dex wird wieder das Katalogfoto gezeigt.")
            } else {
                try SpottingService.setCustomCover(spot, for: train, context: modelContext)
                showToast(icon: "star.fill", tint: AppTheme.gold, title: "Titelbild gespeichert", subtitle: "Dein Foto erscheint jetzt im Train-Dex.")
            }
            UINotificationFeedbackGenerator().notificationOccurred(.success)
        } catch {
            coverError = error.localizedDescription
        }
    }

    private func deleteSpotting(_ spot: SpottedTrain) {
        do {
            try SpottingService.deleteSpotting(spot, context: modelContext)
            selectedPhotoIndex = 0
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        } catch {
            coverError = error.localizedDescription
        }
    }

    private func saveDirectSpot() {
        let coord = locationManager.freshLocation?.coordinate
        do {
            let (_, reward) = try SpottingService.saveSpotting(
                for: train,
                spottedAt: Date(),
                tzNumber: tzInput,
                latitude: coord?.latitude,
                longitude: coord?.longitude,
                stationOrLocationName: locationManager.freshPlaceName,
                notes: notesInput,
                photoData: capturedPhotoData,
                context: modelContext
            )

            UINotificationFeedbackGenerator().notificationOccurred(.success)
            isShowingSpotSheet = false
            capturedPhotoData = nil
            selectedPhotoItem = nil
            tzInput = ""
            notesInput = ""
            selectedPhotoIndex = 0

            if reward.isFirstCatch {
                showToast(
                    icon: "trophy.fill",
                    tint: AppTheme.gold,
                    title: "Erstfund im Train-Dex!",
                    subtitle: "+\(reward.earnedPoints) XP (inkl. 2× Erstfund-Bonus)"
                )
            } else {
                showToast(
                    icon: "checkmark.circle.fill",
                    tint: AppTheme.success,
                    title: "Erfolgreich erfasst!",
                    subtitle: "+\(reward.earnedPoints) Sammler-XP hinzugefügt"
                )
            }
        } catch {
            formError = error.localizedDescription
        }
    }

    private func showToast(icon: String, tint: Color, title: String, subtitle: String) {
        toastIcon = icon
        toastTint = tint
        toastTitle = title
        toastSubtitle = subtitle
        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
            spotSuccessToast = true
        }
    }
}

// MARK: - Fact Pill Component

private struct FactPill: View {
    let icon: String
    let title: String
    let value: String
    var iconColor: Color = AppTheme.brandText
    var valueColor: Color = .primary
    var isMonospaced: Bool = false

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 5) {
                Image(systemName: icon)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(iconColor)

                Text(title)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }

            Text(value)
                .font(isMonospaced ? AppTheme.Typography.technicalValue : .subheadline.weight(.semibold))
                .foregroundStyle(valueColor)
                .lineLimit(2)
                .minimumScaleFactor(0.8)

            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .appCard(radius: AppTheme.Radius.tile, padding: 10)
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
                VStack(alignment: .leading, spacing: AppTheme.Spacing.lg) {
                    TrainImageView(assetName: photo.assetName)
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
                                Text("Urheber / Fotograf")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                                Spacer()
                                Text(photo.photographer)
                                    .font(.subheadline.weight(.semibold))
                                    .multilineTextAlignment(.trailing)
                            }
                            Divider()
                            HStack {
                                Text("Lizenz")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                                Spacer()
                                Text(photo.license)
                                    .font(AppTheme.Typography.technicalCaption.weight(.bold))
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
                                .padding(.top, 2)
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
