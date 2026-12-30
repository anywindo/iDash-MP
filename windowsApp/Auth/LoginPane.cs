using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;

namespace IDash;

internal sealed class LoginPane : UserControl
{
    readonly AppState _app;
    readonly StackPanel _root = new() { Spacing = 12, MaxWidth = 420, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
    string _mode = "login";
    string? _recoveryToken;
    string? _info;
    string? _error;
    bool _loading;
    bool _age;
    bool _accepted;
    bool _remember = true;
    readonly TextBox _email;
    readonly PasswordBox _password = new();
    readonly PasswordBox _confirm = new();
    readonly TextBox _business = new();
    readonly TextBox _recovery = new();
    CaptchaPane? _captcha;
    int _round;

    public LoginPane(AppState app)
    {
        _app = app;
        _email = new TextBox { Text = app.Config.Email };
        Content = new ScrollViewer { Content = _root, Padding = new Thickness(24) };
        Render();
    }

    bool NeedsCaptcha => !string.IsNullOrEmpty(_app.Config.SiteKey) && _mode != "recover";

    void Render()
    {
        _root.Children.Clear();
        _root.Children.Add(Ui.Row(
            Ui.Button(_app.Language == "id" ? "English" : "Bahasa Indonesia", async (_, _) => { await _app.SetLanguage(_app.Language == "id" ? "en" : "id"); Render(); })
        ));
        _root.Children.Add(Ui.Title(_app.Tr(Heading())));
        if (!_app.Config.Configured) _root.Children.Add(Ui.Error(_app.Tr("mobile.missingConfig")));
        if (_mode is "login" or "register")
        {
            var tabs = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
            tabs.Children.Add(Ui.Button(_app.Tr("login.tabLogin"), (_, _) => Switch("login"), _mode == "login"));
            tabs.Children.Add(Ui.Button(_app.Tr("login.tabRegister"), (_, _) => Switch("register"), _mode == "register"));
            _root.Children.Add(tabs);
        }
        if (_info != null) _root.Children.Add(Ui.Body(_info));
        _email.Header = _app.Tr("common.email");
        _root.Children.Add(_email);
        if (_mode == "register")
        {
            _business.Header = _app.Tr("login.businessName");
            _root.Children.Add(_business);
        }
        if (_mode != "forgot")
        {
            _password.Header = _app.Tr("common.password");
            _root.Children.Add(_password);
        }
        if (_mode is "register" or "recover")
        {
            _confirm.Header = _app.Tr("reset.confirmPassword");
            _root.Children.Add(_confirm);
        }
        if (_mode == "recover")
        {
            _recovery.Header = _app.Tr("mobile.recoveryLink");
            _root.Children.Add(_recovery);
        }
        if (_mode == "register")
        {
            var age = new CheckBox { Content = _app.Tr("login.ageConfirm"), IsChecked = _age };
            age.Checked += (_, _) => _age = true;
            age.Unchecked += (_, _) => _age = false;
            var legal = new CheckBox { Content = _app.Tr("login.legalAgreePrefix"), IsChecked = _accepted };
            legal.Checked += (_, _) => _accepted = true;
            legal.Unchecked += (_, _) => _accepted = false;
            _root.Children.Add(age);
            _root.Children.Add(legal);
        }
        if (_mode == "login")
        {
            var remember = new CheckBox { Content = _app.Tr("login.rememberEmail"), IsChecked = _remember };
            remember.Checked += (_, _) => _remember = true;
            remember.Unchecked += (_, _) => _remember = false;
            _root.Children.Add(remember);
        }
        if (NeedsCaptcha)
        {
            _captcha = new CaptchaPane();
            _root.Children.Add(_captcha);
            var dark = _app.Theme == "dark";
            _ = _captcha.StartAsync(_app.Config.SiteKey, _app.Config.WebUrl, dark, _app.Language);
            _ = _round;
        }
        if (_error != null) _root.Children.Add(Ui.Error(_error));
        var submit = Ui.Button(_app.Tr(_loading ? "common.processing" : SubmitKey()), async (_, _) => await Submit(), accent: true);
        submit.IsEnabled = !_loading && _app.Config.Configured;
        _root.Children.Add(submit);
        if (_mode == "login")
        {
            _root.Children.Add(Ui.Button(_app.Tr("login.forgotPassword"), (_, _) => Switch("forgot")));
            _root.Children.Add(Ui.Hint(_app.Tr("login.iboothAccountNotice")));
        }
        else if (_mode == "forgot")
        {
            _root.Children.Add(Ui.Button(_app.Tr("mobile.haveRecovery"), (_, _) => Switch("recover")));
            _root.Children.Add(Ui.Button(_app.Tr("login.backToLogin"), (_, _) => Switch("login")));
        }
        else if (_mode == "recover")
        {
            _root.Children.Add(Ui.Button(_app.Tr("reset.backToLogin"), (_, _) => Switch("login")));
        }
    }

    string Heading() => _mode switch
    {
        "register" => "login.headingRegister",
        "forgot" => "login.headingForgot",
        "recover" => "reset.title",
        _ => "login.headingLogin",
    };

    string SubmitKey() => _mode switch
    {
        "register" => "login.submitRegister",
        "forgot" => "login.submitForgot",
        "recover" => "reset.save",
        _ => "login.submitLogin",
    };

    void Switch(string mode)
    {
        _mode = mode;
        _error = null;
        _info = null;
        _password.Password = "";
        _confirm.Password = "";
        _recoveryToken = null;
        if (mode != "recover") _round++;
        Render();
    }

    async Task Submit()
    {
        _error = null;
        _info = null;
        var mail = _email.Text.Trim();
        if (mail.Length == 0 || (_mode != "forgot" && _password.Password.Length == 0)) return;
        if (_mode == "register" && (!_age || !_accepted)) { _error = _app.Tr("login.needLegal"); Render(); return; }
        if (_mode is "register" or "recover" && _password.Password.Length < 6) { _error = _app.Tr("reset.minLength"); Render(); return; }
        if (_mode == "recover" && _password.Password != _confirm.Password) { _error = _app.Tr("reset.mismatch"); Render(); return; }
        if (NeedsCaptcha && _captcha?.Token == null) { _error = _app.Tr("login.needCaptcha"); Render(); return; }
        _loading = true;
        Render();
        try
        {
            var captcha = NeedsCaptcha ? _captcha?.Token : null;
            if (_mode == "forgot")
            {
                await _app.Call("requestReset", new { email = mail, password = "", captcha });
                Switch("recover");
                _info = _app.Tr("login.resetSent");
                Render();
            }
            else if (_mode == "recover")
            {
                _recoveryToken ??= await _app.Load<string>("verifyRecovery", new { email = mail, input = _recovery.Text.Trim() });
                await _app.Call("updatePassword", new { token = _recoveryToken, password = _password.Password });
                Switch("login");
                _info = _app.Tr("mobile.passwordUpdated");
                Render();
            }
            else if (_mode == "register")
            {
                await _app.Call("preferences", new { email = _remember ? mail : "" });
                var signedIn = await _app.Load<bool>("signUp", new { email = mail, password = _password.Password, business = _business.Text.Trim(), captcha });
                if (!signedIn)
                {
                    Switch("login");
                    _info = _app.Tr("login.registerConfirm");
                    Render();
                }
            }
            else
            {
                await _app.Call("preferences", new { email = _remember ? mail : "" });
                await _app.Call("signIn", new { email = mail, password = _password.Password, captcha });
            }
        }
        catch (Exception e)
        {
            _error = e.Message;
            if (NeedsCaptcha) _round++;
            Render();
        }
        finally { _loading = false; }
    }
}
