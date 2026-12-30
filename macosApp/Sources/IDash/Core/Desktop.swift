import AVFoundation
import AppKit

enum Desktop {
    private static var player: AVAudioPlayer?

    static func copy(_ text: String) {
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(text, forType: .string)
    }

    static func open(_ link: String) {
        guard let url = URL(string: link), url.scheme == "https" || url.scheme == "http" else { return }
        NSWorkspace.shared.open(url)
    }

    static func chime() {
        if player == nil { player = try? AVAudioPlayer(contentsOf: Assets.url("media/notif.mp3")) }
        player?.currentTime = 0
        player?.play()
    }

    static func apply(theme: String) {
        NSApp.appearance = switch theme {
        case "dark": NSAppearance(named: .darkAqua)
        case "light": NSAppearance(named: .aqua)
        default: nil
        }
    }
}
