using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Windows.System;

namespace IDash;

internal sealed class LoginPane : UserControl
{
    readonly AppState _app;
    readonly StackPanel _root = new() { Spacing = 16 };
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
    string? _captchaKey;

    public LoginPane(AppState app)
    {
        _app = app;
        _email = new TextBox { Text = app.Config.Email, IsSpellCheckEnabled = false, IsTextPredictionEnabled = false };
        _email.InputScope = new InputScope { Names = { new InputScopeName(InputScopeNameValue.EmailSmtpAddress) } };
        foreach (var field in new Control[] { _email, _password, _confirm, _business, _recovery })
            field.KeyDown += async (_, e) => { if (e.Key == VirtualKey.Enter && !_loading && _app.Config.Configured) await Submit(); };
        Content = Ui.Centered(_root);
        Render();
    }

    bool NeedsCaptcha => !string.IsNullOrEmpty(_app.Config.SiteKey) && _mode != "recover";

    void Render()
    {
        _root.Children.Clear();
        var brand = new Grid();
        var mark = Ui.Brand(48);
        mark.HorizontalAlignment = HorizontalAlignment.Left;
        brand.Children.Add(mark);
        var language = Ui.Button(_app.Language == "id" ? "English" : "Bahasa Indonesia", async (_, _) => { await _app.SetLanguage(_app.Language == "id" ? "en" : "id"); }, glyph: Glyph.Globe);
        language.Style = Ui.Style("SubtleButtonStyle");
        language.HorizontalAlignment = HorizontalAlignment.Right;
        language.VerticalAlignment = VerticalAlignment.Top;
        brand.Children.Add(language);
        _root.Children.Add(brand);

        var heading = Ui.Stack(4, Ui.Title(_app.Tr(Heading())));
        var subtitle = _mode switch { "login" => "login.subtitleLogin", "register" => "login.subtitleRegister", "forgot" => "login.subtitleForgot", _ => "mobile.recoveryHint" };
        heading.Children.Add(Ui.Hint(_app.Tr(subtitle)));
        _root.Children.Add(heading);

        if (!_app.Config.Configured) _root.Children.Add(Ui.Error(_app.Tr("mobile.missingConfig")));
        if (_mode is "login" or "register")
            _root.Children.Add(Ui.Tabs([_app.Tr("login.tabLogin"), _app.Tr("login.tabRegister")], _mode == "login" ? 0 : 1, i => Switch(i == 0 ? "login" : "register")));
        if (_info != null) _root.Children.Add(Ui.Notice(_info, InfoBarSeverity.Success));
        _email.Header = _app.Tr("common.email");
        _email.PlaceholderText = _app.Tr("login.emailPlaceholder");
        _root.Children.Add(_email);
        if (_mode == "register")
        {
            _business.Header = _app.Tr("login.businessName");
            _business.PlaceholderText = _app.Tr("login.businessNamePlaceholder");
            _root.Children.Add(_business);
        }
        if (_mode != "forgot")
        {
            _password.Header = _app.Tr("common.password");
            _password.PlaceholderText = _app.Tr("login.passwordPlaceholder");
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
            var age = new CheckBox { Content = Ui.Body(_app.Tr("login.ageConfirm")), IsChecked = _age };
            age.Checked += (_, _) => _age = true;
            age.Unchecked += (_, _) => _age = false;
            var legal = new CheckBox { Content = Ui.Body(_app.Tr("login.legalAgreePrefix")), IsChecked = _accepted };
            legal.Checked += (_, _) => _accepted = true;
            legal.Unchecked += (_, _) => _accepted = false;
            _root.Children.Add(Ui.Stack(4, age, legal));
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
            // Keep the widget across renders so a solved captcha survives.
            var dark = (App.Main?.Content as FrameworkElement)?.ActualTheme == ElementTheme.Dark;
            var key = $"{dark}:{_app.Language}";
            if (_captcha == null || _captchaKey != key)
            {
                _captcha = new CaptchaPane();
                _captchaKey = key;
                _root.Children.Add(_captcha);
                _ = _captcha.StartAsync(_app.Config.SiteKey, _app.Config.WebUrl, dark, _app.Language);
            }
            else _root.Children.Add(_captcha);
        }
        if (_error != null) _root.Children.Add(Ui.Error(_error));
        var submit = Ui.Button(_app.Tr(_loading ? "common.processing" : SubmitKey()), async (_, _) => await Submit(), accent: true);
        if (_loading) submit.Content = Ui.Row(new ProgressRing { IsActive = true, Width = 16, Height = 16 }, new TextBlock { Text = _app.Tr("common.processing") });
        submit.HorizontalAlignment = HorizontalAlignment.Stretch;
        submit.Padding = new Thickness(12, 8, 12, 8);
        submit.IsEnabled = !_loading && _app.Config.Configured;
        _root.Children.Add(submit);
        var links = Ui.Stack(0);
        links.HorizontalAlignment = HorizontalAlignment.Center;
        if (_mode == "login")
        {
            links.Children.Add(Ui.Link(_app.Tr("login.forgotPassword"), (_, _) => Switch("forgot")));
            _root.Children.Add(links);
            var notice = Ui.Hint(_app.Tr("login.iboothAccountNotice"));
            notice.TextAlignment = TextAlignment.Center;
            _root.Children.Add(notice);
            return;
        }
        if (_mode == "forgot")
        {
            links.Children.Add(Ui.Link(_app.Tr("mobile.haveRecovery"), (_, _) => Switch("recover")));
            links.Children.Add(Ui.Link(_app.Tr("login.backToLogin"), (_, _) => Switch("login")));
        }
        else if (_mode == "recover")
        {
            links.Children.Add(Ui.Link(_app.Tr("reset.backToLogin"), (_, _) => Switch("login")));
        }
        foreach (var link in links.Children.OfType<FrameworkElement>()) link.HorizontalAlignment = HorizontalAlignment.Center;
        if (links.Children.Count > 0) _root.Children.Add(links);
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
        var captcha = NeedsCaptcha ? _captcha?.Token : null;
        if (NeedsCaptcha && captcha == null) { _error = _app.Tr("login.needCaptcha"); Render(); return; }
        _loading = true;
        Render();
        // Captcha tokens are single use, so the next render starts a fresh widget.
        if (captcha != null) _captcha = null;
        try
        {
            if (_mode == "forgot")
            {
                await _app.Call("requestReset", new { email = mail, password = "", captcha });
                Switch("recover");
                _info = _app.Tr("login.resetSent");
            }
            else if (_mode == "recover")
            {
                _recoveryToken ??= await _app.Load<string>("verifyRecovery", new { email = mail, input = _recovery.Text.Trim() });
                await _app.Call("updatePassword", new { token = _recoveryToken, password = _password.Password });
                Switch("login");
                _info = _app.Tr("mobile.passwordUpdated");
            }
            else if (_mode == "register")
            {
                await _app.Call("preferences", new { email = _remember ? mail : "" });
                var signedIn = await _app.Load<bool>("signUp", new { email = mail, password = _password.Password, business = _business.Text.Trim(), captcha });
                if (!signedIn)
                {
                    Switch("login");
                    _info = _app.Tr("login.registerConfirm");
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
        }
        finally
        {
            _loading = false;
            Render();
        }
    }
}
