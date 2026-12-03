import SwiftUI
import XCTest

@testable import A2UISpike

/// Repo root, found from this file: Tests/A2UISpikeTests -> Tests -> package -> repo.
func repoRoot() -> URL {
    var url = URL(fileURLWithPath: #filePath)
    for _ in 0..<4 { url.deleteLastPathComponent() }
    return url
}

func loadFixture() throws -> JSONValue {
    let url = repoRoot().appendingPathComponent(
        "contract/fixtures/basic-all-components.json")
    return try JSONDecoder().decode(JSONValue.self, from: Data(contentsOf: url))
}

final class FixtureRenderTests: XCTestCase {
    func testFixtureRendersSubset() throws {
        let processor = MessageProcessor()
        try processor.process([try loadFixture()])
        let surface = try XCTUnwrap(processor.surfaces["surf_basic_all"])
        XCTAssertEqual(
            surface.catalogId, "https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json")

        let expectedForm = RenderNode.column([
            .textField(label: "Full name", value: "", path: "/form/name"),
            .checkBox(label: "I accept the terms", value: false, path: "/form/accepted"),
            .placeholder(component: "ChoicePicker", children: []),
            .placeholder(component: "Slider", children: []),
            .placeholder(component: "DateTimeInput", children: []),
            .button(label: .text("Submit"), action: "submit"),
        ])
        let expected = RenderNode.column([
            .text("# Basic catalog"),
            .text("Every component of the A2UI basic catalog on one surface."),
            .row([
                .placeholder(component: "Icon", children: []),
                .placeholder(component: "Image", children: []),
            ]),
            .placeholder(component: "Divider", children: []),
            .placeholder(component: "Card", children: [expectedForm]),
            .text("## Items"),
            // The List template row is built once, not expanded per item; its relative path resolves to "".
            .placeholder(component: "List", children: [.text("")]),
            .placeholder(
                component: "Tabs",
                children: [
                    .placeholder(component: "Video", children: []),
                    .placeholder(component: "AudioPlayer", children: []),
                ]),
            .placeholder(
                component: "Modal",
                children: [
                    .text("About this surface"),
                    .text("Inputs write to `/form`; the name check fails until a name is entered."),
                ]),
        ])
        XCTAssertEqual(try buildRenderTree(surface), expected)
    }

    func testMissingChildThrowsIntegrityErrorInStrictMode() {
        let processor = MessageProcessor(strictMode: true)
        let json: JSONValue = .object([
            "version": .string("1.0"),
            "createSurface": .object([
                "surfaceId": .string("s"),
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
        var actions: [String] = []
        let store = try SurfaceStore(
            processor: processor, surfaceId: "surf_basic_all", actionSink: { actions.append($0) })

        store.write(path: "/form/name", value: .string("Ada"))
        XCTAssertEqual(processor.surfaces["surf_basic_all"]?.dataModel, try loadDataModel(name: "Ada", accepted: false))
        XCTAssertTrue(contains(store.tree, .textField(label: "Full name", value: "Ada", path: "/form/name")))

        store.write(path: "/form/accepted", value: .bool(true))
        XCTAssertEqual(
            try processor.surfaces["surf_basic_all"]?.dataModel.value(at: "/form/accepted"), .bool(true))
        XCTAssertTrue(
            contains(store.tree, .checkBox(label: "I accept the terms", value: true, path: "/form/accepted")))

        store.tap(action: "submit")
        XCTAssertEqual(actions, ["submit"])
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
        if tree == target { return true }
        switch tree {
        case .column(let c), .row(let c), .placeholder(_, let c): return c.contains { contains($0, target) }
        case .button(let label, _): return contains(label, target)
        default: return false
        }
    }
}
