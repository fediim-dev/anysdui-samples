// swift-tools-version:6.0
import PackageDescription

let package = Package(
    name: "A2UISpike",
    platforms: [.macOS(.v14), .iOS(.v17), .visionOS(.v1)],
    products: [.library(name: "A2UISpike", targets: ["A2UISpike"])],
    targets: [
        .target(name: "A2UISpike"),
        .testTarget(name: "A2UISpikeTests", dependencies: ["A2UISpike"]),
    ]
)
