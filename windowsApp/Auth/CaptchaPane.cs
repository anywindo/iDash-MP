using System.Runtime.InteropServices.WindowsRuntime;
using Microsoft.UI.Xaml.Controls;
using Microsoft.Web.WebView2.Core;
using Windows.Storage.Streams;

namespace IDash;

internal sealed class CaptchaPane : UserControl
{
    readonly WebView2 _view = new() { Height = 70, MinWidth = 300, DefaultBackgroundColor = Microsoft.UI.Colors.Transparent };
    public string? Token { get; private set; }
    public string? Error { get; private set; }
    public event Action? Changed;

    public CaptchaPane()
    {
        Content = _view;
        _view.WebMessageReceived += OnMessage;
    }

    public async Task StartAsync(string siteKey, string origin, bool dark, string language)
    {
        Token = null;
        Error = null;
        await _view.EnsureCoreWebView2Async();
        var key = new string(siteKey.Where(c => char.IsLetterOrDigit(c) || c is '-' or '_').ToArray());
        var theme = dark ? "dark" : "light";
        var html = $$$"""
            <!doctype html><html><head><meta name="color-scheme" content="{{{theme}}}">
            <style>html,body{margin:0;padding:0;background:transparent;overflow:hidden}</style>
            <script>
            function post(k,v){window.chrome.webview.postMessage([k,v])}
            function ready(){turnstile.render('#w',{sitekey:'{{{key}}}',theme:'{{{theme}}}',language:'{{{language}}}',size:'flexible',
            callback:function(t){post('ok',t)},'expired-callback':function(){post('expired','')},'error-callback':function(c){post('error',String(c))}})}
            </script>
            <script src="https://challenges.cloudflare.com/turnstile/v0/api.js?onload=ready&render=explicit" async defer onerror="post('error','network')"></script>
            </head><body><div id="w"></div></body></html>
            """;
        // Turnstile checks the page origin, so serve the widget document from the dashboard host.
        var page = origin.TrimEnd('/') + "/winui-captcha";
        var core = _view.CoreWebView2;
        core.Settings.IsWebMessageEnabled = true;
        core.AddWebResourceRequestedFilter(page, CoreWebView2WebResourceContext.Document);
        core.WebResourceRequested += (_, e) =>
        {
            if (!string.Equals(e.Request.Uri, page, StringComparison.OrdinalIgnoreCase)) return;
            var bytes = System.Text.Encoding.UTF8.GetBytes(html);
            var stream = new MemoryStream(bytes).AsRandomAccessStream();
            e.Response = core.Environment.CreateWebResourceResponse(stream, 200, "OK", "Content-Type: text/html; charset=utf-8");
        };
        _view.Source = new Uri(page);
    }

    void OnMessage(WebView2 sender, CoreWebView2WebMessageReceivedEventArgs args)
    {
        try
        {
            var body = System.Text.Json.JsonSerializer.Deserialize<string[]>(args.WebMessageAsJson);
            if (body is not { Length: 2 }) return;
            switch (body[0])
            {
                case "ok": Token = body[1]; Error = null; break;
                case "expired": Token = null; break;
                default: Token = null; Error = body[1]; break;
            }
            Changed?.Invoke();
        }
        catch { /* ignore malformed widget messages */ }
    }
}
