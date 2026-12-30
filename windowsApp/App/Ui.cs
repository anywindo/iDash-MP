using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.Foundation;

namespace IDash;

internal static class Glyph
{
    public const string Home = "\uE80F";
    public const string Device = "\uE7F4";
    public const string Receipt = "\uE8A1";
    public const string Photo = "\uE91B";
    public const string Lock = "\uE72E";
    public const string Document = "\uE8A5";
    public const string Palette = "\uE790";
    public const string Template = "\uF0E2";
    public const string Shop = "\uE719";
    public const string Payment = "\uE8C7";
    public const string Tag = "\uE8EC";
    public const string Bell = "\uEA8F";
    public const string People = "\uE716";
    public const string History = "\uE81C";
    public const string Library = "\uE8F1";
    public const string Refresh = "\uE72C";
    public const string Add = "\uE710";
    public const string Edit = "\uE70F";
    public const string Delete = "\uE74D";
    public const string Copy = "\uE8C8";
    public const string Open = "\uE8A7";
    public const string Download = "\uE896";
    public const string Upload = "\uE898";
    public const string Save = "\uE74E";
    public const string Sync = "\uE895";
    public const string Send = "\uE724";
    public const string More = "\uE712";
    public const string Chevron = "\uE76C";
    public const string Globe = "\uE774";
    public const string Theme = "\uE793";
    public const string Sound = "\uE767";
    public const string SignOut = "\uF3B1";
    public const string Back = "\uE72B";
    public const string Undo = "\uE7A7";
    public const string Redo = "\uE7A6";
    public const string Camera = "\uE722";
    public const string Print = "\uE749";
    public const string Settings = "\uE713";
    public const string Search = "\uE721";
    public const string Check = "\uE73E";
    public const string Mail = "\uE715";
    public const string Key = "\uE8D7";
    public const string Clock = "\uE823";
    public const string Share = "\uE72D";
    public const string Font = "\uE8D2";
    public const string Layers = "\uE81E";
    public const string Power = "\uE7E8";
    public const string Warning = "\uE7BA";
    public const string Info = "\uE946";
    public const string Person = "\uE77B";
    public const string Money = "\uE8EF";
    public const string Code = "\uE943";
}

internal static class Ui
{
    public static Style Style(string key) => (Style)Application.Current.Resources[key];

    public static FontIcon Icon(string glyph, double size = 16) => new() { Glyph = glyph, FontSize = size };

    public static TextBlock Title(string text) => new() { Text = text, Style = Style("PageTitleStyle") };
    public static TextBlock Section(string text) => new() { Text = text, Style = Style("SectionTitleStyle"), Margin = new Thickness(0, 12, 0, 0) };
    public static TextBlock Strong(string text) => new() { Text = text, Style = Style("StrongWrapStyle") };
    public static TextBlock Body(string text) => new() { Text = text, Style = Style("BodyWrapStyle") };
    public static TextBlock Hint(string text) => new() { Text = text, Style = Style("SecondaryTextStyle") };
    public static TextBlock Value(string text) => new() { Text = text, Style = Style("StatValueStyle") };

    public static InfoBar Error(string text) => Notice(text, InfoBarSeverity.Error);

    public static InfoBar Notice(string text, InfoBarSeverity severity = InfoBarSeverity.Informational, string? title = null) => new()
    {
        Title = title ?? "",
        Message = text,
        Severity = severity,
        IsOpen = true,
        IsClosable = false,
    };

    public static Button Button(string text, RoutedEventHandler click, bool accent = false, string? glyph = null)
    {
        var button = new Button { Content = glyph == null ? text : Labeled(glyph, text) };
        if (glyph != null) AutomationProperties.SetName(button, text);
        if (accent) button.Style = Style("AccentButtonStyle");
        button.Click += click;
        return button;
    }

    public static Button IconButton(string glyph, string label, RoutedEventHandler click)
    {
        var button = new Button { Content = Icon(glyph), Style = Style("SubtleButtonStyle"), Padding = new Thickness(8), VerticalAlignment = VerticalAlignment.Center };
        ToolTipService.SetToolTip(button, label);
        AutomationProperties.SetName(button, label);
        button.Click += click;
        return button;
    }

    public static HyperlinkButton Link(string text, RoutedEventHandler click)
    {
        var link = new HyperlinkButton { Content = text, Padding = new Thickness(0, 4, 0, 4) };
        link.Click += click;
        return link;
    }

    static StackPanel Labeled(string glyph, string text)
    {
        var panel = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        panel.Children.Add(Icon(glyph, 14));
        panel.Children.Add(new TextBlock { Text = text, VerticalAlignment = VerticalAlignment.Center });
        return panel;
    }

    public static StackPanel Row(params UIElement[] children)
    {
        var panel = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
        foreach (var child in children)
        {
            if (child is FrameworkElement element) element.VerticalAlignment = VerticalAlignment.Center;
            panel.Children.Add(child);
        }
        return panel;
    }

    public static WrapPanel Wrap(params UIElement[] children)
    {
        var panel = new WrapPanel();
        foreach (var child in children) panel.Children.Add(child);
        return panel;
    }

    public static StackPanel Column(params UIElement[] children)
    {
        var panel = new StackPanel { Spacing = 12 };
        foreach (var child in children) panel.Children.Add(child);
        return panel;
    }

    public static StackPanel Stack(double spacing, params UIElement[] children)
    {
        var panel = new StackPanel { Spacing = spacing };
        foreach (var child in children) panel.Children.Add(child);
        return panel;
    }

    public static Border Card(UIElement child) => new() { Child = child, Style = Style("CardStyle") };

    public static Border Divider() => new() { Style = Style("DividerStyle") };

    public static Border IconTile(string glyph) => new() { Style = Style("IconTileStyle"), Child = Icon(glyph, 18) };

    /// <summary>A row with a leading icon, a title and description, and trailing content.</summary>
    public static Grid Line(string title, string? description = null, UIElement? trailing = null, string? glyph = null, UIElement? leading = null)
    {
        var grid = new Grid { ColumnSpacing = 16 };
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        leading ??= glyph == null ? null : IconTile(glyph);
        if (leading != null) grid.Children.Add(leading);
        else grid.ColumnDefinitions[0].Width = new GridLength(0);
        if (leading == null) grid.ColumnSpacing = 0;
        var text = Stack(2, Strong(title));
        if (!string.IsNullOrWhiteSpace(description)) text.Children.Add(Hint(description));
        text.VerticalAlignment = VerticalAlignment.Center;
        Grid.SetColumn(text, 1);
        grid.Children.Add(text);
        if (trailing != null)
        {
            if (trailing is FrameworkElement element)
            {
                element.VerticalAlignment = VerticalAlignment.Center;
                if (leading == null) element.Margin = new Thickness(16, 0, 0, 0);
            }
            Grid.SetColumn((FrameworkElement)trailing, 2);
            grid.Children.Add(trailing);
        }
        return grid;
    }

    public static Border Item(string title, string? description = null, UIElement? trailing = null, string? glyph = null, UIElement? leading = null)
    {
        var card = Card(Line(title, description, trailing, glyph, leading));
        card.Padding = new Thickness(16, 12, 16, 12);
        return card;
    }

    public static Button Clickable(string title, string? description, Action click, UIElement? trailing = null, string? glyph = null)
    {
        var end = Row();
        if (trailing != null) end.Children.Add(trailing);
        end.Children.Add(Icon(Glyph.Chevron, 12));
        var button = new Button { Style = Style("CardButtonStyle"), Content = Line(title, description, end, glyph) };
        AutomationProperties.SetName(button, title);
        button.Click += (_, _) => click();
        return button;
    }

    public static Border Setting(string title, string? description, FrameworkElement control, string? glyph = null)
    {
        AutomationProperties.SetName(control, title);
        if (control is ToggleSwitch toggle)
        {
            toggle.OnContent = null;
            toggle.OffContent = null;
            toggle.MinWidth = 0;
        }
        else if (control is TextBox or PasswordBox or ComboBox or NumberBox && double.IsNaN(control.Width))
            control.Width = 280;
        return Item(title, description, control, glyph);
    }

    public static Border Form(params UIElement[] fields) => Card(Column(fields));

    public static Border Empty(string title, string? description = null, string glyph = Glyph.Info)
    {
        var icon = Icon(glyph, 28);
        var heading = Strong(title);
        heading.HorizontalAlignment = HorizontalAlignment.Center;
        var body = Stack(8, icon, heading);
        if (!string.IsNullOrWhiteSpace(description))
        {
            var hint = Hint(description);
            hint.HorizontalAlignment = HorizontalAlignment.Center;
            hint.TextAlignment = TextAlignment.Center;
            body.Children.Add(hint);
        }
        var card = Card(body);
        card.Padding = new Thickness(24, 32, 24, 32);
        return card;
    }

    public static Grid Header(string title, string? subtitle = null, params UIElement[] actions)
    {
        var grid = new Grid { ColumnSpacing = 16, Margin = new Thickness(0, 0, 0, 8) };
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var text = Stack(4, Title(title));
        if (!string.IsNullOrWhiteSpace(subtitle)) text.Children.Add(Hint(subtitle));
        grid.Children.Add(text);
        if (actions.Length > 0)
        {
            var row = Row(actions);
            row.VerticalAlignment = VerticalAlignment.Bottom;
            Grid.SetColumn(row, 1);
            grid.Children.Add(row);
        }
        return grid;
    }

    public static Grid Tiles(IEnumerable<UIElement> tiles, int columns)
    {
        var grid = new Grid { ColumnSpacing = 12, RowSpacing = 12 };
        var list = tiles.ToList();
        columns = Math.Max(1, Math.Min(columns, list.Count));
        for (var c = 0; c < columns; c++) grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        for (var i = 0; i < list.Count; i++)
        {
            if (i % columns == 0) grid.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
            var tile = (FrameworkElement)list[i];
            Grid.SetRow(tile, i / columns);
            Grid.SetColumn(tile, i % columns);
            grid.Children.Add(tile);
        }
        return grid;
    }

    public static SelectorBar Tabs(string[] labels, int selected, Action<int> changed)
    {
        var bar = new SelectorBar();
        foreach (var label in labels) bar.Items.Add(new SelectorBarItem { Text = label });
        bar.SelectedItem = bar.Items[selected];
        bar.SelectionChanged += (sender, _) =>
        {
            var index = sender.Items.IndexOf(sender.SelectedItem);
            if (index < 0 || index == selected) return;
            selected = index;
            changed(index);
        };
        return bar;
    }

    public static Button Menu(string label, params (string Text, string Glyph, Action Action)[] items)
    {
        var flyout = new MenuFlyout { Placement = Microsoft.UI.Xaml.Controls.Primitives.FlyoutPlacementMode.BottomEdgeAlignedRight };
        foreach (var (text, glyph, action) in items)
        {
            var item = new MenuFlyoutItem { Text = text, Icon = Icon(glyph) };
            item.Click += (_, _) => action();
            flyout.Items.Add(item);
        }
        var button = IconButton(Glyph.More, label, (_, _) => { });
        button.Flyout = flyout;
        return button;
    }

    public static Border? Picture(string url, double width, double height, Stretch stretch = Stretch.UniformToFill)
    {
        if (string.IsNullOrEmpty(url) || !ImageLoader.Supports(url)) return null;
        var image = new Image { Stretch = stretch };
        _ = Load(image, url, (int)Math.Ceiling(Math.Max(width, height) * 2));
        return new Border
        {
            Style = Style("CanvasBackdropStyle"),
            Width = width,
            Height = height,
            CornerRadius = new CornerRadius(6),
            VerticalAlignment = VerticalAlignment.Center,
            Child = image,
        };

        static async Task Load(Image image, string url, int size) => image.Source = await ImageLoader.ThumbnailAsync(url, size);
    }

    public static Windows.UI.Color ColorOf(string css, Windows.UI.Color fallback)
    {
        var argb = Native.CssColor(css, (fallback.A << 24) | (fallback.R << 16) | (fallback.G << 8) | fallback.B);
        return Windows.UI.Color.FromArgb((byte)(argb >> 24), (byte)(argb >> 16), (byte)(argb >> 8), (byte)argb);
    }

    public static Button ColorButton(string value, Action<string> changed)
    {
        var color = ColorOf(value, Microsoft.UI.Colors.Black);
        var swatch = new Border { Width = 20, Height = 20, CornerRadius = new CornerRadius(4), Background = new SolidColorBrush(color) };
        var label = new TextBlock { Text = value, VerticalAlignment = VerticalAlignment.Center };
        var picker = new ColorPicker { Color = color, IsAlphaEnabled = false, IsMoreButtonVisible = true, IsColorChannelTextInputVisible = false };
        picker.ColorChanged += (_, e) =>
        {
            var hex = $"#{e.NewColor.R:x2}{e.NewColor.G:x2}{e.NewColor.B:x2}";
            swatch.Background = new SolidColorBrush(e.NewColor);
            label.Text = hex;
            changed(hex);
        };
        return new Button { Content = Row(swatch, label), Flyout = new Flyout { Content = picker } };
    }

    public static NumberBox Number(double value, double min = 0, double max = double.MaxValue, double step = 1) => new()
    {
        Value = value,
        Minimum = min,
        Maximum = max,
        SmallChange = step,
        LargeChange = step * 10,
        SpinButtonPlacementMode = NumberBoxSpinButtonPlacementMode.Compact,
        ValidationMode = NumberBoxValidationMode.InvalidInputOverwritten,
    };

    public static ComboBox Choice(IEnumerable<(string Id, string Label)> options, string selected)
    {
        var box = new ComboBox { MinWidth = 140 };
        foreach (var (id, label) in options)
        {
            var item = new ComboBoxItem { Content = label, Tag = id };
            box.Items.Add(item);
            if (id == selected) box.SelectedItem = item;
        }
        if (box.SelectedItem == null && box.Items.Count > 0) box.SelectedIndex = 0;
        return box;
    }

    public static string Selected(ComboBox box) => box.SelectedItem switch
    {
        ComboBoxItem item => item.Tag?.ToString() ?? "",
        string text => text,
        _ => "",
    };

    public static Border Group(IEnumerable<UIElement> rows)
    {
        var stack = Stack(0);
        var first = true;
        foreach (var row in rows)
        {
            if (!first) stack.Children.Add(Divider());
            first = false;
            stack.Children.Add(new Border { Padding = new Thickness(16, 12, 16, 12), Child = row });
        }
        var card = Card(stack);
        card.Padding = new Thickness(0);
        return card;
    }

    public static Image Brand(double size) => new()
    {
        Source = new BitmapImage(new Uri(Assets.PathOf("brand/app_mark.png"))) { DecodePixelWidth = (int)(size * 2) },
        Width = size,
        Height = size,
    };

    public static ScrollViewer Scroll(UIElement child)
    {
        if (child is FrameworkElement element)
        {
            element.MaxWidth = 1100;
            element.HorizontalAlignment = HorizontalAlignment.Stretch;
        }
        // Keep the padding off the element with MaxWidth, which would otherwise overflow its parent.
        return new ScrollViewer { Content = new Border { Padding = new Thickness(36, 24, 36, 36), Child = child } };
    }

    public static ScrollViewer Centered(UIElement child, double width = 440)
    {
        var card = Card(child);
        card.Width = width;
        card.Padding = new Thickness(28);
        card.HorizontalAlignment = HorizontalAlignment.Center;
        card.VerticalAlignment = VerticalAlignment.Center;
        card.Margin = new Thickness(24);
        var host = new Grid();
        host.Children.Add(card);
        var scroll = new ScrollViewer { Content = host };
        scroll.SizeChanged += (_, e) => host.MinHeight = e.NewSize.Height;
        return scroll;
    }

    public static TextBox Field(string header, string value) => new() { Header = header, Text = value };

    public static Border Pill(StatusBadge badge)
    {
        var tone = badge.Tone switch
        {
            "ok" => "Ok",
            "warn" => "Warn",
            "err" => "Err",
            "accent" => "Accent",
            _ => "Neutral",
        };
        return new Border
        {
            Style = Style($"Pill{tone}Style"),
            CornerRadius = new CornerRadius(10),
            Padding = new Thickness(10, 2, 10, 3),
            Child = new TextBlock { Text = badge.Text, Style = Style($"Pill{tone}TextStyle") },
            VerticalAlignment = VerticalAlignment.Center,
            HorizontalAlignment = HorizontalAlignment.Left,
        };
    }

    public static string Join(params string?[] parts) => string.Join(" · ", parts.Where(p => !string.IsNullOrWhiteSpace(p)));

    public static string TextOf(FrameworkElement element) => element switch
    {
        TextBox box => box.Text,
        PasswordBox box => box.Password,
        _ => "",
    };

    public static ContentDialog Dialog(ContentDialog dialog)
    {
        dialog.Style = Style("DefaultContentDialogStyle");
        if (App.Main?.Content is FrameworkElement root) dialog.RequestedTheme = root.ActualTheme;
        return dialog;
    }

    public static async Task<bool> Confirm(XamlRoot root, string title, string message, string action)
    {
        var dialog = Dialog(new ContentDialog
        {
            Title = title,
            Content = message,
            PrimaryButtonText = action,
            CloseButtonText = AppState.Current?.Tr("common.cancel") ?? "Cancel",
            XamlRoot = root,
            DefaultButton = ContentDialogButton.Primary,
        });
        return await dialog.ShowAsync() == ContentDialogResult.Primary;
    }

    public static async Task<string?> Prompt(XamlRoot root, string title, string header, bool password = false)
    {
        FrameworkElement input = password ? new PasswordBox { Header = header } : new TextBox { Header = header };
        var dialog = Dialog(new ContentDialog
        {
            Title = title,
            Content = input,
            PrimaryButtonText = AppState.Current?.Tr("common.save") ?? "OK",
            CloseButtonText = AppState.Current?.Tr("common.cancel") ?? "Cancel",
            XamlRoot = root,
            DefaultButton = ContentDialogButton.Primary,
        });
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return null;
        return TextOf(input);
    }
}

/// <summary>Lays children out left to right and wraps onto new lines.</summary>
internal sealed partial class WrapPanel : Panel
{
    public double Spacing { get; set; } = 8;

    protected override Size MeasureOverride(Size available)
    {
        double x = 0, y = 0, line = 0, widest = 0;
        foreach (var child in Children)
        {
            child.Measure(new Size(available.Width, double.PositiveInfinity));
            var size = child.DesiredSize;
            if (x > 0 && x + size.Width > available.Width)
            {
                y += line + Spacing;
                x = 0;
                line = 0;
            }
            x += size.Width + Spacing;
            widest = Math.Max(widest, x - Spacing);
            line = Math.Max(line, size.Height);
        }
        return new Size(widest, y + line);
    }

    protected override Size ArrangeOverride(Size final)
    {
        double x = 0, y = 0, line = 0;
        foreach (var child in Children)
        {
            var size = child.DesiredSize;
            if (x > 0 && x + size.Width > final.Width)
            {
                y += line + Spacing;
                x = 0;
                line = 0;
            }
            child.Arrange(new Rect(x, y, size.Width, size.Height));
            x += size.Width + Spacing;
            line = Math.Max(line, size.Height);
        }
        return final;
    }
}
