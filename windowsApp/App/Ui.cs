using Microsoft.UI;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Windows.UI;

namespace IDash;

internal static class Ui
{
    public static TextBlock Title(string text) => new() { Text = text, FontSize = 22, FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, TextWrapping = TextWrapping.Wrap };
    public static TextBlock Body(string text) => new() { Text = text, TextWrapping = TextWrapping.Wrap };
    public static TextBlock Hint(string text) => new() { Text = text, Opacity = 0.7, TextWrapping = TextWrapping.Wrap, FontSize = 12 };
    public static TextBlock Error(string text) => new() { Text = text, Foreground = new SolidColorBrush(Colors.IndianRed), TextWrapping = TextWrapping.Wrap };

    public static Button Button(string text, RoutedEventHandler click, bool accent = false)
    {
        var button = new Button { Content = text, Margin = new Thickness(0, 0, 8, 8) };
        if (accent) button.Style = (Style)Application.Current.Resources["AccentButtonStyle"];
        button.Click += click;
        return button;
    }

    public static StackPanel Row(params UIElement[] children)
    {
        var panel = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        foreach (var child in children) panel.Children.Add(child);
        return panel;
    }

    public static StackPanel Column(params UIElement[] children)
    {
        var panel = new StackPanel { Spacing = 10 };
        foreach (var child in children) panel.Children.Add(child);
        return panel;
    }

    public static Border Card(UIElement child) => new()
    {
        Child = child,
        Padding = new Thickness(14),
        CornerRadius = new CornerRadius(8),
        Background = (Brush)Application.Current.Resources["CardBackgroundFillColorDefaultBrush"],
        Margin = new Thickness(0, 0, 0, 8),
    };

    public static ScrollViewer Scroll(UIElement child) => new() { Content = child, Padding = new Thickness(20) };

    public static TextBox Field(string header, string value) => new() { Header = header, Text = value };

    public static Border Pill(StatusBadge badge)
    {
        var color = badge.Tone switch
        {
            "ok" => Colors.SeaGreen,
            "warn" => Colors.DarkGoldenrod,
            "err" => Colors.IndianRed,
            "accent" => Colors.RoyalBlue,
            _ => Colors.Gray,
        };
        return new Border
        {
            Background = new SolidColorBrush(Color.FromArgb(40, color.R, color.G, color.B)),
            CornerRadius = new CornerRadius(10),
            Padding = new Thickness(8, 2, 8, 2),
            Child = new TextBlock { Text = badge.Text, FontSize = 12 },
            VerticalAlignment = VerticalAlignment.Center,
        };
    }

    public static string TextOf(FrameworkElement element) => element switch
    {
        TextBox box => box.Text,
        PasswordBox box => box.Password,
        _ => "",
    };

    public static async Task<bool> Confirm(XamlRoot root, string title, string message, string action)
    {
        var dialog = new ContentDialog
        {
            Title = title,
            Content = message,
            PrimaryButtonText = action,
            CloseButtonText = AppState.Current?.Tr("common.cancel") ?? "Cancel",
            XamlRoot = root,
            DefaultButton = ContentDialogButton.Primary,
        };
        return await dialog.ShowAsync() == ContentDialogResult.Primary;
    }

    public static async Task<string?> Prompt(XamlRoot root, string title, string header, bool password = false)
    {
        FrameworkElement input = password ? new PasswordBox { Header = header } : new TextBox { Header = header };
        var dialog = new ContentDialog
        {
            Title = title,
            Content = input,
            PrimaryButtonText = AppState.Current?.Tr("common.save") ?? "OK",
            CloseButtonText = AppState.Current?.Tr("common.cancel") ?? "Cancel",
            XamlRoot = root,
        };
        if (await dialog.ShowAsync() != ContentDialogResult.Primary) return null;
        return TextOf(input);
    }
}
