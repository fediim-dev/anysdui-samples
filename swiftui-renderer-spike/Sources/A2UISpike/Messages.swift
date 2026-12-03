import Foundation

/// A processing failure. `category` is one of the conformance suite's strings:
/// ValidationError, CatalogError, IntegrityError, RecursionError.
public struct A2UIError: Error, Equatable {
    public let category: String
    public let message: String

    public init(category: String, message: String) {
        self.category = category
        self.message = message
    }
}

public struct CreateSurface {
    public var surfaceId: String
    public var catalogId: String?
    public var sendDataModel: Bool
    public var components: [JSONValue]
    public var dataModel: JSONValue?
}

public struct UpdateComponents {
    public var surfaceId: String
    public var components: [JSONValue]
}

public struct UpdateDataModel {
    public var surfaceId: String
    /// nil means the document root.
    public var path: String?
    /// nil or null removes the value at `path`.
    public var value: JSONValue?
}

/// One decoded v1.0 server-to-client envelope.
public enum ServerMessage {
    case createSurface(CreateSurface)
    case updateComponents(UpdateComponents)
    case updateDataModel(UpdateDataModel)
    case deleteSurface(surfaceId: String)

    static let supportedVersions: Set<String> = ["1.0", "v0.9.1"]
    static let actionKeys = ["createSurface", "updateComponents", "updateDataModel", "deleteSurface"]

    /// Decodes one envelope. Throws `ValidationError` for a missing or unsupported version,
    /// zero or several message keys, or malformed fields.
    public static func decode(_ json: JSONValue) throws -> ServerMessage {
        guard let envelope = json.objectValue else { throw invalid("Message must be an object") }
        guard let version = envelope["version"] else { throw invalid("Missing required version field") }
        guard let versionString = version.stringValue, supportedVersions.contains(versionString) else {
            throw invalid("Unsupported protocol version '\(version.stringValue ?? "?")'")
        }
        let keys = envelope.keys.filter { $0 != "version" }.sorted()
        guard keys.count == 1 else {
            throw invalid(
                keys.isEmpty
                    ? "Message contains no action" : "Message contains multiple conflicting update actions")
        }
        let key = keys[0]
        guard actionKeys.contains(key), let body = envelope[key]?.objectValue else {
            throw invalid("action '\(key)' is not supported in protocol version \(versionString)")
        }
        guard let surfaceId = body["surfaceId"]?.stringValue else { throw invalid("surfaceId must be a string") }

        switch key {
        case "createSurface":
            try checkMetadata(body["metadata"])
            let components = try decodeComponents(body["components"])
            return .createSurface(
                CreateSurface(
                    surfaceId: surfaceId,
                    catalogId: body["catalogId"]?.stringValue,
                    sendDataModel: body["sendDataModel"] == .bool(true),
                    components: components,
                    dataModel: body["dataModel"]))
        case "updateComponents":
            return .updateComponents(
                UpdateComponents(surfaceId: surfaceId, components: try decodeComponents(body["components"])))
        case "updateDataModel":
            var value = body["value"]
            if value == .null { value = nil }
            return .updateDataModel(
                UpdateDataModel(surfaceId: surfaceId, path: body["path"]?.stringValue, value: value))
        default:
            return .deleteSurface(surfaceId: surfaceId)
        }
    }

    private static func invalid(_ message: String) -> A2UIError {
        A2UIError(category: "ValidationError", message: message)
    }

    private static func decodeComponents(_ json: JSONValue?) throws -> [JSONValue] {
        guard let json else { return [] }
        guard let list = json.arrayValue else { throw invalid("components must be an array") }
        for c in list {
            guard let o = c.objectValue, o["id"]?.stringValue != nil else {
                throw invalid("component must be an object with a string id")
            }
        }
        return list
    }

    /// metadata may only hold `extensions`, whose keys are identifiers (letters, digits, `_`).
    private static func checkMetadata(_ metadata: JSONValue?) throws {
        guard let metadata else { return }
        guard let o = metadata.objectValue, o.keys.allSatisfy({ $0 == "extensions" }) else {
            throw invalid("metadata may only contain extensions")
        }
        guard let ext = o["extensions"] else { return }
        guard let extObject = ext.objectValue else { throw invalid("extensions must be an object") }
        for key in extObject.keys {
            let ok =
                !key.isEmpty && !(key.first!.isNumber)
                && key.allSatisfy { $0.isLetter || $0.isNumber || $0 == "_" }
            if !ok { throw invalid("extension key '\(key)' is not an identifier") }
        }
    }
}
