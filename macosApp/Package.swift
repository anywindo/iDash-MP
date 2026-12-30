// swift-tools-version: 6.2
import Foundation
import PackageDescription

// `./build.sh` links the Kotlin framework before building this package.
let root = URL(filePath: #filePath).deletingLastPathComponent().deletingLastPathComponent().path
let core = ProcessInfo.processInfo.environment["IDASH_CORE_CONFIG"] == "release" ? "release" : "debug"
let frameworks = "\(root)/core/build/bin/macosArm64/\(core)Framework"

let package = Package(
    name: "IDash",
    platforms: [.macOS(.v26)],
    targets: [
        .executableTarget(
            name: "IDash",
            swiftSettings: [
                .defaultIsolation(MainActor.self),
                .unsafeFlags(["-F", frameworks]),
            ],
            linkerSettings: [
                .unsafeFlags(["-F", frameworks, "-framework", "IDashCore", "-lc++"]),
                .linkedFramework("Carbon"),
                .linkedFramework("Cocoa"),
            ]
        ),
        .testTarget(
            name: "IDashTests",
            dependencies: ["IDash"],
            swiftSettings: [.unsafeFlags(["-F", frameworks])],
            linkerSettings: [.unsafeFlags(["-F", frameworks, "-framework", "IDashCore", "-lc++"])]
        ),
    ]
)
