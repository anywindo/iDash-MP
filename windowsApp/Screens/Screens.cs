using System.Text.Json;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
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

    public static UIElement Preferences(AppState app)
    {
        var language = new ComboBox { Header = app.Tr("mobile.language"), ItemsSource = new[] { "id", "en" }, SelectedItem = app.Language };
        var theme = new ComboBox { Header = app.Tr("mobile.theme"), ItemsSource = new[] { "system", "light", "dark" }, SelectedItem = app.Theme };
        var sound = new ToggleSwitch { Header = app.Tr("mobile.sound"), IsOn = app.Sound };
        language.SelectionChanged += async (_, _) => { if (language.SelectedItem is string value) await app.SetLanguage(value); };
        theme.SelectionChanged += async (_, _) => { if (theme.SelectedItem is string value) await app.SetTheme(value); };
        sound.Toggled += async (_, _) => await app.SetSound(sound.IsOn);
        return Ui.Scroll(Ui.Column(Ui.Title(app.Tr("mobile.preferences")), language, theme, sound));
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
                    host.Children.Add(Ui.Scroll(Ui.Column(Ui.Error(e.Message), Ui.Button(app.Tr("common.retry"), (_, _) => app.Refresh()))));
                });
            }
        });
        return host;
    }

    static UIElement Overview(AppState app, Overview data)
    {
        var column = Ui.Column(Ui.Title(app.Tr("nav.items.overview")));
        var stats = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        foreach (var stat in data.Stats)
            stats.Children.Add(Ui.Card(Ui.Column(Ui.Hint(stat.Label), Ui.Title(stat.Value), Ui.Hint(stat.Hint))));
        column.Children.Add(stats);
        foreach (var alert in data.Alerts)
            column.Children.Add(Ui.Card(Ui.Column(Ui.Body(alert.Title), Ui.Hint(alert.Detail))));
        foreach (var range in data.Ranges)
            column.Children.Add(Ui.Body($"{range.Label}: {range.Total} · {range.Count} · {range.Split}"));
        column.Children.Add(Ui.Body(app.Tr("overview.recentTx")));
        foreach (var payment in data.Recent.Take(8))
            column.Children.Add(Ui.Row(Ui.Body($"{payment.OrderId} · {payment.Amount} · {payment.Device}"), Ui.Pill(payment.Badge)));
        foreach (var device in data.Devices)
            column.Children.Add(DeviceRow(app, device));
        foreach (var command in data.Commands.Take(8))
            column.Children.Add(Ui.Hint($"{command.Label} · {command.Details}"));
        return Ui.Scroll(column);
    }

    static UIElement Devices(AppState app, List<Device> devices)
    {
        var column = Ui.Column(Ui.Title(app.Tr("nav.items.devices")));
        column.Children.Add(Ui.Row(
            Ui.Button(app.Tr("devices.maintainAll"), async (_, _) => await app.Run(async () => await app.Load<string>("fleet", new { on = true, ids = devices.Select(d => d.Id).ToArray() }))),
            Ui.Button(app.Tr("devices.activateAll"), async (_, _) => await app.Run(async () => await app.Load<string>("fleet", new { on = false, ids = devices.Select(d => d.Id).ToArray() })))
        ));
        foreach (var device in devices) column.Children.Add(DeviceRow(app, device));
        return Ui.Scroll(column);
    }

    static UIElement DeviceRow(AppState app, Device device)
    {
        var open = Ui.Button(device.Name, (_, _) => { app.DeviceId = device.Id; app.Refresh(); });
        return Ui.Card(Ui.Column(
            Ui.Row(open, Ui.Pill(new StatusBadge { Text = app.Tr(device.Online ? "kioskShared.online" : "kioskShared.offline"), Tone = device.Online ? "ok" : "neutral" })),
            Ui.Hint($"{device.Summary} · {device.LastSeen}"),
            Ui.Hint(device.Meta)
        ));
    }

    static UIElement DeviceForm(AppState app, DeviceDetail detail)
    {
        var d = detail.Device;
        var column = Ui.Column(Ui.Title(d.Name), Ui.Hint(d.DeviceId), Ui.Hint($"{app.Tr("devices.lastActive")} {d.LastSeen}"), Ui.Body(d.Summary));
        foreach (var badge in d.Badges) column.Children.Add(Ui.Pill(badge));
        column.Children.Add(Ui.Hint($"{d.CameraLabel} · {d.PrinterLabel} · {d.PaperRemaining}/{d.PaperCapacity}"));
        var maintenance = new ToggleSwitch { Header = app.Tr("devices.maintenanceAria"), IsOn = d.Maintenance };
        maintenance.Toggled += async (_, _) => await app.Mutate("PATCH", $"/api/devices/{d.Id}", new { maintenanceMode = maintenance.IsOn }, app.Tr(maintenance.IsOn ? "devices.maintenanceOn" : "devices.maintenanceOff", ("name", d.Name)));
        column.Children.Add(maintenance);
        column.Children.Add(Ui.Button(app.Tr("devices.edit"), async (_, _) => await EditDevice(app, d)));
        foreach (var spec in app.Config.RemoteCommands)
        {
            var command = spec;
            column.Children.Add(Ui.Button(app.Tr("devices." + command.Title), async (_, _) => await SendCommand(app, d, command)));
        }
        foreach (var command in detail.Commands)
        {
            var row = Ui.Row(Ui.Body($"{command.Label} · {command.Badge.Text}"));
            if (command.Pending)
            {
                var id = command.Id;
                row.Children.Add(Ui.Button(app.Tr("devices.cancel"), async (_, _) => await app.Run(async () => await app.Load<string>("cancelCommand", new { id }))));
            }
            column.Children.Add(row);
        }
        column.Children.Add(Ui.Button(app.Tr("devices.unbind"), async (_, _) =>
        {
            var password = await Ui.Prompt(XamlRootOf(), app.Tr("devices.unbind"), app.Tr("common.password"), password: true);
            if (string.IsNullOrEmpty(password)) return;
            await app.Mutate("DELETE", $"/api/devices/{d.Id}", new { password }, app.Tr("devices.unbindSuccess", ("name", d.Name)), () => { app.DeviceId = null; app.Refresh(); });
        }));
        return Ui.Scroll(column);
    }

    static async Task EditDevice(AppState app, Device d)
    {
        var name = new TextBox { Header = app.Tr("devices.deviceName"), Text = d.Name };
        var capacity = new TextBox { Header = app.Tr("devices.paperCapacity"), Text = d.PaperCapacity.ToString() };
        var message = new TextBox { Header = app.Tr("devices.maintMessage"), Text = d.MaintenanceMessage };
        var price = new TextBox { Header = app.Tr("devices.sessionPriceOverride"), Text = d.Price?.ToString() ?? "" };
        var reprint = new TextBox { Header = app.Tr("devices.reprintPriceOverride"), Text = d.ReprintPrice?.ToString() ?? "" };
        var dialog = new ContentDialog
        {
            Title = app.Tr("devices.editTitle"),
            Content = Ui.Column(name, capacity, message, price, reprint),
            PrimaryButtonText = app.Tr("common.save"),
            CloseButtonText = app.Tr("common.cancel"),
            XamlRoot = XamlRootOf(),
        };
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return;
        int? Parse(string text) => int.TryParse(text, out var n) ? n : null;
        await app.Mutate("PATCH", $"/api/devices/{d.Id}", new
        {
            deviceName = name.Text.Trim(),
            paperCapacity = Parse(capacity.Text),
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
            password = await Ui.Prompt(XamlRootOf(), app.Tr("devices." + spec.Title), app.Tr("common.password"), password: true);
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
        var column = Ui.Column(Ui.Title(app.Tr("nav.items.transactions")));
        var query = new TextBox { PlaceholderText = app.Tr("transactions.searchPlaceholder") };
        var status = Combo(list.Statuses, "all", app.Tr("transactions.statusAll"));
        var device = Combo(list.Devices, "all", app.Tr("transactions.filterDeviceAria"));
        var type = new ComboBox { ItemsSource = new[] { "all", "session", "reprint" }, SelectedItem = "all" };
        var range = new ComboBox { ItemsSource = new[] { "all", "today", "week", "month", "custom" }, SelectedItem = "all" };
        var rows = new StackPanel { Spacing = 6 };
        column.Children.Add(Ui.Row(query, status, device, type, range));
        column.Children.Add(Ui.Button(app.Tr("transactions.exportCsv"), async (_, _) =>
        {
            var file = await app.Load<ExportFile>("csv", Query(query, status, range, type, device));
            var folder = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
            var path = Path.Combine(folder, "Downloads", file.Name);
            Directory.CreateDirectory(Path.GetDirectoryName(path)!);
            await File.WriteAllTextAsync(path, file.Csv);
            app.Notify(path);
        }));
        column.Children.Add(rows);
        async void Reload()
        {
            try
            {
                var filter = await app.Load<PaymentFilter>("filterTransactions", Query(query, status, range, type, device));
                var ids = filter.Ids.ToHashSet();
                rows.Children.Clear();
                rows.Children.Add(Ui.Hint(filter.Summary));
                foreach (var payment in list.Items.Where(p => ids.Contains(p.Id)))
                {
                    var item = payment;
                    var line = Ui.Button($"{item.OrderId} · {item.Amount} · {item.Device} · {item.Created}", async (_, _) => await ShowPayment(app, item));
                    rows.Children.Add(Ui.Row(line, Ui.Pill(item.Badge)));
                }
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

    static object Query(TextBox query, ComboBox status, ComboBox range, ComboBox type, ComboBox device) => new
    {
        query = query.Text,
        status = Selected(status),
        range = Selected(range),
        from = "",
        to = "",
        type = Selected(type),
        device = Selected(device),
    };

    static async Task ShowPayment(AppState app, Payment payment)
    {
        var body = Ui.Column(
            Ui.Body(payment.OrderId),
            Ui.Body($"{payment.Amount} · {payment.TypeDetail}"),
            Ui.Body($"{payment.Device} · {payment.Created}"),
            Ui.Pill(payment.Badge)
        );
        var dialog = new ContentDialog
        {
            Title = app.Tr("transactions.detail"),
            Content = body,
            CloseButtonText = app.Tr("common.close"),
            XamlRoot = XamlRootOf(),
        };
        if (payment.Status == "pending")
        {
            dialog.PrimaryButtonText = app.Tr("transactions.checkStatus");
            dialog.PrimaryButtonClick += async (_, _) => await app.Run(async () => await app.Load<string>("syncTransaction", new { id = payment.Id, status = payment.Status, orderId = payment.OrderId }));
        }
        dialog.SecondaryButtonText = app.Tr("transactions.webhookPayload");
        dialog.SecondaryButtonClick += async (_, _) =>
        {
            var raw = await app.Load<string?>("webhook", new { id = payment.Id });
            if (raw != null) app.Notify(raw);
        };
        await dialog.ShowAsync();
    }

    static UIElement Outputs(AppState app, OutputList list)
    {
        var column = Ui.Column(
            Ui.Title(app.Tr("nav.items.outputs")),
            Ui.Hint($"{list.Total} · {list.Active} · {list.Size}"),
            Ui.Button(app.Tr("outputs.syncR2"), async (_, _) => await app.Run(async () => await app.Load<string>("syncOutputs")))
        );
        foreach (var output in list.Items)
        {
            var item = output;
            column.Children.Add(Ui.Card(Ui.Column(
                Ui.Row(Ui.Body(item.Name), Ui.Pill(item.Badge)),
                Ui.Hint($"{item.Device} · {item.Media} · {item.Size} · {item.Created}"),
                Ui.Row(
                    Ui.Button(app.Tr("outputs.copyLink"), (_, _) => Copy(item.ShareUrl)),
                    Ui.Button(app.Tr("outputs.openShareAria"), (_, _) => Open(item.ShareUrl)),
                    Ui.Button(app.Tr("outputs.deleteShort"), async (_, _) =>
                    {
                        if (!await Ui.Confirm(XamlRootOf(), item.Name, app.Tr("outputs.deleteTitle"), app.Tr("outputs.deleteShort"))) return;
                        await app.Mutate("DELETE", $"/api/tenant/shared-outputs/{item.Id}", null, app.Tr("outputs.deleteSuccess"));
                    }))
            )));
        }
        return Ui.Scroll(column);
    }

    static UIElement Kiosk(AppState app, string page, List<Device> devices)
    {
        var column = Ui.Column(Ui.Title(app.Tr("nav.items." + (page == "Options" ? "kiosk" : page == "Terms" ? "terms" : "branding"))));
        if (devices.Count == 0)
        {
            column.Children.Add(Ui.Hint(app.Tr("kioskShared.noDevicesTitle")));
            return Ui.Scroll(column);
        }
        var picker = new ComboBox { ItemsSource = devices.Select(d => d.Name).ToList(), SelectedIndex = 0, Header = app.Tr("kioskShared.targetDevice") };
        var form = new StackPanel { Spacing = 8 };
        var draft = new Dictionary<string, JsonElement>();
        void Bind()
        {
            form.Children.Clear();
            draft.Clear();
            var device = devices[Math.Max(0, picker.SelectedIndex)];
            if (device.Settings is JsonElement settings && settings.ValueKind == JsonValueKind.Object)
            {
                foreach (var prop in settings.EnumerateObject()) draft[prop.Name] = prop.Value.Clone();
            }
            if (device.Reported != true)
            {
                var prefix = page == "Options" ? "kioskOptions" : page == "Terms" ? "kioskTerms" : "kioskBranding";
                form.Children.Add(Ui.Hint(app.Tr(prefix + ".waitingHeartbeat")));
            }
            foreach (var key in draft.Keys.ToList())
            {
                var value = draft[key];
                if (value.ValueKind is JsonValueKind.True or JsonValueKind.False)
                {
                    var toggle = new ToggleSwitch { Header = key, IsOn = value.GetBoolean() };
                    toggle.Toggled += (_, _) => draft[key] = JsonSerializer.SerializeToElement(toggle.IsOn);
                    form.Children.Add(toggle);
                }
                else
                {
                    var box = new TextBox { Header = key, Text = value.ValueKind == JsonValueKind.String ? value.GetString() : value.ToString(), AcceptsReturn = key.Contains("Markdown") || key.Contains("terms", StringComparison.OrdinalIgnoreCase) };
                    box.TextChanged += (_, _) =>
                    {
                        if (value.ValueKind == JsonValueKind.Number && double.TryParse(box.Text, out var number)) draft[key] = JsonSerializer.SerializeToElement(number);
                        else draft[key] = JsonSerializer.SerializeToElement(box.Text);
                    };
                    form.Children.Add(box);
                }
            }
        }
        picker.SelectionChanged += (_, _) => Bind();
        Bind();
        column.Children.Add(picker);
        column.Children.Add(form);
        column.Children.Add(Ui.Row(
            Ui.Button(app.Tr("kioskShared.applyToKiosk"), async (_, _) => await Push(app, page, [devices[Math.Max(0, picker.SelectedIndex)].Id], draft), accent: true),
            Ui.Button(app.Tr("kioskShared.applyAllOnline"), async (_, _) => await Push(app, page, devices.Where(d => d.Online).Select(d => d.Id).ToArray(), draft))
        ));
        if (page == "Options")
        {
            column.Children.Add(Ui.Button(app.Tr("kioskOptions.resetHome"), async (_, _) =>
            {
                var device = devices[Math.Max(0, picker.SelectedIndex)];
                await app.Mutate("POST", $"/api/devices/{device.Id}/command", new { commandType = "reset_to_idle" }, app.Tr("kioskOptions.resetSent", ("device", device.Name)));
            }));
        }
        return Ui.Scroll(column);
    }

    static Task Push(AppState app, string page, string[] ids, Dictionary<string, JsonElement> draft) =>
        app.Run(async () =>
        {
            var payload = draft.ToDictionary(p => p.Key, p => (object?)JsonValue(p.Value));
            var result = await app.Load<PushResult>("push", new { page, ids, payload, success = app.Tr("kioskShared.applyToKiosk") });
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
        var column = Ui.Column(Ui.Title(app.Tr("nav.items.templates")));
        column.Children.Add(Ui.Row(
            Ui.Button(app.Tr("templates.tabLocal", ("count", list.Local.Count)), (_, _) => { app.TemplateScope = "local"; app.Refresh(); }, local),
            Ui.Button(app.Tr("templates.tabCloud", ("count", list.Cloud.Count)), (_, _) => { app.TemplateScope = "cloud"; app.Refresh(); }, !local),
            Ui.Button(app.Tr("templates.createLocal"), (_, _) => app.OpenEditor("local", null), accent: true),
            Ui.Button(app.Tr("templates.syncBothWays"), async (_, _) => await app.Run(async () =>
            {
                var res = await app.Api("POST", "/api/tenant/templates/sync");
                var count = res.TryGetProperty("syncedDevices", out var n) ? n.GetInt32() : 0;
                return app.Tr("templates.syncSent", ("count", count));
            }))
        ));
        foreach (var template in local ? list.Local : list.Cloud)
        {
            var item = template;
            var path = (item.Local ? "/api/tenant/templates/" : "/api/cloud-templates/") + item.Id;
            var actions = Ui.Row(
                Ui.Button(app.Tr("templates.edit"), (_, _) => app.OpenEditor(item.Local ? "local" : "cloud", item.Id), accent: true)
            );
            if (item.Local)
            {
                actions.Children.Add(Ui.Button(app.Tr("templates.duplicateTitle"), async (_, _) => await app.Run(async () => await app.Load<string>("duplicateTemplate", new { id = item.Id, name = item.Name }))));
                actions.Children.Add(Ui.Button(app.Tr("templates.publishTitle"), async (_, _) => await app.Mutate("POST", path + "/publish", null, app.Tr("templates.publishSuccess"))));
                actions.Children.Add(Ui.Button(app.Tr("templates.targetTitleAttr"), async (_, _) => await Target(app, item)));
            }
            else actions.Children.Add(Ui.Button(app.Tr("templates.copyToLocal"), async (_, _) => await app.Mutate("POST", path + "/copy-local", null, app.Tr("templates.copyLocalSuccess"), () => app.TemplateScope = "local")));
            actions.Children.Add(Ui.Button(app.Tr(item.Local ? "templates.deleteTitle" : "templates.deleteCloudTitle"), async (_, _) =>
            {
                if (!await Ui.Confirm(XamlRootOf(), app.Tr("templates.deleteDialogTitle"), item.Name, app.Tr("templates.deletePermanent"))) return;
                await app.Mutate("DELETE", path, null, app.Tr("templates.deleteSuccess"));
            }));
            column.Children.Add(Ui.Card(Ui.Column(Ui.Row(Ui.Body(item.Name), Ui.Pill(item.Badge)), Ui.Hint(item.Details), actions)));
        }
        return Ui.Scroll(column);
    }

    static async Task Target(AppState app, TemplateSummary template)
    {
        var active = new ToggleSwitch { Header = app.Tr("templates.activeInCatalog"), IsOn = template.Active };
        var mode = new ComboBox { ItemsSource = new[] { "all", "include", "exclude" }, SelectedItem = string.IsNullOrEmpty(template.SyncMode) ? "all" : template.SyncMode };
        var dialog = new ContentDialog
        {
            Title = app.Tr("templates.targetTitleAttr"),
            Content = Ui.Column(active, mode),
            PrimaryButtonText = app.Tr("common.save"),
            CloseButtonText = app.Tr("common.cancel"),
            XamlRoot = XamlRootOf(),
        };
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return;
        await app.Mutate("PATCH", $"/api/tenant/templates/{template.Id}", new { is_active = active.IsOn, sync_mode = Selected(mode), target_device_ids = template.Targets }, app.Tr("templates.targetUpdated"));
    }

    static UIElement Merchant(AppState app)
    {
        var t = app.Account.Tenant;
        var name = new TextBox { Header = app.Tr("settingsForms.merchantName"), Text = t.Name };
        var price = new TextBox { Header = app.Tr("settingsForms.sessionPrice"), Text = t.Price.ToString() };
        var reprint = new TextBox { Header = app.Tr("settingsForms.reprintPrice"), Text = t.ReprintPrice?.ToString() ?? "" };
        var timeout = new TextBox { Header = app.Tr("settingsForms.paymentTimeout"), Text = t.Expiry.ToString() };
        return Ui.Scroll(Ui.Column(Ui.Title(app.Tr("nav.items.merchant")), name, price, reprint, timeout, Ui.Button(app.Tr("settingsForms.saveMerchant"), async (_, _) =>
        {
            await app.Run(async () =>
            {
                app.Account = await app.Load<Account>("saveTenant", new
                {
                    body = new
                    {
                        merchantName = name.Text.Trim(),
                        defaultPriceIdr = int.Parse(price.Text),
                        reprintPriceIdr = int.TryParse(reprint.Text, out var r) ? r : (int?)null,
                        qrisExpirySeconds = int.Parse(timeout.Text),
                    },
                });
                return app.Tr("settingsForms.merchantSaved");
            });
        }, accent: true)));
    }

    static UIElement Payment(AppState app, PaymentConfig config)
    {
        var environment = new ComboBox { Header = app.Tr("settingsForms.midtransEnv"), ItemsSource = new[] { "sandbox", "production" }, SelectedItem = string.IsNullOrEmpty(config.Environment) ? "sandbox" : config.Environment };
        var merchant = new TextBox { Header = app.Tr("settingsForms.merchantId"), Text = config.MerchantId };
        var server = new PasswordBox { Header = config.ServerKeyHint ?? app.Tr("settingsForms.serverKey") };
        var enabled = new ToggleSwitch { Header = app.Tr("settingsForms.enablePayment"), IsOn = config.IsEnabled };
        var password = new PasswordBox { Header = app.Tr("common.password") };
        return Ui.Scroll(Ui.Column(
            Ui.Title(app.Tr("nav.items.payment")),
            environment, merchant, server, enabled, password,
            Ui.Row(
                Ui.Button(app.Tr("settingsForms.testConnection"), async (_, _) => await app.Run(async () =>
                {
                    var res = await app.Api("POST", "/api/tenant/payment-config/test", new { environment = Selected(environment), serverKey = server.Password });
                    return res.TryGetProperty("message", out var message) ? message.GetString() : app.Tr("settingsForms.midtransValid");
                })),
                Ui.Button(app.Tr("settingsForms.saveMidtrans"), async (_, _) => await app.Mutate("POST", "/api/tenant/payment-config", new
                {
                    environment = Selected(environment),
                    merchantId = merchant.Text.Trim(),
                    serverKey = server.Password,
                    isEnabled = enabled.IsOn,
                    password = password.Password,
                }, app.Tr("settingsForms.midtransSaved")), accent: true)
            )
        ));
    }

    static UIElement Vouchers(AppState app, VoucherList list)
    {
        var column = Ui.Column(Ui.Title(app.Tr("nav.items.vouchers")), Ui.Button(app.Tr("vouchers.createTitle"), async (_, _) => await CreateVoucher(app, list.Devices), accent: true));
        foreach (var voucher in list.Vouchers)
        {
            var item = voucher;
            var toggle = new ToggleSwitch { IsOn = item.Active, OnContent = item.Code, OffContent = item.Code };
            toggle.Toggled += async (_, _) => await app.Mutate("PATCH", $"/api/tenant/vouchers/{item.Id}", new { isActive = toggle.IsOn }, app.Tr(toggle.IsOn ? "vouchers.activated" : "vouchers.deactivated", ("code", item.Code)));
            column.Children.Add(Ui.Card(Ui.Column(toggle, Ui.Hint($"{item.Discount} · {item.Usage} · {item.Details}"), Ui.Button(app.Tr("vouchers.delete"), async (_, _) =>
            {
                if (!await Ui.Confirm(XamlRootOf(), item.Code, app.Tr("vouchers.delete"), app.Tr("vouchers.delete"))) return;
                await app.Mutate("DELETE", $"/api/tenant/vouchers/{item.Id}", null, app.Tr("vouchers.deleteSuccess", ("code", item.Code)));
            }))));
        }
        return Ui.Scroll(column);
    }

    static async Task CreateVoucher(AppState app, List<Option> devices)
    {
        var code = new TextBox { Header = app.Tr("vouchers.codeLabel"), Text = Native.VoucherCode() };
        var type = new ComboBox { Header = app.Tr("vouchers.discountType"), ItemsSource = new[] { "free", "fixed", "percent" }, SelectedItem = "free" };
        var value = new TextBox { Header = app.Tr("vouchers.fixedLabel") };
        var quota = new TextBox { Header = app.Tr("vouchers.quota"), Text = "1" };
        var device = Combo(devices, "", app.Tr("vouchers.allMachines"));
        var dialog = new ContentDialog
        {
            Title = app.Tr("vouchers.createTitle"),
            Content = Ui.Column(code, type, value, quota, device),
            PrimaryButtonText = app.Tr("vouchers.create"),
            CloseButtonText = app.Tr("common.cancel"),
            XamlRoot = XamlRootOf(),
        };
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return;
        var kind = Selected(type);
        await app.Mutate("POST", "/api/tenant/vouchers", new
        {
            code = code.Text.Trim(),
            discountType = kind,
            discountValue = kind == "free" ? 0 : int.Parse(value.Text),
            maxUses = int.Parse(quota.Text),
            deviceId = string.IsNullOrEmpty(Selected(device)) ? null : Selected(device),
            expiresAt = (string?)null,
        }, app.Tr("vouchers.createSuccess", ("code", code.Text.Trim())));
    }

    static UIElement Alerts(AppState app)
    {
        var t = app.Account.Tenant;
        var enabled = new ToggleSwitch { Header = app.Tr("settingsForms.enableAlerts"), IsOn = t.Alerts };
        var webhook = new TextBox { Header = app.Tr("settingsForms.webhookUrl"), Text = t.Webhook };
        var chat = new TextBox { Header = app.Tr("settingsForms.telegramChatId"), Text = t.ChatId };
        var threshold = new TextBox { Header = app.Tr("settingsForms.lowPaper"), Text = t.Threshold.ToString() };
        return Ui.Scroll(Ui.Column(
            Ui.Title(app.Tr("nav.items.alerts")),
            enabled, webhook, chat, threshold,
            Ui.Row(
                Ui.Button(app.Tr("settingsForms.testAlert"), async (_, _) => await app.Mutate("POST", "/api/tenant/alerts/test", new { alertWebhookUrl = webhook.Text.Trim(), alertTelegramChatId = chat.Text.Trim() }, app.Tr("settingsForms.alertTestSent"))),
                Ui.Button(app.Tr("settingsForms.saveAlerts"), async (_, _) => await app.Run(async () =>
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
                            alertLowPaperThreshold = int.Parse(threshold.Text),
                        },
                    });
                    return app.Tr("settingsForms.alertsSaved");
                }), accent: true)
            )
        ));
    }

    static UIElement Team(AppState app, List<TeamMember> members)
    {
        var column = Ui.Column(Ui.Title(app.Tr("nav.items.team")));
        foreach (var member in members)
        {
            var item = member;
            var row = Ui.Row(Ui.Body(item.Me ? $"{item.Email} {app.Tr("team.you")}" : item.Email), Ui.Hint(item.Role));
            if (app.Account.IsOwner && !item.Me)
                row.Children.Add(Ui.Button(app.Tr("team.remove"), async (_, _) => await app.Mutate("DELETE", $"/api/tenant/members/{item.Id}", null, app.Tr("team.removeSuccess", ("email", item.Email)))));
            column.Children.Add(row);
        }
        if (app.Account.IsOwner)
        {
            var email = new TextBox { Header = app.Tr("common.email") };
            var role = new ComboBox { ItemsSource = new[] { "admin", "owner" }, SelectedItem = "admin" };
            column.Children.Add(email);
            column.Children.Add(role);
            column.Children.Add(Ui.Button(app.Tr("team.addMember"), async (_, _) => await app.Mutate("POST", "/api/tenant/members", new { email = email.Text.Trim(), role = Selected(role) }, app.Tr("team.addSuccess", ("email", email.Text.Trim()), ("role", Selected(role)))), accent: true));
        }
        return Ui.Scroll(column);
    }

    static UIElement Logs(AppState app, LogList list)
    {
        var column = Ui.Column(Ui.Title(app.Tr("nav.items.logs")));
        foreach (var log in list.Logs)
            column.Children.Add(Ui.Card(Ui.Column(Ui.Row(Ui.Body(log.Summary), Ui.Pill(log.Badge)), Ui.Hint(log.Details))));
        foreach (var command in list.Commands.Take(40))
            column.Children.Add(Ui.Hint($"{command.Label} · {command.Status} · {command.Details}"));
        return Ui.Scroll(column);
    }

    static ComboBox Combo(List<Option> options, string allId, string allLabel)
    {
        var box = new ComboBox { MinWidth = 140 };
        box.Items.Add(new ComboBoxItem { Content = allLabel, Tag = allId });
        foreach (var option in options) box.Items.Add(new ComboBoxItem { Content = option.Label, Tag = option.Id });
        box.SelectedIndex = 0;
        return box;
    }

    static string Selected(ComboBox box) => box.SelectedItem switch
    {
        ComboBoxItem item => item.Tag?.ToString() ?? "",
        string text => text,
        _ => "",
    };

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
