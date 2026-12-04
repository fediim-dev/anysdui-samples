import Foundation

/// Evaluates dynamic values against a surface's data model: literals, `{"@path": ...}` bindings
/// (relative ones against [scope], the List template item) and `{"@call": ...}` calls of the basic
/// catalog functions and `@index`. A call it does not know evaluates to nil.
struct Evaluator {
    let dataModel: JSONValue
    /// The template item's pointer, such as `/items/1`; nil outside a List template.
    var scope: String?
    var index: Int?

    /// [path] as an absolute pointer: relative paths are taken from [scope].
    func absolute(_ path: String) -> String {
        if path.hasPrefix("/") { return path }
        guard let scope else { return "/" + path }
        return path.isEmpty ? scope : scope + "/" + path
    }

    func value(_ json: JSONValue?) -> JSONValue? {
        guard let json else { return nil }
        guard let o = json.objectValue else { return json }
        if let path = o["@path"]?.stringValue { return (try? dataModel.value(at: absolute(path))) ?? nil }
        guard let name = o["@call"]?.stringValue else { return json }
        return call(name, o["args"]?.objectValue ?? [:])
    }

    func string(_ json: JSONValue?) -> String {
        switch value(json) {
        case .string(let s): return s
        case .number(let n): return n == n.rounded() && abs(n) < 1e15 ? String(Int(n)) : String(n)
        case .bool(let b): return String(b)
        default: return ""
        }
    }

    func number(_ json: JSONValue?) -> Double? {
        switch value(json) {
        case .number(let n): return n
        case .string(let s): return Double(s)
        default: return nil
        }
    }

    func bool(_ json: JSONValue?) -> Bool { value(json) == .bool(true) }

    /// The message of the first failing `@checks` rule, or nil when all pass.
    func failedCheck(_ checks: JSONValue?) -> String? {
        for rule in checks?.arrayValue ?? [] {
            let r = rule.objectValue ?? [:]
            if !bool(r["condition"]) { return r["message"]?.stringValue ?? "Invalid value" }
        }
        return nil
    }

    private func call(_ name: String, _ args: [String: JSONValue]) -> JSONValue? {
        let text = string(args["value"])
        switch name {
        case "@index":
            return index.map { .number(Double($0) + (number(args["offset"]) ?? 0)) }
        case "required":
            switch value(args["value"]) {
            case nil, .null?: return .bool(false)
            case .string(let s)?: return .bool(!s.isEmpty)
            case .array(let a)?: return .bool(!a.isEmpty)
            default: return .bool(true)
            }
        case "regex":
            let pattern = string(args["pattern"])
            return .bool(text.range(of: "^(?:\(pattern))$", options: .regularExpression) != nil)
        case "length":
            return .bool(inRange(Double(text.count), args))
        case "numeric":
            return .bool(number(args["value"]).map { inRange($0, args) } ?? false)
        case "email":
            return .bool(text.range(of: #"^[^@\s]+@[^@\s]+\.[^@\s]+$"#, options: .regularExpression) != nil)
        case "and":
            return .bool((args["values"]?.arrayValue ?? []).allSatisfy { bool($0) })
        case "or":
            return .bool((args["values"]?.arrayValue ?? []).contains { bool($0) })
        case "not":
            return .bool(!bool(args["value"]))
        case "formatString":
            return .string(interpolate(text))
        case "formatNumber", "formatCurrency":
            guard let n = number(args["value"]) else { return nil }
            let f = NumberFormatter()
            f.numberStyle = name == "formatNumber" ? .decimal : .currency
            if name == "formatCurrency" { f.currencyCode = string(args["currency"]) }
            if let d = number(args["decimals"]) {
                f.minimumFractionDigits = Int(d)
                f.maximumFractionDigits = Int(d)
            }
            if args["grouping"] != nil { f.usesGroupingSeparator = bool(args["grouping"]) }
            return f.string(from: NSNumber(value: n)).map(JSONValue.string)
        case "formatDate":
            guard let date = parseDate(text) else { return nil }
            let f = DateFormatter()
            f.dateFormat = string(args["format"])
            return .string(f.string(from: date))
        case "pluralize":
            // ponytail: English plural rules only (zero, one, other); CLDR categories two/few/many need a locale table.
            let n = number(args["value"]) ?? 0
            let key = n == 0 && args["zero"] != nil ? "zero" : n == 1 && args["one"] != nil ? "one" : "other"
            return .string(string(args[key]))
        default:
            return nil
        }
    }

    private func inRange(_ n: Double, _ args: [String: JSONValue]) -> Bool {
        if let min = number(args["min"]), n < min { return false }
        if let max = number(args["max"]), n > max { return false }
        return true
    }

    /// Replaces each `${pointer}` with the data model value. `\${` stays literal.
    /// ponytail: only paths inside `${}`; nested function expressions are left as they are.
    private func interpolate(_ template: String) -> String {
        var out = ""
        var rest = Substring(template)
        while let open = rest.range(of: "${") {
            if open.lowerBound > rest.startIndex, rest[rest.index(before: open.lowerBound)] == "\\" {
                out += rest[..<rest.index(before: open.lowerBound)] + "${"
                rest = rest[open.upperBound...]
                continue
            }
            guard let close = rest[open.upperBound...].firstIndex(of: "}") else { break }
            out += rest[..<open.lowerBound]
            let expr = String(rest[open.upperBound..<close]).trimmingCharacters(in: .whitespaces)
            out += string(.object(["@path": .string(expr)]))
            rest = rest[rest.index(after: close)...]
        }
        return out + rest
    }
}

/// Reads `yyyy-MM-dd`, `HH:mm[:ss]` or an ISO 8601 date-time.
func parseDate(_ s: String) -> Date? {
    if let d = ISO8601DateFormatter().date(from: s) { return d }
    for format in ["yyyy-MM-dd", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm", "HH:mm:ss", "HH:mm"] {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = format
        if let d = f.date(from: s) { return d }
    }
    return nil
}

/// Writes a date the way DateTimeInput stores it: date only, time only, or both.
func formatDate(_ date: Date, date enableDate: Bool, time enableTime: Bool) -> String {
    let f = DateFormatter()
    f.locale = Locale(identifier: "en_US_POSIX")
    f.dateFormat =
        switch (enableDate, enableTime) {
        case (true, true): "yyyy-MM-dd'T'HH:mm:ss"
        case (false, true): "HH:mm:ss"
        default: "yyyy-MM-dd"
        }
    return f.string(from: date)
}
