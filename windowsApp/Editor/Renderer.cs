using System.Runtime.InteropServices.WindowsRuntime;
using System.Numerics;
using System.Text.Json;
using Microsoft.Graphics.Canvas;
using Microsoft.Graphics.Canvas.Brushes;
using Microsoft.Graphics.Canvas.Geometry;
using Microsoft.Graphics.Canvas.Text;
using Microsoft.UI;
using Windows.Foundation;
using Windows.UI;

namespace IDash;

internal static class Renderer
{
    public static void Draw(CanvasDrawingSession ds, EditorSession session, float scale)
    {
        var doc = session.Doc;
        ds.Transform = Matrix3x2.CreateScale(scale) * Matrix3x2.CreateTranslation((float)session.PanX, (float)session.PanY) * ds.Transform;
        ds.Clear(Colors.Transparent);
        ds.FillRectangle(0, 0, doc.Width, doc.Height, Parse(doc.Background, Colors.White));
        var slot = 0;
        Walk(ds, session, doc.Layers, bake: false, ref slot);
        var frame = session.Image(doc.Frame);
        if (frame != null) ds.DrawImage(frame, new Rect(0, 0, doc.Width, doc.Height));
        DrawSelection(ds, session);
        ds.Transform = Matrix3x2.Identity;
    }

    public static async Task<string> Bake(EditorSession session)
    {
        var doc = session.Doc;
        var device = CanvasDevice.GetSharedDevice();
        var target = new CanvasRenderTarget(device, doc.Width, doc.Height, 96);
        using (var ds = target.CreateDrawingSession())
        {
            ds.Clear(Parse(doc.Background, Colors.White));
            var frame = session.Image(doc.Frame);
            if (frame != null) ds.DrawImage(frame, new Rect(0, 0, doc.Width, doc.Height));
            var slot = 0;
            Walk(ds, session, doc.Layers, bake: true, ref slot);
            Punch(ds, doc.Layers, 0, 0);
        }
        using var stream = new MemoryStream();
        await target.SaveAsync(stream.AsRandomAccessStream(), CanvasBitmapFileFormat.Png);
        return "data:image/png;base64," + Convert.ToBase64String(stream.ToArray());
    }

    static void Walk(CanvasDrawingSession ds, EditorSession session, IEnumerable<JsonElement> layers, bool bake, ref int slot)
    {
        foreach (var layer in layers)
        {
            if (!EditorSession.Flag(layer, "visible", true)) continue;
            var type = EditorSession.Str(layer, "type", "slot");
            var x = (float)EditorSession.Num(layer, "x");
            var y = (float)EditorSession.Num(layer, "y");
            var w = (float)EditorSession.Num(layer, "width", 100);
            var h = (float)EditorSession.Num(layer, "height", 100);
            var rotation = (float)EditorSession.Num(layer, "rotation");
            var previous = ds.Transform;
            ds.Transform = Matrix3x2.CreateTranslation(-w / 2, -h / 2)
                * Matrix3x2.CreateScale(EditorSession.Flag(layer, "flipX") ? -1 : 1, EditorSession.Flag(layer, "flipY") ? -1 : 1)
                * Matrix3x2.CreateRotation(rotation * MathF.PI / 180)
                * Matrix3x2.CreateTranslation(x + w / 2, y + h / 2)
                * previous;
            if (type == "slot")
            {
                if (!bake) DrawSlot(ds, session, layer, slot, w, h);
                slot++;
            }
            else
            {
                var opacity = (float)Math.Clamp(EditorSession.Num(layer, "opacity", 1), 0, 1);
                if (opacity < 1)
                {
                    using (ds.CreateLayer(opacity)) DrawLayerBody(ds, session, layer, type, bake, ref slot, w, h);
                }
                else DrawLayerBody(ds, session, layer, type, bake, ref slot, w, h);
            }
            ds.Transform = previous;
        }
    }

    static void DrawLayerBody(CanvasDrawingSession ds, EditorSession session, JsonElement layer, string type, bool bake, ref int slot, float w, float h)
    {
        if (type == "group" && layer.TryGetProperty("children", out var children))
            Walk(ds, session, children.EnumerateArray(), bake, ref slot);
        else DrawContent(ds, session, layer, w, h);
    }

    static void Punch(CanvasDrawingSession ds, IEnumerable<JsonElement> layers, float originX, float originY)
    {
        var previousBlend = ds.Blend;
        ds.Blend = CanvasBlend.Copy;
        foreach (var layer in layers)
        {
            if (!EditorSession.Flag(layer, "visible", true)) continue;
            var x = originX + (float)EditorSession.Num(layer, "x");
            var y = originY + (float)EditorSession.Num(layer, "y");
            if (EditorSession.Str(layer, "type") == "group" && layer.TryGetProperty("children", out var children))
            {
                Punch(ds, children.EnumerateArray(), x, y);
                continue;
            }
            if (EditorSession.Str(layer, "type") != "slot") continue;
            var w = (float)EditorSession.Num(layer, "width", 100);
            var h = (float)EditorSession.Num(layer, "height", 100);
            ds.FillRoundedRectangle(x, y, w, h, (float)EditorSession.Num(layer, "radius"), (float)EditorSession.Num(layer, "radius"), Colors.Transparent);
        }
        ds.Blend = previousBlend;
    }

    static void DrawSlot(CanvasDrawingSession ds, EditorSession session, JsonElement layer, int index, float w, float h)
    {
        var radius = (float)EditorSession.Num(layer, "radius");
        using var geometry = CanvasGeometry.CreateRoundedRectangle(ds, 0, 0, w, h, radius, radius);
        using (ds.CreateLayer(1, geometry))
        {
            ds.FillRectangle(0, 0, w, h, Color.FromArgb(255, 226, 232, 240));
            var photo = session.Preview ? session.Placeholder : null;
            if (photo != null) DrawFitted(ds, photo, w, h, EditorSession.Str(layer, "fit", "cover") == "cover");
        }
        ds.DrawRoundedRectangle(0, 0, w, h, radius, radius, Color.FromArgb(255, 99, 102, 241), Math.Max(2, Math.Min(w, h) / 120));
        var size = Math.Min(64, Math.Max(18, Math.Min(w, h) / 6));
        ds.FillEllipse(size, size, size * 0.7f, size * 0.7f, Color.FromArgb(204, 17, 24, 39));
        ds.DrawText((index + 1).ToString(), size * 0.55f, size * 0.45f, Colors.White, new CanvasTextFormat { FontSize = size * 0.7f });
    }

    static void DrawContent(CanvasDrawingSession ds, EditorSession session, JsonElement layer, float w, float h)
    {
        var type = EditorSession.Str(layer, "type");
        var stroke = EditorSession.Str(layer, "stroke");
        var strokeWidth = (float)EditorSession.Num(layer, "strokeWidth");
        switch (type)
        {
            case "rect":
            case "ellipse":
            case "star":
            case "polygon":
            {
                using var shape = Shape(ds, layer, w, h);
                {
                    if (EditorSession.Str(layer, "fillType") == "gradient")
                    {
                        var angle = EditorSession.Num(layer, "gradientAngle", 45) * Math.PI / 180;
                        var brush = new CanvasLinearGradientBrush(ds, Parse(EditorSession.Str(layer, "gradientColor1"), Color.FromArgb(255, 99, 102, 241)), Parse(EditorSession.Str(layer, "gradientColor2"), Color.FromArgb(255, 236, 72, 153)))
                        {
                            StartPoint = new Vector2(w / 2 - (float)Math.Cos(angle) * w / 2, h / 2 - (float)Math.Sin(angle) * h / 2),
                            EndPoint = new Vector2(w / 2 + (float)Math.Cos(angle) * w / 2, h / 2 + (float)Math.Sin(angle) * h / 2),
                        };
                        ds.FillGeometry(shape, brush);
                    }
                    else
                    {
                        var fill = EditorSession.Str(layer, "fill");
                        if (!string.IsNullOrEmpty(fill)) ds.FillGeometry(shape, Parse(fill, Colors.Transparent));
                    }
                    if (!string.IsNullOrEmpty(stroke) && strokeWidth > 0) ds.DrawGeometry(shape, Parse(stroke, Colors.Black), strokeWidth);
                }
                break;
            }
            case "line":
                ds.FillRectangle(0, 0, w, Math.Max(1, strokeWidth != 0 ? strokeWidth : h != 0 ? h : 4), Parse(stroke, Color.FromArgb(255, 17, 24, 39)));
                break;
            case "arrow":
            {
                var ink = Parse(stroke, Color.FromArgb(255, 17, 24, 39));
                var sw = Math.Max(2, strokeWidth != 0 ? strokeWidth : 6);
                var pl = (float)Positive(layer, "pointerLength", 18);
                var pw = (float)Positive(layer, "pointerWidth", 18);
                var end = Math.Max(0, w - pl);
                if (end > 0) ds.DrawLine(0, h / 2, end, h / 2, ink, sw);
                ds.FillGeometry(CanvasGeometry.CreatePolygon(ds, [new Vector2(w, h / 2), new Vector2(end, h / 2 - pw / 2), new Vector2(end, h / 2 + pw / 2)]), ink);
                break;
            }
            case "text":
                DrawText(ds, layer, w);
                break;
            case "image":
            {
                var image = session.Image(EditorSession.Str(layer, "src"));
                if (image == null) break;
                using var clip = CanvasGeometry.CreateRoundedRectangle(ds, 0, 0, w, h, (float)EditorSession.Num(layer, "radius"), (float)EditorSession.Num(layer, "radius"));
                using (ds.CreateLayer(1, clip))
                    DrawFitted(ds, image, w, h, EditorSession.Str(layer, "fit") == "cover");
                break;
            }
        }
    }

    static void DrawText(CanvasDrawingSession ds, JsonElement layer, float w)
    {
        var size = (float)Positive(layer, "fontSize", 44);
        var align = EditorSession.Str(layer, "align", "center");
        var format = new CanvasTextFormat
        {
            FontFamily = EditorSession.Str(layer, "fontFamily", "Segoe UI").Split(',')[0].Trim(' ', '"', '\''),
            FontSize = size,
            WordWrapping = CanvasWordWrapping.NoWrap,
        };
        var color = Parse(EditorSession.Str(layer, "color"), Color.FromArgb(255, 17, 24, 39));
        var lines = EditorSession.Str(layer, "text").Split('\n');
        var lineHeight = size * (float)Positive(layer, "lineHeight", 1.2);
        for (var i = 0; i < lines.Length; i++)
        {
            if (lines[i].Length == 0) continue;
            using var layout = new CanvasTextLayout(ds, lines[i], format, Math.Max(w, 1), lineHeight);
            var width = (float)layout.LayoutBounds.Width;
            var x = align == "center" ? (w - width) / 2 : align == "right" ? w - width : 0;
            ds.DrawTextLayout(layout, x, i * lineHeight, color);
        }
    }

    static CanvasGeometry Shape(ICanvasResourceCreator resource, JsonElement layer, float w, float h)
    {
        var type = EditorSession.Str(layer, "type");
        if (type == "rect") return CanvasGeometry.CreateRoundedRectangle(resource, 0, 0, Math.Max(1, w), Math.Max(1, h), (float)EditorSession.Num(layer, "radius"), (float)EditorSession.Num(layer, "radius"));
        if (type == "ellipse") return CanvasGeometry.CreateEllipse(resource, w / 2, h / 2, Math.Max(1, w) / 2, Math.Max(1, h) / 2);
        var star = type == "star";
        var n = Math.Clamp((int)Positive(layer, star ? "numPoints" : "sides", star ? 5 : 6), 3, 200);
        var outer = Math.Min(w, h) / 2;
        var inner = outer * (float)Positive(layer, "innerRadiusRatio", 0.45);
        var count = star ? n * 2 : n;
        var points = new Vector2[count];
        for (var i = 0; i < count; i++)
        {
            var r = star && i % 2 == 1 ? inner : outer;
            var a = i * 2 * Math.PI / count - Math.PI / 2;
            points[i] = new Vector2(w / 2 + (float)Math.Cos(a) * r, h / 2 + (float)Math.Sin(a) * r);
        }
        return CanvasGeometry.CreatePolygon(resource, points);
    }

    static void DrawFitted(CanvasDrawingSession ds, CanvasBitmap image, float w, float h, bool cover)
    {
        var iw = (float)image.Size.Width;
        var ih = (float)image.Size.Height;
        if (iw <= 0 || ih <= 0) return;
        var s = cover ? Math.Max(w / iw, h / ih) : Math.Min(w / iw, h / ih);
        ds.DrawImage(image, new Rect((w - iw * s) / 2, (h - ih * s) / 2, iw * s, ih * s));
    }

    static void DrawSelection(CanvasDrawingSession ds, EditorSession session)
    {
        foreach (var layer in EditorSession.Flatten(session.Doc.Layers))
        {
            var id = EditorSession.Str(layer, "id");
            if (!session.Doc.Selection.Contains(id)) continue;
            var x = (float)EditorSession.Num(layer, "x");
            var y = (float)EditorSession.Num(layer, "y");
            var w = (float)EditorSession.Num(layer, "width", 100);
            var h = (float)EditorSession.Num(layer, "height", 100);
            ds.DrawRectangle(x, y, w, h, Colors.DeepSkyBlue, 2);
            ds.FillCircle(x + w, y + h, 6, Colors.DeepSkyBlue);
        }
    }

    static double Positive(JsonElement layer, string key, double fallback)
    {
        var value = EditorSession.Num(layer, key);
        return value > 0 ? value : fallback;
    }

    public static Color Parse(string css, Color fallback)
    {
        if (string.IsNullOrWhiteSpace(css)) return fallback;
        var argb = Native.CssColor(css, unchecked((int)0xFF000000) | (fallback.R << 16) | (fallback.G << 8) | fallback.B);
        return Color.FromArgb((byte)(argb >> 24), (byte)(argb >> 16), (byte)(argb >> 8), (byte)argb);
    }
}
