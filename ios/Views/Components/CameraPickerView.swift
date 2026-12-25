import SwiftUI
import UIKit
import PhotosUI

public struct CameraPickerView: UIViewControllerRepresentable {
    public static var isCameraAvailable: Bool {
        UIImagePickerController.isSourceTypeAvailable(.camera)
    }

    public var onImagePicked: (Data) -> Void
    @Environment(\.dismiss) private var dismiss

    public init(onImagePicked: @escaping (Data) -> Void) {
        self.onImagePicked = onImagePicked
    }

    public func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    public func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = .camera
        picker.allowsEditing = false
        picker.delegate = context.coordinator
        return picker
    }

    public func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    public final class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        private let parent: CameraPickerView

        init(_ parent: CameraPickerView) {
            self.parent = parent
        }

        public func imagePickerController(
            _ picker: UIImagePickerController,
            didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
        ) {
            if let image = info[.originalImage] as? UIImage,
               let compressed = ImageCompressor.compress(image: image) {
                parent.onImagePicked(compressed)
            }
            parent.dismiss()
        }

        public func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            parent.dismiss()
        }
    }
}

extension View {
    /// Tie the import to the selection and the lifetime of the presenting form.
    func loadSpotPhoto(selection: Binding<PhotosPickerItem?>, data: Binding<Data?>,
                       error: Binding<String?>) -> some View {
        task(id: selection.wrappedValue) {
            guard let item = selection.wrappedValue, data.wrappedValue == nil else { return }
            do {
                guard let original = try await item.loadTransferable(type: Data.self) else {
                    throw CocoaError(.fileReadCorruptFile)
                }
                let image = await Task.detached(priority: .userInitiated) {
                    ImageCompressor.compress(imageData: original)
                }.value
                guard !Task.isCancelled, selection.wrappedValue == item else { return }
                guard let image else {
                    throw CocoaError(.fileReadCorruptFile)
                }
                data.wrappedValue = image
            } catch let failure {
                guard !Task.isCancelled, selection.wrappedValue == item else { return }
                selection.wrappedValue = nil
                error.wrappedValue = "Foto konnte nicht geladen werden. " + failure.localizedDescription
            }
        }
    }
}
