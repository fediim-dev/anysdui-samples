// swift-tools-version:6.0
import PackageDescription

let package = Package(
    name: "A2UISwiftUI",
    platforms: [.macOS(.v14), .iOS(.v17), .visionOS(.v1)],
    products: [
        .library(name: "A2UISwiftUI", targets: ["A2UISwiftUI"]),
        .executable(name: "A2UIDemo", targets: ["A2UIDemo"]),
    ],
    targets: [
        // SwiftUI's VideoPlayer needs AVKit loaded at run time, which the import alone does not guarantee in a test bundle.
        .target(name: "A2UISwiftUI", linkerSettings: [.linkedFramework("AVKit")]),
        .executableTarget(name: "A2UIDemo", dependencies: ["A2UISwiftUI"]),
        .testTarget(name: "A2UISwiftUITests", dependencies: ["A2UISwiftUI"]),
    ]
)
