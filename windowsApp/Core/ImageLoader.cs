using System.Runtime.InteropServices;
using System.Runtime.InteropServices.WindowsRuntime;
using Microsoft.Graphics.Canvas;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Media.Imaging;
using SkiaSharp;
using Windows.Graphics.DirectX;
using Windows.Graphics.Imaging;

namespace IDash;

/// <summary>Loads images from URLs, data URLs, and bundled assets, including WebP on systems without that codec.</summary>
internal static class ImageLoader
{
    static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(60) };
    static readonly SemaphoreSlim Gate = new(6);
    static readonly Dictionary<(string Src, int Size), Task<ImageSource?>> Thumbnails = [];

    readonly record struct Pixels(byte[] Data, int Width, int Height);

    public static bool Supports(string src) =>
        src.StartsWith("data:", StringComparison.Ordinal) ? src.Contains(',')
        : IsRemote(src) || AssetPath(src) != null;

    static bool IsRemote(string src) =>
        src.StartsWith("http://", StringComparison.OrdinalIgnoreCase) || src.StartsWith("https://", StringComparison.OrdinalIgnoreCase);

    static string? AssetPath(string src)
    {
        if (src.Length == 0 || src.Contains(':')) return null;
        var relative = src.StartsWith('/') ? "media" + src : src;
        var path = Assets.PathOf(relative);
        return File.Exists(path) ? path : null;
    }

    static async Task<byte[]> ReadAsync(string src)
    {
        if (src.StartsWith("data:", StringComparison.Ordinal)) return DecodeDataUrl(src);
        if (IsRemote(src)) return await Http.GetByteArrayAsync(src).ConfigureAwait(false);
        var path = AssetPath(src) ?? throw new InvalidDataException("Unsupported image source");
        return await File.ReadAllBytesAsync(path).ConfigureAwait(false);
    }

    static byte[] DecodeDataUrl(string src)
    {
        var body = new string(src[(src.IndexOf(',') + 1)..].Where(c => !char.IsWhiteSpace(c)).ToArray()).Replace('-', '+').Replace('_', '/');
        if (body.Length % 4 != 0) body = body.PadRight(body.Length + 4 - body.Length % 4, '=');
        return Convert.FromBase64String(body);
    }

    static bool IsWebp(byte[] bytes) =>
        bytes.Length >= 12 && bytes.AsSpan(0, 4).SequenceEqual("RIFF"u8) && bytes.AsSpan(8, 4).SequenceEqual("WEBP"u8);

    static Pixels DecodeWebp(byte[] bytes, int maxDim)
    {
        using var data = SKData.CreateCopy(bytes);
        using var codec = SKCodec.Create(data) ?? throw new InvalidDataException("Invalid WebP image");
        var info = new SKImageInfo(codec.Info.Width, codec.Info.Height, SKColorType.Bgra8888, SKAlphaType.Premul);
        using var bitmap = new SKBitmap(info);
        var result = codec.GetPixels(info, bitmap.GetPixels());
        if (result is not (SKCodecResult.Success or SKCodecResult.IncompleteInput)) throw new InvalidDataException("Invalid WebP image");
        var (width, height) = Fit(info.Width, info.Height, maxDim);
        if (width == info.Width && height == info.Height) return Copy(bitmap);
        using var scaled = bitmap.Resize(new SKImageInfo(width, height, SKColorType.Bgra8888, SKAlphaType.Premul), new SKSamplingOptions(SKCubicResampler.Mitchell))
            ?? throw new InvalidDataException("Could not scale WebP image");
        return Copy(scaled);
    }

    static Pixels Copy(SKBitmap bitmap)
    {
        var row = bitmap.Width * 4;
        var pixels = new byte[row * bitmap.Height];
        var start = bitmap.GetPixels();
        for (var y = 0; y < bitmap.Height; y++) Marshal.Copy(start + y * bitmap.RowBytes, pixels, y * row, row);
        return new Pixels(pixels, bitmap.Width, bitmap.Height);
    }

    static (int Width, int Height) Fit(int width, int height, int maxDim)
    {
        var scale = Math.Min(1.0, (double)maxDim / Math.Max(width, height));
        return (Math.Max(1, (int)Math.Round(width * scale)), Math.Max(1, (int)Math.Round(height * scale)));
    }

    static async Task<Pixels> DecodeAsync(byte[] bytes, int maxDim)
    {
        if (IsWebp(bytes)) return await Task.Run(() => DecodeWebp(bytes, maxDim)).ConfigureAwait(false);
        using var stream = new MemoryStream(bytes);
        var decoder = await BitmapDecoder.CreateAsync(stream.AsRandomAccessStream());
        var (width, height) = Fit((int)decoder.PixelWidth, (int)decoder.PixelHeight, maxDim);
        var transform = new BitmapTransform { ScaledWidth = (uint)width, ScaledHeight = (uint)height, InterpolationMode = BitmapInterpolationMode.Fant };
        var provider = await decoder.GetPixelDataAsync(BitmapPixelFormat.Bgra8, BitmapAlphaMode.Premultiplied, transform, ExifOrientationMode.RespectExifOrientation, ColorManagementMode.DoNotColorManage);
        var rotated = decoder.OrientedPixelWidth != decoder.PixelWidth;
        return new Pixels(provider.DetachPixelData(), rotated ? height : width, rotated ? width : height);
    }

    /// <summary>Must be called on the UI thread.</summary>
    public static Task<ImageSource?> ThumbnailAsync(string src, int maxDim)
    {
        var key = (src, maxDim);
        if (Thumbnails.TryGetValue(key, out var cached)) return cached;
        if (Thumbnails.Count > 200) Thumbnails.Clear();
        var task = LoadThumbnailAsync(src, maxDim);
        Thumbnails[key] = task;
        _ = Forget(key, task);
        return task;

        static async Task Forget((string, int) key, Task<ImageSource?> task)
        {
            if (await task == null) Thumbnails.Remove(key);
        }
    }

    static async Task<ImageSource?> LoadThumbnailAsync(string src, int maxDim)
    {
        await Gate.WaitAsync();
        try
        {
            var bytes = await ReadAsync(src);
            var pixels = await DecodeAsync(bytes, maxDim);
            var bitmap = new WriteableBitmap(pixels.Width, pixels.Height);
            using (var target = bitmap.PixelBuffer.AsStream()) target.Write(pixels.Data);
            bitmap.Invalidate();
            return bitmap;
        }
        catch { return null; }
        finally { Gate.Release(); }
    }

    public static async Task<CanvasBitmap> CanvasAsync(CanvasDevice device, string src) => await CanvasAsync(device, await ReadAsync(src));

    public static async Task<CanvasBitmap> FileAsync(CanvasDevice device, string path) => await CanvasAsync(device, await File.ReadAllBytesAsync(path));

    static async Task<CanvasBitmap> CanvasAsync(CanvasDevice device, byte[] bytes)
    {
        if (IsWebp(bytes))
        {
            var pixels = await Task.Run(() => DecodeWebp(bytes, 8192));
            return CanvasBitmap.CreateFromBytes(device, pixels.Data, pixels.Width, pixels.Height, DirectXPixelFormat.B8G8R8A8UIntNormalized);
        }
        using var stream = new MemoryStream(bytes);
        return await CanvasBitmap.LoadAsync(device, stream.AsRandomAccessStream());
    }
}
