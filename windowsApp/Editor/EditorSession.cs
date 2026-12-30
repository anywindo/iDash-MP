using System.Runtime.InteropServices.WindowsRuntime;
using System.Text.Json;
using Microsoft.Graphics.Canvas;
using Windows.Storage.Streams;

namespace IDash;

internal sealed class EditorSession : IDisposable
{
    public AppState App { get; }
    public long Id { get; }
    public string Scope { get; }
    public EditorSnapshot Doc { get; private set; } = new();
    public bool Loaded { get; private set; }
    public bool ShowWizard { get; set; }
    public string? Error { get; private set; }
    public int Revision { get; private set; }
    public double Zoom { get; set; } = 1;
    public double PanX { get; set; }
    public double PanY { get; set; }
    public bool PanTool { get; set; }
    public bool Preview { get; set; } = true;
    public event Action? Changed;

    readonly string? _templateId;
    readonly Dictionary<string, CanvasBitmap> _images = [];
    readonly HashSet<string> _failed = [];
    CanvasBitmap? _placeholder;

    public EditorSession(AppState app, string scope, string? templateId)
    {
        App = app;
        Scope = scope;
        _templateId = templateId;
        ShowWizard = templateId == null;
        Id = Native.EditorOpen(scope);
        Native.EditorNotice(Id, message => app.Notify(message));
        _ = LoadAsync();
    }

    public string Resolve(string src) => src.StartsWith("blob:", StringComparison.Ordinal) ? Native.EditorResolve(Id, src) : src;

    public void Refresh()
    {
        Doc = Json.Parse<EditorSnapshot>(Native.EditorSnapshot(Id));
        Revision++;
        Changed?.Invoke();
    }

    public void Perform(string command, object? args = null)
    {
        Native.EditorPerform(Id, command, args == null ? "{}" : Json.Dump(args));
        Refresh();
    }

    async Task LoadAsync()
    {
        try
        {
            await Native.EditorLoad(Id, _templateId);
            Loaded = true;
            Refresh();
            await PrepareAsync();
        }
        catch (Exception e)
        {
            Error = e.Message;
            Changed?.Invoke();
        }
    }

    public async Task PrepareAsync()
    {
        var sources = new HashSet<string> { Doc.Frame, "media/photo-placeholder.webp" };
        foreach (var layer in Flatten(Doc.Layers))
            if (Str(layer, "type") == "image") sources.Add(Str(layer, "src"));
        var changed = false;
        foreach (var src in sources.Where(s => !string.IsNullOrEmpty(s) && !_images.ContainsKey(s) && !_failed.Contains(s)))
        {
            try
            {
                var bitmap = await LoadBitmap(src == "media/photo-placeholder.webp" ? src : Resolve(src));
                if (bitmap == null) { _failed.Add(src); continue; }
                _images[src] = bitmap;
                if (src == "media/photo-placeholder.webp") _placeholder = bitmap;
                changed = true;
            }
            catch { _failed.Add(src); }
        }
        if (changed) { Revision++; Changed?.Invoke(); }
    }

    public CanvasBitmap? Image(string src) => _images.TryGetValue(src, out var bitmap) ? bitmap : null;
    public CanvasBitmap? Placeholder => _placeholder;

    public async Task SaveAsync(bool sync)
    {
        if (!Loaded) return;
        if (Doc.SlotCount <= 0) { App.Notify(App.Tr("editor.toast.needSlot"), true); return; }
        try
        {
            string? baked = null;
            if (Doc.NeedsBake)
            {
                await PrepareAsync();
                baked = await Renderer.Bake(this);
            }
            await Native.EditorSave(Id, baked);
            Refresh();
            App.Refresh();
            App.Notify(App.Tr("editor.toast.saved"));
            if (sync)
            {
                var message = await Native.EditorSync(Id);
                App.Notify(message);
                App.Refresh();
            }
        }
        catch (Exception e) { App.Notify(e.Message, true); }
    }

    public async Task<(string Src, int Width, int Height)> ImportAsync(string path, int maxDim, int maxBytes)
    {
        var device = CanvasDevice.GetSharedDevice();
        using var file = File.OpenRead(path);
        var bitmap = await CanvasBitmap.LoadAsync(device, file.AsRandomAccessStream());
        var scale = Math.Min(1, maxDim / Math.Max(bitmap.SizeInPixels.Width, bitmap.SizeInPixels.Height));
        var width = Math.Max(1, (int)Math.Round(bitmap.SizeInPixels.Width * scale));
        var height = Math.Max(1, (int)Math.Round(bitmap.SizeInPixels.Height * scale));
        var target = new CanvasRenderTarget(device, width, height, 96);
        using (var ds = target.CreateDrawingSession())
        {
            ds.Clear(Microsoft.UI.Colors.Transparent);
            ds.DrawImage(bitmap, new Windows.Foundation.Rect(0, 0, width, height));
        }
        var bytes = await Encode(target, maxBytes);
        var mime = bytes.Mime;
        var data = $"data:{mime};base64,{Convert.ToBase64String(bytes.Data)}";
        var src = Native.EditorIntern(Id, data);
        _images[src] = target;
        return (src, width, height);
    }

    public async Task<Detection> DetectAsync(string frame, int width, int height)
    {
        string raw;
        if (string.IsNullOrEmpty(frame)) raw = await Native.EditorDetectNone(Id, width, height);
        else
        {
            await PrepareAsync();
            var image = Image(frame) ?? await LoadBitmap(Resolve(frame));
            if (image == null) raw = await Native.EditorDetectNone(Id, width, height);
            else raw = await Native.EditorDetect(Id, Rgba(image, width, height), width, height);
        }
        return Json.Parse<Detection>(raw);
    }

    public static byte[] Rgba(CanvasBitmap image, int width, int height)
    {
        var device = image.Device;
        var target = new CanvasRenderTarget(device, width, height, 96);
        using (var ds = target.CreateDrawingSession())
        {
            ds.Clear(Microsoft.UI.Colors.Transparent);
            ds.DrawImage(image, new Windows.Foundation.Rect(0, 0, width, height));
        }
        var bgra = target.GetPixelBytes();
        var rgba = new byte[bgra.Length];
        for (var i = 0; i < bgra.Length; i += 4)
        {
            rgba[i] = bgra[i + 2];
            rgba[i + 1] = bgra[i + 1];
            rgba[i + 2] = bgra[i];
            rgba[i + 3] = bgra[i + 3];
        }
        return rgba;
    }

    async Task<CanvasBitmap?> LoadBitmap(string src)
    {
        var device = CanvasDevice.GetSharedDevice();
        if (src.StartsWith("data:", StringComparison.Ordinal))
        {
            var comma = src.IndexOf(',');
            if (comma < 0) return null;
            var bytes = Convert.FromBase64String(src[(comma + 1)..]);
            using var stream = new MemoryStream(bytes);
            return await CanvasBitmap.LoadAsync(device, stream.AsRandomAccessStream());
        }
        if (src.StartsWith("http://", StringComparison.Ordinal) || src.StartsWith("https://", StringComparison.Ordinal))
        {
            using var client = new HttpClient();
            var bytes = await client.GetByteArrayAsync(src);
            using var stream = new MemoryStream(bytes);
            return await CanvasBitmap.LoadAsync(device, stream.AsRandomAccessStream());
        }
        var local = Assets.PathOf(src.TrimStart('/'));
        if (!File.Exists(local)) return null;
        using var file = File.OpenRead(local);
        return await CanvasBitmap.LoadAsync(device, file.AsRandomAccessStream());
    }

    static async Task<(byte[] Data, string Mime)> Encode(CanvasRenderTarget target, int maxBytes)
    {
        using var png = new MemoryStream();
        await target.SaveAsync(png.AsRandomAccessStream(), CanvasBitmapFileFormat.Png);
        if (png.Length <= maxBytes) return (png.ToArray(), "image/png");
        using var jpeg = new MemoryStream();
        await target.SaveAsync(jpeg.AsRandomAccessStream(), CanvasBitmapFileFormat.Jpeg, 0.85f);
        return (jpeg.ToArray(), "image/jpeg");
    }

    public static IEnumerable<JsonElement> Flatten(IEnumerable<JsonElement> layers)
    {
        foreach (var layer in layers)
        {
            yield return layer;
            if (layer.TryGetProperty("children", out var children) && children.ValueKind == JsonValueKind.Array)
                foreach (var child in Flatten(children.EnumerateArray())) yield return child;
        }
    }

    public static string Str(JsonElement layer, string key, string fallback = "") =>
        layer.TryGetProperty(key, out var value) && value.ValueKind == JsonValueKind.String ? value.GetString() ?? fallback : fallback;

    public static double Num(JsonElement layer, string key, double fallback = 0) =>
        layer.TryGetProperty(key, out var value) && value.ValueKind == JsonValueKind.Number ? value.GetDouble() : fallback;

    public static bool Flag(JsonElement layer, string key, bool fallback = false) =>
        layer.TryGetProperty(key, out var value) ? value.ValueKind == JsonValueKind.True || (value.ValueKind != JsonValueKind.False && fallback) : fallback;

    public void Dispose()
    {
        Native.EditorNotice(Id, null);
        Native.EditorClose(Id);
    }
}
