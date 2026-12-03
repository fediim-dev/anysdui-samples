import Foundation

/// One rendered surface: its component map (by id) and its data model.
public struct Surface {
    public let id: String
    public var catalogId: String?
    public var sendDataModel: Bool
    public var components: [String: JSONValue]
    public var dataModel: JSONValue
}

/// Applies v1.0 messages to surface state. No catalog is loaded, so component names are not validated.
public final class MessageProcessor {
    public let strictMode: Bool
    public private(set) var surfaces: [String: Surface] = [:]

    public init(strictMode: Bool = false) {
        self.strictMode = strictMode
    }

    /// Applies the batch in order. If any message fails, `surfaces` is left as it was before the batch.
    public func process(_ messages: [JSONValue]) throws {
        let snapshot = surfaces
        do {
            for json in messages { try apply(try ServerMessage.decode(json)) }
        } catch {
            surfaces = snapshot
            throw error
        }
    }

    /// Writes (or removes, when nil) a data model value on an existing surface.
    public func writeDataModel(surfaceId: String, path: String, value: JSONValue?) throws {
        try apply(.updateDataModel(UpdateDataModel(surfaceId: surfaceId, path: path, value: value)))
    }

    private func apply(_ message: ServerMessage) throws {
        switch message {
        case .createSurface(let m):
            if surfaces[m.surfaceId] != nil {
                throw integrity("Surface '\(m.surfaceId)' already exists")
            }
            var surface = Surface(
                id: m.surfaceId, catalogId: m.catalogId, sendDataModel: m.sendDataModel,
                components: [:], dataModel: m.dataModel ?? .object([:]))
            try upsert(m.components, into: &surface)
            surfaces[m.surfaceId] = surface
        case .updateComponents(let m):
            var surface = try existing(m.surfaceId)
            try upsert(m.components, into: &surface)
            surfaces[m.surfaceId] = surface
        case .updateDataModel(let m):
            var surface = try existing(m.surfaceId)
            try surface.dataModel.set(m.value, at: m.path ?? "")
            surfaces[m.surfaceId] = surface
        case .deleteSurface(let id):
            surfaces[id] = nil
        }
    }

    private func existing(_ id: String) throws -> Surface {
        guard let surface = surfaces[id] else { throw integrity("Surface '\(id)' does not exist") }
        return surface
    }

    private func upsert(_ components: [JSONValue], into surface: inout Surface) throws {
        var seen = Set<String>()
        for c in components {
            let id = c.objectValue!["id"]!.stringValue!
            if !seen.insert(id).inserted { throw integrity("Duplicate component id '\(id)'") }
            surface.components[id] = c
        }
        try checkCycles(surface)
        if strictMode { try checkStrict(surface) }
    }

    private func checkCycles(_ surface: Surface) throws {
        var done = Set<String>()
        func visit(_ id: String, _ path: Set<String>) throws {
            if path.contains(id) { throw integrity("Component cycle through '\(id)'") }
            if done.contains(id) { return }
            guard let c = surface.components[id] else { return }
            for child in childIds(of: c) { try visit(child, path.union([id])) }
            done.insert(id)
        }
        for id in surface.components.keys { try visit(id, []) }
    }

    /// Strict mode: every referenced child exists and every component is reachable from `root`.
    private func checkStrict(_ surface: Surface) throws {
        if surface.components.isEmpty { return }
        var reachable = Set<String>()
        var stack = ["root"]
        while let id = stack.popLast() {
            if !reachable.insert(id).inserted { continue }
            guard let c = surface.components[id] else {
                throw integrity("Component '\(id)' is referenced but not defined")
            }
            stack.append(contentsOf: childIds(of: c))
        }
        if let orphan = surface.components.keys.sorted().first(where: { !reachable.contains($0) }) {
            throw integrity("Component '\(orphan)' is not reachable from root")
        }
    }

    private func integrity(_ message: String) -> A2UIError {
        A2UIError(category: "IntegrityError", message: message)
    }
}

/// Component ids a component refers to: `child`, `children` (list or template `componentId`), `trigger`, `content`, `tabs[].child`.
func childIds(of component: JSONValue) -> [String] {
    guard let o = component.objectValue else { return [] }
    var ids: [String] = []
    for key in ["child", "trigger", "content"] {
        if let s = o[key]?.stringValue { ids.append(s) }
    }
    if let list = o["children"]?.arrayValue { ids.append(contentsOf: list.compactMap { $0.stringValue }) }
    if let template = o["children"]?.objectValue?["componentId"]?.stringValue { ids.append(template) }
    if let tabs = o["tabs"]?.arrayValue {
        ids.append(contentsOf: tabs.compactMap { $0.objectValue?["child"]?.stringValue })
    }
    return ids
}
