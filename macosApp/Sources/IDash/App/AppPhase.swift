import Foundation

enum AppPhase: Equatable {
    case loading, signedOut, needsLegal, ready
    case failed(String)
}
