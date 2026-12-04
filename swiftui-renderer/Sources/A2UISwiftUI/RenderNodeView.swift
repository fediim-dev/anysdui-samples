import AVKit
import SwiftUI

/// 1:1 mapping of a `RenderNode` to SwiftUI. Edits go through `SurfaceStore.write`.
public struct RenderNodeView: View {
    let node: RenderNode
    let store: SurfaceStore
    @Environment(\.openURL) private var openURL

    public init(node: RenderNode, store: SurfaceStore) {
        self.node = node
        self.store = store
    }

    public var body: some View {
        switch node {
        case .text(let s, let variant):
            // SwiftUI's inline Markdown drops block syntax, so a leading `#` heading picks the font.
            let level = s.prefix(while: { $0 == "#" }).count
            if (1...6).contains(level), s.dropFirst(level).first == " " {
                Text(LocalizedStringKey(String(s.dropFirst(level + 1))))
                    .font([.largeTitle, .title, .title2, .title3, .headline, .subheadline][level - 1])
            } else {
                Text(LocalizedStringKey(s)).font(variant == "caption" ? .caption : .body)
            }
        case .column(let children):
            VStack(alignment: .leading, spacing: 8) { each(children) }
        case .row(let children):
            HStack(spacing: 8) { each(children) }
        case .list(let children, let horizontal):
            if horizontal {
                ScrollView(.horizontal) { LazyHStack { each(children) } }
            } else {
                LazyVStack(alignment: .leading, spacing: 8) { each(children) }
            }
        case .button(let label, let action, let enabled, let primary):
            let button = Button {
                if case .openUrl(let url)? = action, let url = URL(string: url) { openURL(url) } else { store.tap(action) }
            } label: {
                RenderNodeView(node: label, store: store)
            }
            .disabled(!enabled)
            if primary { button.buttonStyle(.borderedProminent) } else { button.buttonStyle(.bordered) }
        case .textField(let label, let value, let placeholder, let variant, let path):
            let text = binding(value, path) { .string($0) }
            VStack(alignment: .leading) {
                Text(label).font(.caption)
                if variant == "obscured" {
                    SecureField(placeholder ?? "", text: text)
                } else {
                    TextField(placeholder ?? "", text: text, axis: variant == "longText" ? .vertical : .horizontal)
                }
            }
            .textFieldStyle(.roundedBorder)
        case .checkBox(let label, let value, let path):
            Toggle(label, isOn: binding(value, path) { .bool($0) })
        case .choicePicker(let label, let options, let selected, let multiple, let path):
            VStack(alignment: .leading) {
                if let label { Text(label).font(.caption) }
                if multiple {
                    ForEach(options, id: \.value) { option in
                        Toggle(
                            option.label,
                            isOn: binding(selected.contains(option.value), path) { on in
                                .array((on ? selected + [option.value] : selected.filter { $0 != option.value }).map(JSONValue.string))
                            })
                    }
                } else {
                    Picker(label ?? "", selection: binding(selected.first ?? "", path) { .array([.string($0)]) }) {
                        ForEach(options, id: \.value) { Text($0.label).tag($0.value) }
                    }
                    .pickerStyle(.segmented)
                    .labelsHidden()
                }
            }
        case .slider(let label, let value, let min, let max, let steps, let path):
            VStack(alignment: .leading) {
                if let label { Text("\(label): \(value, specifier: "%g")").font(.caption) }
                let range = min...Swift.max(min, max)
                let bound = binding(value, path) { .number($0) }
                if let steps, steps > 0 {
                    Slider(value: bound, in: range, step: (range.upperBound - range.lowerBound) / Double(steps))
                } else {
                    Slider(value: bound, in: range)
                }
            }
        case .dateTimeInput(let label, let value, let date, let time, let path):
            DatePicker(
                label ?? "",
                selection: binding(parseDate(value) ?? Date(), path) { .string(formatDate($0, date: date, time: time)) },
                displayedComponents: DatePickerComponents(date ? [.date] : []).union(time ? [.hourAndMinute] : []))
        case .card(let child):
            RenderNodeView(node: child, store: store)
                .padding(12)
                .background(RoundedRectangle(cornerRadius: 12).fill(Color.gray.opacity(0.12)))
        case .tabs(let tabs):
            TabsView(tabs: tabs, store: store)
        case .modal(let trigger, let content):
            ModalView(trigger: trigger, content: content, store: store)
        case .divider:
            Divider()
        case .icon(let name):
            Image(systemName: sfSymbol(name))
        case .image(let url, let description):
            AsyncImage(url: URL(string: url)) { image in
                image.resizable().scaledToFit()
            } placeholder: {
                Image(systemName: "photo")
            }
            .frame(maxHeight: 160)
            .accessibilityLabel(description ?? "")
        case .video(let url):
            VideoPlayer(player: URL(string: url).map { AVPlayer(url: $0) })
                .frame(height: 200)
        case .audio(let url, let description):
            VideoPlayer(player: URL(string: url).map { AVPlayer(url: $0) })
                .frame(height: 44)
                .accessibilityLabel(description ?? "Audio")
        case .invalid(let inner, let message):
            VStack(alignment: .leading, spacing: 2) {
                RenderNodeView(node: inner, store: store)
                Text(message).font(.caption).foregroundStyle(.red)
            }
        case .placeholder(let component, let children):
            VStack(alignment: .leading) {
                Text("[\(component)]")
                each(children)
            }
            .padding(4)
            .border(Color.gray)
        }
    }

    /// A binding that shows [value] and writes [encode]d edits to [path]; read-only without a path.
    private func binding<T>(_ value: T, _ path: String?, _ encode: @escaping (T) -> JSONValue) -> Binding<T> {
        Binding(get: { value }, set: { if let path { store.write(path: path, value: encode($0)) } })
    }

    private func each(_ children: [RenderNode]) -> some View {
        ForEach(children.indices, id: \.self) { RenderNodeView(node: children[$0], store: store) }
    }

    /// Basic-catalog icon names are Material names; the common ones map to an SF Symbol.
    private func sfSymbol(_ name: String) -> String {
        ["info": "info.circle", "check": "checkmark", "close": "xmark", "search": "magnifyingglass",
         "settings": "gearshape", "home": "house", "favorite": "heart", "add": "plus",
         "delete": "trash", "edit": "pencil", "share": "square.and.arrow.up", "warning": "exclamationmark.triangle",
         "person": "person", "mail": "envelope", "menu": "line.3.horizontal"][name] ?? "questionmark.square"
    }
}

/// Tabs as a segmented picker over the selected child, so they nest inside a surface on every platform.
private struct TabsView: View {
    let tabs: [RenderNode.Tab]
    let store: SurfaceStore
    @State private var selected = 0

    var body: some View {
        VStack(alignment: .leading) {
            Picker("", selection: $selected) {
                ForEach(tabs.indices, id: \.self) { Text(tabs[$0].title).tag($0) }
            }
            .pickerStyle(.segmented)
            .labelsHidden()
            if tabs.indices.contains(selected) { RenderNodeView(node: tabs[selected].child, store: store) }
        }
    }
}

/// The trigger opens the content in a sheet.
private struct ModalView: View {
    let trigger: RenderNode
    let content: RenderNode
    let store: SurfaceStore
    @State private var presented = false

    var body: some View {
        Button { presented = true } label: { RenderNodeView(node: trigger, store: store) }
            .sheet(isPresented: $presented) {
                VStack(alignment: .leading, spacing: 12) {
                    RenderNodeView(node: content, store: store)
                    Button("Close") { presented = false }
                }
                .padding()
                .frame(minWidth: 320)
            }
    }
}
