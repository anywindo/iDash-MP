import Foundation

struct PaymentQuery: Equatable {
    var text = ""
    var status = "all"
    var range = "all"
    var from: Date?
    var to: Date?
    var type = "all"
    var device = "all"

    var args: JSONObject {
        ["query": .string(text), "status": .string(status), "range": .string(range), "from": .string(from?.wibDay ?? ""),
         "to": .string(to?.wibDay ?? ""), "type": .string(type), "device": .string(device)]
    }
}
