import Foundation

struct Confirmation: Identifiable {
    let id = UUID()
    var title: String
    var message: String
    var action: String
    var destructive = false
    var perform: () -> Void
}
