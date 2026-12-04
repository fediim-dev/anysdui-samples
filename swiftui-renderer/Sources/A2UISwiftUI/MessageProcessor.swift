import Foundation

/// One rendered surface: its component map (by id) and its data model.
public struct Surface {
    public let id: String
    public var catalogId: String?
    public var sendDataModel: Bool
    public var components: [String: JSONValue]
    public var dataModel: JSONValue
}

/// Applies v1.0 messages to surface state. Components and function calls are checked against the
/// [catalogs] the client has; a surface whose default catalog is not among them is not checked.
public final class MessageProcessor {
    /// Strict mode: unknown components and functions are errors, and the topology rules apply
    /// (no dangling child, no orphan) unless a call passes its own [ValidationConfig].
    public let strictMode: Bool
    public let catalogs: [String: Catalog]
    public private(set) var surfaces: [String: Surface] = [:]
    private var topology = ValidationConfig.permissive

    public init(strictMode: Bool = false, catalogs: [Catalog] = []) {
        self.strictMode = strictMode
        self.catalogs = Dictionary(catalogs.map { ($0.id, $0) }, uniquingKeysWith: { _, last in last })
    }

    /// Applies the batch in order. If any message fails, `surfaces` is left as it was before the batch.
    /// [validationConfig] replaces the topology rules of [strictMode] for this call only.
    public func process(_ messages: [JSONValue], validationConfig: ValidationConfig? = nil) throws {
        let snapshot = surfaces
        topology = validationConfig ?? (strictMode ? .strict : .permissive)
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
            if strictMode, m.theme != nil { throw invalid("createSurface.theme is not part of v1.0") }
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
        for (index, c) in components.enumerated() {
            let id = c.objectValue!["id"]!.stringValue!
            if !seen.insert(id).inserted { throw integrity("Duplicate component id '\(id)'") }
            surface.components[id] = try checked(c, on: surface, at: "/components/\(index)")
        }
        try checkCycles(surface)
        try checkTopology(surface)
    }

    /// Resolves the component's catalog, checks it and its function calls, and returns it as stored:
    /// envelope metadata under `@metadata`. A bare `catalogId` or `metadata` is the standard
    /// ComponentCommon field unless the component's schema declares it as a property of its own
    /// (it stays standard when that `properties` block also declares `id` and the field has the standard shape).
    private func checked(_ component: JSONValue, on surface: Surface, at path: String) throws -> JSONValue {
        var o = component.objectValue!
        let id = o["id"]!.stringValue!
        let type = o["component"]?.stringValue ?? ""
        var named: String?
        if let v = o["@catalogId"] {
            guard let s = v.stringValue else { throw invalid("Component '\(id)': @catalogId must be a string") }
            named = s
        }
        let schema = (named ?? surface.catalogId).flatMap { catalogs[$0] }?.components[type]?.objectValue
        if named == nil, let v = o["catalogId"], isCommon("catalogId", schema) {
            guard let s = v.stringValue else { throw invalid("Component '\(id)': catalogId must be a string") }
            named = s
        }
        if let v = o["metadata"], isCommon("metadata", schema) {
            if o["@metadata"] == nil { o["@metadata"] = v }
            o["metadata"] = nil
        }
        if let meta = o["@metadata"] { try ServerMessage.checkMetadata(meta) }

        guard let catalogId = named ?? surface.catalogId else {
            throw catalogError("Surface '\(surface.id)' has no default catalogId for component '\(id)'")
        }
        if let catalog = try resolve(catalogId, named: named != nil), strictMode, catalog.components[type] == nil {
            throw invalid("Component type '\(type)' is not in catalog '\(catalogId)'")
        }
        for (key, value) in o where !["id", "component", "@catalogId", "catalogId", "@metadata", "metadata"].contains(key) {
            try checkCalls(in: value, surface: surface, at: "\(path)/\(key)")
        }
        return .object(o)
    }

    private func isCommon(_ key: String, _ schema: [String: JSONValue]?) -> Bool {
        guard let props = schema.flatMap(propertyBlocks)?.first(where: { $0[key] != nil }), let p = props[key]?.objectValue
        else { return true }
        guard props["id"] != nil else { return false }
        if key == "catalogId" { return p["type"] == .string("string") }
        return p["type"] == .string("object") && p["properties"]?.objectValue?.keys.sorted() == ["extensions"]
    }

    /// The `properties` blocks of [schema] and of its `allOf` / `anyOf` / `oneOf` branches.
    private func propertyBlocks(_ schema: [String: JSONValue]) -> [[String: JSONValue]] {
        var blocks = schema["properties"]?.objectValue.map { [$0] } ?? []
        for combiner in ["allOf", "anyOf", "oneOf"] {
            for branch in schema[combiner]?.arrayValue ?? [] {
                if let b = branch.objectValue { blocks += propertyBlocks(b) }
            }
        }
        return blocks
    }

    /// The catalog for [id], or nil for an unknown surface default. A catalog a message names must exist,
    /// and every catalog a v1.0 surface uses must be built for v1.0.
    private func resolve(_ id: String, named: Bool) throws -> Catalog? {
        guard let catalog = catalogs[id] else {
            if named { throw catalogError("Catalog not found: \(id)") }
            return nil
        }
        guard catalog.protocolVersion == "1.0" else {
            throw catalogError("Catalog '\(id)' is for protocol version \(catalog.protocolVersion), not 1.0")
        }
        return catalog
    }

    /// Every `{"@call": ...}` in [value]: a call resolves its own catalog (its `catalogId`, else the
    /// surface default), never the component's or an enclosing call's. `@` names are system functions;
    /// v1.0 defines only `@index`.
    private func checkCalls(in value: JSONValue, surface: Surface, at path: String) throws {
        switch value {
        case .array(let items):
            for (i, item) in items.enumerated() { try checkCalls(in: item, surface: surface, at: "\(path)/\(i)") }
        case .object(let o):
            guard let callValue = o["@call"] else {
                for (k, v) in o { try checkCalls(in: v, surface: surface, at: "\(path)/\(k)") }
                return
            }
            guard let name = callValue.stringValue, name == "@index" || isIdentifier(name) else {
                throw invalid("\(path): function name '\(callValue.stringValue ?? "?")' is not a valid UAX #31 identifier")
            }
            if name.hasPrefix("@") {
                guard name == "@index" else { throw invalid("\(path): unrecognized system function '\(name)'") }
            } else {
                var named: String?
                if let v = o["catalogId"] {
                    guard let s = v.stringValue else { throw invalid("\(path): catalogId must be a string") }
                    named = s
                }
                guard let catalogId = named ?? surface.catalogId else {
                    throw catalogError("Surface '\(surface.id)' has no default catalogId for function '\(name)'")
                }
                if let catalog = try resolve(catalogId, named: named != nil), strictMode {
                    guard let schema = catalog.functions[name] else {
                        throw invalid("\(path): Unrecognized function '\(name)'")
                    }
                    let argsSchema = schema.objectValue?["properties"]?.objectValue?["args"] ?? .object([:])
                    if let error = schemaErrors(o["args"] ?? .object([:]), argsSchema, at: "\(path)/args").first {
                        throw invalid(error)
                    }
                }
            }
            if let args = o["args"] { try checkCalls(in: args, surface: surface, at: "\(path)/args") }
        default:
            return
        }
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

    /// Every referenced child exists and every component is reachable from `root`, unless [topology] allows it.
    private func checkTopology(_ surface: Surface) throws {
        if surface.components.isEmpty { return }
        var reachable = Set<String>()
        var stack = ["root"]
        while let id = stack.popLast() {
            if !reachable.insert(id).inserted { continue }
            guard let c = surface.components[id] else {
                if topology.allowDanglingReferences { continue }
                throw integrity("Dangling reference: component '\(id)' is referenced but not defined")
            }
            stack.append(contentsOf: childIds(of: c))
        }
        if !topology.allowOrphanComponents,
            let orphan = surface.components.keys.sorted().first(where: { !reachable.contains($0) })
        {
            throw integrity("Component '\(orphan)' is not reachable from root")
        }
    }

    private func integrity(_ message: String) -> A2UIError {
        A2UIError(category: "IntegrityError", message: message)
    }

    private func invalid(_ message: String) -> A2UIError {
        A2UIError(category: "ValidationError", message: message)
    }

    private func catalogError(_ message: String) -> A2UIError {
        A2UIError(category: "CatalogError", message: message)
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
