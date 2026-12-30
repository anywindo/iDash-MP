using System.Text.Json;
using Microsoft.Graphics.Canvas.UI.Xaml;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using Windows.System;

namespace IDash;

internal sealed class EditorPane : UserControl
{
    readonly AppState _app;
    readonly EditorSession _session;
    readonly CanvasControl _canvas = new() { ClearColor = Microsoft.UI.Colors.Transparent };
    readonly StackPanel _side = new() { Spacing = 12 };
    readonly TextBlock _status = Ui.Hint("");
    readonly AppBarButton _undo;
    readonly AppBarButton _redo;
    string? _dragId;
    string _dragMode = "move";
    bool _dragging;
    int _fits = -1;
    Windows.Foundation.Point _press;

    public EditorPane(AppState app, EditorSession session)
    {
        _app = app;
        _session = session;
        _session.Changed += RebuildSide;
        Unloaded += (_, _) => _session.Changed -= RebuildSide;
        var root = new Grid();
        root.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        root.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
        _undo = Command(Glyph.Undo, _app.Tr("editor.toolbar.undo"), () => _session.Perform("undo"));
        _redo = Command(Glyph.Redo, _app.Tr("editor.toolbar.redo"), () => _session.Perform("redo"));
        var bar = Toolbar();
        Grid.SetRow(bar, 0);
        var body = new Grid { ColumnSpacing = 12, Padding = new Thickness(12, 0, 12, 12) };
        body.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        body.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(320) });
        _canvas.Draw += (_, e) => Renderer.Draw(e.DrawingSession, _session, (float)_session.Zoom);
        _canvas.PointerPressed += OnPress;
        _canvas.PointerMoved += OnMove;
        _canvas.PointerReleased += OnRelease;
        _canvas.PointerWheelChanged += OnWheel;
        _canvas.SizeChanged += (_, _) => { if (_fits < 0) Fit(); };
        var stage = new Border { Style = Ui.Style("CanvasBackdropStyle"), Child = _canvas };
        var side = Ui.Card(new ScrollViewer { Content = _side, Padding = new Thickness(16) });
        side.Padding = new Thickness(0);
        Grid.SetColumn(side, 1);
        body.Children.Add(stage);
        body.Children.Add(side);
        Grid.SetRow(body, 1);
        root.Children.Add(bar);
        root.Children.Add(body);
        Content = root;
        KeyDown += OnKey;
        IsTabStop = true;
        UseSystemFocusVisuals = false;
        Loaded += (_, _) =>
        {
            Focus(FocusState.Programmatic);
            if (_session.ShowWizard) _ = WizardAsync();
        };
        RebuildSide();
    }

    static AppBarButton Command(string glyph, string label, Action action, bool showLabel = false)
    {
        var button = new AppBarButton { Icon = Ui.Icon(glyph), Label = label, LabelPosition = showLabel ? CommandBarLabelPosition.Default : CommandBarLabelPosition.Collapsed };
        ToolTipService.SetToolTip(button, label);
        button.Click += (_, _) => action();
        return button;
    }

    Grid Toolbar()
    {
        var bar = new Grid { Padding = new Thickness(8, 4, 12, 4), ColumnSpacing = 8 };
        bar.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        bar.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        bar.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var commands = new CommandBar { DefaultLabelPosition = CommandBarDefaultLabelPosition.Right, Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent), IsDynamicOverflowEnabled = true, HorizontalAlignment = HorizontalAlignment.Left };
        _status.MaxWidth = 220;
        commands.PrimaryCommands.Add(Command(Glyph.Back, _app.Tr("editor.toolbar.back"), () => _ = LeaveAsync()));
        commands.PrimaryCommands.Add(new AppBarSeparator());
        commands.PrimaryCommands.Add(_undo);
        commands.PrimaryCommands.Add(_redo);
        commands.PrimaryCommands.Add(new AppBarSeparator());
        commands.PrimaryCommands.Add(Command(Glyph.Camera, _app.Tr("editor.layers.addSlot"), () => _session.Perform("add", new { type = "slot" }), true));
        var shapes = new MenuFlyout();
        foreach (var tool in new[] { "rect", "ellipse", "star", "polygon", "line", "arrow" })
        {
            var type = tool;
            var item = new MenuFlyoutItem { Text = _app.Tr("editor.tools." + type), Icon = Ui.Icon(LayerGlyph(type)) };
            item.Click += (_, _) => _session.Perform("add", new { type });
            shapes.Items.Add(item);
        }
        var shape = new AppBarButton { Icon = Ui.Icon("\uE739"), Label = _app.Tr("editor.tools.rect"), Flyout = shapes };
        ToolTipService.SetToolTip(shape, _app.Tr("editor.tools.ariaLabel"));
        commands.PrimaryCommands.Add(shape);
        commands.PrimaryCommands.Add(Command(Glyph.Font, _app.Tr("editor.tools.text"), () => _session.Perform("add", new { type = "text" }), true));
        commands.PrimaryCommands.Add(Command(Glyph.Photo, _app.Tr("editor.layerTypes.image"), () => _ = AddImage(), true));
        commands.PrimaryCommands.Add(new AppBarSeparator());
        commands.PrimaryCommands.Add(Command(Glyph.Upload, _app.Tr("editor.toolbar.uploadFrame"), () => _ = UploadFrame()));
        commands.PrimaryCommands.Add(Command("\uE9A6", _app.Tr("editor.inspector.fit"), Fit));
        bar.Children.Add(commands);
        _status.VerticalAlignment = VerticalAlignment.Center;
        _status.TextWrapping = TextWrapping.NoWrap;
        _status.TextTrimming = TextTrimming.CharacterEllipsis;
        Grid.SetColumn(_status, 1);
        bar.Children.Add(_status);
        var save = Ui.Row(
            Ui.Button(_app.Tr("editor.toolbar.saveAndSync"), (_, _) => _ = _session.SaveAsync(true), glyph: Glyph.Sync),
            Ui.Button(_app.Tr("editor.toolbar.saveTemplate"), (_, _) => _ = _session.SaveAsync(false), accent: true, Glyph.Save));
        Grid.SetColumn(save, 2);
        bar.Children.Add(save);
        return bar;
    }

    static string LayerGlyph(string type) => type switch
    {
        "slot" => Glyph.Camera,
        "rect" => "\uE739",
        "ellipse" => "\uEA3A",
        "star" => "\uE734",
        "polygon" => "\uE8B9",
        "line" => "\uE738",
        "arrow" => "\uE72A",
        "text" => Glyph.Font,
        "image" => Glyph.Photo,
        _ => Glyph.Layers,
    };

    void Fit()
    {
        var doc = _session.Doc;
        var w = _canvas.ActualWidth;
        var h = _canvas.ActualHeight;
        if (doc.Width <= 0 || doc.Height <= 0 || w <= 0 || h <= 0) return;
        _fits = doc.Fits;
        _session.Zoom = Math.Clamp(Math.Min((w - 48) / doc.Width, (h - 48) / doc.Height), 0.05, 8);
        _session.PanX = (w - doc.Width * _session.Zoom) / 2;
        _session.PanY = (h - doc.Height * _session.Zoom) / 2;
        _canvas.Invalidate();
    }

    void RebuildSide()
    {
        var doc = _session.Doc;
        _status.Text = _session.Error ?? Ui.Join(doc.Name, $"{doc.Width}×{doc.Height}", _app.Tr(doc.Dirty ? "editor.toolbar.unsaved" : "editor.toolbar.saved"));
        _undo.IsEnabled = doc.CanUndo;
        _redo.IsEnabled = doc.CanRedo;
        if (doc.Fits != _fits) Fit();
        _canvas.Invalidate();
        if (_dragging) return;
        _side.Children.Clear();

        var current = Selected();
        if (current != null)
        {
            var layer = current.Value;
            var id = EditorSession.Str(layer, "id");
            _side.Children.Add(Ui.Strong(_app.Tr("editor.inspector.title")));
            _side.Children.Add(Ui.Tiles([
                Number(id, "x", "X", EditorSession.Num(layer, "x")),
                Number(id, "y", "Y", EditorSession.Num(layer, "y")),
                Number(id, "width", _app.Tr("editor.inspector.width"), EditorSession.Num(layer, "width", 100)),
                Number(id, "height", _app.Tr("editor.inspector.height"), EditorSession.Num(layer, "height", 100)),
                Number(id, "rotation", _app.Tr("editor.inspector.rotation"), EditorSession.Num(layer, "rotation")),
            ], 2));
            if (EditorSession.Str(layer, "type") == "text")
            {
                var text = new TextBox { Header = _app.Tr("editor.inspector.text"), AcceptsReturn = true, TextWrapping = TextWrapping.Wrap };
                text.Text = EditorSession.Str(layer, "text");
                text.LostFocus += (_, _) =>
                {
                    var next = text.Text.Replace("\r", "\n");
                    if (next != EditorSession.Str(layer, "text")) _session.Perform("edit", new { id, changes = new { text = next } });
                };
                _side.Children.Add(text);
            }
            _side.Children.Add(Ui.Wrap(
                Ui.Button(_app.Tr("editor.inspector.duplicate"), (_, _) => _session.Perform("duplicate"), glyph: Glyph.Copy),
                Ui.Button(_app.Tr("editor.inspector.delete"), (_, _) => _session.Perform("delete", new { id }), glyph: Glyph.Delete)));
            _side.Children.Add(Ui.Divider());
        }
        else if (doc.Selection.Count > 1)
        {
            _side.Children.Add(Ui.Strong(_app.Tr("editor.inspector.selectedLayers", ("count", doc.Selection.Count))));
            _side.Children.Add(Ui.Wrap(
                Ui.Button(_app.Tr("editor.layerTypes.group"), (_, _) => _session.Perform("group"), glyph: Glyph.Layers),
                Ui.Button(_app.Tr("editor.inspector.duplicate"), (_, _) => _session.Perform("duplicate"), glyph: Glyph.Copy),
                Ui.Button(_app.Tr("editor.inspector.delete"), (_, _) => _session.Perform("delete"), glyph: Glyph.Delete)));
            _side.Children.Add(Ui.Divider());
        }

        _side.Children.Add(Ui.Strong(_app.Tr("editor.layers.title", ("count", doc.Layers.Count))));
        if (doc.Layers.Count == 0) _side.Children.Add(Ui.Hint(_app.Tr("editor.layers.empty")));
        else
        {
            var list = new ListView { SelectionMode = ListViewSelectionMode.Single, MaxHeight = 260 };
            foreach (var layer in doc.Layers.AsEnumerable().Reverse())
            {
                var id = EditorSession.Str(layer, "id");
                var type = EditorSession.Str(layer, "type");
                var name = EditorSession.Str(layer, "name");
                var label = name.Length > 0 ? name : _app.Tr("editor.layerTypes." + type);
                var item = new ListViewItem { Content = Ui.Row(Ui.Icon(LayerGlyph(type), 14), new TextBlock { Text = label, TextTrimming = TextTrimming.CharacterEllipsis }), Tag = id };
                AutomationProperties.SetName(item, label);
                list.Items.Add(item);
                if (doc.Selection.Contains(id)) list.SelectedItem = item;
            }
            list.SelectionChanged += (_, _) =>
            {
                if (list.SelectedItem is ListViewItem { Tag: string id } && !(doc.Selection.Count == 1 && doc.Selection[0] == id))
                    DispatcherQueue.TryEnqueue(() => _session.Perform("select", new { id }));
            };
            _side.Children.Add(list);
        }

        _side.Children.Add(Ui.Divider());
        _side.Children.Add(Ui.Strong(_app.Tr("editor.settings.infoTitle")));
        var title = new TextBox { Header = _app.Tr("editor.settings.name"), Text = doc.Name, MaxLength = 120 };
        title.LostFocus += (_, _) => { if (title.Text != _session.Doc.Name) _session.Perform("template", new { changes = new { name = title.Text } }); };
        _side.Children.Add(title);
        var preset = Ui.Choice(_app.Config.Presets.Select(p => (p.Id, _app.Tr(p.Label))), doc.PresetId);
        preset.Header = _app.Tr("editor.settings.preset");
        preset.HorizontalAlignment = HorizontalAlignment.Stretch;
        preset.SelectionChanged += (_, _) =>
        {
            var id = Ui.Selected(preset);
            if (id != _session.Doc.PresetId) DispatcherQueue.TryEnqueue(() => _session.Perform("preset", new { id }));
        };
        _side.Children.Add(preset);
    }

    NumberBox Number(string id, string key, string label, double value)
    {
        var box = Ui.Number(Math.Round(value, 2), -100_000, 100_000);
        box.Header = label;
        box.SpinButtonPlacementMode = NumberBoxSpinButtonPlacementMode.Hidden;
        box.ValueChanged += (_, e) =>
        {
            if (double.IsNaN(e.NewValue) || e.NewValue == Math.Round(value, 2)) return;
            var next = e.NewValue;
            DispatcherQueue.TryEnqueue(() => _session.Perform("edit", new { id, changes = new Dictionary<string, double> { [key] = next } }));
        };
        return box;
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
        _session.Zoom = Math.Clamp(_session.Zoom * (delta > 0 ? 1.1 : 0.9), 0.05, 8);
        _canvas.Invalidate();
    }

    void OnKey(object sender, KeyRoutedEventArgs e)
    {
        if (e.OriginalSource is TextBox or PasswordBox) return;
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
        var name = new TextBox { Header = _app.Tr("editor.wizard.name"), PlaceholderText = _app.Tr("editor.wizard.namePlaceholder") };
        var frameNote = Ui.Hint(_app.Tr("editor.wizard.dropHint"));
        string frame = "";
        var width = 0;
        var height = 0;
        var dialog = Ui.Dialog(new ContentDialog
        {
            Title = _app.Tr("editor.wizard.titleNew"),
            Content = Ui.Column(
                Ui.Hint(_app.Tr("editor.wizard.fullEditorDesc")),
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
                }, glyph: Glyph.Upload),
                frameNote
            ),
            PrimaryButtonText = _app.Tr("editor.wizard.openFull"),
            SecondaryButtonText = _app.Tr("editor.wizard.quickMode"),
            CloseButtonText = _app.Tr("editor.wizard.close"),
            DefaultButton = ContentDialogButton.Primary,
            XamlRoot = XamlRoot,
        });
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
