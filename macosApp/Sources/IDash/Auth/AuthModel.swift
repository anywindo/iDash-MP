import Foundation
import Observation

@Observable
final class AuthModel {
    var mode = AuthMode.login
    var email: String
    var password = ""
    var confirm = ""
    var business = ""
    var recovery = "" { didSet { if recovery != oldValue { recoveryToken = nil } } }
    var age = false
    var accepted = false
    var remember = true
    var reveal = false
    var loading = false
    var error: String?
    var info: String?
    var round = 0
    let captcha = CaptchaModel()
    private var recoveryToken: String?

    init(email: String) { self.email = email }

    var tab: AuthMode {
        get { mode }
        set { if newValue != mode { switchTo(newValue) } }
    }

    func needsCaptcha(_ app: AppModel) -> Bool { !app.config.siteKey.isEmpty && mode != .recover }

    func switchTo(_ next: AuthMode) {
        mode = next
        error = nil; info = nil
        password = ""; confirm = ""
        reveal = false
        recoveryToken = nil
        if next != .recover { round += 1 }
    }

    var ready: Bool {
        guard !email.isBlank, !loading else { return false }
        switch mode {
        case .forgot: return true
        case .recover: return !recovery.isBlank && !password.isEmpty && !confirm.isEmpty
        default: return !password.isEmpty
        }
    }

    func submit(_ app: AppModel) {
        guard ready, app.config.configured else { return }
        error = nil; info = nil
        let guarded = needsCaptcha(app)
        if mode == .register && (!age || !accepted) { error = tr("login.needLegal"); return }
        if (mode == .register || mode == .recover) && password.count < 6 { error = tr("reset.minLength"); return }
        if mode == .recover && password != confirm { error = tr("reset.mismatch"); return }
        if guarded && captcha.token == nil { error = tr("login.needCaptcha"); return }
        loading = true
        Task {
            defer { loading = false }
            let mail = email.trimmed
            var args: JSONObject = ["email": .string(mail), "password": .string(password), "captcha": JSONValue(guarded ? captcha.token : nil)]
            do {
                switch mode {
                case .forgot:
                    _ = try await app.call("requestReset", args)
                    switchTo(.recover)
                    info = tr("login.resetSent")
                case .recover:
                    var token = recoveryToken
                    if token == nil {
                        token = try await app.load("verifyRecovery", ["email": .string(mail), "input": .string(recovery)])
                        recoveryToken = token
                    }
                    _ = try await app.call("updatePassword", ["token": JSONValue(token), "password": .string(password)])
                    switchTo(.login)
                    info = tr("mobile.passwordUpdated")
                case .register:
                    app.remember(email: remember ? mail : "")
                    args["business"] = .string(business.trimmed)
                    let signedIn: Bool = try await app.load("signUp", args)
                    if !signedIn { switchTo(.login); info = tr("login.registerConfirm") }
                case .login:
                    app.remember(email: remember ? mail : "")
                    _ = try await app.call("signIn", args)
                }
            } catch {
                self.error = error.localizedDescription
                if guarded { round += 1 }
            }
        }
    }
}
