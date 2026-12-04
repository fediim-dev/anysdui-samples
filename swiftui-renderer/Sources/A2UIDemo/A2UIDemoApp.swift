import A2UISwiftUI
import Foundation
import SwiftUI

#if os(macOS)
    import AppKit
#endif

/// Renders one A2UI v1.0 message file in a window: `swift run A2UIDemo [path/to/messages.json]`.
/// Without a path it shows `contract/fixtures/basic-all-components.json` from this checkout.
@main
struct A2UIDemoApp: App {
    @State private var model = DemoModel()

    init() {
        #if os(macOS)
            // `swift run` starts a bare process; make it a regular app with a Dock icon and focus.
            NSApplication.shared.setActivationPolicy(.regular)
            NSApplication.shared.activate()
        #endif
    }

    var body: some Scene {
        WindowGroup("A2UI SwiftUI renderer") {
            VStack(alignment: .leading, spacing: 8) {
                if let store = model.store {
                    ScrollView { RenderNodeView(node: store.tree, store: store).padding() }
                } else {
                    Text(model.error ?? "Loading…").padding()
                }
                Text(model.lastAction.map { "Last action: \($0)" } ?? "Tap a button to send an action.")
                    .font(.caption)
                    .padding([.horizontal, .bottom])
            }
            .frame(minWidth: 480, minHeight: 640)
        }
    }
}

@MainActor
@Observable
final class DemoModel {
    var store: SurfaceStore?
    var error: String?
    var lastAction: String?

    init() {
        do {
            let messages = try JSONDecoder().decode(JSONValue.self, from: Data(contentsOf: Self.input()))
            let list = messages.arrayValue ?? [messages]
            let processor = MessageProcessor(strictMode: true, catalogs: Self.basicCatalog().map { [$0] } ?? [])
            try processor.process(list)
            guard let surfaceId = processor.surfaces.keys.sorted().first else {
                error = "The file creates no surface."
                return
            }
            store = try SurfaceStore(processor: processor, surfaceId: surfaceId) { [weak self] action in
                guard case .event(let name, let context) = action else { return }
                let json = (try? JSONEncoder().encode(context)).map { String(decoding: $0, as: UTF8.self) } ?? ""
                self?.lastAction = "\(name) \(json)"
                print("action \(name) \(json)")
            }
        } catch {
            self.error = "Could not render: \(error)"
        }
    }

    private static func input() -> URL {
        if CommandLine.arguments.count > 1 { return URL(fileURLWithPath: CommandLine.arguments[1]) }
        return repository().appendingPathComponent("contract/fixtures/basic-all-components.json")
    }

    /// The basic catalog, so surfaces that use it are checked in strict mode.
    private static func basicCatalog() -> Catalog? {
        let url = repository().appendingPathComponent("contract/a2ui/basic_catalog.json")
        return (try? Data(contentsOf: url)).flatMap { try? JSONDecoder().decode(JSONValue.self, from: $0) }.flatMap(Catalog.init)
    }

    private static func repository() -> URL {
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<4 { root.deleteLastPathComponent() }  // Sources/A2UIDemo/<file> -> repository
        return root
    }
}
