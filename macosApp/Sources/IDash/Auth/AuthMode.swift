import Foundation

enum AuthMode {
    case login, register, forgot, recover

    var heading: (String, String) {
        switch self {
        case .login: ("login.headingLogin", "login.subtitleLogin")
        case .register: ("login.headingRegister", "login.subtitleRegister")
        case .forgot: ("login.headingForgot", "login.subtitleForgot")
        case .recover: ("reset.title", "reset.subtitle")
        }
    }

    var submit: String {
        switch self {
        case .login: "login.submitLogin"
        case .register: "login.submitRegister"
        case .forgot: "login.submitForgot"
        case .recover: "reset.save"
        }
    }
}
