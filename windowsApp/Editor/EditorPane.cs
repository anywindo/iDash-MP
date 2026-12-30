using System.Text.Json;
using Microsoft.Graphics.Canvas.UI.Xaml;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Windows.System;

namespace IDash;

internal sealed class EditorPane : UserControl
{
    readonly AppState _app;
    readonly EditorSession _session;
    readonly CanvasControl _canvas = new();
    readonly StackPanel _side = new() { Spacing = 8, Width = 300 };
    readonly TextBlock _status = new() { Opacity = 0.7 };
    string? _dragId;
    string _dragMode = "move";
    bool _dragging;
    Windows.Foundation.Point _press;

    public EditorPane(AppState app, EditorSession session)
    {
        _app = app;
        _session = session;
        _session.Changed += RebuildSide;
        var root = new Grid();
        root.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        root.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
        var bar = Toolbar();
        Grid.SetRow(bar, 0);
        var body = new Grid();
        body.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        body.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        _canvas.Draw += (_, e) => Renderer.Draw(e.DrawingSession, _session, (float)_session.Zoom);
        _canvas.PointerPressed += OnPress;
        _canvas.PointerMoved += OnMove;
        _canvas.PointerReleased += OnRelease;
        _canvas.PointerWheelChanged += OnWheel;
        var sideScroll = new ScrollViewer { Content = _side, Width = 320, Padding = new Thickness(12) };
        Grid.SetColumn(sideScroll, 1);
        body.Children.Add(_canvas);
        body.Children.Add(sideScroll);
        Grid.SetRow(body, 1);
        root.Children.Add(bar);
        root.Children.Add(body);
        Content = root;
        KeyDown += OnKey;
        IsTabStop = true;
        Loaded += (_, _) =>
        {
            Focus(FocusState.Programmatic);
            if (_session.ShowWizard) _ = WizardAsync();
        };
        RebuildSide();
    }

    StackPanel Toolbar()
    {
        var bar = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 4, Padding = new Thickness(8) };
        void Add(string label, Action action) => bar.Children.Add(Ui.Button(label, (_, _) => action()));
        Add(_app.Tr("editor.toolbar.back"), () => _ = LeaveAsync());
        Add(_app.Tr("editor.toolbar.undo"), () => _session.Perform("undo"));
        Add(_app.Tr("editor.toolbar.redo"), () => _session.Perform("redo"));
        foreach (var tool in new[] { "slot", "rect", "ellipse", "star", "polygon", "line", "arrow", "text", "image" })
        {
            var type = tool;
            Add(type, () =>
            {
                if (type == "image") _ = AddImage();
                else _session.Perform("add", new { type });
            });
        }
        Add(_app.Tr("editor.toolbar.saveTemplate"), () => _ = _session.SaveAsync(false));
        Add(_app.Tr("editor.toolbar.saveAndSync"), () => _ = _session.SaveAsync(true));
        Add(_app.Tr("editor.toolbar.uploadFrame"), () => _ = UploadFrame());
        bar.Children.Add(_status);
        return bar;
    }

    void RebuildSide()
    {
        _status.Text = _session.Error ?? $"{_session.Doc.Name} · {_session.Doc.Width}×{_session.Doc.Height} · {_session.Doc.SlotCount}";
        _side.Children.Clear();
        _side.Children.Add(Ui.Title(_session.Doc.Name));
        var name = new TextBox { Header = _app.Tr("editor.inspector.name"), Text = _session.Doc.Name };
        name.LostFocus += (_, _) => _session.Perform("template", new { changes = new { name = name.Text } });
        _side.Children.Add(name);
        var preset = new ComboBox { Header = _app.Tr("editor.settings.preset"), ItemsSource = _app.Config.Presets.Select(p => p.Id).ToList(), SelectedItem = _session.Doc.PresetId };
        preset.SelectionChanged += (_, _) => { if (preset.SelectedItem is string id && id != _session.Doc.PresetId) _session.Perform("preset", new { id }); };
        _side.Children.Add(preset);
        _side.Children.Add(Ui.Body(_app.Tr("editor.layers.title")));
        foreach (var layer in _session.Doc.Layers.AsEnumerable().Reverse())
        {
            var id = EditorSession.Str(layer, "id");
            var label = $"{EditorSession.Str(layer, "type")} {EditorSession.Str(layer, "name")}".Trim();
            var selected = _session.Doc.Selection.Contains(id);
            _side.Children.Add(Ui.Button(label, (_, _) => _session.Perform("select", new { id }), selected));
        }
        var current = Selected();
        if (current != null)
        {
            var id = EditorSession.Str(current.Value, "id");
            Number(id, "x", EditorSession.Num(current.Value, "x"));
            Number(id, "y", EditorSession.Num(current.Value, "y"));
            Number(id, "width", EditorSession.Num(current.Value, "width", 100));
            Number(id, "height", EditorSession.Num(current.Value, "height", 100));
            Number(id, "rotation", EditorSession.Num(current.Value, "rotation"));
            if (EditorSession.Str(current.Value, "type") == "text")
            {
                var text = new TextBox { Header = _app.Tr("editor.inspector.text"), Text = EditorSession.Str(current.Value, "text"), AcceptsReturn = true };
                text.LostFocus += (_, _) => _session.Perform("edit", new { id, changes = new { text = text.Text } });
                _side.Children.Add(text);
            }
            _side.Children.Add(Ui.Row(
                Ui.Button(_app.Tr("editor.inspector.delete"), (_, _) => _session.Perform("delete", new { id })),
                Ui.Button(_app.Tr("editor.inspector.duplicate"), (_, _) => _session.Perform("duplicate")),
                Ui.Button(_app.Tr("editor.inspector.group"), (_, _) => _session.Perform("group"))
            ));
        }
        _canvas.Invalidate();
    }

    void Number(string id, string key, double value)
    {
        var box = new TextBox { Header = key, Text = value.ToString("0.##") };
        box.LostFocus += (_, _) =>
        {
            if (double.TryParse(box.Text, out var next)) _session.Perform("edit", new { id, changes = new Dictionary<string, double> { [key] = next } });
        };
        _side.Children.Add(box);
    }

    JsonElement? Selected()
    {
        if (_session.Doc.Selection.Count != 1) return null;
        var id = _session.Doc.Selection[0];
        foreach (var layer in EditorSession.Flatten(_session.Doc.Layers))
            if (EditorSession.Str(layer, "id") == id) return layer;
        return null;
    }

    (double X, double Y) CanvasPoint(PointerRoutedEventArgs e)
    {
        var p = e.GetCurrentPoint(_canvas).Position;
        return ((p.X - _session.PanX) / _session.Zoom, (p.Y - _session.PanY) / _session.Zoom);
    }

    void OnPress(object sender, PointerRoutedEventArgs e)
    {
        _canvas.CapturePointer(e.Pointer);
        var point = e.GetCurrentPoint(_canvas).Position;
        _press = point;
        if (_session.PanTool) return;
        var (x, y) = CanvasPoint(e);
        var hit = Native.EditorHit(_session.Id, x, y, 8 / _session.Zoom);
        _dragId = hit;
        _dragMode = "move";
        if (hit != null)
        {
            var layer = EditorSession.Flatten(_session.Doc.Layers).FirstOrDefault(l => EditorSession.Str(l, "id") == hit);
            if (layer.ValueKind != JsonValueKind.Undefined)
            {
                var lx = EditorSession.Num(layer, "x") + EditorSession.Num(layer, "width", 100);
                var ly = EditorSession.Num(layer, "y") + EditorSession.Num(layer, "height", 100);
                if (Math.Abs(x - lx) < 12 / _session.Zoom && Math.Abs(y - ly) < 12 / _session.Zoom) _dragMode = "resize";
            }
            _session.Perform("select", new { id = hit });
            Native.EditorBeginDrag(_session.Id, hit);
            _dragging = true;
        }
        else _session.Perform("select", new { id = (string?)null });
    }

    void OnMove(object sender, PointerRoutedEventArgs e)
    {
        if (!_canvas.PointerCaptures?.Contains(e.Pointer) ?? true) return;
        if (!e.GetCurrentPoint(_canvas).Properties.IsLeftButtonPressed) return;
        var point = e.GetCurrentPoint(_canvas).Position;
        if (_session.PanTool || _dragId == null)
        {
            _session.PanX += point.X - _press.X;
            _session.PanY += point.Y - _press.Y;
            _press = point;
            _canvas.Invalidate();
            return;
        }
        if (!_dragging) return;
        var (x, y) = CanvasPoint(e);
        Native.EditorDrag(_session.Id, _dragMode, x, y, 3 / _session.Zoom);
        _session.Refresh();
    }

    void OnRelease(object sender, PointerRoutedEventArgs e)
    {
        if (_dragging) Native.EditorEndDrag(_session.Id);
        _dragging = false;
        _dragId = null;
        _canvas.ReleasePointerCapture(e.Pointer);
        _session.Refresh();
    }

    void OnWheel(object sender, PointerRoutedEventArgs e)
    {
        var delta = e.GetCurrentPoint(_canvas).Properties.MouseWheelDelta;
        _session.Zoom = Math.Clamp(_session.Zoom * (delta > 0 ? 1.1 : 0.9), 0.2, 8);
        _canvas.Invalidate();
    }

    void OnKey(object sender, KeyRoutedEventArgs e)
    {
        var ctrl = Microsoft.UI.Input.InputKeyboardSource.GetKeyStateForCurrentThread(VirtualKey.Control).HasFlag(Windows.UI.Core.CoreVirtualKeyStates.Down);
        if (ctrl && e.Key == VirtualKey.Z) { _session.Perform(Shift() ? "redo" : "undo"); e.Handled = true; }
        else if (ctrl && e.Key == VirtualKey.Y) { _session.Perform("redo"); e.Handled = true; }
        else if (ctrl && e.Key == VirtualKey.C) { _session.Perform("copy"); e.Handled = true; }
        else if (ctrl && e.Key == VirtualKey.V) { _session.Perform("paste"); e.Handled = true; }
        else if (ctrl && e.Key == VirtualKey.D) { _session.Perform("duplicate"); e.Handled = true; }
        else if (ctrl && e.Key == VirtualKey.G) { _session.Perform(Shift() ? "ungroup" : "group"); e.Handled = true; }
        else if (ctrl && e.Key == VirtualKey.A) { _session.Perform("selectAll"); e.Handled = true; }
        else if (ctrl && e.Key == VirtualKey.S) { _ = _session.SaveAsync(Shift()); e.Handled = true; }
        else if (e.Key == VirtualKey.Delete) { _session.Perform("delete", new { unlocked = true }); e.Handled = true; }
        else if (e.Key == VirtualKey.Left) { _session.Perform("nudge", new { dx = Shift() ? -10 : -1, dy = 0 }); e.Handled = true; }
        else if (e.Key == VirtualKey.Right) { _session.Perform("nudge", new { dx = Shift() ? 10 : 1, dy = 0 }); e.Handled = true; }
        else if (e.Key == VirtualKey.Up) { _session.Perform("nudge", new { dx = 0, dy = Shift() ? -10 : -1 }); e.Handled = true; }
        else if (e.Key == VirtualKey.Down) { _session.Perform("nudge", new { dx = 0, dy = Shift() ? 10 : 1 }); e.Handled = true; }
        else if (e.Key == VirtualKey.H) { _session.PanTool = true; e.Handled = true; }
        else if (e.Key == VirtualKey.V) { _session.PanTool = false; e.Handled = true; }
    }

    static bool Shift() => Microsoft.UI.Input.InputKeyboardSource.GetKeyStateForCurrentThread(VirtualKey.Shift).HasFlag(Windows.UI.Core.CoreVirtualKeyStates.Down);

    async Task AddImage()
    {
        var path = await Screens.PickImageAsync();
        if (path == null) return;
        try
        {
            var image = await _session.ImportAsync(path, 1600, 400 * 1024);
            _session.Perform("image", new { src = image.Src, width = image.Width, height = image.Height });
        }
        catch (Exception e) { _app.Notify(e.Message, true); }
    }

    async Task UploadFrame()
    {
        var path = await Screens.PickImageAsync();
        if (path == null) return;
        try
        {
            var image = await _session.ImportAsync(path, 4096, 2 * 1024 * 1024);
            var preset = Native.FramePreset(_session.Id, image.Width, image.Height);
            var found = await _session.DetectAsync(image.Src, preset.W, preset.H);
            _session.Perform("applySlots", new { frame = image.Src, width = image.Width, height = image.Height });
            _app.Notify(found.Notice);
        }
        catch (Exception e) { _app.Notify(e.Message, true); }
    }

    async Task LeaveAsync()
    {
        if (_session.Doc.Dirty && _session.Doc.CanUndo)
        {
            var ok = await Ui.Confirm(XamlRoot, _app.Tr("mobile.discardTitle"), _app.Tr("mobile.discardBody"), _app.Tr("mobile.discard"));
            if (!ok) return;
        }
        _app.CloseEditor();
    }

    async Task WizardAsync()
    {
        var name = new TextBox { Header = _app.Tr("editor.wizard.name") };
        var frameNote = new TextBlock { Text = _app.Tr("editor.wizard.dropHint"), TextWrapping = TextWrapping.Wrap };
        string frame = "";
        var width = 0;
        var height = 0;
        var dialog = new ContentDialog
        {
            Title = _app.Tr("editor.wizard.titleNew"),
            Content = Ui.Column(
                Ui.Button(_app.Tr("editor.wizard.fullEditor"), (_, _) => { }),
                name,
                Ui.Button(_app.Tr("mobile.pickFrame"), async (_, _) =>
                {
                    var path = await Screens.PickImageAsync();
                    if (path == null) return;
                    var image = await _session.ImportAsync(path, 4096, 2 * 1024 * 1024);
                    var size = Native.WizardSize(_session.Id, image.Width, image.Height);
                    var found = await _session.DetectAsync(image.Src, size.W, size.H);
                    frame = image.Src;
                    width = size.W;
                    height = size.H;
                    frameNote.Text = found.Status;
                }),
                frameNote
            ),
            PrimaryButtonText = _app.Tr("editor.wizard.openFull"),
            SecondaryButtonText = _app.Tr("editor.wizard.quickMode"),
            CloseButtonText = _app.Tr("editor.wizard.close"),
            XamlRoot = XamlRoot,
        };
        var result = await dialog.ShowAsync();
        _session.ShowWizard = false;
        if (result == ContentDialogResult.None) return;
        if (result == ContentDialogResult.Primary && string.IsNullOrWhiteSpace(name.Text) && frame.Length == 0)
        {
            _session.Perform("create", new { blank = true });
            return;
        }
        if (result == ContentDialogResult.Secondary && (string.IsNullOrWhiteSpace(name.Text) || frame.Length == 0))
        {
            _app.Notify(_app.Tr(string.IsNullOrWhiteSpace(name.Text) ? "editor.toast.wizardNeedName" : "editor.toast.wizardNeedFrame"), true);
            return;
        }
        _session.Perform("create", new { name = name.Text, description = "", tags = "", theme = "General", style = "Light", frame, width, height });
        if (result == ContentDialogResult.Secondary) await _session.SaveAsync(false);
    }
}
