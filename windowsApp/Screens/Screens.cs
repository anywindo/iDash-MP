using System.Text.Json;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Windows.ApplicationModel.DataTransfer;
using Windows.Storage.Pickers;
using WinRT.Interop;

namespace IDash;

internal static class Screens
{
    public static UIElement Page(AppState app, string tag) => tag switch
    {
        "overview" => Load(app, "overview", null, (Overview data) => Overview(app, data)),
        "devices" => Load(app, "devices", null, (List<Device> data) => Devices(app, data)),
        "transactions" => Load(app, "transactions", null, (PaymentList data) => Transactions(app, data)),
        "outputs" => Load(app, "outputs", null, (OutputList data) => Outputs(app, data)),
        "kiosk" => Load(app, "kiosk", new { page = "Options" }, (List<Device> data) => Kiosk(app, "Options", data)),
        "terms" => Load(app, "kiosk", new { page = "Terms" }, (List<Device> data) => Kiosk(app, "Terms", data)),
        "branding" => Load(app, "kiosk", new { page = "Branding" }, (List<Device> data) => Kiosk(app, "Branding", data)),
        "templates" => Load(app, "templates", null, (TemplateList data) => Templates(app, data)),
        "merchant" => Merchant(app),
        "payment" => Load(app, "payment", null, (PaymentConfig data) => Payment(app, data)),
        "vouchers" => Load(app, "vouchers", null, (VoucherList data) => Vouchers(app, data)),
        "alerts" => Alerts(app),
        "team" => Load(app, "team", null, (List<TeamMember> data) => Team(app, data)),
        "logs" => Load(app, "logs", null, (LogList data) => Logs(app, data)),
        _ => Ui.Scroll(Ui.Body(tag)),
    };

    static Grid PageHeader(AppState app, string page, params UIElement[] actions) =>
        Ui.Header(app.Tr($"pages.{page}Title"), app.Tr($"pages.{page}Subtitle"), actions);

    public static UIElement Preferences(AppState app)
    {
        var language = Ui.Choice([("id", "Bahasa Indonesia"), ("en", "English")], app.Language);
        var theme = Ui.Choice([("system", app.Tr("mobile.system")), ("light", app.Tr("common.lightMode")), ("dark", app.Tr("common.darkMode"))], app.Theme);
        var sound = new ToggleSwitch { IsOn = app.Sound };
        language.SelectionChanged += async (_, _) => await app.SetLanguage(Ui.Selected(language));
        theme.SelectionChanged += async (_, _) => await app.SetTheme(Ui.Selected(theme));
        sound.Toggled += async (_, _) => await app.SetSound(sound.IsOn);
        var account = new PersonPicture { DisplayName = app.Account.Email, Width = 40, Height = 40 };
        return Ui.Scroll(Ui.Column(
            Ui.Header(app.Tr("mobile.preferences")),
            Ui.Item(app.Account.Email, app.Account.Tenant.Name, Ui.Button(app.Tr("common.logout"), async (_, _) => await app.SignOut(), glyph: Glyph.SignOut), leading: account),
            Ui.Stack(4,
                Ui.Setting(app.Tr("mobile.language"), null, language, Glyph.Globe),
                Ui.Setting(app.Tr("mobile.theme"), null, theme, Glyph.Theme),
                Ui.Setting(app.Tr("mobile.sound"), null, sound, Glyph.Sound))
        ));
    }

    public static UIElement DeviceDetail(AppState app, string id) =>
        Load(app, "device", new { id }, (DeviceDetail data) => DeviceForm(app, data));

    static UIElement Load<T>(AppState app, string method, object? args, Func<T, UIElement> build)
    {
        var host = new Grid();
        host.Children.Add(new ProgressRing { IsActive = true, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center });
        _ = Task.Run(async () =>
        {
            try
            {
                var data = await app.Load<T>(method, args);
                AppState.Ui(() =>
                {
                    host.Children.Clear();
                    host.Children.Add(build(data));
                });
            }
            catch (Exception e)
            {
                AppState.Ui(() =>
                {
                    host.Children.Clear();
                    host.Children.Add(Ui.Scroll(Ui.Column(Ui.Error(e.Message), Ui.Button(app.Tr("common.retry"), (_, _) => app.Refresh(), glyph: Glyph.Refresh))));
                });
            }
        });
        return host;
    }

    static UIElement Overview(AppState app, Overview data)
    {
        var column = Ui.Column(Ui.Header(app.Tr("overview.title"), app.Account.Tenant.Name));
        string[] glyphs = [Glyph.Money, Glyph.Device, Glyph.Receipt, Glyph.Print];
        column.Children.Add(Ui.Tiles(data.Stats.Select((stat, i) => Stat(stat.Label, stat.Value, stat.Hint, glyphs[i % glyphs.Length])), 4));

        foreach (var alert in data.Alerts)
        {
            var severity = alert.Tone switch
            {
                "ok" => InfoBarSeverity.Success,
                "warn" => InfoBarSeverity.Warning,
                "err" => InfoBarSeverity.Error,
                _ => InfoBarSeverity.Informational,
            };
            var bar = Ui.Notice(alert.Detail, severity, alert.Title);
            if (alert.Payment) bar.ActionButton = Ui.Button(app.Tr("overview.setupMidtrans"), (_, _) => app.Go("payment"));
            column.Children.Add(bar);
        }

        if (data.Ranges.Count > 0) column.Children.Add(Revenue(app, data));

        column.Children.Add(SectionHeader(app.Tr("overview.recentTx"), app.Tr("overview.viewAll"), () => app.Go("transactions")));
        if (data.Recent.Count == 0) column.Children.Add(Ui.Empty(app.Tr("overview.noTx"), app.Tr("overview.noTxDesc"), Glyph.Receipt));
        else column.Children.Add(Ui.Stack(4, data.Recent.Take(8).Select(p => (UIElement)PaymentRow(app, p)).ToArray()));

        column.Children.Add(SectionHeader(app.Tr("overview.deviceStatus"), app.Tr("overview.manageAll"), () => app.Go("devices")));
        if (data.Devices.Count == 0) column.Children.Add(Ui.Empty(app.Tr("overview.noKiosk"), app.Tr("overview.noKioskDesc"), Glyph.Device));
        else column.Children.Add(Ui.Stack(4, data.Devices.Select(d => DeviceRow(app, d)).ToArray()));

        column.Children.Add(SectionHeader(app.Tr("overview.recentCommands"), app.Tr("overview.openLogs"), () => app.Go("logs")));
        if (data.Commands.Count == 0) column.Children.Add(Ui.Empty(app.Tr("overview.noCommands"), null, Glyph.Send));
        else column.Children.Add(Ui.Group(data.Commands.Take(8).Select(c => (UIElement)Ui.Line(c.Label, c.Details, Ui.Pill(c.Badge)))));
        return Ui.Scroll(column);
    }

    static Border Stat(string label, string value, string? hint, string glyph)
    {
        var top = new Grid();
        var caption = Ui.Hint(label);
        caption.VerticalAlignment = VerticalAlignment.Center;
        caption.Margin = new Thickness(0, 0, 44, 0);
        top.Children.Add(caption);
        var icon = Ui.IconTile(glyph);
        icon.HorizontalAlignment = HorizontalAlignment.Right;
        top.Children.Add(icon);
        var body = Ui.Stack(6, top, Ui.Value(value));
        if (!string.IsNullOrWhiteSpace(hint)) body.Children.Add(Ui.Hint(hint));
        return Ui.Card(body);
    }

    static Grid SectionHeader(string title, string action, Action click)
    {
        var grid = new Grid { Margin = new Thickness(0, 12, 0, 0) };
        var heading = Ui.Section(title);
        heading.Margin = new Thickness(0);
        heading.VerticalAlignment = VerticalAlignment.Center;
        grid.Children.Add(heading);
        var link = Ui.Link(action, (_, _) => click());
        link.HorizontalAlignment = HorizontalAlignment.Right;
        link.VerticalAlignment = VerticalAlignment.Center;
        grid.Children.Add(link);
        return grid;
    }

    static Border Revenue(AppState app, Overview data)
    {
        var host = Ui.Stack(12);
        var index = 0;
        void Show()
        {
            var range = data.Ranges[index];
            host.Children.Clear();
            host.Children.Add(Ui.Stack(2, Ui.Hint(range.Caption), Ui.Value(range.Total), Ui.Hint(Ui.Join(range.Count, range.Split))));
            var days = data.Series.TakeLast(range.Days).ToList();
            var peak = Math.Max(1, days.Count == 0 ? 1 : days.Max(d => d.Session + d.Reprint));
            var chart = new Grid { Height = 160, ColumnSpacing = days.Count > 10 ? 3 : 8 };
            for (var i = 0; i < days.Count; i++)
            {
                var day = days[i];
                chart.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
                var total = day.Session + day.Reprint;
                var bar = new Border
                {
                    Style = Ui.Style("BarStyle"),
                    Height = Math.Max(2, 160.0 * total / peak),
                    VerticalAlignment = VerticalAlignment.Bottom,
                    Opacity = total == 0 ? 0.25 : 1,
                };
                var slot = new Grid { Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent) };
                slot.Children.Add(bar);
                ToolTipService.SetToolTip(slot, day.Title);
                Grid.SetColumn(slot, i);
                chart.Children.Add(slot);
            }
            host.Children.Add(chart);
        }
        var head = new Grid();
        var title = Ui.Strong(app.Tr("analytics.title"));
        title.VerticalAlignment = VerticalAlignment.Center;
        head.Children.Add(title);
        var tabs = new SelectorBar { HorizontalAlignment = HorizontalAlignment.Right };
        foreach (var range in data.Ranges) tabs.Items.Add(new SelectorBarItem { Text = range.Label });
        tabs.SelectedItem = tabs.Items[0];
        tabs.SelectionChanged += (s, _) =>
        {
            var next = s.Items.IndexOf(s.SelectedItem);
            if (next < 0) return;
            index = next;
            Show();
        };
        head.Children.Add(tabs);
        Show();
        var body = Ui.Column(head, host);
        if (data.PerDevice.Count > 0)
        {
            body.Children.Add(Ui.Divider());
            body.Children.Add(Ui.Stack(2, Ui.Strong(app.Tr("analytics.perDevice")), Ui.Hint(app.Tr("analytics.perDeviceDesc"))));
            foreach (var device in data.PerDevice)
            {
                var line = new Grid();
                line.Children.Add(Ui.Body(device.Name));
                var total = Ui.Strong(device.Total);
                total.HorizontalAlignment = HorizontalAlignment.Right;
                line.Children.Add(total);
                body.Children.Add(Ui.Stack(4, line, new ProgressBar { Value = device.Share * 100, Maximum = 100 }, Ui.Hint(device.Count)));
            }
        }
        return Ui.Card(body);
    }

    static Button PaymentRow(AppState app, Payment payment) =>
        Ui.Clickable(payment.OrderId, Ui.Join(payment.Type, payment.Device, payment.Time), async () => await ShowPayment(app, payment),
            Ui.Row(Ui.Strong(payment.Amount), Ui.Pill(payment.Badge)), Glyph.Receipt);

    static UIElement Devices(AppState app, List<Device> devices)
    {
        var ids = devices.Select(d => d.Id).ToArray();
        var maintain = Ui.Button(app.Tr("devices.maintainAll"), async (_, _) =>
        {
            if (await Ui.Confirm(XamlRootOf(), app.Tr("devices.confirmFleetOnTitle"), app.Tr("devices.confirmFleetOnDesc", ("count", ids.Length)), app.Tr("devices.confirmContinue")))
                await app.Run(async () => await app.Load<string>("fleet", new { on = true, ids }));
        }, glyph: Glyph.Settings);
        var activate = Ui.Button(app.Tr("devices.activateAll"), async (_, _) =>
        {
            if (await Ui.Confirm(XamlRootOf(), app.Tr("devices.confirmFleetOffTitle"), app.Tr("devices.confirmFleetOffDesc", ("count", ids.Length)), app.Tr("devices.confirmContinue")))
                await app.Run(async () => await app.Load<string>("fleet", new { on = false, ids }));
        }, glyph: Glyph.Power);
        maintain.IsEnabled = activate.IsEnabled = ids.Length > 0;
        var column = Ui.Column(PageHeader(app, "devices", maintain, activate));
        if (devices.Count == 0) column.Children.Add(Ui.Empty(app.Tr("devices.noDevicesTitle"), app.Tr("overview.noKioskDesc"), Glyph.Device));
        else column.Children.Add(Ui.Stack(4, devices.Select(d => DeviceRow(app, d)).ToArray()));
        return Ui.Scroll(column);
    }

    static UIElement DeviceRow(AppState app, Device device)
    {
        var badges = Ui.Row();
        if (device.Badges.Count == 0)
            badges.Children.Add(Ui.Pill(new StatusBadge { Text = app.Tr(device.Online ? "kioskShared.online" : "kioskShared.offline"), Tone = device.Online ? "ok" : "neutral" }));
        foreach (var badge in device.Badges) badges.Children.Add(Ui.Pill(badge));
        var detail = Ui.Join(device.Summary, device.LastSeen);
        if (device.Meta.Length > 0) detail += "\n" + device.Meta;
        return Ui.Clickable(device.Name, detail, () => { app.DeviceId = device.Id; app.Refresh(); }, badges, Glyph.Device);
    }

    static UIElement DeviceForm(AppState app, DeviceDetail detail)
    {
        var d = detail.Device;
        var column = Ui.Column(Ui.Header(d.Name, Ui.Join(d.DeviceId, $"{app.Tr("devices.lastActive")} {d.LastSeen}"),
            Ui.Button(app.Tr("devices.edit"), async (_, _) => await EditDevice(app, d), accent: true, Glyph.Edit)));
        var badges = Ui.Wrap(d.Badges.Select(b => (UIElement)Ui.Pill(b)).ToArray());
        column.Children.Add(badges);

        var maintenance = new ToggleSwitch { IsOn = d.Maintenance };
        maintenance.Toggled += async (_, _) => await app.Mutate("PATCH", $"/api/devices/{d.Id}", new { maintenanceMode = maintenance.IsOn }, app.Tr(maintenance.IsOn ? "devices.maintenanceOn" : "devices.maintenanceOff", ("name", d.Name)));
        column.Children.Add(Ui.Setting(app.Tr("devices.maintenanceAria"), d.MaintenanceMessage, maintenance, Glyph.Settings));

        column.Children.Add(Ui.Section(app.Tr("devices.hardwarePaper")));
        var paper = d.PaperRemaining is int left ? app.Tr("devices.paperRemaining", ("remaining", left), ("capacity", d.PaperCapacity)) : "-";
        var meter = new ProgressBar { Width = 200, Maximum = Math.Max(1, d.PaperCapacity), Value = d.PaperRemaining ?? 0, ShowPaused = d.LowPaper };
        column.Children.Add(Ui.Group([
            Ui.Line(app.Tr("devices.camera"), d.CameraLabel, Ui.Pill(d.Camera), Glyph.Camera),
            Ui.Line(app.Tr("devices.printer"), d.PrinterLabel, Ui.Pill(d.Printer), Glyph.Print),
            Ui.Line(app.Tr("devices.paper"), Ui.Join(paper, app.Tr("devices.printedCount", ("count", d.PrintCount))), meter, Glyph.Document),
            Ui.Line(app.Tr("devices.export"), d.ExportSummary, null, Glyph.Download),
            Ui.Line(d.Platform, d.Meta, null, Glyph.Info),
        ]));

        column.Children.Add(Ui.Section(app.Tr("devices.remoteControls")));
        var commands = Ui.Wrap();
        foreach (var spec in app.Config.RemoteCommands)
        {
            var command = spec;
            commands.Children.Add(Ui.Button(app.Tr("devices." + command.Title), async (_, _) => await SendCommand(app, d, command), glyph: CommandGlyph(command.Type)));
        }
        column.Children.Add(Ui.Card(commands));

        if (detail.Commands.Count > 0)
        {
            column.Children.Add(Ui.Section(app.Tr("overview.recentCommands")));
            column.Children.Add(Ui.Group(detail.Commands.Select(command =>
            {
                var end = Ui.Row(Ui.Pill(command.Badge));
                if (command.Pending)
                {
                    var id = command.Id;
                    end.Children.Add(Ui.Button(app.Tr("devices.cancel"), async (_, _) => await app.Run(async () => await app.Load<string>("cancelCommand", new { id }))));
                }
                return (UIElement)Ui.Line(command.Label, command.Details, end);
            })));
        }

        var unbind = Ui.Button(app.Tr("devices.unbind"), async (_, _) =>
        {
            var password = await Ui.Prompt(XamlRootOf(), app.Tr("devices.unbind"), app.Tr("devices.dashboardPassword"), password: true);
            if (string.IsNullOrEmpty(password)) return;
            await app.Mutate("DELETE", $"/api/devices/{d.Id}", new { password }, app.Tr("devices.unbindSuccess", ("name", d.Name)), () => { app.DeviceId = null; app.Refresh(); });
        }, glyph: Glyph.Delete);
        var danger = Ui.Item(app.Tr("devices.unbind"), app.Tr("devices.confirmUnbindDesc", ("name", d.Name)), unbind, Glyph.Warning);
        danger.Margin = new Thickness(0, 12, 0, 0);
        column.Children.Add(danger);
        return Ui.Scroll(column);
    }

    static string CommandGlyph(string type) => type switch
    {
        "grant_free_session" => Glyph.Tag,
        "reprint_last" or "test_print" => Glyph.Print,
        "reset_to_idle" => Glyph.Home,
        "unlock_settings" => Glyph.Settings,
        "reload_ui" => Glyph.Refresh,
        "restart_app" => Glyph.Power,
        "force_logout" => Glyph.SignOut,
        _ => Glyph.Send,
    };

    static async Task EditDevice(AppState app, Device d)
    {
        var name = new TextBox { Header = app.Tr("devices.deviceName"), Text = d.Name };
        var capacity = Ui.Number(d.PaperCapacity, 0, 10000);
        capacity.Header = app.Tr("devices.paperCapacity");
        var message = new TextBox { Header = app.Tr("devices.maintMessage"), Text = d.MaintenanceMessage, PlaceholderText = app.Tr("devices.maintMsgPlaceholder") };
        var price = new TextBox { Header = app.Tr("devices.sessionPriceOverride"), Text = d.Price?.ToString() ?? "", PlaceholderText = app.Tr("devices.followTenantPrice") };
        var reprint = new TextBox { Header = app.Tr("devices.reprintPriceOverride"), Text = d.ReprintPrice?.ToString() ?? "", PlaceholderText = app.Tr("devices.followDefault") };
        var dialog = Ui.Dialog(new ContentDialog
        {
            Title = app.Tr("devices.editTitle"),
            Content = new ScrollViewer { Content = Ui.Column(name, capacity, message, price, reprint) },
            PrimaryButtonText = app.Tr("common.save"),
            CloseButtonText = app.Tr("common.cancel"),
            DefaultButton = ContentDialogButton.Primary,
            XamlRoot = XamlRootOf(),
        });
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return;
        int? Parse(string text) => int.TryParse(text, out var n) ? n : null;
        await app.Mutate("PATCH", $"/api/devices/{d.Id}", new
        {
            deviceName = name.Text.Trim(),
            paperCapacity = double.IsNaN(capacity.Value) ? d.PaperCapacity : (int)capacity.Value,
            maintenanceMessage = string.IsNullOrWhiteSpace(message.Text) ? null : message.Text,
            priceOverrideIdr = Parse(price.Text),
            reprintPriceOverrideIdr = Parse(reprint.Text),
            operatingHoursEnabled = d.Hours,
        }, app.Tr("devices.settingsSaved", ("name", d.Name)));
    }

    static async Task SendCommand(AppState app, Device device, RemoteCommandSpec spec)
    {
        object payload = new { };
        string? password = null;
        if (spec.Type == "force_logout")
        {
            password = await Ui.Prompt(XamlRootOf(), app.Tr("devices." + spec.Title), app.Tr("devices.dashboardPassword"), password: true);
            if (string.IsNullOrEmpty(password)) return;
        }
        else if (spec.Type == "grant_free_session")
        {
            payload = new { count = 1, note = "" };
        }
        else if (!await Ui.Confirm(XamlRootOf(), app.Tr("devices." + spec.Title), app.Tr("devices." + spec.Desc, ("name", device.Name)), app.Tr("devices.confirmContinue")))
            return;
        await app.Run(async () => await app.Load<string>("command", new { id = device.Id, name = device.Name, type = spec.Type, payload, password }));
    }

    static UIElement Transactions(AppState app, PaymentList list)
    {
        var query = new AutoSuggestBox { PlaceholderText = app.Tr("transactions.searchPlaceholder"), QueryIcon = Ui.Icon(Glyph.Search), Width = 300 };
        var status = Combo(list.Statuses, "all", app.Tr("transactions.statusAll"));
        var device = Combo(list.Devices, "all", app.Tr("transactions.allDevices"));
        AutomationProperties.SetName(device, app.Tr("transactions.filterDeviceAria"));
        var type = Ui.Choice([("all", app.Tr("transactions.allTypes")), ("session", app.Tr("transactions.sessionPhoto")), ("reprint", app.Tr("transactions.reprint"))], "all");
        AutomationProperties.SetName(type, app.Tr("transactions.filterTypeAria"));
        var range = Ui.Choice([("all", app.Tr("transactions.dateAll")), ("today", app.Tr("transactions.dateToday")), ("7d", app.Tr("transactions.date7d")), ("30d", app.Tr("transactions.date30d"))], "all");
        AutomationProperties.SetName(range, app.Tr("transactions.dateRangeAria"));
        var rows = Ui.Stack(4);
        var export = Ui.Button(app.Tr("transactions.exportCsv"), async (_, _) =>
        {
            try
            {
                var file = await app.Load<ExportFile>("csv", Query(query, status, range, type, device));
                var folder = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
                var path = Path.Combine(folder, "Downloads", file.Name);
                Directory.CreateDirectory(Path.GetDirectoryName(path)!);
                await File.WriteAllTextAsync(path, file.Csv);
                app.Notify(path);
            }
            catch (Exception e) { app.Notify(e.Message, true); }
        }, glyph: Glyph.Download);
        var column = Ui.Column(PageHeader(app, "transactions", export), Ui.Wrap(query, status, device, type, range), rows);
        var generation = 0;
        async void Reload()
        {
            var mine = ++generation;
            try
            {
                var filter = await app.Load<PaymentFilter>("filterTransactions", Query(query, status, range, type, device));
                if (mine != generation) return;
                var ids = filter.Ids.ToHashSet();
                rows.Children.Clear();
                var summary = Ui.Hint(filter.Summary);
                summary.Margin = new Thickness(0, 0, 0, 4);
                rows.Children.Add(summary);
                var shown = list.Items.Where(p => ids.Contains(p.Id)).ToList();
                if (shown.Count == 0) rows.Children.Add(Ui.Empty(app.Tr("transactions.empty"), null, Glyph.Receipt));
                foreach (var payment in shown) rows.Children.Add(PaymentRow(app, payment));
            }
            catch (Exception e) { app.Notify(e.Message, true); }
        }
        query.TextChanged += (_, _) => Reload();
        status.SelectionChanged += (_, _) => Reload();
        device.SelectionChanged += (_, _) => Reload();
        type.SelectionChanged += (_, _) => Reload();
        range.SelectionChanged += (_, _) => Reload();
        Reload();
        return Ui.Scroll(column);
    }

    static object Query(AutoSuggestBox query, ComboBox status, ComboBox range, ComboBox type, ComboBox device) => new
    {
        query = query.Text,
        status = Ui.Selected(status),
        range = Ui.Selected(range),
        from = "",
        to = "",
        type = Ui.Selected(type),
        device = Ui.Selected(device),
    };

    static async Task ShowPayment(AppState app, Payment payment)
    {
        var body = Ui.Column(Ui.Row(Ui.Value(payment.Amount), Ui.Pill(payment.Badge)));
        (string, string)[] fields =
        [
            ("transactions.colOrderId", payment.OrderId),
            ("transactions.colType", payment.TypeDetail),
            ("transactions.colDevice", payment.Device),
            ("transactions.providerTxId", payment.ProviderId),
            ("transactions.colCreated", payment.Created),
            ("transactions.colPaid", payment.Paid),
            ("transactions.colExpires", payment.Expires),
        ];
        foreach (var (label, value) in fields)
        {
            var text = Ui.Body(value);
            text.IsTextSelectionEnabled = true;
            body.Children.Add(Ui.Stack(0, Ui.Hint(app.Tr(label)), text));
        }
        var dialog = Ui.Dialog(new ContentDialog
        {
            Title = app.Tr("transactions.detailTitle"),
            Content = new ScrollViewer { Content = body },
            CloseButtonText = app.Tr("common.close"),
            XamlRoot = XamlRootOf(),
        });
        if (payment.Status == "pending")
        {
            dialog.PrimaryButtonText = app.Tr("transactions.checkStatus");
            dialog.PrimaryButtonClick += async (_, _) => await app.Run(async () => await app.Load<string>("syncTransaction", new { id = payment.Id, status = payment.Status, orderId = payment.OrderId }));
        }
        dialog.SecondaryButtonText = app.Tr("transactions.webhookPayload");
        dialog.SecondaryButtonClick += async (_, _) =>
        {
            try
            {
                var raw = await app.Load<string?>("webhook", new { id = payment.Id });
                if (raw != null) app.Notify(raw);
            }
            catch (Exception e) { app.Notify(e.Message, true); }
        };
        await dialog.ShowAsync();
    }

    static UIElement Outputs(AppState app, OutputList list)
    {
        var sync = Ui.Button(app.Tr("outputs.syncR2"), async (_, _) => await app.Run(async () => await app.Load<string>("syncOutputs")), glyph: Glyph.Sync);
        var column = Ui.Column(PageHeader(app, "outputs", sync));
        column.Children.Add(Ui.Tiles([
            Stat(app.Tr("outputs.totalOutputs"), list.Total, null, Glyph.Photo),
            Stat(app.Tr("outputs.activeLinks"), list.Active, null, Glyph.Share),
            Stat(app.Tr("outputs.totalSize"), list.Size, null, Glyph.Download),
        ], 3));
        if (list.Items.Count == 0) column.Children.Add(Ui.Empty(app.Tr("outputs.emptyTitle"), app.Tr("outputs.emptyDesc"), Glyph.Photo));
        var rows = Ui.Stack(4);
        foreach (var output in list.Items)
        {
            var item = output;
            var actions = Ui.Row(Ui.Pill(item.Badge));
            if (item.ShareUrl.Length > 0)
            {
                actions.Children.Add(Ui.IconButton(Glyph.Copy, app.Tr("outputs.copyLink"), (_, _) => { Copy(item.ShareUrl); app.Notify(app.Tr("outputs.copySuccess")); }));
                actions.Children.Add(Ui.IconButton(Glyph.Open, app.Tr("outputs.openShareAria"), (_, _) => Open(item.ShareUrl)));
            }
            actions.Children.Add(Ui.IconButton(Glyph.Delete, app.Tr("outputs.deleteShort"), async (_, _) =>
            {
                var message = $"{app.Tr("outputs.deleteDescBefore")} {item.SessionId} {app.Tr("outputs.deleteDescAfter")}";
                if (!await Ui.Confirm(XamlRootOf(), app.Tr("outputs.deleteTitle"), message, app.Tr("outputs.deletePermanent"))) return;
                await app.Mutate("DELETE", $"/api/tenant/shared-outputs/{item.Id}", null, app.Tr("outputs.deleteSuccess"));
            }));
            UIElement preview = Ui.Picture(item.Preview, 64, 64) ?? (UIElement)Ui.IconTile(Glyph.Photo);
            rows.Children.Add(Ui.Item(item.Name, Ui.Join(item.Device, item.Media, item.Size, item.Created), actions, leading: preview));
        }
        column.Children.Add(rows);
        return Ui.Scroll(column);
    }

    static UIElement Kiosk(AppState app, string page, List<Device> devices)
    {
        var tag = page == "Options" ? "kiosk" : page == "Terms" ? "terms" : "branding";
        var prefix = page == "Options" ? "kioskOptions" : page == "Terms" ? "kioskTerms" : "kioskBranding";
        var column = Ui.Column(PageHeader(app, tag));
        if (devices.Count == 0)
        {
            column.Children.Add(Ui.Empty(app.Tr("kioskShared.noDevicesTitle"), app.Tr(prefix + ".emptyDesc"), Glyph.Device));
            return Ui.Scroll(column);
        }
        var picker = Ui.Choice(devices.Select(d => (d.Id, app.Tr("kioskShared.deviceOption", ("name", d.Name), ("status", app.Tr(d.Online ? "kioskShared.online" : "kioskShared.offline"))))), devices[0].Id);
        var form = Ui.Column();
        var draft = new Dictionary<string, JsonElement>();
        Device Current() => devices[Math.Max(0, picker.SelectedIndex)];

        string Str(string key) => draft.TryGetValue(key, out var v) ? v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : v.ToString() : "";
        bool Bool(string key) => draft.TryGetValue(key, out var v) && v.ValueKind == JsonValueKind.True;
        double Num(string key, double fallback) => draft.TryGetValue(key, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetDouble() : fallback;
        void Set<T>(string key, T value) => draft[key] = JsonSerializer.SerializeToElement(value);

        ToggleSwitch Toggle(string key, Action? after = null)
        {
            var toggle = new ToggleSwitch { IsOn = Bool(key), OnContent = null, OffContent = null, MinWidth = 0 };
            toggle.Toggled += (_, _) => { Set(key, toggle.IsOn); after?.Invoke(); };
            return toggle;
        }
        TextBox Text(string key, string header, int max, string? placeholder = null)
        {
            var box = new TextBox { Header = header, Text = Str(key), MaxLength = max, PlaceholderText = placeholder ?? "" };
            box.TextChanged += (_, _) => Set(key, box.Text);
            return box;
        }
        NumberBox Count(string key, double max)
        {
            var box = Ui.Number(Num(key, 0), 0, max);
            box.Width = 160;
            box.ValueChanged += (_, e) => { if (!double.IsNaN(e.NewValue)) Set(key, (int)e.NewValue); };
            return box;
        }
        ComboBox Pick(string key, (string, string)[] options, Action? after = null)
        {
            var box = Ui.Choice(options, Str(key));
            box.SelectionChanged += (_, _) => { Set(key, Ui.Selected(box)); after?.Invoke(); };
            return box;
        }
        UIElement ImageField(string key, string label, string upload, int maxDim)
        {
            var host = new ContentControl { HorizontalContentAlignment = HorizontalAlignment.Stretch };
            void Fill()
            {
                var src = Str(key);
                var actions = Ui.Row(Ui.Button(upload, async (_, _) =>
                {
                    var path = await PickImageAsync();
                    if (path == null) return;
                    try
                    {
                        var data = await EditorSession.EncodeImageAsync(path, maxDim, 240 * 1024);
                        if (data.Length > 340_000) { app.Notify(app.Tr("kioskBranding.imageTooLarge"), true); return; }
                        Set(key, data);
                        Fill();
                    }
                    catch { app.Notify(app.Tr("kioskBranding.unsupportedImage"), true); }
                }, glyph: Glyph.Upload));
                if (src.Length > 0) actions.Children.Add(Ui.Button(app.Tr("kioskShared.remove"), (_, _) => { Set(key, ""); Fill(); }));
                UIElement preview = (src.Length > 0 ? Ui.Picture(src, 48, 48, Stretch.Uniform) : null) ?? (UIElement)Ui.IconTile(Glyph.Photo);
                host.Content = Ui.Line(label, null, actions, leading: preview);
            }
            Fill();
            return host;
        }
        void Reset(string group)
        {
            if (!app.Config.KioskDefaults.TryGetValue(group, out var defaults) || defaults.ValueKind != JsonValueKind.Object) return;
            foreach (var prop in defaults.EnumerateObject()) draft[prop.Name] = prop.Value.Clone();
            Render();
        }

        void Render()
        {
            form.Children.Clear();
            var device = Current();
            if (device.Reported != true) form.Children.Add(Ui.Notice(app.Tr(prefix + ".waitingHeartbeat"), InfoBarSeverity.Warning));
            if (page == "Options")
            {
                var active = device.KioskActive;
                var mode = Ui.Row(Ui.Pill(new StatusBadge { Text = app.Tr(active ? "kioskOptions.statusOn" : "kioskOptions.statusOff"), Tone = active ? "ok" : "neutral" }));
                if (active)
                    mode.Children.Add(Ui.Button(app.Tr("kioskOptions.resetHome"), async (_, _) =>
                    {
                        if (!await Ui.Confirm(XamlRootOf(), app.Tr("kioskOptions.resetHomeTitle"), app.Tr("kioskOptions.resetHomeDesc", ("device", device.Name)), app.Tr("kioskOptions.resetHome"))) return;
                        await app.Mutate("POST", $"/api/devices/{device.Id}/command", new { commandType = "reset_to_idle" }, app.Tr("kioskOptions.resetSent", ("device", device.Name)));
                    }, glyph: Glyph.Home));
                mode.Children.Add(Ui.Button(app.Tr(active ? "kioskOptions.exitMode" : "kioskOptions.enterMode"), async (_, _) => await app.Run(async () =>
                    (await app.Load<PushResult>("push", new { slice = "kioskOptions", ids = new[] { device.Id }, payload = new { kioskActive = !active }, success = app.Tr(active ? "kioskOptions.exitSent" : "kioskOptions.enterSent", ("device", device.Name)) })).Message
                ), accent: !active, Glyph.Lock));
                form.Children.Add(Ui.Item(app.Tr("kioskOptions.modeTitle"), app.Tr("kioskOptions.modeDesc"), mode, Glyph.Lock));

                form.Children.Add(Ui.Section(app.Tr("kioskOptions.sessionTitle")));
                form.Children.Add(Ui.Stack(4,
                    Ui.Setting(app.Tr("kioskOptions.sessionTimer"), app.Tr("kioskOptions.sessionTimerDesc"), Count("sessionDurationMinutes", 120), Glyph.Clock),
                    Ui.Setting(app.Tr("kioskOptions.maxPrints"), app.Tr("kioskOptions.maxPrintsDesc"), Count("maxPrintCopies", 20), Glyph.Print)));
                form.Children.Add(Ui.Hint(app.Tr("kioskOptions.sessionFooter")));

                for (var i = 0; i < app.Config.KioskGroups.Count; i++)
                {
                    var group = app.Config.KioskGroups[i];
                    var title = app.Tr("kioskOptions." + group.Title);
                    form.Children.Add(i == 0 ? SectionHeader(title, app.Tr("kioskShared.resetDefault"), () => Reset("options")) : Ui.Section(title));
                    form.Children.Add(Ui.Group(group.Options.Select(o =>
                    {
                        var label = app.Tr("kioskOptions." + o.Label);
                        var toggle = Toggle(o.Key);
                        AutomationProperties.SetName(toggle, label);
                        return (UIElement)Ui.Line(label, app.Tr($"kioskOptions.{o.Label}Desc"), toggle);
                    })));
                    if (i == 0) form.Children.Add(Ui.Hint(app.Tr("kioskOptions.accessFooter")));
                }
            }
            else if (page == "Terms")
            {
                form.Children.Add(Ui.Setting(app.Tr("kioskTerms.requireAcceptance"), app.Tr("kioskTerms.sectionFooter"), Toggle("termsEnabled", Render), Glyph.Document));
                if (Bool("termsEnabled"))
                {
                    var markdown = new TextBox
                    {
                        Header = app.Tr("kioskTerms.customMarkdown"),
                        AcceptsReturn = true,
                        TextWrapping = TextWrapping.Wrap,
                        Height = 320,
                        MaxLength = 16000,
                        PlaceholderText = app.Tr("kioskTerms.markdownPlaceholder"),
                    };
                    markdown.Text = Str("customTermsMarkdown");
                    ScrollViewer.SetVerticalScrollBarVisibility(markdown, ScrollBarVisibility.Auto);
                    markdown.TextChanged += (_, _) => Set("customTermsMarkdown", markdown.Text.Replace("\r", "\n"));
                    form.Children.Add(Ui.Form(Text("termsTitle", app.Tr("kioskTerms.screenTitle"), 120), markdown));
                }
            }
            else
            {
                form.Children.Add(SectionHeader(app.Tr("kioskBranding.welcomeTitle"), app.Tr("kioskShared.resetDefault"), () => Reset("welcome")));
                form.Children.Add(Ui.Setting(app.Tr("kioskBranding.enableWelcome"), app.Tr("kioskBranding.welcomeFooter"), Toggle("welcomeEnabled"), Glyph.Home));
                form.Children.Add(Ui.Form(
                    Text("welcomeTitle", app.Tr("kioskBranding.titleLabel"), 120),
                    Text("welcomeSubtitle", app.Tr("kioskBranding.subtitleLabel"), 240),
                    Text("welcomeButtonText", app.Tr("kioskBranding.buttonTextLabel"), 80)));
                var rows = new List<UIElement>
                {
                    ImageField("welcomeLogoUrl", app.Tr("kioskBranding.customLogo"), app.Tr("kioskBranding.uploadLogo"), 512),
                    Ui.Line(app.Tr("kioskBranding.bgType"), null, Pick("welcomeBackgroundType", [("color", app.Tr("kioskBranding.bgSolid")), ("image", app.Tr("kioskBranding.bgImage"))], Render), Glyph.Photo),
                    Ui.Line(app.Tr("kioskBranding.bgColor"), null, Ui.ColorButton(Str("welcomeBackgroundColor"), v => Set("welcomeBackgroundColor", v)), Glyph.Palette),
                    Ui.Line(app.Tr("kioskBranding.accentColor"), null, Ui.ColorButton(Str("welcomeAccentColor"), v => { Set("welcomeAccentColor", v); Set("mainUiAccentColor", v); }), Glyph.Palette),
                    Ui.Line(app.Tr("kioskBranding.textColor"), null, Ui.ColorButton(Str("welcomeTextColor"), v => Set("welcomeTextColor", v)), Glyph.Font),
                };
                if (Str("welcomeBackgroundType") == "image")
                {
                    rows.Add(ImageField("welcomeBackgroundImage", app.Tr("kioskBranding.bgImageLabel"), app.Tr("kioskBranding.uploadImage"), 1280));
                    var overlay = Math.Clamp(Num("welcomeOverlayOpacity", 0.45), 0, 1);
                    var slider = new Slider { Minimum = 0, Maximum = 100, Value = Math.Round(overlay * 100), Width = 280 };
                    var label = Ui.Strong(app.Tr("kioskBranding.overlayDarkness", ("percent", (int)slider.Value)));
                    slider.ValueChanged += (_, e) =>
                    {
                        Set("welcomeOverlayOpacity", Math.Round(e.NewValue) / 100);
                        label.Text = app.Tr("kioskBranding.overlayDarkness", ("percent", (int)e.NewValue));
                    };
                    var line = new Grid();
                    label.VerticalAlignment = VerticalAlignment.Center;
                    slider.HorizontalAlignment = HorizontalAlignment.Right;
                    line.Children.Add(label);
                    line.Children.Add(slider);
                    rows.Add(line);
                }
                form.Children.Add(Ui.Group(rows));

                form.Children.Add(SectionHeader(app.Tr("kioskBranding.mainUiTitle"), app.Tr("kioskShared.resetDefault"), () => Reset("mainUi")));
                form.Children.Add(Ui.Form(Text("mainUiBrandName", app.Tr("kioskBranding.brandName"), 80, app.Tr("kioskBranding.brandNamePlaceholder"))));
                form.Children.Add(Ui.Group([
                    Ui.Line(app.Tr("kioskBranding.themeLabel"), null, Pick("mainUiTheme", [("inherit", app.Tr("kioskBranding.themeInherit")), ("light", app.Tr("kioskBranding.themeLight")), ("dark", app.Tr("kioskBranding.themeDark"))]), Glyph.Theme),
                    ImageField("mainUiLogoUrl", app.Tr("kioskBranding.headerLogo"), app.Tr("kioskBranding.uploadLogo"), 512),
                ]));
                form.Children.Add(Ui.Hint(app.Tr("kioskBranding.mainUiFooter")));
            }
        }

        void Bind()
        {
            draft.Clear();
            if (Current().Settings is JsonElement settings && settings.ValueKind == JsonValueKind.Object)
                foreach (var prop in settings.EnumerateObject()) draft[prop.Name] = prop.Value.Clone();
            Render();
        }
        picker.SelectionChanged += (_, _) => Bind();
        Bind();
        column.Children.Add(Ui.Setting(app.Tr("kioskShared.targetDevice"), null, picker, Glyph.Device));
        column.Children.Add(form);

        var one = page == "Options" ? "appliedToDevice" : "sentToDevice";
        var all = page == "Options" ? "appliedToOnline" : "sentToOnline";
        var apply = Ui.Button(app.Tr("kioskShared.applyToKiosk"), async (_, _) =>
            await Push(app, page, [Current().Id], draft, app.Tr($"{prefix}.{one}", ("device", Current().Name))), accent: true, Glyph.Send);
        var applyAll = Ui.Button(app.Tr("kioskShared.applyAllOnline"), async (_, _) =>
        {
            var online = devices.Where(d => d.Online).Select(d => d.Id).ToArray();
            if (online.Length == 0) { app.Notify(app.Tr("kioskShared.noOnlineDevices"), true); return; }
            await Push(app, page, online, draft, app.Tr($"{prefix}.{all}", ("count", online.Length)));
        }, glyph: Glyph.Sync);
        var actions = Ui.Row(apply, applyAll);
        actions.Margin = new Thickness(0, 12, 0, 0);
        column.Children.Add(actions);
        return Ui.Scroll(column);
    }

    static Task Push(AppState app, string page, string[] ids, Dictionary<string, JsonElement> draft, string success) =>
        app.Run(async () =>
        {
            var payload = draft.ToDictionary(p => p.Key, p => JsonValue(p.Value));
            var result = await app.Load<PushResult>("push", new { page, ids, payload, success });
            return result.Message;
        });

    static object? JsonValue(JsonElement value) => value.ValueKind switch
    {
        JsonValueKind.True => true,
        JsonValueKind.False => false,
        JsonValueKind.Number => value.TryGetInt64(out var n) ? n : value.GetDouble(),
        JsonValueKind.String => value.GetString(),
        _ => value.ToString(),
    };

    static UIElement Templates(AppState app, TemplateList list)
    {
        var local = app.TemplateScope != "cloud";
        var column = Ui.Column(PageHeader(app, "templates",
            Ui.Button(app.Tr("templates.syncBothWays"), async (_, _) => await app.Run(async () =>
            {
                var res = await app.Api("POST", "/api/tenant/templates/sync");
                var count = res.TryGetProperty("syncedDevices", out var n) ? n.GetInt32() : 0;
                return app.Tr("templates.syncSent", ("count", count));
            }), glyph: Glyph.Sync),
            Ui.Button(app.Tr("templates.createLocal"), (_, _) => app.OpenEditor("local", null), accent: true, Glyph.Add)));
        column.Children.Add(Ui.Tabs(
            [app.Tr("templates.tabLocal", ("count", list.Local.Count)), app.Tr("templates.tabCloud", ("count", list.Cloud.Count))],
            local ? 0 : 1,
            i => { app.TemplateScope = i == 0 ? "local" : "cloud"; app.Refresh(); }));
        var items = local ? list.Local : list.Cloud;
        if (items.Count == 0)
            column.Children.Add(Ui.Empty(app.Tr(local ? "templates.emptyLocalTitle" : "templates.emptyCloudTitle"), app.Tr(local ? "templates.emptyLocalDesc" : "templates.emptyCloudDesc"), Glyph.Template));
        var rows = Ui.Stack(4);
        foreach (var template in items)
        {
            var item = template;
            var path = (item.Local ? "/api/tenant/templates/" : "/api/cloud-templates/") + item.Id;
            var menu = new List<(string, string, Action)>();
            if (item.Local)
            {
                menu.Add((app.Tr("templates.duplicateTitle"), Glyph.Copy, async () => await app.Run(async () => await app.Load<string>("duplicateTemplate", new { id = item.Id, name = item.Name }))));
                menu.Add((app.Tr("templates.publishTitle"), Glyph.Upload, async () => await app.Mutate("POST", path + "/publish", null, app.Tr("templates.publishSuccess"))));
                menu.Add((app.Tr("templates.targetTitleAttr"), Glyph.Device, async () => await Target(app, item, list.Devices)));
            }
            else menu.Add((app.Tr("templates.copyToLocal"), Glyph.Download, async () => await app.Mutate("POST", path + "/copy-local", null, app.Tr("templates.copyLocalSuccess"), () => app.TemplateScope = "local")));
            menu.Add((app.Tr(item.Local ? "templates.deleteTitle" : "templates.deleteCloudTitle"), Glyph.Delete, async () =>
            {
                if (!await Ui.Confirm(XamlRootOf(), app.Tr("templates.deleteDialogTitle"), item.Name, app.Tr("templates.deletePermanent"))) return;
                await app.Mutate("DELETE", path, null, app.Tr("templates.deleteSuccess"));
            }));
            var actions = Ui.Row(
                Ui.Pill(item.Badge),
                Ui.Button(app.Tr("templates.edit"), (_, _) => app.OpenEditor(item.Local ? "local" : "cloud", item.Id), glyph: Glyph.Edit),
                Ui.Menu(item.Name, menu.ToArray()));
            rows.Children.Add(Ui.Item(item.Name, item.Details, actions, leading: TemplatePreview(item)));
        }
        column.Children.Add(rows);
        return Ui.Scroll(column);
    }

    static Border TemplatePreview(TemplateSummary item)
    {
        double w = Math.Max(100, item.Width), h = Math.Max(100, item.Height);
        var scale = Math.Min(48 / w, 64 / h);
        var canvas = new Canvas
        {
            Width = w * scale,
            Height = h * scale,
            Background = new SolidColorBrush(Ui.ColorOf(item.Background, Microsoft.UI.Colors.White)),
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Center,
        };
        var accent = Windows.UI.Color.FromArgb(255, 0, 103, 192);
        foreach (var slot in item.Slots.Where(s => s.Count >= 4))
        {
            var box = new Border
            {
                Width = Math.Max(0, slot[2] * scale),
                Height = Math.Max(0, slot[3] * scale),
                CornerRadius = new CornerRadius(slot.Count > 4 ? Math.Max(0, slot[4] * scale) : 0),
                Background = new SolidColorBrush(Windows.UI.Color.FromArgb(40, accent.R, accent.G, accent.B)),
                BorderBrush = new SolidColorBrush(Windows.UI.Color.FromArgb(128, accent.R, accent.G, accent.B)),
                BorderThickness = new Thickness(1),
            };
            Canvas.SetLeft(box, slot[0] * scale);
            Canvas.SetTop(box, slot[1] * scale);
            canvas.Children.Add(box);
        }
        if (Ui.Picture(item.Frame, canvas.Width, canvas.Height, Stretch.Uniform) is { Child: Image image } holder)
        {
            holder.Child = null;
            image.Width = canvas.Width;
            image.Height = canvas.Height;
            canvas.Children.Add(image);
        }
        return new Border { Style = Ui.Style("CanvasBackdropStyle"), Width = 56, Height = 72, CornerRadius = new CornerRadius(6), Child = canvas };
    }

    static async Task Target(AppState app, TemplateSummary template, List<Device> devices)
    {
        var active = new ToggleSwitch { Header = app.Tr("templates.activeInCatalog"), IsOn = template.Active };
        var mode = Ui.Choice([("all", app.Tr("templates.modeAll")), ("selected", app.Tr("templates.modeSelected")), ("none", app.Tr("templates.modeNone"))], string.IsNullOrEmpty(template.SyncMode) ? "all" : template.SyncMode);
        mode.Header = app.Tr("templates.distributionMode");
        mode.HorizontalAlignment = HorizontalAlignment.Stretch;
        var checks = Ui.Stack(0);
        foreach (var device in devices)
            checks.Children.Add(new CheckBox { Content = device.Name, Tag = device.Id, IsChecked = template.Targets.Contains(device.Id) });
        if (devices.Count == 0) checks.Children.Add(Ui.Hint(app.Tr("templates.noDevicesRegistered")));
        void Sync() => checks.Visibility = Ui.Selected(mode) == "selected" ? Visibility.Visible : Visibility.Collapsed;
        mode.SelectionChanged += (_, _) => Sync();
        Sync();
        var dialog = Ui.Dialog(new ContentDialog
        {
            Title = app.Tr("templates.targetDialogTitle"),
            Content = new ScrollViewer { Content = Ui.Column(Ui.Hint($"{app.Tr("templates.targetDescBefore")} {template.Name} {app.Tr("templates.targetDescAfter")}"), active, mode, checks) },
            PrimaryButtonText = app.Tr("templates.saveTarget"),
            CloseButtonText = app.Tr("common.cancel"),
            DefaultButton = ContentDialogButton.Primary,
            XamlRoot = XamlRootOf(),
        });
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return;
        var targets = checks.Children.OfType<CheckBox>().Where(c => c.IsChecked == true).Select(c => (string)c.Tag).ToArray();
        await app.Mutate("PATCH", $"/api/tenant/templates/{template.Id}", new { is_active = active.IsOn, sync_mode = Ui.Selected(mode), target_device_ids = targets }, app.Tr("templates.targetUpdated"));
    }

    static int IntOf(NumberBox box, int fallback) => double.IsNaN(box.Value) ? fallback : (int)Math.Round(box.Value);

    static UIElement Merchant(AppState app)
    {
        var t = app.Account.Tenant;
        var name = new TextBox { Text = t.Name };
        var price = Ui.Number(t.Price, 1000, 100_000_000, 500);
        var reprint = new TextBox { Text = t.ReprintPrice?.ToString() ?? "", PlaceholderText = app.Tr("settingsForms.optional") };
        var timeout = Ui.Number(t.Expiry, 60, 3600, 30);
        var save = Ui.Button(app.Tr("settingsForms.saveMerchant"), async (_, _) =>
        {
            await app.Run(async () =>
            {
                app.Account = await app.Load<Account>("saveTenant", new
                {
                    body = new
                    {
                        merchantName = name.Text.Trim(),
                        defaultPriceIdr = IntOf(price, t.Price),
                        reprintPriceIdr = int.TryParse(reprint.Text, out var r) ? r : (int?)null,
                        qrisExpirySeconds = IntOf(timeout, t.Expiry),
                    },
                });
                return app.Tr("settingsForms.merchantSaved");
            });
        }, accent: true, Glyph.Save);
        return Ui.Scroll(Ui.Column(
            PageHeader(app, "merchant", save),
            Ui.Stack(4,
                Ui.Setting(app.Tr("settingsForms.merchantName"), null, name, Glyph.Shop),
                Ui.Setting(app.Tr("settingsForms.sessionPrice"), app.Tr("settingsForms.sessionPriceDesc"), price, Glyph.Money),
                Ui.Setting(app.Tr("settingsForms.reprintPrice"), app.Tr("settingsForms.reprintPriceDesc"), reprint, Glyph.Print),
                Ui.Setting(app.Tr("settingsForms.paymentTimeout"), app.Tr("settingsForms.paymentTimeoutDesc"), timeout, Glyph.Clock)),
            Ui.Hint(app.Tr("settingsForms.merchantFooter"))));
    }

    static UIElement Payment(AppState app, PaymentConfig config)
    {
        var environment = Ui.Choice([("sandbox", app.Tr("settingsForms.sandbox")), ("production", app.Tr("settingsForms.production"))], string.IsNullOrEmpty(config.Environment) ? "sandbox" : config.Environment);
        var merchant = new TextBox { Text = config.MerchantId, PlaceholderText = app.Tr("settingsForms.optional") };
        var server = new PasswordBox { PlaceholderText = app.Tr("settingsForms.serverKeyPlaceholder") };
        var enabled = new ToggleSwitch { IsOn = config.IsEnabled };
        var password = new PasswordBox { PlaceholderText = app.Tr("settingsForms.ownerPasswordPlaceholder") };
        var test = Ui.Button(app.Tr("settingsForms.testConnection"), async (_, _) => await app.Run(async () =>
        {
            var res = await app.Api("POST", "/api/tenant/payment-config/test", new { environment = Ui.Selected(environment), serverKey = server.Password });
            return res.TryGetProperty("message", out var message) ? message.GetString() : app.Tr("settingsForms.midtransValid");
        }), glyph: Glyph.Sync);
        var save = Ui.Button(app.Tr("settingsForms.saveMidtrans"), async (_, _) => await app.Mutate("POST", "/api/tenant/payment-config", new
        {
            environment = Ui.Selected(environment),
            merchantId = merchant.Text.Trim(),
            serverKey = server.Password,
            isEnabled = enabled.IsOn,
            password = password.Password,
        }, app.Tr("settingsForms.midtransSaved")), accent: true, Glyph.Save);
        return Ui.Scroll(Ui.Column(
            PageHeader(app, "payment", test, save),
            Ui.Stack(4,
                Ui.Setting(app.Tr("settingsForms.enablePayment"), app.Tr("settingsForms.enablePaymentDesc"), enabled, Glyph.Payment),
                Ui.Setting(app.Tr("settingsForms.midtransEnv"), null, environment, Glyph.Globe),
                Ui.Setting(app.Tr("settingsForms.merchantId"), null, merchant, Glyph.Shop),
                Ui.Setting(app.Tr("settingsForms.serverKey"), config.ServerKeyHint ?? app.Tr("settingsForms.serverKeyHint"), server, Glyph.Key),
                Ui.Setting(app.Tr("settingsForms.confirmPassword"), app.Tr("settingsForms.confirmPasswordDesc"), password, Glyph.Lock)),
            Ui.Hint(app.Tr("settingsForms.midtransFooter"))));
    }

    static UIElement Vouchers(AppState app, VoucherList list)
    {
        var column = Ui.Column(PageHeader(app, "vouchers", Ui.Button(app.Tr("vouchers.createTitle"), async (_, _) => await CreateVoucher(app, list.Devices), accent: true, Glyph.Add)));
        if (list.Vouchers.Count == 0) column.Children.Add(Ui.Empty(app.Tr("vouchers.emptyTitle"), app.Tr("vouchers.emptyDesc"), Glyph.Tag));
        var rows = Ui.Stack(4);
        foreach (var voucher in list.Vouchers)
        {
            var item = voucher;
            var toggle = new ToggleSwitch { IsOn = item.Active, OnContent = null, OffContent = null, MinWidth = 0 };
            AutomationProperties.SetName(toggle, item.Code);
            toggle.Toggled += async (_, _) => await app.Mutate("PATCH", $"/api/tenant/vouchers/{item.Id}", new { isActive = toggle.IsOn }, app.Tr(toggle.IsOn ? "vouchers.activated" : "vouchers.deactivated", ("code", item.Code)));
            var actions = Ui.Row(
                Ui.Pill(new StatusBadge { Text = item.Discount, Tone = "accent" }),
                toggle,
                Ui.IconButton(Glyph.Copy, app.Tr("vouchers.copyAria", ("code", item.Code)), (_, _) => { Copy(item.Code); app.Notify(app.Tr("vouchers.copySuccess", ("code", item.Code))); }),
                Ui.IconButton(Glyph.Delete, app.Tr("vouchers.delete"), async (_, _) =>
                {
                    if (!await Ui.Confirm(XamlRootOf(), item.Code, app.Tr("mobile.deleteVoucher"), app.Tr("vouchers.delete"))) return;
                    await app.Mutate("DELETE", $"/api/tenant/vouchers/{item.Id}", null, app.Tr("vouchers.deleteSuccess", ("code", item.Code)));
                }));
            rows.Children.Add(Ui.Item(item.Code, item.Details, actions, Glyph.Tag));
        }
        column.Children.Add(rows);
        return Ui.Scroll(column);
    }

    static async Task CreateVoucher(AppState app, List<Option> devices)
    {
        var code = new TextBox { Header = app.Tr("vouchers.codeLabel"), Text = Native.VoucherCode() };
        var type = Ui.Choice([("free", app.Tr("vouchers.free")), ("fixed", app.Tr("vouchers.fixed")), ("percent", app.Tr("vouchers.percent"))], "free");
        type.Header = app.Tr("vouchers.discountType");
        type.HorizontalAlignment = HorizontalAlignment.Stretch;
        var value = Ui.Number(0, 0, 100_000_000);
        value.Header = app.Tr("vouchers.fixedLabel");
        value.Visibility = Visibility.Collapsed;
        type.SelectionChanged += (_, _) =>
        {
            var kind = Ui.Selected(type);
            value.Visibility = kind == "free" ? Visibility.Collapsed : Visibility.Visible;
            value.Header = app.Tr(kind == "percent" ? "vouchers.percentLabel" : "vouchers.fixedLabel");
            value.Maximum = kind == "percent" ? 100 : 100_000_000;
        };
        var quota = Ui.Number(1, 1, 1_000_000);
        quota.Header = app.Tr("vouchers.quota");
        var device = Combo(devices, "", app.Tr("vouchers.allMachines"));
        device.Header = app.Tr("vouchers.targetDevice");
        device.HorizontalAlignment = HorizontalAlignment.Stretch;
        var dialog = Ui.Dialog(new ContentDialog
        {
            Title = app.Tr("vouchers.createTitle"),
            Content = new ScrollViewer { Content = Ui.Column(code, type, value, quota, device) },
            PrimaryButtonText = app.Tr("vouchers.create"),
            CloseButtonText = app.Tr("common.cancel"),
            DefaultButton = ContentDialogButton.Primary,
            XamlRoot = XamlRootOf(),
        });
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return;
        var kind = Ui.Selected(type);
        await app.Mutate("POST", "/api/tenant/vouchers", new
        {
            code = code.Text.Trim(),
            discountType = kind,
            discountValue = kind == "free" ? 0 : IntOf(value, 0),
            maxUses = IntOf(quota, 1),
            deviceId = string.IsNullOrEmpty(Ui.Selected(device)) ? null : Ui.Selected(device),
            expiresAt = (string?)null,
        }, app.Tr("vouchers.createSuccess", ("code", code.Text.Trim())));
    }

    static UIElement Alerts(AppState app)
    {
        var t = app.Account.Tenant;
        var enabled = new ToggleSwitch { IsOn = t.Alerts };
        var webhook = new TextBox { Text = t.Webhook, IsSpellCheckEnabled = false };
        var chat = new TextBox { Text = t.ChatId, IsSpellCheckEnabled = false };
        var threshold = Ui.Number(t.Threshold, 1, 500);
        var test = Ui.Button(app.Tr("settingsForms.testAlert"), async (_, _) => await app.Mutate("POST", "/api/tenant/alerts/test", new { alertWebhookUrl = webhook.Text.Trim(), alertTelegramChatId = chat.Text.Trim() }, app.Tr("settingsForms.alertTestSent")), glyph: Glyph.Send);
        var save = Ui.Button(app.Tr("settingsForms.saveAlerts"), async (_, _) => await app.Run(async () =>
        {
            app.Account = await app.Load<Account>("saveTenant", new
            {
                body = new
                {
                    merchantName = t.Name,
                    defaultPriceIdr = t.Price,
                    qrisExpirySeconds = t.Expiry,
                    alertsEnabled = enabled.IsOn,
                    alertWebhookUrl = string.IsNullOrWhiteSpace(webhook.Text) ? null : webhook.Text.Trim(),
                    alertTelegramChatId = string.IsNullOrWhiteSpace(chat.Text) ? null : chat.Text.Trim(),
                    alertLowPaperThreshold = IntOf(threshold, t.Threshold),
                },
            });
            return app.Tr("settingsForms.alertsSaved");
        }), accent: true, Glyph.Save);
        return Ui.Scroll(Ui.Column(
            PageHeader(app, "alerts", test, save),
            Ui.Stack(4,
                Ui.Setting(app.Tr("settingsForms.enableAlerts"), app.Tr("settingsForms.enableAlertsDesc"), enabled, Glyph.Bell),
                Ui.Setting(app.Tr("settingsForms.webhookUrl"), app.Tr("settingsForms.webhookUrlDesc"), webhook, Glyph.Share),
                Ui.Setting(app.Tr("settingsForms.telegramChatId"), app.Tr("settingsForms.telegramChatIdDesc"), chat, Glyph.Mail),
                Ui.Setting(app.Tr("settingsForms.lowPaper"), app.Tr("settingsForms.lowPaperDesc"), threshold, Glyph.Print)),
            Ui.Hint(app.Tr("settingsForms.alertsFooter"))));
    }

    static UIElement Team(AppState app, List<TeamMember> members)
    {
        var column = Ui.Column(PageHeader(app, "team"));
        var rows = Ui.Stack(4);
        foreach (var member in members)
        {
            var item = member;
            var role = app.Tr("team." + item.Role);
            var end = Ui.Row(Ui.Pill(new StatusBadge { Text = role, Tone = item.Role == "owner" ? "accent" : "neutral" }));
            if (app.Account.IsOwner && !item.Me)
                end.Children.Add(Ui.IconButton(Glyph.Delete, app.Tr("team.remove"), async (_, _) =>
                {
                    if (!await Ui.Confirm(XamlRootOf(), item.Email, app.Tr("mobile.removeMember"), app.Tr("team.remove"))) return;
                    await app.Mutate("DELETE", $"/api/tenant/members/{item.Id}", null, app.Tr("team.removeSuccess", ("email", item.Email)));
                }));
            rows.Children.Add(Ui.Item(item.Me ? $"{item.Email} {app.Tr("team.you")}" : item.Email, app.Tr("team.role", ("role", role)), end,
                leading: new PersonPicture { DisplayName = item.Email, Width = 36, Height = 36 }));
        }
        column.Children.Add(rows);
        if (app.Account.IsOwner)
        {
            var email = new TextBox { Header = app.Tr("common.email"), PlaceholderText = app.Tr("team.emailPlaceholder"), IsSpellCheckEnabled = false };
            var role = Ui.Choice([("admin", app.Tr("team.admin")), ("owner", app.Tr("team.owner"))], "admin");
            role.Header = app.Tr("team.roleAria");
            var add = Ui.Button(app.Tr("team.addMember"), async (_, _) => await app.Mutate("POST", "/api/tenant/members", new { email = email.Text.Trim(), role = Ui.Selected(role) }, app.Tr("team.addSuccess", ("email", email.Text.Trim()), ("role", Ui.Selected(role)))), accent: true, Glyph.Add);
            var form = new Grid { ColumnSpacing = 12 };
            form.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            form.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            form.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            Grid.SetColumn(role, 1);
            Grid.SetColumn(add, 2);
            add.VerticalAlignment = VerticalAlignment.Bottom;
            form.Children.Add(email);
            form.Children.Add(role);
            form.Children.Add(add);
            column.Children.Add(Ui.Card(form));
        }
        column.Children.Add(Ui.Hint(app.Tr(app.Account.IsOwner ? "team.ownerFooter" : "team.adminFooter")));
        return Ui.Scroll(column);
    }

    static UIElement Logs(AppState app, LogList list)
    {
        var host = new ContentControl { HorizontalContentAlignment = HorizontalAlignment.Stretch };
        var search = new AutoSuggestBox { PlaceholderText = app.Tr("logs.searchPlaceholder"), QueryIcon = Ui.Icon(Glyph.Search), MaxWidth = 420, HorizontalAlignment = HorizontalAlignment.Left };
        search.Width = 420;
        var tab = 0;
        void Fill()
        {
            var q = search.Text.Trim();
            bool Match(string text) => q.Length == 0 || text.Contains(q, StringComparison.OrdinalIgnoreCase);
            var rows = tab == 0
                ? list.Logs.Where(l => Match(l.Search)).Select(l => (UIElement)Ui.Line(l.Summary, l.Details, Ui.Pill(l.Badge))).ToList()
                : list.Commands.Where(c => Match(c.Search)).Select(c => (UIElement)Ui.Line(c.Label, c.Details, Ui.Pill(c.Badge))).ToList();
            host.Content = rows.Count == 0 ? Ui.Empty(app.Tr(tab == 0 ? "logs.emptyUsage" : "logs.emptyCommands"), null, Glyph.History) : Ui.Group(rows);
        }
        var tabs = new SelectorBar();
        tabs.Items.Add(new SelectorBarItem { Text = app.Tr("logs.usageTab", ("count", list.Logs.Count)) });
        tabs.Items.Add(new SelectorBarItem { Text = app.Tr("logs.commandsTab", ("count", list.Commands.Count)) });
        tabs.SelectedItem = tabs.Items[0];
        tabs.SelectionChanged += (s, _) => { tab = Math.Max(0, s.Items.IndexOf(s.SelectedItem)); Fill(); };
        search.TextChanged += (_, _) => Fill();
        Fill();
        return Ui.Scroll(Ui.Column(PageHeader(app, "logs"), tabs, search, host));
    }

    static ComboBox Combo(List<Option> options, string allId, string allLabel) =>
        Ui.Choice(new[] { (allId, allLabel) }.Concat(options.Select(o => (o.Id, o.Label))), allId);

    static void Copy(string text)
    {
        var data = new DataPackage();
        data.SetText(text);
        Clipboard.SetContent(data);
    }

    static void Open(string url)
    {
        if (Uri.TryCreate(url, UriKind.Absolute, out var uri) && uri.Scheme is "https" or "http")
            _ = Windows.System.Launcher.LaunchUriAsync(uri);
    }

    static XamlRoot XamlRootOf() => App.Main!.Content.XamlRoot;

    public static async Task<string?> PickImageAsync()
    {
        var picker = new FileOpenPicker();
        InitializeWithWindow.Initialize(picker, WindowNative.GetWindowHandle(App.Main));
        picker.FileTypeFilter.Add(".png");
        picker.FileTypeFilter.Add(".jpg");
        picker.FileTypeFilter.Add(".jpeg");
        picker.FileTypeFilter.Add(".webp");
        var file = await picker.PickSingleFileAsync();
        return file?.Path;
    }
}
