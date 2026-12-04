import Foundation

/// What a Button does when tapped.
public enum RenderAction: Equatable, Sendable {
    /// An event sent to the agent, with its `context` resolved against the data model.
    case event(name: String, context: JSONValue)
    /// The basic catalog's `openUrl` function.
    case openUrl(String)
}

/// One basic-catalog component, with its dynamic values resolved. Input `path`s are absolute
/// pointers to write back to. A component outside the basic catalog is a `placeholder`.
public indirect enum RenderNode: Equatable {
    case text(String, variant: String?)
    case column([RenderNode])
    case row([RenderNode])
    case list([RenderNode], horizontal: Bool)
    case button(label: RenderNode, action: RenderAction?, enabled: Bool, primary: Bool)
    case textField(label: String, value: String, placeholder: String?, variant: String?, path: String?)
    case checkBox(label: String, value: Bool, path: String?)
    case choicePicker(label: String?, options: [ChoiceOption], selected: [String], multiple: Bool, path: String?)
    case slider(label: String?, value: Double, min: Double, max: Double, steps: Int?, path: String?)
    case dateTimeInput(label: String?, value: String, date: Bool, time: Bool, path: String?)
    case card(RenderNode)
    case tabs([Tab])
    case modal(trigger: RenderNode, content: RenderNode)
    case divider
    case icon(String)
    case image(url: String, description: String?)
    case video(url: String)
    case audio(url: String, description: String?)
    /// An input whose `@checks` fail, with the first failing message.
    case invalid(RenderNode, message: String)
    case placeholder(component: String, children: [RenderNode])

    public struct ChoiceOption: Equatable, Sendable {
        public let label: String
        public let value: String
    }

    public struct Tab: Equatable {
        public let title: String
        public let child: RenderNode
    }
}

/// Builds the tree from component `root`: bindings and function calls are evaluated, List templates
/// are expanded once per item, and `@checks` are run. Throws `IntegrityError` when `root` or a
/// referenced child is missing.
public func buildRenderTree(_ surface: Surface) throws -> RenderNode {
    try node("root", surface, Evaluator(dataModel: surface.dataModel))
}

private func node(_ id: String, _ surface: Surface, _ e: Evaluator) throws -> RenderNode {
    guard let c = surface.components[id]?.objectValue else {
        throw A2UIError(category: "IntegrityError", message: "Component '\(id)' is not defined")
    }
    let name = c["component"]?.stringValue ?? ""
    func child(_ key: String) throws -> RenderNode {
        try c[key]?.stringValue.map { try node($0, surface, e) } ?? .text("", variant: nil)
    }
    func label() -> String? { c["label"].map { e.string($0) } }
    func path() -> String? { c["value"]?.objectValue?["@path"]?.stringValue.map(e.absolute) }

    let built: RenderNode
    switch name {
    case "Text":
        built = .text(e.string(c["text"]), variant: c["variant"]?.stringValue)
    case "Column":
        built = .column(try children(c, surface, e))
    case "Row":
        built = .row(try children(c, surface, e))
    case "List":
        built = .list(try children(c, surface, e), horizontal: c["direction"]?.stringValue == "horizontal")
    case "Button":
        built = .button(
            label: try child("child"), action: action(c["action"], e), enabled: true,
            primary: c["variant"]?.stringValue == "primary")
    case "TextField":
        built = .textField(
            label: label() ?? "", value: e.string(c["value"]), placeholder: c["placeholder"].map { e.string($0) },
            variant: c["variant"]?.stringValue, path: path())
    case "CheckBox":
        built = .checkBox(label: label() ?? "", value: e.bool(c["value"]), path: path())
    case "ChoicePicker":
        let options = (c["options"]?.arrayValue ?? []).compactMap { o -> RenderNode.ChoiceOption? in
            guard let o = o.objectValue, let value = o["value"]?.stringValue else { return nil }
            return .init(label: e.string(o["label"]), value: value)
        }
        let selected = e.value(c["value"])?.arrayValue?.compactMap(\.stringValue) ?? []
        built = .choicePicker(
            label: label(), options: options, selected: selected,
            multiple: c["variant"]?.stringValue == "multipleSelection", path: path())
    case "Slider":
        built = .slider(
            label: label(), value: e.number(c["value"]) ?? 0, min: e.number(c["min"]) ?? 0,
            max: e.number(c["max"]) ?? 100, steps: c["steps"]?.numberValue.map { Int($0) }, path: path())
    case "DateTimeInput":
        let time = c["enableTime"] == .bool(true)
        built = .dateTimeInput(
            label: label(), value: e.string(c["value"]), date: c["enableDate"] == .bool(true) || !time, time: time,
            path: path())
    case "Card":
        built = .card(try child("child"))
    case "Tabs":
        built = .tabs(
            try (c["tabs"]?.arrayValue ?? []).compactMap(\.objectValue).map { t in
                RenderNode.Tab(
                    title: e.string(t["title"]),
                    child: try t["child"]?.stringValue.map { try node($0, surface, e) } ?? .text("", variant: nil))
            })
    case "Modal":
        built = .modal(trigger: try child("trigger"), content: try child("content"))
    case "Divider":
        built = .divider
    case "Icon":
        built = .icon(e.string(c["name"]))
    case "Image":
        built = .image(url: e.string(c["url"]), description: c["description"].map { e.string($0) })
    case "Video":
        built = .video(url: e.string(c["url"]))
    case "AudioPlayer":
        built = .audio(url: e.string(c["url"]), description: c["description"].map { e.string($0) })
    default:
        built = .placeholder(component: name, children: try children(c, surface, e))
    }
    guard let message = e.failedCheck(c["@checks"]) else { return built }
    if case .button(let l, let a, _, let p) = built {
        return .invalid(.button(label: l, action: a, enabled: false, primary: p), message: message)
    }
    return .invalid(built, message: message)
}

/// A static child list, or a template (`{componentId, path}`) built once per item of the array at `path`.
private func children(_ c: [String: JSONValue], _ surface: Surface, _ e: Evaluator) throws -> [RenderNode] {
    if let template = c["children"]?.objectValue, let componentId = template["componentId"]?.stringValue {
        let base = e.absolute(template["path"]?.stringValue ?? "")
        let items = ((try? surface.dataModel.value(at: base)) ?? nil)?.arrayValue ?? []
        return try items.indices.map { i in
            try node(componentId, surface, Evaluator(dataModel: e.dataModel, scope: "\(base)/\(i)", index: i))
        }
    }
    return try childIds(of: .object(c)).map { try node($0, surface, e) }
}

private func action(_ json: JSONValue?, _ e: Evaluator) -> RenderAction? {
    guard let o = json?.objectValue else { return nil }
    if let event = o["event"]?.objectValue, let name = event["name"]?.stringValue {
        let context = (event["context"]?.objectValue ?? [:]).mapValues { e.value($0) ?? .null }
        return .event(name: name, context: .object(context))
    }
    if let call = o["functionCall"]?.objectValue, call["@call"] == .string("openUrl") {
        return .openUrl(e.string(call["args"]?.objectValue?["url"]))
    }
    return nil
}
