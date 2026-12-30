import Foundation
import Observation
import WebKit

@Observable
final class CaptchaModel: NSObject, WKScriptMessageHandler {
    var token: String?
    var error: String?
    private(set) var page: WebPage?
    @ObservationIgnored private var controller: WKUserContentController?

    func start(siteKey: String, origin: String, dark: Bool, language: String) {
        stop()
        var config = WebPage.Configuration()
        config.websiteDataStore = .nonPersistent()
        config.userContentController.add(self, name: "bridge")
        let page = WebPage(configuration: config)
        controller = config.userContentController
        self.page = page
        let key = siteKey.filter { $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" }
        let html = """
        <!doctype html><html><head><meta name="color-scheme" content="\(dark ? "dark" : "light")">
        <style>html,body{margin:0;padding:0;background:transparent;overflow:hidden}</style>
        <script>
        function post(k,v){window.webkit.messageHandlers.bridge.postMessage([k,v])}
        function ready(){turnstile.render('#w',{sitekey:'\(key)',theme:'\(dark ? "dark" : "light")',language:'\(language)',size:'flexible',
        callback:function(t){post('ok',t)},'expired-callback':function(){post('expired','')},'error-callback':function(c){post('error',String(c))}})}
        </script>
        <script src="https://challenges.cloudflare.com/turnstile/v0/api.js?onload=ready&render=explicit" async defer onerror="post('error','network')"></script>
        </head><body><div id="w"></div></body></html>
        """
        _ = page.load(html: html, baseURL: URL(string: origin + "/") ?? URL(string: "about:blank")!)
    }

    func stop() {
        controller?.removeAllScriptMessageHandlers()
        controller = nil
        page = nil
        token = nil
        error = nil
    }

    func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
        guard message.frameInfo.isMainFrame, let body = message.body as? [String], body.count == 2 else { return }
        switch body[0] {
        case "ok": token = body[1]; error = nil
        case "expired": token = nil
        default: token = nil; error = body[1]
        }
    }
}
