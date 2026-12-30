using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Windows.System;

namespace IDash;

public sealed partial class MainWindow : Window
{
    readonly AppState _app;
    readonly Grid _shell = new();
    readonly InfoBar _toast = new() { IsOpen = false, IsClosable = true, Margin = new Thickness(16) };
    NavigationView? _nav;
    readonly Frame _frame = new();
    string _shown = "";

    public MainWindow()
    {
        InitializeComponent();
        Title = "iBooth Dash";
        ExtendsContentIntoTitleBar = false;
        AppWindow.Resize(new Windows.Graphics.SizeInt32(1280, 840));
        _app = new AppState(DispatcherQueue);
        _app.Changed += Render;
        Root.Children.Add(_shell);
        Root.Children.Add(_toast);
        _toast.VerticalAlignment = VerticalAlignment.Bottom;
        Root.KeyDown += OnKey;
        Root.Loaded += async (_, _) => await _app.StartAsync();
        Render();
    }

    void OnKey(object sender, KeyRoutedEventArgs e)
    {
        var ctrl = Microsoft.UI.Input.InputKeyboardSource.GetKeyStateForCurrentThread(VirtualKey.Control).HasFlag(Windows.UI.Core.CoreVirtualKeyStates.Down);
        if (e.Key == VirtualKey.F5 || (ctrl && e.Key == VirtualKey.R)) { _app.Refresh(); e.Handled = true; }
        if (e.Key == VirtualKey.Escape && _app.DeviceId != null) { _app.DeviceId = null; _app.Refresh(); e.Handled = true; }
        if (ctrl && e.Key == VirtualKey.S && _app.Editor != null) { _ = _app.Editor.SaveAsync(false); e.Handled = true; }
    }

    void Render()
    {
        _app.ApplyTheme();
        if (_app.Toast != null)
        {
            _toast.Message = _app.Toast;
            _toast.Severity = _app.ToastFailed ? InfoBarSeverity.Error : InfoBarSeverity.Success;
            _toast.IsOpen = true;
        }
        else _toast.IsOpen = false;

        var key = _app.Editor != null
            ? $"editor:{_app.Editor.Id}:{_app.Language}"
            : $"{_app.Phase}:{_app.Destination}:{_app.DeviceId}:{_app.Revision}:{_app.Language}:{_app.Account.Tenant.Id}";
        if (key == _shown && _shell.Children.Count > 0) return;
        _shown = key;
        _shell.Children.Clear();

        switch (_app.Phase)
        {
            case Phase.Loading:
                _shell.Children.Add(new ProgressRing { IsActive = true, Width = 48, Height = 48, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center });
                break;
            case Phase.Failed:
                _shell.Children.Add(Ui.Scroll(Ui.Column(Ui.Error(_app.Failure ?? ""), Ui.Button(_app.Tr("common.retry"), async (_, _) => await _app.BootAsync(), accent: true))));
                break;
            case Phase.SignedOut:
                _shell.Children.Add(new LoginPane(_app));
                break;
            case Phase.NeedsLegal:
                _shell.Children.Add(new LegalGate(_app));
                break;
            default:
                if (_app.Editor != null) _shell.Children.Add(new EditorPane(_app, _app.Editor));
                else _shell.Children.Add(Dashboard());
                break;
        }
    }

    UIElement Dashboard()
    {
        _nav = new NavigationView
        {
            IsBackButtonVisible = _app.DeviceId != null ? NavigationViewBackButtonVisible.Visible : NavigationViewBackButtonVisible.Collapsed,
            PaneDisplayMode = NavigationViewPaneDisplayMode.Left,
            IsSettingsVisible = true,
            Content = _frame,
        };
        _nav.BackRequested += (_, _) => { _app.DeviceId = null; _app.Refresh(); };
        _nav.SelectionChanged += (_, e) =>
        {
            if (e.IsSettingsSelected) { Show("preferences"); return; }
            if (e.SelectedItem is NavigationViewItem item && item.Tag is string tag)
            {
                _app.DeviceId = null;
                _app.Destination = tag;
                Show(tag);
            }
        };
        foreach (var (group, items) in Groups())
        {
            _nav.MenuItems.Add(new NavigationViewItemHeader { Content = _app.Tr(group) });
            foreach (var item in items)
                _nav.MenuItems.Add(new NavigationViewItem { Content = _app.Tr(item == "legal" ? "common.legalDocs" : "nav.items." + item), Tag = item });
        }
        var footer = new NavigationViewItem { Content = _app.Account.Tenant.Name, Tag = "tenant" };
        foreach (var membership in _app.Account.Memberships)
            footer.MenuItems.Add(new NavigationViewItem { Content = membership.Name, Tag = "tenant:" + membership.Id });
        footer.MenuItems.Add(new NavigationViewItem { Content = _app.Tr("common.logout"), Tag = "logout" });
        _nav.FooterMenuItems.Add(footer);
        Show(_app.DeviceId != null ? "device" : _app.Destination);
        return _nav;
    }

    void Show(string tag)
    {
        if (tag == "logout") { _ = _app.SignOut(); return; }
        if (tag.StartsWith("tenant:")) { _ = _app.SwitchTenant(tag[7..]); return; }
        _frame.Content = tag switch
        {
            "preferences" => Screens.Preferences(_app),
            "device" => Screens.DeviceDetail(_app, _app.DeviceId ?? ""),
            "legal" => LegalMenu(),
            _ => Screens.Page(_app, tag),
        };
    }

    UIElement LegalMenu()
    {
        var column = Ui.Column(Ui.Title(_app.Tr("common.legalDocs")));
        foreach (var slug in _app.Config.LegalDocs)
        {
            var name = slug;
            column.Children.Add(Ui.Button(name, (_, _) => _frame.Content = new LegalScreen(_app, name)));
        }
        return Ui.Scroll(column);
    }

    static (string Group, string[] Items)[] Groups() =>
    [
        ("nav.groups.operational", ["overview", "devices", "transactions", "outputs"]),
        ("nav.groups.kiosk", ["kiosk", "terms", "branding", "templates"]),
        ("nav.groups.commerce", ["merchant", "payment", "vouchers"]),
        ("nav.groups.system", ["alerts", "team", "logs", "legal"]),
    ];
}
