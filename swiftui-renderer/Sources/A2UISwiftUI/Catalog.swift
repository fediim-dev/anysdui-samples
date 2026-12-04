import Foundation

/// A catalog the client has: its component and function schemas, keyed by name.
public struct Catalog: Sendable {
    public let id: String
    public let protocolVersion: String
    public let components: [String: JSONValue]
    public let functions: [String: JSONValue]

    /// Reads a catalog document (`catalogId`, optional `protocolVersion` defaulting to 1.0, `components`, `functions`).
    public init?(_ json: JSONValue) {
        guard let o = json.objectValue, let id = o["catalogId"]?.stringValue else { return nil }
        self.id = id
        protocolVersion = o["protocolVersion"]?.stringValue ?? "1.0"
        components = o["components"]?.objectValue ?? [:]
        functions = o["functions"]?.objectValue ?? [:]
    }
}

/// Per-call topology rules. A rule left out is strict.
public struct ValidationConfig: Sendable {
    public var allowOrphanComponents = false
    public var allowDanglingReferences = false

    public init(allowOrphanComponents: Bool = false, allowDanglingReferences: Bool = false) {
        self.allowOrphanComponents = allowOrphanComponents
        self.allowDanglingReferences = allowDanglingReferences
    }

    static let strict = ValidationConfig()
    static let permissive = ValidationConfig(allowOrphanComponents: true, allowDanglingReferences: true)
}

/// A small JSON Schema subset, enough for function arguments: `const`, `type`, `properties`,
/// `required`, `additionalProperties: false`. Dynamic values (`@path`, `@call`) satisfy any type.
/// ponytail: no `$ref`, `oneOf` or `items`; component properties are not checked, only component names.
func schemaErrors(_ value: JSONValue, _ schema: JSONValue, at path: String) -> [String] {
    guard let s = schema.objectValue else { return [] }
    if let o = value.objectValue, o["@path"] != nil || o["@call"] != nil { return [] }
    if let c = s["const"], c != value { return ["\(path): must be \(c)"] }
    if let type = s["type"]?.stringValue, !matches(value, type) { return ["\(path): must be \(type)"] }
    guard let o = value.objectValue else { return [] }
    let props = s["properties"]?.objectValue ?? [:]
    var errors: [String] = []
    for key in s["required"]?.arrayValue?.compactMap(\.stringValue) ?? [] where o[key] == nil {
        errors.append("\(path)/\(key): '\(key)' is required")
    }
    for (key, v) in o.sorted(by: { $0.key < $1.key }) {
        if let p = props[key] {
            errors += schemaErrors(v, p, at: "\(path)/\(key)")
        } else if s["additionalProperties"] == .bool(false) {
            errors.append("\(path)/\(key): '\(key)' is not allowed")
        }
    }
    return errors
}

private func matches(_ value: JSONValue, _ type: String) -> Bool {
    switch (type, value) {
    case ("string", .string), ("boolean", .bool), ("object", .object), ("array", .array), ("null", .null),
        ("number", .number):
        return true
    case ("integer", .number(let n)): return n == n.rounded()
    default: return false
    }
}

/// UAX #31 style identifier: a letter or `_`, then letters, digits or `_`.
func isIdentifier(_ s: String) -> Bool {
    guard let first = s.first, first.isLetter || first == "_" else { return false }
    return s.allSatisfy { $0.isLetter || $0.isNumber || $0 == "_" }
}
