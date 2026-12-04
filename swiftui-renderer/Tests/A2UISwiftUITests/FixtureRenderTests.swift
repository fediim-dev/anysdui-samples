import SwiftUI
import XCTest

@testable import A2UISwiftUI

/// Repo root, found from this file: Tests/A2UISwiftUITests -> Tests -> package -> repo.
func repoRoot() -> URL {
    var url = URL(fileURLWithPath: #filePath)
    for _ in 0..<4 { url.deleteLastPathComponent() }
    return url
}

func basicCatalog() throws -> Catalog {
    let url = repoRoot().appendingPathComponent("contract/a2ui/basic_catalog.json")
    return try XCTUnwrap(Catalog(try JSONDecoder().decode(JSONValue.self, from: Data(contentsOf: url))))
}

func loadFixture() throws -> JSONValue {
    let url = repoRoot().appendingPathComponent(
        "contract/fixtures/basic-all-components.json")
    return try JSONDecoder().decode(JSONValue.self, from: Data(contentsOf: url))
}

final class FixtureRenderTests: XCTestCase {
    func testFixtureRendersEveryBasicComponent() throws {
        let processor = MessageProcessor(strictMode: true, catalogs: [try basicCatalog()])
        try processor.process([try loadFixture()])
        let surface = try XCTUnwrap(processor.surfaces["surf_basic_all"])
        XCTAssertEqual(
            surface.catalogId, "https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json")

        let submitContext: JSONValue = .object([
            "name": .string(""), "accepted": .bool(false), "plan": .array([.string("free")]),
            "seats": .number(3), "start": .string("2026-10-05"),
        ])
        let expectedForm = RenderNode.column([
            .invalid(
                .textField(label: "Full name", value: "", placeholder: "Ada Lovelace", variant: nil, path: "/form/name"),
                message: "Enter your name"),
            .checkBox(label: "I accept the terms", value: false, path: "/form/accepted"),
            .choicePicker(
                label: "Plan", options: [.init(label: "Free", value: "free"), .init(label: "Team", value: "team")],
                selected: ["free"], multiple: false, path: "/form/plan"),
            .slider(label: "Seats", value: 3, min: 1, max: 20, steps: 19, path: "/form/seats"),
            .dateTimeInput(label: "Start date", value: "2026-10-05", date: true, time: false, path: "/form/start"),
            .invalid(
                .button(
                    label: .text("Submit", variant: nil), action: .event(name: "submit", context: submitContext),
                    enabled: false, primary: true),
                message: "Fill in your name to continue"),
        ])
        let expected = RenderNode.column([
            .text("# Basic catalog", variant: nil),
            .text("Every component of the A2UI basic catalog on one surface.", variant: "caption"),
            .row([
                .icon("info"),
                .image(url: "https://example.com/basic/hero.png", description: "A placeholder hero image"),
            ]),
            .divider,
            .card(expectedForm),
            .text("## Items", variant: nil),
            // The template is built once per item, its relative path read from that item.
            .list([.text("First item", variant: nil), .text("Second item", variant: nil)], horizontal: false),
            .tabs([
                .init(title: "Video", child: .video(url: "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4")),
                .init(
                    title: "Audio",
                    child: .audio(
                        url: "https://interactive-examples.mdn.mozilla.net/media/cc0-audio/t-rex-roar.mp3",
                        description: "T-Rex roar")),
            ]),
            .modal(
                trigger: .text("About this surface", variant: nil),
                content: .text("Inputs write to `/form`; the name check fails until a name is entered.", variant: nil)),
        ])
        XCTAssertEqual(try buildRenderTree(surface), expected)
    }

    func testFunctionsIndexAndRelativeWrites() throws {
        let processor = MessageProcessor(strictMode: true, catalogs: [try basicCatalog()])
        let call: (String, JSONValue) -> JSONValue = { .object(["@call": .string($0), "args": $1]) }
        try processor.process([
            .object([
                "version": .string("1.0"),
                "createSurface": .object([
                    "surfaceId": .string("s"),
                    "catalogId": .string("https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json"),
                    "dataModel": .object(["user": .string("Ada"), "rows": .array([.object(["n": .number(2)])])]),
                    "components": .array([
                        .object(["id": .string("root"), "component": .string("Column"), "children": .array([.string("hi"), .string("rows")])]),
                        .object([
                            "id": .string("hi"), "component": .string("Text"),
                            "text": call("formatString", .object(["value": .string("Hello, ${/user}!")])),
                        ]),
                        .object([
                            "id": .string("rows"), "component": .string("List"),
                            "children": .object(["componentId": .string("row"), "path": .string("/rows")]),
                        ]),
                        .object([
                            "id": .string("row"), "component": .string("Slider"),
                            "label": call("pluralize", .object([
                                "value": .object(["@path": .string("n")]), "one": .string("one seat"), "other": .string("seats"),
                            ])),
                            "value": .object(["@path": .string("n")]),
                            "@checks": .array([.object([
                                "condition": call("numeric", .object(["value": .object(["@path": .string("n")]), "max": .number(5)])),
                                "message": .string("At most 5"),
                            ])]),
                        ]),
                    ]),
                ]),
            ])
        ])
        let tree = try buildRenderTree(try XCTUnwrap(processor.surfaces["s"]))
        XCTAssertEqual(
            tree,
            .column([
                .text("Hello, Ada!", variant: nil),
                .list([.slider(label: "seats", value: 2, min: 0, max: 100, steps: nil, path: "/rows/0/n")], horizontal: false),
            ]))
        try processor.writeDataModel(surfaceId: "s", path: "/rows/0/n", value: .number(7))
        guard case .column(let items) = try buildRenderTree(try XCTUnwrap(processor.surfaces["s"])),
            case .list(let rows, _) = items[1], case .invalid(_, let message) = rows[0]
        else { return XCTFail("the row should fail its check") }
        XCTAssertEqual(message, "At most 5")
    }

    func testMissingChildThrowsIntegrityErrorInStrictMode() {
        let processor = MessageProcessor(strictMode: true)
        let json: JSONValue = .object([
            "version": .string("1.0"),
            "createSurface": .object([
                "surfaceId": .string("s"),
                "catalogId": .string("test"),
                "components": .array([
                    .object([
                        "id": .string("root"), "component": .string("Column"),
                        "children": .array([.string("missing")]),
                    ])
                ]),
            ]),
        ])
        XCTAssertThrowsError(try processor.process([json])) {
            XCTAssertEqual(($0 as? A2UIError)?.category, "IntegrityError")
        }
    }

    func testUnknownVersionThrowsValidationError() {
        let json: JSONValue = .object([
            "version": .string("v99.0"), "createSurface": .object(["surfaceId": .string("s")]),
        ])
        XCTAssertThrowsError(try MessageProcessor().process([json])) {
            XCTAssertEqual(($0 as? A2UIError)?.category, "ValidationError")
        }
    }

    @MainActor
    func testBindingRoundTrip() throws {
        let processor = MessageProcessor()
        try processor.process([try loadFixture()])
        var actions: [RenderAction] = []
        let store = try SurfaceStore(
            processor: processor, surfaceId: "surf_basic_all", actionSink: { actions.append($0) })

        store.write(path: "/form/name", value: .string("Ada"))
        XCTAssertEqual(processor.surfaces["surf_basic_all"]?.dataModel, try loadDataModel(name: "Ada", accepted: false))
        // The name check passes now, so the field is no longer wrapped in `.invalid`.
        XCTAssertTrue(
            contains(
                store.tree,
                .textField(label: "Full name", value: "Ada", placeholder: "Ada Lovelace", variant: nil, path: "/form/name")))

        store.write(path: "/form/accepted", value: .bool(true))
        XCTAssertEqual(
            try processor.surfaces["surf_basic_all"]?.dataModel.value(at: "/form/accepted"), .bool(true))
        XCTAssertTrue(
            contains(store.tree, .checkBox(label: "I accept the terms", value: true, path: "/form/accepted")))

        guard let submit = find(store.tree, { if case .button = $0 { true } else { false } }),
            case .button(_, let action, let enabled, _) = submit
        else { return XCTFail("no submit button") }
        XCTAssertTrue(enabled)
        store.tap(action)
        guard case .event("submit", let context)? = actions.first else { return XCTFail("no submit event") }
        XCTAssertEqual(context.objectValue?["name"], .string("Ada"))
        XCTAssertEqual(context.objectValue?["accepted"], .bool(true))
    }

    #if os(macOS)
        @MainActor
        func testImageRendererSmoke() throws {
            let processor = MessageProcessor()
            try processor.process([try loadFixture()])
            let store = try SurfaceStore(processor: processor, surfaceId: "surf_basic_all", actionSink: { _ in })
            let renderer = ImageRenderer(content: RenderNodeView(node: store.tree, store: store))
            let image = try XCTUnwrap(renderer.nsImage)
            XCTAssertGreaterThan(image.size.width, 0)
            XCTAssertGreaterThan(image.size.height, 0)
        }
    #endif

    /// The fixture's dataModel with `/form/name` and `/form/accepted` replaced.
    private func loadDataModel(name: String, accepted: Bool) throws -> JSONValue {
        var model = try XCTUnwrap(
            try loadFixture().objectValue?["createSurface"]?.objectValue?["dataModel"])
        try model.set(.string(name), at: "/form/name")
        try model.set(.bool(accepted), at: "/form/accepted")
        return model
    }

    private func contains(_ tree: RenderNode, _ target: RenderNode) -> Bool {
        find(tree, { $0 == target }) != nil
    }

    private func find(_ tree: RenderNode, _ match: (RenderNode) -> Bool) -> RenderNode? {
        if match(tree) { return tree }
        let children: [RenderNode]
        switch tree {
        case .column(let c), .row(let c), .list(let c, _), .placeholder(_, let c): children = c
        case .button(let label, _, _, _), .card(let label), .invalid(let label, _): children = [label]
        case .modal(let t, let c): children = [t, c]
        case .tabs(let tabs): children = tabs.map(\.child)
        default: children = []
        }
        for c in children { if let hit = find(c, match) { return hit } }
        return nil
    }
}
