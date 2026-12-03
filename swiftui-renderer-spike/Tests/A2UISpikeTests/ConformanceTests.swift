import XCTest

@testable import A2UISpike

/// Runs the vendored `message_processor_v1_0.yaml` `process_messages` cases through the processor.
final class ConformanceTests: XCTestCase {
    /// Observed pass count. Fails on a regression and on an improvement, so update it deliberately.
    static let expectedPassed = 32
    static let expectedTotal = 57

    func testMessageProcessorConformance() throws {
        let cases = try loadCases()
        var total = 0
        var passed = 0
        var excluded: [String] = []
        var failures: [String] = []
        for c in cases {
            let o = c.objectValue ?? [:]
            let name = o["name"]?.stringValue ?? "?"
            guard o["action"]?.stringValue == "process_messages" else {
                excluded.append(name)
                continue
            }
            total += 1
            if let reason = run(o) { failures.append("\(name): \(reason)") } else { passed += 1 }
        }
        print("CONFORMANCE passed \(passed)/\(total); excluded (not process_messages): \(excluded.count)")
        for f in failures { print("CONFORMANCE FAIL \(f)") }
        XCTAssertEqual(total, Self.expectedTotal)
        XCTAssertEqual(passed, Self.expectedPassed)
    }

    /// Returns nil when the case passes, else a one-line reason.
    private func run(_ c: [String: JSONValue]) -> String? {
        let processor = MessageProcessor(strictMode: c["strictMode"] == .bool(true))
        var steps: [[String: JSONValue]] = []
        if let s = c["steps"]?.arrayValue {
            steps = s.compactMap { $0.objectValue }
        } else {
            steps = [c]
        }
        for (i, step) in steps.enumerated() {
            let label = steps.count > 1 ? "step \(i + 1): " : ""
            var thrown: A2UIError?
            do {
                try processor.process(messageList(step["messages"]))
            } catch let e as A2UIError {
                thrown = e
            } catch {
                return "\(label)non-A2UI error \(error)"
            }
            if let expectError = step["expectError"]?.objectValue {
                guard let thrown else { return "\(label)expected \(expectError["category"]?.stringValue ?? "?") but no error" }
                if thrown.category != expectError["category"]?.stringValue {
                    return "\(label)expected \(expectError["category"]?.stringValue ?? "?") got \(thrown.category): \(thrown.message)"
                }
            } else if let thrown {
                return "\(label)unexpected \(thrown.category): \(thrown.message)"
            }
            if let expect = step["expect"]?.objectValue, let reason = check(expect, processor) {
                return "\(label)\(reason)"
            }
        }
        return nil
    }

    /// `messages` is a list, or a wrapper object `{messages: [...]}`.
    private func messageList(_ json: JSONValue?) -> [JSONValue] {
        if let list = json?.arrayValue { return list }
        if let inner = json?.objectValue?["messages"]?.arrayValue { return inner }
        return []
    }

    private func check(_ expect: [String: JSONValue], _ processor: MessageProcessor) -> String? {
        for (id, spec) in expect["surfaces"]?.objectValue ?? [:] {
            let s = spec.objectValue ?? [:]
            let surface = processor.surfaces[id]
            if let exists = s["exists"] {
                if exists != .bool(surface != nil) { return "surface '\(id)' exists != \(exists)" }
            }
            guard let surface else { continue }
            if let v = s["sendDataModel"], v != .bool(surface.sendDataModel) {
                return "surface '\(id)' sendDataModel mismatch"
            }
            if let v = s["dataModel"], v != surface.dataModel { return "surface '\(id)' dataModel mismatch" }
            for want in s["components"]?.arrayValue ?? [] {
                let w = want.objectValue ?? [:]
                guard let cid = w["id"]?.stringValue, let have = surface.components[cid]?.objectValue else {
                    return "component '\(w["id"]?.stringValue ?? "?")' missing"
                }
                for (k, v) in w where have[k] != v { return "component '\(cid)' key '\(k)' mismatch" }
            }
        }
        return nil
    }

    private func loadCases() throws -> [JSONValue] {
        let yaml = repoRoot().appendingPathComponent("contract/a2ui-conformance/core/message_processor_v1_0.yaml")
        let ruby = "/usr/bin/ruby"
        guard FileManager.default.isExecutableFile(atPath: ruby) else {
            XCTFail("\(ruby) is missing; the conformance test needs it to convert YAML to JSON")
            return []
        }
        let p = Process()
        p.executableURL = URL(fileURLWithPath: ruby)
        p.arguments = [
            "-ryaml", "-rjson", "-e", "puts JSON.generate(YAML.load_file(ARGV[0]))", yaml.path,
        ]
        let out = Pipe()
        let err = Pipe()
        p.standardOutput = out
        p.standardError = err
        try p.run()
        let data = out.fileHandleForReading.readDataToEndOfFile()
        let errText = String(decoding: err.fileHandleForReading.readDataToEndOfFile(), as: UTF8.self)
        p.waitUntilExit()
        guard p.terminationStatus == 0 else {
            XCTFail("ruby exited \(p.terminationStatus): \(errText)")
            return []
        }
        let json = try JSONDecoder().decode(JSONValue.self, from: data)
        return try XCTUnwrap(json.arrayValue)
    }
}
