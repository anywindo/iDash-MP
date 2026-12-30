import Foundation

struct LoadKey: Equatable {
    var id: String
    var revision: Int
    var changes: [Int]
    var poll: Int
}
