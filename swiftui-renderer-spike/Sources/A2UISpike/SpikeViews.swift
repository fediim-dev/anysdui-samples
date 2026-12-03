import SwiftUI

/// 1:1 mapping of a `RenderNode` to SwiftUI. Edits go through `SurfaceStore.write`.
public struct RenderNodeView: View {
    let node: RenderNode
    let store: SurfaceStore

    public init(node: RenderNode, store: SurfaceStore) {
        self.node = node
        self.store = store
    }

    public var body: some View {
        switch node {
        case .text(let s):
            Text(s)
        case .column(let children):
            VStack(alignment: .leading) { ForEach(children.indices, id: \.self) { child($0, children) } }
        case .row(let children):
            HStack { ForEach(children.indices, id: \.self) { child($0, children) } }
        case .button(let label, let action):
            Button(action: { store.tap(action: action) }) { RenderNodeView(node: label, store: store) }
        case .textField(let label, let value, let path):
            TextField(
                label ?? "",
                text: Binding(
                    get: { value },
                    set: { if let path { store.write(path: path, value: .string($0)) } }))
        case .checkBox(let label, let value, let path):
            Toggle(
                label ?? "",
                isOn: Binding(
                    get: { value },
                    set: { if let path { store.write(path: path, value: .bool($0)) } }))
        case .placeholder(let component, let children):
            VStack(alignment: .leading) {
                Text("[\(component)]")
                ForEach(children.indices, id: \.self) { child($0, children) }
            }
            .padding(4)
            .border(Color.gray)
        }
    }

    private func child(_ i: Int, _ children: [RenderNode]) -> RenderNodeView {
        RenderNodeView(node: children[i], store: store)
    }
}
