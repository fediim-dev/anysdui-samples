import Foundation
import Observation

/// Holds one surface and its derived render tree. Data model writes re-derive `tree`.
@MainActor
@Observable
public final class SurfaceStore {
    public private(set) var tree: RenderNode
    private let processor: MessageProcessor
    private let surfaceId: String
    private let actionSink: (String) -> Void

    /// `processor` must already hold `surfaceId` with a valid tree. Button taps call `actionSink` with the action name.
    public init(
        processor: MessageProcessor, surfaceId: String, actionSink: @escaping (String) -> Void
    ) throws {
        self.processor = processor
        self.surfaceId = surfaceId
        self.actionSink = actionSink
        self.tree = try Self.derive(processor, surfaceId)
    }

    public func write(path: String, value: JSONValue) {
        do {
            try processor.writeDataModel(surfaceId: surfaceId, path: path, value: value)
            tree = try Self.derive(processor, surfaceId)
        } catch {
            assertionFailure("write failed: \(error)")
        }
    }

    public func tap(action: String?) {
        if let action { actionSink(action) }
    }

    private static func derive(_ processor: MessageProcessor, _ surfaceId: String) throws -> RenderNode {
        guard let surface = processor.surfaces[surfaceId] else {
            throw A2UIError(category: "IntegrityError", message: "Surface '\(surfaceId)' does not exist")
        }
        return try buildRenderTree(surface)
    }
}
