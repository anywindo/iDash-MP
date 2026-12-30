using System.Text.Json;
using Microsoft.UI.Dispatching;
using Microsoft.UI.Xaml;

namespace IDash;

internal enum Phase { Loading, SignedOut, NeedsLegal, Failed, Ready }

internal sealed class AppState
{
    public static AppState? Current { get; private set; }
    public static WinStore Store { get; } = new();

    public event Action? Changed;
    public AppConfig Config { get; private set; } = new();
    public Phase Phase { get; private set; } = Phase.Loading;
    public string? Failure { get; private set; }
    public Account Account { get; set; } = new();
    public string Destination { get; set; } = "overview";
    public string? DeviceId { get; set; }
    public string TemplateScope { get; set; } = "local";
    public EditorSession? Editor { get; set; }
    public string? Toast { get; private set; }
    public bool ToastFailed { get; private set; }
    public int Revision { get; private set; }
    public bool Busy { get; private set; }
    public string Theme { get; private set; } = "system";
    public bool Sound { get; private set; } = true;
    public string Language => Config.Language;

    readonly DispatcherQueue _ui;
    CancellationTokenSource? _toast;

    public AppState(DispatcherQueue ui)
    {
        _ui = ui;
        Current = this;
    }

    public static void Ui(Action action)
    {
        var state = Current;
        if (state == null) return;
        if (state._ui.HasThreadAccess) action();
        else state._ui.TryEnqueue(() => action());
    }

    public string Tr(string key, params (string Name, object Value)[] vars)
    {
        var text = Config.Strings.TryGetValue(key, out var found) ? found : key;
        foreach (var (name, value) in vars) text = text.Replace("{{" + name + "}}", Convert.ToString(value) ?? "");
        return text;
    }

    public async Task StartAsync()
    {
        try
        {
            Native.Open();
            Config = Json.Parse<AppConfig>(await Native.Call("config", "{}"));
            Theme = Config.Theme;
            Sound = Config.Sound;
            ApplyTheme();
            Native.Observe(SessionChanged, _ =>
            {
                Revision++;
                Changed?.Invoke();
            });
        }
        catch (Exception e)
        {
            Phase = Phase.Failed;
            Failure = e.Message;
            Changed?.Invoke();
        }
    }

    async void SessionChanged(string? user)
    {
        Editor = null;
        DeviceId = null;
        Destination = "overview";
        Phase = Phase.Loading;
        Changed?.Invoke();
        if (user == null)
        {
            Phase = Phase.SignedOut;
            Changed?.Invoke();
            return;
        }
        await BootAsync();
    }

    public async Task BootAsync()
    {
        Phase = Phase.Loading;
        Changed?.Invoke();
        try
        {
            var raw = await Native.Call("boot", "{}");
            var boot = Json.Parse<BootResult>(raw);
            if (boot.NeedsLegal) Phase = Phase.NeedsLegal;
            else
            {
                Account = Json.Parse<Account>(raw);
                Phase = Phase.Ready;
            }
        }
        catch (Exception e)
        {
            Phase = Phase.Failed;
            Failure = e.Message;
        }
        Changed?.Invoke();
    }

    public async Task<T> Load<T>(string method, object? args = null)
    {
        var raw = await Native.Call(method, args == null ? "{}" : Json.Dump(args));
        return Json.Parse<T>(raw);
    }

    public async Task Call(string method, object? args = null) => await Native.Call(method, args == null ? "{}" : Json.Dump(args));

    public async Task<JsonElement> Api(string method, string path, object? body = null)
    {
        var args = new Dictionary<string, object?> { ["method"] = method, ["path"] = path };
        if (body != null) args["body"] = body;
        return Json.Parse<JsonElement>(await Native.Call("api", Json.Dump(args)));
    }

    public async Task Run(Func<Task<string?>> work, Action? then = null)
    {
        if (Busy) return;
        Busy = true;
        Changed?.Invoke();
        try
        {
            var message = await work();
            Revision++;
            if (!string.IsNullOrEmpty(message)) Notify(message);
            then?.Invoke();
        }
        catch (Exception e) { Notify(e.Message, failed: true); }
        finally
        {
            Busy = false;
            Changed?.Invoke();
        }
    }

    public Task Mutate(string method, string path, object? body, string message, Action? then = null) =>
        Run(async () =>
        {
            await Api(method, path, body);
            return message;
        }, then);

    public void Notify(string text, bool failed = false)
    {
        Toast = text;
        ToastFailed = failed;
        Changed?.Invoke();
        _toast?.Cancel();
        _toast = new CancellationTokenSource();
        var token = _toast.Token;
        _ = Task.Delay(failed ? 8000 : 4000, token).ContinueWith(_ =>
        {
            if (token.IsCancellationRequested) return;
            Ui(() =>
            {
                Toast = null;
                Changed?.Invoke();
            });
        }, TaskScheduler.Default);
    }

    public void DismissToast()
    {
        _toast?.Cancel();
        Toast = null;
    }

    public void Go(string destination)
    {
        DeviceId = null;
        Destination = destination;
        Refresh();
    }

    public void Refresh()
    {
        Revision++;
        Changed?.Invoke();
    }

    public async Task SetLanguage(string language)
    {
        var raw = await Native.Call("preferences", Json.Dump(new { language }));
        Config.Strings = Json.Parse<Dictionary<string, string>>(raw);
        Config.Language = language;
        Revision++;
        Changed?.Invoke();
    }

    public async Task SetTheme(string theme)
    {
        Theme = theme;
        ApplyTheme();
        await Call("preferences", new { theme });
    }

    public async Task SetSound(bool sound)
    {
        Sound = sound;
        await Call("preferences", new { sound });
    }

    public void ApplyTheme()
    {
        if (App.Main?.Content is FrameworkElement root)
        {
            root.RequestedTheme = Theme switch
            {
                "dark" => ElementTheme.Dark,
                "light" => ElementTheme.Light,
                _ => ElementTheme.Default,
            };
            App.Main.AppWindow.TitleBar.PreferredTheme = Theme switch
            {
                "dark" => Microsoft.UI.Windowing.TitleBarTheme.Dark,
                "light" => Microsoft.UI.Windowing.TitleBarTheme.Light,
                _ => Microsoft.UI.Windowing.TitleBarTheme.UseDefaultAppMode,
            };
        }
    }

    public async Task SwitchTenant(string id)
    {
        if (id == Account.Tenant.Id) return;
        try
        {
            Account = await Load<Account>("switchTenant", new { id });
            Destination = "overview";
            DeviceId = null;
            Editor = null;
            Revision++;
            Changed?.Invoke();
        }
        catch (Exception e) { Notify(e.Message, failed: true); }
    }

    public async Task SignOut()
    {
        try { await Call("signOut"); }
        catch (Exception e) { Notify(e.Message, failed: true); }
    }

    public void OpenEditor(string scope, string? id)
    {
        Editor = new EditorSession(this, scope, id);
        Changed?.Invoke();
    }

    public void CloseEditor()
    {
        Editor?.Dispose();
        Editor = null;
        Revision++;
        Changed?.Invoke();
    }
}
