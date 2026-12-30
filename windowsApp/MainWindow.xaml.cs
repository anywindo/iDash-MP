using Microsoft.UI.Windowing;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Windows.System;

namespace IDash;

public sealed partial class MainWindow : Window
{
    readonly AppState _app;
    readonly Grid _shell = new();
    readonly InfoBar _toast = new() { IsOpen = false, IsClosable = true, Margin = new Thickness(16), MaxWidth = 560 };
    NavigationView? _nav;
    readonly ContentControl _frame = new() { HorizontalContentAlignment = HorizontalAlignment.Stretch, VerticalContentAlignment = VerticalAlignment.Stretch };
    readonly Button _refresh;
    string _shown = "";
    string _navLanguage = "";

    public MainWindow()
    {
        InitializeComponent();
        Title = "iBooth Dash";
        AppWindow.SetIcon(Path.Combine(AppContext.BaseDirectory, "icon.ico"));
        ExtendsContentIntoTitleBar = true;
        SetTitleBar(Bar);
        AppWindow.TitleBar.PreferredHeightOption = TitleBarHeightOption.Tall;
        var scale = GetDpiForWindow(WinRT.Interop.WindowNative.GetWindowHandle(this)) / 96.0;
        var work = DisplayArea.GetFromWindowId(AppWindow.Id, DisplayAreaFallback.Nearest).WorkArea;
        AppWindow.Resize(new Windows.Graphics.SizeInt32(Math.Min((int)(1280 * scale), work.Width), Math.Min((int)(840 * scale), work.Height)));
        _app = new AppState(DispatcherQueue);
        _app.Changed += Render;
        _refresh = Ui.IconButton(Glyph.Refresh, "Refresh", (_, _) => _app.Refresh());
        Bar.RightHeader = _refresh;
        Bar.LayoutUpdated += (_, _) => FitTitleBar();
        Bar.BackRequested += (_, _) => { _app.DeviceId = null; _app.Refresh(); };
        Bar.PaneToggleRequested += (_, _) => { if (_nav != null) _nav.IsPaneOpen = !_nav.IsPaneOpen; };
        Host.Children.Add(_shell);
        Host.Children.Add(_toast);
        _toast.VerticalAlignment = VerticalAlignment.Bottom;
        _toast.HorizontalAlignment = HorizontalAlignment.Center;
        _toast.Closed += (_, _) => { if (_app.Toast != null) _app.DismissToast(); };
        Root.KeyDown += OnKey;
        Root.Loaded += async (_, _) => await _app.StartAsync();
        Render();
    }

    // TitleBar can reserve the caption-button inset in physical pixels, which leaves a gap on scaled displays.
    void FitTitleBar()
    {
        if (Bar.XamlRoot == null || Microsoft.UI.Xaml.Media.VisualTreeHelper.GetChildrenCount(Bar) == 0) return;
        if (Microsoft.UI.Xaml.Media.VisualTreeHelper.GetChild(Bar, 0) is not Grid { ColumnDefinitions.Count: 12 } layout) return;
        var inset = AppWindow.TitleBar.RightInset / Bar.XamlRoot.RasterizationScale + 8;
        var padding = layout.ColumnDefinitions[11];
        if (Math.Abs(padding.Width.Value - inset) > 0.5) padding.Width = new GridLength(inset);
        var drag = layout.ColumnDefinitions[10];
        if (drag.Width.Value != 0) drag.Width = new GridLength(0);
    }

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern uint GetDpiForWindow(IntPtr hwnd);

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

        var dashboard = _app.Phase == Phase.Ready && _app.Editor == null;
        Bar.IsPaneToggleButtonVisible = dashboard;
        Bar.IsBackButtonVisible = dashboard && _app.DeviceId != null;
        Bar.IsBackButtonEnabled = Bar.IsBackButtonVisible;
        Bar.Subtitle = _app.Phase == Phase.Ready ? _app.Account.Tenant.Name : "";
        _refresh.Visibility = dashboard ? Visibility.Visible : Visibility.Collapsed;
        var refresh = _app.Tr("mobile.refresh");
        ToolTipService.SetToolTip(_refresh, refresh);
        AutomationProperties.SetName(_refresh, refresh);

        var key = _app.Editor != null
            ? $"editor:{_app.Editor.Id}:{_app.Language}"
            : $"{_app.Phase}:{_app.Destination}:{_app.DeviceId}:{_app.Revision}:{_app.Language}:{_app.Account.Tenant.Id}";
        if (key == _shown && _shell.Children.Count > 0) return;
        _shown = key;

        if (dashboard && _nav != null && _shell.Children.Contains(_nav) && _navLanguage == NavKey())
        {
            var selected = _app.Destination == "preferences"
                ? _nav.SettingsItem
                : _nav.MenuItems.OfType<NavigationViewItem>().FirstOrDefault(i => (string)i.Tag == _app.Destination);
            if (selected != null && !ReferenceEquals(_nav.SelectedItem, selected)) _nav.SelectedItem = selected;
            Show(_app.DeviceId != null ? "device" : _app.Destination);
            return;
        }
        if (_nav != null) _nav.Content = null;
        _shell.Children.Clear();
        _nav = null;

        switch (_app.Phase)
        {
            case Phase.Loading:
                _shell.Children.Add(new ProgressRing { IsActive = true, Width = 48, Height = 48, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center });
                break;
            case Phase.Failed:
                _shell.Children.Add(Ui.Centered(Ui.Column(Ui.Error(_app.Failure ?? ""), Ui.Button(_app.Tr("common.retry"), async (_, _) => await _app.BootAsync(), accent: true, Glyph.Refresh))));
                break;
            case Phase.SignedOut:
                _shell.Children.Add(new LoginPane(_app));
                break;
            case Phase.NeedsLegal:
                _shell.Children.Add(new LegalGate(_app));
                break;
            default:
                if (_app.Editor != null) _shell.Children.Add(new Border { Style = Ui.Style("SurfaceStyle"), Child = new EditorPane(_app, _app.Editor) });
                else _shell.Children.Add(Dashboard());
                break;
        }
    }

    string NavKey() => $"{_app.Language}:{_app.Account.Tenant.Id}:{_app.Account.Tenant.Name}:{_app.Account.Memberships.Count}";

    UIElement Dashboard()
    {
        _navLanguage = NavKey();
        _nav = new NavigationView
        {
            IsBackButtonVisible = NavigationViewBackButtonVisible.Collapsed,
            IsPaneToggleButtonVisible = false,
            PaneDisplayMode = NavigationViewPaneDisplayMode.Auto,
            OpenPaneLength = 260,
            IsSettingsVisible = true,
            Content = _frame,
        };
        foreach (var (group, items) in Groups())
        {
            _nav.MenuItems.Add(new NavigationViewItemHeader { Content = _app.Tr(group) });
            foreach (var (item, glyph) in items)
                _nav.MenuItems.Add(new NavigationViewItem { Content = _app.Tr(item == "legal" ? "common.legalDocs" : "nav.items." + item), Tag = item, Icon = Ui.Icon(glyph) });
        }
        var footer = new NavigationViewItem
        {
            Content = _app.Account.Tenant.Name,
            Icon = Ui.Icon(Glyph.Person),
            SelectsOnInvoked = false,
        };
        ToolTipService.SetToolTip(footer, _app.Account.Email);
        footer.Tag = "account";
        var account = new MenuFlyout { Placement = Microsoft.UI.Xaml.Controls.Primitives.FlyoutPlacementMode.TopEdgeAlignedLeft };
        foreach (var membership in _app.Account.Memberships)
        {
            var id = membership.Id;
            var entry = new RadioMenuFlyoutItem { Text = membership.Name, GroupName = "tenant", IsChecked = id == _app.Account.Tenant.Id };
            entry.Click += (_, _) => { if (id != _app.Account.Tenant.Id) _ = _app.SwitchTenant(id); };
            account.Items.Add(entry);
        }
        if (account.Items.Count > 0) account.Items.Add(new MenuFlyoutSeparator());
        var logout = new MenuFlyoutItem { Text = _app.Tr("common.logout"), Icon = Ui.Icon(Glyph.SignOut) };
        logout.Click += (_, _) => _ = _app.SignOut();
        account.Items.Add(logout);
        _nav.FooterMenuItems.Add(footer);

        _nav.Loaded += (_, _) =>
        {
            if (_nav?.SettingsItem is NavigationViewItem settings)
            {
                settings.Content = _app.Tr("mobile.preferences");
                AutomationProperties.SetName(settings, _app.Tr("mobile.preferences"));
                if (_app.Destination == "preferences") _nav.SelectedItem = settings;
            }
        };
        _nav.SelectedItem = _nav.MenuItems.OfType<NavigationViewItem>().FirstOrDefault(i => (string)i.Tag == _app.Destination);
        _nav.ItemInvoked += (sender, e) =>
        {
            if (e.InvokedItemContainer?.Tag is not string tag) return;
            if (tag == "account") account.ShowAt(footer);
            else if (tag == _app.Destination && _app.DeviceId != null) { _app.DeviceId = null; _app.Refresh(); }
        };
        _nav.SelectionChanged += (_, e) =>
        {
            var tag = e.IsSettingsSelected ? "preferences" : (e.SelectedItem as NavigationViewItem)?.Tag as string;
            if (tag == null || tag == "account" || tag == _app.Destination) return;
            _app.DeviceId = null;
            _app.Destination = tag;
            _app.Refresh();
        };
        Show(_app.DeviceId != null ? "device" : _app.Destination);
        return _nav;
    }

    void Show(string tag)
    {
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
        var column = Ui.Column(Ui.Header(_app.Tr("common.legalDocs")));
        foreach (var slug in _app.Config.LegalDocs)
        {
            var name = slug;
            var doc = LegalDocs.Load(_app.Language, name);
            string Field(string key) => doc.ValueKind == System.Text.Json.JsonValueKind.Object && doc.TryGetProperty(key, out var v) ? v.GetString() ?? "" : "";
            var title = Field("title");
            column.Children.Add(Ui.Clickable(title.Length > 0 ? title : name, Field("description"), () => _frame.Content = new LegalScreen(_app, name, () => _frame.Content = LegalMenu()), glyph: Glyph.Document));
        }
        return Ui.Scroll(column);
    }

    static (string Group, (string Item, string Glyph)[] Items)[] Groups() =>
    [
        ("nav.groups.operational", [("overview", Glyph.Home), ("devices", Glyph.Device), ("transactions", Glyph.Receipt), ("outputs", Glyph.Photo)]),
        ("nav.groups.kiosk", [("kiosk", Glyph.Lock), ("terms", Glyph.Document), ("branding", Glyph.Palette), ("templates", Glyph.Template)]),
        ("nav.groups.commerce", [("merchant", Glyph.Shop), ("payment", Glyph.Payment), ("vouchers", Glyph.Tag)]),
        ("nav.groups.system", [("alerts", Glyph.Bell), ("team", Glyph.People), ("logs", Glyph.History), ("legal", Glyph.Library)]),
    ];
}
