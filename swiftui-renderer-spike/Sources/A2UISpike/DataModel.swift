import Foundation

extension JSONValue {
    /// Reads the value at an RFC 6901 pointer. Returns nil when the path does not exist.
    /// "" is the whole document. Throws `ValidationError` on a malformed pointer.
    public func value(at pointer: String) throws -> JSONValue? {
        var current: JSONValue = self
        for token in try Self.tokens(pointer) {
            switch current {
            case .object(let o):
                guard let next = o[token] else { return nil }
                current = next
            case .array(let a):
                guard let i = Int(token), i >= 0, i < a.count else { return nil }
                current = a[i]
            default:
                return nil
            }
        }
        return current
    }

    /// Sets the value at an RFC 6901 pointer; nil removes it. "" replaces the whole document.
    /// Missing intermediate objects are created. "-" appends to an array.
    /// Throws `ValidationError` on a malformed pointer or an array index out of range.
    public mutating func set(_ v: JSONValue?, at pointer: String) throws {
        let tokens = try Self.tokens(pointer)
        if tokens.isEmpty {
            self = v ?? .null
            return
        }
        self = try Self.setting(self, tokens[...], v)
    }

    private static func tokens(_ pointer: String) throws -> [String] {
        if pointer.isEmpty { return [] }
        guard pointer.hasPrefix("/") else {
            throw A2UIError(category: "ValidationError", message: "Invalid JSON pointer '\(pointer)'")
        }
        return pointer.dropFirst().split(separator: "/", omittingEmptySubsequences: false).map {
            $0.replacingOccurrences(of: "~1", with: "/").replacingOccurrences(of: "~0", with: "~")
        }
    }

    private static func setting(_ node: JSONValue, _ tokens: ArraySlice<String>, _ v: JSONValue?) throws
        -> JSONValue
    {
        let token = tokens.first!
        let rest = tokens.dropFirst()
        switch node {
        case .array(var a):
            if token == "-" {
                guard rest.isEmpty, let v else {
                    throw A2UIError(category: "ValidationError", message: "'-' only appends")
                }
                a.append(v)
                return .array(a)
            }
            guard let i = Int(token), i >= 0, i < a.count else {
                throw A2UIError(category: "ValidationError", message: "Array index '\(token)' out of range")
            }
            if rest.isEmpty {
                if let v { a[i] = v } else { a.remove(at: i) }
            } else {
                a[i] = try setting(a[i], rest, v)
            }
            return .array(a)
        case .object(var o):
            if rest.isEmpty {
                o[token] = v
            } else {
                o[token] = try setting(o[token] ?? .object([:]), rest, v)
            }
            return .object(o)
        default:
            // A scalar in the way is replaced by an object, like a missing intermediate.
            return try setting(.object([:]), tokens, v)
        }
    }
}
