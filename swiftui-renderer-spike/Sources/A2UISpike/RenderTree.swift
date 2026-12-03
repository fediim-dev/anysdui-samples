import Foundation

/// The renderable subset of a surface. Every component outside the subset is a `placeholder`.
public indirect enum RenderNode: Equatable {
    case text(String)
    case column([RenderNode])
    case row([RenderNode])
    case button(label: RenderNode, action: String?)
    case textField(label: String?, value: String, path: String?)
    case checkBox(label: String?, value: Bool, path: String?)
    case placeholder(component: String, children: [RenderNode])
}

/// Builds the tree from component `root`. Checks and functions are not evaluated.
/// Throws `IntegrityError` when `root` or a referenced child is missing.
public func buildRenderTree(_ surface: Surface) throws -> RenderNode {
    try node("root", surface)
}

private func node(_ id: String, _ surface: Surface) throws -> RenderNode {
    guard let c = surface.components[id]?.objectValue else {
        throw A2UIError(category: "IntegrityError", message: "Component '\(id)' is not defined")
    }
    let name = c["component"]?.stringValue ?? ""
    func children() throws -> [RenderNode] {
        try childIds(of: .object(c)).map { try node($0, surface) }
    }
    switch name {
    case "Text":
        return .text(resolveString(c["text"], surface))
    case "Column":
        return .column(try children())
    case "Row":
        return .row(try children())
    case "Button":
        let label = try c["child"]?.stringValue.map { try node($0, surface) } ?? .text("")
        let action = c["action"]?.objectValue?["event"]?.objectValue?["name"]?.stringValue
        return .button(label: label, action: action)
    case "TextField":
        let path = bindingPath(c["value"])
        return .textField(
            label: c["label"]?.stringValue, value: resolveString(c["value"], surface), path: path)
    case "CheckBox":
        let path = bindingPath(c["value"])
        return .checkBox(
            label: c["label"]?.stringValue, value: resolveBool(c["value"], surface), path: path)
    default:
        return .placeholder(component: name, children: try children())
    }
}

private func bindingPath(_ value: JSONValue?) -> String? {
    value?.objectValue?["@path"]?.stringValue
}

private func resolve(_ value: JSONValue?, _ surface: Surface) -> JSONValue? {
    guard let value else { return nil }
    if let path = bindingPath(value) { return (try? surface.dataModel.value(at: path)) ?? nil }
    return value
}

private func resolveString(_ value: JSONValue?, _ surface: Surface) -> String {
    switch resolve(value, surface) {
    case .string(let s): return s
    case .number(let n): return String(n)
    case .bool(let b): return String(b)
    default: return ""
    }
}

private func resolveBool(_ value: JSONValue?, _ surface: Surface) -> Bool {
    resolve(value, surface) == .bool(true)
}
